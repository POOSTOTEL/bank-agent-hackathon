# agent-processor

Цикл агента: по реплике пользователя строит и выполняет цепочку шагов через инструменты, пишет трассу каждого шага, объясняет прошлый ответ, прогоняет сравнение моделей. Порт 8082, схема PostgreSQL `agent`, Redis.

## Запуск

```bash
export JAVA_HOME="C:/Users/Lenovo/.jdks/openjdk-21.0.2"   # только в этой среде
./mvnw -f agent-processor/pom.xml test                    # тесты: Testcontainers (PostgreSQL, Redis), WireMock вместо соседей
docker compose up -d --build --no-deps agent-processor    # сервис в Docker
curl http://127.0.0.1:8082/actuator/health
```

Вне Docker сервис ждёт PostgreSQL, Redis и Kafka на `localhost` (значения по умолчанию в `application.yml`). Миграции Flyway выполняются при старте.

## API (`/internal/v1`)

| Метод | URI | Что делает |
|---|---|---|
| POST | `/turns` | Ход диалога: ответ агента `AgentReply` со статусом, фактами, допущениями, пробелами, шагами и действиями для UI |
| GET | `/turns/{turnId}` | Завершённый ход с трассой |
| POST | `/events` | Событие намерения платежа (подтверждено, отменено, истекло, заменено, подтверждение не удалось): шаг `DIALOG_EVENT` в трассе, обновление состояния, сообщение для чата |
| GET | `/model-profiles` | Профили моделей из `llm-service` |
| POST | `/evals` | Запуск сравнения моделей; 202 и id прогона сразу, прогон идёт в фоне |
| GET | `/evals`, `/evals/{runId}` | Последние 50 прогонов (без разбора по сценариям); прогон с разбором |

Ошибки - ProblemDetail из `platform-commons`, тексты кодов сервиса в `messages_*.properties`.

## Как устроен ход

1. Подсказки словаря: `retrieval-processor /text/normalize`. Сбой словаря не останавливает ход, шаг `TEXT_NORMALIZATION` фиксирует, что подсказок нет.
2. Цикл: `llm-service /v1/agent/step` -> вызовы инструментов -> результаты модели -> ... до финального ответа. Пределы `agent.max-steps` (8 шагов модели) и `agent.turn-timeout` (60 с). Исчерпание предела даёт статус `INCOMPLETE` и текст «что успел / что не успел»; факты такого ответа - итоги успешных шагов. Каждый вызов модели, инструмента и словаря выполняется в отдельном виртуальном потоке и прерывается, когда время хода вышло, даже если он начался до этого: ход не длится дольше `agent.turn-timeout`, а фасад ждёт агента 75 с. Прерванный вызов инструмента записывается шагом `FAILED` с кодом `TIME_LIMIT_REACHED` и текстом «результат вызова неизвестен».
3. Инструмент: имя и record параметров - из `contracts` (`AgentTool`), JSON Schema строится по record (`ToolSchemas`), описание для модели - `tool-descriptions.properties`. Аргументы проверяются по схеме; неизвестный инструмент, ошибка схемы и повтор того же вызова с теми же аргументами в одном ходе возвращаются модели как результат с `error`, инструмент при этом не исполняется.
4. Результат инструмента - `ToolResult {data, sources, suggestions, error}`. Ошибка соседа превращается в `error {code, message, retryable}` с локализованным текстом из ProblemDetail.
5. Финальный ответ: факт остаётся фактом, только если его `stepId` указывает на шаг этого хода (по id шага или id вызова инструмента) или прошлого хода того же чата; иначе он переносится в допущения с пометкой «нет источника». `CLARIFICATION` даёт `NEEDS_CLARIFICATION`, `missing` и `reason` пишутся шагом `CLARIFICATION`.
6. Действия для UI строит код по результатам инструментов: `SHOW_PAYMENT_CONFIRMATION` - только для намерения, созданного `prepare_payment` в этом ходе; `OPEN_OTP_DIALOG` - только когда `request_otp_dialog` нашёл ожидающее намерение. Если показана карточка платежа, а текст модели не просит подтверждения, текст заменяется на «Черновик платежа подготовлен. Подтвердите отправку».
7. Недоступная модель или ответ без вызовов и без финала: статус `FAILED`, `errorCode`, понятный текст с советом, событие аудита `ERROR`.

Подписи нет ни в одном инструменте; `prepare_payment` принимает только ссылку на источник реквизитов (`basedOnDocumentId` или `counterpartyId`), сумму, назначение и выбор из вариантов банка (`counterpartyAccountChoice`, `payerAccount`); проверку выбора делает `payment-processor`.

## Инструменты

| Инструмент | Сосед |
|---|---|
| `get_client_profile`, `get_balances` | `bank-adapter` |
| `find_counterparties` | `retrieval-processor /counterparties/resolve` |
| `find_payments`, `prepare_payment`, `get_pending_payment`, `cancel_payment` | `payment-processor` |
| `request_otp_dialog` | `payment-processor` (проверка ожидающего намерения), действие `OPEN_OTP_DIALOG` |
| `forecast_cash_flow` | `forecast-processor` |
| `get_reasoning_trace` | своя БД: реплика и ответ прошлого хода с шагами, фактами, допущениями, пробелами, а для уточнения - `missing` и `clarificationReason` |

## Данные

- `agent_turn` - ход: текст, статус, ответ целиком. `agent_step` - номер, тип, инструмент, аргументы, краткий итог, источники, статус, ошибка, длительность, найденные объекты. `llm_call` - профиль, модель, версия промпта, запрос и ответ (JSONB), токены, задержка; партиции по месяцу, задача в 03:00 UTC создаёт партиции текущего и следующего месяца.
- `eval_run`, `eval_result` - прогоны сравнения моделей; доли хранятся с четырьмя знаками.
- Redis `agent:{chatId}:state` (TTL `agent.state-ttl`, 1 ч): ожидаемое уточнение, найденные объекты, id активного намерения. Redis - кэш: при промахе или сбое состояние собирается из трассы последних ходов чата.

## Сравнение моделей

Эталон - `contracts/reference/scenarios.yaml` (в classpath из модуля `contracts`). Для каждого выбранного профиля и сценария выполняется один шаг модели с историей сценария, подсказками словаря и признаком ожидающего платежа; инструменты не исполняются, банк не вызывается. Ход совпал, если первый вызов инструмента (или вид финала) равен ожидаемому или одной из альтернатив; параметры сравниваются по правилам из шапки `scenarios.yaml`, даты `${today-30d}` и т.п. - относительно сегодняшней даты в `agent.bank-zone`. Метрики профиля: доля верного хода, доля верных параметров, задержка p50/p95 (ближайший ранг, только успешные шаги), токены, стоимость по ценам профиля (нет цен - `null`), число сбоев. Прогоны выполняются по одному, сценарии прогона - в `agent.eval.parallelism` потоков.

## Настройки

| Настройка | Переменная | По умолчанию |
|---|---|---|
| `agent.max-steps` | - | 8 |
| `agent.turn-timeout` | - | 60s |
| `agent.bank-zone` | - | Europe/Minsk |
| `agent.state-ttl` | - | 1h |
| `agent.eval.parallelism` | - | 4 |
| `spring.datasource.*` | `POSTGRES_HOST`, `POSTGRES_PORT`, `POSTGRES_DB`, `DB_USER`, `DB_PASSWORD` | localhost, 5432, bankagent, agent, agent |
| `spring.data.redis.*` | `REDIS_HOST`, `REDIS_PORT` | localhost, 6379 |
| `platform.audit.bootstrap-servers` | `KAFKA_BOOTSTRAP_SERVERS` | localhost:9092 |
| адреса соседей | `LLM_SERVICE_URL`, `RETRIEVAL_PROCESSOR_URL`, `PAYMENT_PROCESSOR_URL`, `FORECAST_PROCESSOR_URL`, `BANK_ADAPTER_URL` | localhost и порты раздела 3 архитектуры |

Таймаут чтения `llm-service` - 60 с, остальных соседей - 20-30 с (`platform.http.clients.*`). Эти таймауты ограничивают отдельный вызов; ход в целом ограничивает `agent.turn-timeout`.

## Аудит и метрики

Аудит: `LLM_CALL` на каждый шаг модели, `TOOL_CALL` на каждый вызов инструмента, `ERROR` на сбой соседа и проваленный ход. Метрики Micrometer (экспорт OTLP из `platform-commons`): `agent.turn.duration`, `agent.turn.steps`, `agent.tool.duration`, `agent.tool.errors`, `agent.llm.latency`, `agent.llm.tokens`, `agent.eval.runs`.

## Допущения

- Ход, остановленный пределом, не помечается ошибкой: статус `INCOMPLETE`, `errorCode` пустой, код предела - в последнем шаге.
- Вызов, прерванный по времени хода, мог успеть выполниться на стороне соседа: например, `prepare_payment` мог создать намерение, о котором ход не узнал. Такое намерение не подписано, в чат не показано и истекает само; в ответе вызов назван незавершённым.
- Факт может ссылаться на шаг по id вызова инструмента: модели известен именно он.
- Прогон сравнения, прерванный перезапуском сервиса, остаётся в статусе `RUNNING`.
