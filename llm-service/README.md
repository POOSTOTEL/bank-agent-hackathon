# llm-service

Шлюз к моделям: шаг агента, эмбеддинги, реранк, распознавание речи. Состояния и бизнес-логики банка нет: сервис собирает промпт, вызывает модель, проверяет и чинит её ответ. Контракт - `contracts/openapi/llm-service.yaml`, порт 8000.

## Запуск

В Docker (контекст сборки - корень репозитория, переменные берутся из `.env`):

```
docker compose up -d --build --no-deps llm-service
curl http://127.0.0.1:8000/health
```

Локально (Python 3.12, uv):

```
cd llm-service
uv sync
uv run python -m app
```

## Эндпоинты

| Метод | Что делает |
|---|---|
| `POST /v1/agent/step` | Один шаг агента: `toolCalls` либо `final`, `usage` (профиль, модель, версия промпта, токены, задержка), `rawResponse` |
| `POST /v1/chat-title` | Название чата (3-6 слов, до 60 символов) по первой реплике и ответу агента: один вызов модели (`temperature` 0.2, `max_tokens` 48, промпт `chat_title_v1`). Пустой или непригодный ответ модели и профиль `stub` дают начало реплики пользователя до 48 символов |
| `POST /v1/embeddings` | Векторы пакетами по `EMBEDDING_BATCH_SIZE`, урезанные до `EMBEDDING_DIMENSIONS` и L2-нормализованные |
| `POST /v1/rerank` | Провайдер `<RERANK_BASE_URL>/rerank`; если он не настроен или не ответил - косинусная близость эмбеддингов и `fallback: true` |
| `POST /v1/transcriptions` | Аудио потоком в теле (без multipart) передаётся потоком в `<STT_BASE_URL>/audio/transcriptions` |
| `GET /v1/models` | Профили из `config/models.yaml` и профиль по умолчанию |
| `GET /health` | Healthcheck |

Ошибки - `application/problem+json` с `code` и `retryable`; язык текста - по `Accept-Language` (`ru` по умолчанию, `en`).

## Профили моделей

`config/models.yaml`, формат полей описан в самом файле. В значениях подставляются переменные `${ИМЯ}`; ключ читается из переменной, имя которой указано в `apiKeyEnv`.

| Профиль | Назначение |
|---|---|
| `default` | Собирается из `LLM_BASE_URL`, `LLM_MODEL`, `LLM_API_KEY`; tool calling провайдера (`native`) |
| `default-json` | Та же модель, вызовы инструментов JSON-текстом (`json`) - для моделей без tool calling и сравнения режимов |
| `stub` | Детерминированная подделка без сети для тестов и сквозных сценариев |

Профиль для сравнения моделей добавляется в `models.yaml` новой записью; запрос шага выбирает его полем `profile`.

Шаг агента: невалидный JSON, неизвестный инструмент или аргументы не по JSON Schema инструмента - один повторный запрос с перечнем ошибок (`app/prompts/agent_repair_v1.md`), затем `LLM_INVALID_OUTPUT` (502). Сбой провайдера (сеть, 408/409/429/5xx) повторяет SDK `openai` до `maxRetries` раз с таймаутом `requestTimeoutSeconds` на запрос; весь шаг ограничен `stepTimeoutSeconds`; после этого - `LLM_UNAVAILABLE` (503).

Промпты - `app/prompts`, версия в имени файла; в `usage.promptVersion` - `agent_system_v2` (у `stub` - `stub_scenarios_v1`).

### Профиль `stub`

Воспроизводит `contracts/reference/scenarios.yaml`: реплика пользователя (вместе с историей и признаком ожидающего платежа) выбирает сценарий; первый шаг - `expected` сценария, после результата инструмента - следующий шаг `chain` со ссылками (`${steps[N].data...}`), подставленными из полученных результатов, либо `final`, собранный из полей результатов. Ошибка инструмента и пустой результат дают ответ с пробелом в данных. Реплика вне набора - ответ `ANSWER` с пояснением, что профиль её не знает. Включается только выбором профиля в запросе или в `LLM_DEFAULT_PROFILE`.

## Настройки

| Переменная | По умолчанию | Смысл |
|---|---|---|
| `LLM_DEFAULT_PROFILE` | `default` | Профиль, если запрос шага его не указал |
| `LLM_BASE_URL`, `LLM_MODEL`, `LLM_API_KEY` | - | Профили `default` и `default-json` |
| `MODELS_CONFIG_PATH` | `config/models.yaml` | Файл профилей |
| `STUB_SCENARIOS_PATH` | `../contracts/reference/scenarios.yaml` | Сценарии профиля `stub` |
| `EMBEDDING_BASE_URL`, `EMBEDDING_MODEL`, `EMBEDDING_API_KEY` | - | Без адреса или модели `/v1/embeddings` отвечает 503 |
| `EMBEDDING_DIMENSIONS` | `1024` | Размерность после урезания |
| `EMBEDDING_BATCH_SIZE` | `64` | Текстов в одном запросе к провайдеру |
| `EMBEDDING_TIMEOUT_SECONDS`, `EMBEDDING_MAX_RETRIES` | `20`, `2` | Таймаут запроса и повторы |
| `RERANK_BASE_URL`, `RERANK_MODEL`, `RERANK_API_KEY` | - | Без адреса или модели - ранжирование по эмбеддингам |
| `RERANK_TIMEOUT_SECONDS`, `RERANK_MAX_RETRIES` | `15`, `1` | Таймаут запроса и повторы |
| `STT_BASE_URL`, `STT_MODEL`, `STT_API_KEY` | - | Без адреса или модели `/v1/transcriptions` отвечает 503 |
| `STT_TIMEOUT_SECONDS` | `60` | Таймаут распознавания; поток не повторяется |
| `OTEL_EXPORTER_OTLP_ENDPOINT` | - | Приёмник OTLP/HTTP; без него телеметрия не экспортируется |

Пустая переменная считается незаданной. Пустой ключ заменяется заглушкой `not-required`: локальным серверам моделей ключ не нужен, а SDK пустой не принимает.

## Наблюдаемость

- Трасса продолжается из входящего `traceparent`; свои спаны `llm.agent_step`, `llm.chat_title`, `llm.embeddings`, `llm.rerank`, `llm.transcription`.
- Логи - JSON в stdout с `traceId`, `spanId` и сквозными идентификаторами из заголовков `X-Request-ID`, `X-Client-Id`, `X-User-Id`, `X-Chat-Id`, `X-Turn-Id`. Значения всех настроенных ключей маскируются в каждой строке лога.
- С `OTEL_EXPORTER_OTLP_ENDPOINT` те же записи уходят по OTLP (в Loki на стенде): тело - замаскированное сообщение, атрибуты - `logger` и те же идентификаторы, трасса - из текущего спана. Записи самого SDK OpenTelemetry не экспортируются, чтобы ошибка отправки не порождала новую.
- Метрики: `llm.request.duration` (операция, профиль, модель, исход) и `llm.tokens` (операция, профиль, модель, `prompt`/`completion`).
- Без профиля `observability` в compose коллектор не запущен, и экспортёр пишет ошибки отправки - это ожидаемо.

## Тесты

```
uv run pytest          # всё, кроме проверок на реальной модели; провайдер - поддельный HTTP-сервер
uv run ruff check . && uv run ruff format --check .
```

Проверки промпта на реальной модели (`tests/test_prompt_network.py`, маркер `network`) запускаются вручную: первый шаг каждого сценария из `scenarios.yaml` на профиле `LLM_DEFAULT_PROFILE` с переменными `LLM_*` в окружении процесса.

```
set -a; . ../.env; set +a
uv run pytest -m network
```

Каталог инструментов для этих проверок (`tests/agent_tools.py`) повторяет параметры из `contracts` с краткими описаниями; рабочие описания для модели принадлежат `agent-processor`.

## Допущения

- `401`/`403` провайдера тоже возвращаются как `LLM_UNAVAILABLE` (`retryable: true`): в контракте нет отдельного кода для неверного ключа; причина видна в логе сервиса.
- Ошибка провайдера реранка не выдаётся вызывающему: сервис переходит на ранжирование по эмбеддингам с `fallback: true` и пишет `WARN`.
- Провайдер распознавания, отклонивший запись с 400/415/422, означает нечитаемую запись: `SPEECH_NOT_RECOGNIZED`, а не `LLM_UNAVAILABLE`.
- Факт со `stepId`, которого нет среди вызовов, сервис не исправляет: перенос таких фактов в допущения - дело `agent-processor` (описание `LlmFact` в контракте).
