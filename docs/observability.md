# Наблюдаемость

Трассы, метрики и логи всех сервисов уходят по OTLP в контейнер `otel-lgtm` (Tempo, Prometheus, Loki, Grafana). Журнал аудита лежит в PostgreSQL (`audit.audit_event`), переписка и вызовы моделей - в схемах сервисов.

## Запуск

В `.env` задайте `OTEL_EXPORTER_OTLP_ENDPOINT=http://otel-lgtm:4318` (или передайте переменную в окружении команды) и поднимите стенд с профилем:

```
docker compose --profile observability up -d --build
```

Grafana: `http://127.0.0.1:3000`, вход не нужен. Дашборды - в папке **Bank Agent**. Данные Tempo, Prometheus и Loki живут внутри контейнера `otel-lgtm` и пропадают при его пересоздании; журнал аудита в PostgreSQL остаётся.

## Идентификаторы

| Идентификатор | Откуда | Где искать |
|---|---|---|
| `traceId` | Создаёт `chat-facade` на входящем запросе или продолжает присланный `traceparent` (nginx только пробрасывает) | Tempo; поле `traceId` и метка `trace_id` в Loki; колонка `trace_id` журнала аудита; поле `traceId` в ответе с ошибкой (Problem) |
| `requestId` | Заголовок `X-Request-ID`; без него фасад создаёт UUID и возвращает в ответе | Loki (`requestId`); журнал доступа `edge`; `bank-adapter` передаёт его в банк |
| `chatId`, `turnId`, `clientId`, `userId` | Заголовки `X-Chat-Id`, `X-Turn-Id`, `X-Client-Id`, `X-User-Id` между сервисами | Loki; журнал аудита; `facade.chat_message`, `agent.agent_turn`, `agent.llm_call` |

У каждой записи лога Java-сервисов и `llm-service` в Loki есть поля `traceId`, `spanId`, `requestId`, `clientId`, `userId`, `chatId`, `turnId` (structured metadata), уровень `severity_text` и сервис `service_name`. В stdout контейнера те же записи - JSON.

### Найти запрос по `traceId`

- Трасса: Grafana -> Explore -> Tempo -> TraceQL, в поле запроса - сам `traceId`.
- Логи всех сервисов этого запроса: Explore -> Loki, `{service_name=~".+"} | trace_id="<traceId>"`. В деталях записи ссылка `trace_id` открывает трассу; из трассы кнопка **Related logs** ведёт обратно в логи.
- События аудита: дашборд «Аудит», поле `traceId`.

### По `chatId`

- Дашборд «Аудит», поле `chatId`: все события диалога по порядку, в колонке `trace_id` - ссылка на трассу каждого хода.
- Логи: `{service_name=~".+"} | chatId="<chatId>"`.

### По `requestId`

- Логи: `{service_name=~".+"} | requestId="<requestId>"`, из записи - переход в трассу.
- Журнал доступа nginx: `docker compose logs edge | grep <requestId>` (`edge` пишет JSON с `requestId` и `traceparent` только в stdout, в Loki его нет).

## Дашборды

| Дашборд | Источник | Что показывает |
|---|---|---|
| **Сервисы** | Prometheus, Loki, журнал аудита | На связи ли сервис (метрики за последние 2 минуты); доля ответов без 5xx; частота, p95 и ошибки входящих запросов; самые медленные эндпоинты; вызовы банка по HTTP-статусу и их p95; повторы запросов к банку (события `BANK_API_CALL` с попыткой больше 1); отставание потребителя аудита по `audit.events.v1`; публикация событий аудита (`published`, `failed`, `dropped`); последние WARN и ERROR |
| **Агент и LLM** | Prometheus, журнал аудита | Ходов за период; доли ходов с уточнением, с ошибкой (`FAILED`) и незавершённых; ходы по итогу; p50/p95 длительности хода; число шагов; вызовы, p95 и ошибки инструментов по коду; p95 шага модели по профилю и модели; длительность операций `llm-service`; токены по моделям; последние вызовы модели (`LLM_CALL`) со ссылкой на трассу |
| **Аудит** | PostgreSQL `audit` (роль `grafana_reader`) | Фильтры: клиент, `chatId`, `traceId`, тип события. События по типу во времени и их число; лента последних 500 событий с кратким содержанием и `payload`; подтверждения, отмены и истечения с суммами, получателем, УНП, счетами, пользователем и номером документа; итоги по типу |

Особенности метрик:

- Сервисы отправляют метрики раз в минуту, поэтому графики скоростей считают по окну 3 минуты и отстают от событий на 1-2 минуты.
- Счётчик, который появился впервые (первый ход с новым статусом, первая ошибка инструмента), не попадает в `rate()`: у Prometheus нет более раннего значения. Плитки и таблицы «за период» считают прирост как разницу значений в начале и конце периода и такие ряды учитывают; графики скоростей показывают их со второй отправки.
- Метрики агента: `agent.turn.duration` (по `status`), `agent.turn.steps`, `agent.tool.duration` и `agent.tool.errors` (по `tool`, `code`), `agent.llm.latency` и `agent.llm.tokens` (по `profile`, `model`). `llm-service`: `llm.request.duration` и `llm.tokens` (по `operation`, `profile`, `model`).

Дашборды - JSON-файлы в `infra/grafana/dashboards`, правка в интерфейсе Grafana не сохраняется. После правки файла: `docker compose --profile observability restart otel-lgtm`.

## Разбор инцидента

1. Найти ход. Жалоба по чату - `chatId` (в UI, в адресе чата). В дашборде «Аудит» отфильтровать по `chatId`: `USER_MESSAGE`, `LLM_CALL`, `TOOL_CALL`, `BANK_API_CALL`, `AGENT_REPLY`, `ERROR` показывают ход по шагам, `turnId` и `traceId` - в колонках.
2. Трасса хода (ссылка из `trace_id`): какой сервис ответил ошибкой или долго, какие вызовы банка и модели были. Логи этого хода - кнопка **Related logs** или запрос по `trace_id`.
3. Переписка, которую видел пользователь:

   ```
   docker compose exec postgres psql -U postgres -d bankagent -c "select created_at, role, status, turn_id, text, details from facade.chat_message where chat_id = '<chatId>' order by created_at, seq"
   ```

4. Ход агента и вызовы модели целиком (запрос с промптом и ответ модели):

   ```
   docker compose exec postgres psql -U postgres -d bankagent -c "select turn_id, kind, status, error_code, model_profile, user_text from agent.agent_turn where chat_id = '<chatId>' order by created_at"
   docker compose exec postgres psql -U postgres -d bankagent -c "select number, type, tool, status, arguments, summary, error, duration_ms from agent.agent_step where turn_id = '<turnId>' order by number"
   docker compose exec postgres psql -U postgres -d bankagent -c "select step_number, profile, model, prompt_version, outcome, error_code, latency_ms, request, response from agent.llm_call where turn_id = '<turnId>' order by step_number"
   ```

   `llm_call.request` - сообщения и инструменты, отправленные модели; `response` - её ответ до проверки. По ним видно, выбрала ли модель не тот инструмент или параметры, и какая версия промпта работала.
5. Платёж: в дашборде «Аудит» таблица подтверждений, отмен и истечений показывает, кто и когда подтвердил или отменил, сумму, получателя, документ и `bank_reference`; `BANK_API_CALL` с операцией `DOCUMENT_SIGN` - ответ банка на подпись.

## Секреты

В логах и атрибутах спанов нет OTP, токенов и ключей:

- Java-сервисы не пишут их в логи (правило `CLAUDE.md`), JWT для банка уходит заголовком, который не попадает в атрибуты спанов.
- `llm-service` маскирует значения всех настроенных ключей в строке stdout и в записи OTLP.

Проверка после сквозного сценария с подписью (OTP стенда `123456`) - в Loki не должно быть ни одной строки:

```
{service_name=~".+"} |= `123456`
{service_name=~".+"} |= `eyJ`
{service_name=~".+"} |= `Bearer `
```

## Чего нет

- Kafka не переносит трассу: публикация события аудита и его запись в `audit-service` не входят в трассу хода. Связь - поле `trace_id` события.
- Вызов провайдера модели из `llm-service` виден как внутренний спан `llm.agent_step`, `llm.embeddings`, `llm.rerank` (модель и профиль в атрибутах), без отдельного HTTP-спана и без проброса `traceparent` провайдеру.
- Журнал доступа `edge` (nginx) в Loki не собирается.
- `bank-mock` не инструментирован: трасса заканчивается клиентским спаном `bank-adapter` к банку.
