# retrieval-processor

Словарь жаргона платёжной темы и поиск контрагента клиента по неточному названию, УНП или счёту. Поиск гибридный: триграммы `pg_trgm`, эмбеддинги `pgvector` (HNSW), реранк через `llm-service`. Без `llm-service` работает на триграммах и помечает ответ `degraded`.

## Запуск

Из корня репозитория:

```
./mvnw -f retrieval-processor/pom.xml test
docker compose up -d --build --no-deps retrieval-processor
curl http://127.0.0.1:8085/actuator/health
```

Порт 8085. Тестам нужен Docker: PostgreSQL с pgvector поднимается Testcontainers (`pgvector/pgvector:0.8.7-pg17`), `bank-adapter` и `llm-service` подменяются поддельными HTTP-серверами по контракту. Схема `retrieval` и расширения `vector`, `pg_trgm` создаются скриптом `infra/postgres/init`; таблицы - миграциями Flyway при старте.

## Внутренний API (`/internal/v1`)

| Метод | URI | Тело | Ответ |
|---|---|---|---|
| POST | `/text/normalize` | `NormalizeTextRequest` | `NormalizeTextResponse` |
| POST | `/clients/{clientId}/counterparties/resolve` | `ResolveCounterpartyRequest` | `ResolveCounterpartyResponse` |
| POST | `/clients/{clientId}/index/refresh` | - | `RefreshIndexResponse` |
| GET | `/glossary/terms` | - | `GlossaryTermList` |
| PUT | `/glossary/terms` | `GlossaryTermList` | `GlossaryTermList` - сохранённые термины |

DTO - `by.bankagent.contracts.retrieval`. Ошибки - ProblemDetail общего обработчика: `VALIDATION_FAILED` (422), ошибки `bank-adapter` (например `CLIENT_NOT_FOUND`) передаются как есть.

## Словарь

- Таблица `glossary_term`: термин, каноническая форма, категория (`ABBREVIATION`, `JARGON`, `COMMAND`, `PERIOD`), язык. Миграция `V2__seed_glossary.sql` - 119 терминов.
- Термин ищется только целыми словами, без учёта регистра и «ё/е». Жаргон и периоды находятся и в других падежах («платёжку» -> «платёжка»), сокращения и команды - только как написаны. Из терминов, начинающихся с одного слова, выбирается самый длинный.
- `normalizedText` - исходный текст с заменой найденных терминов на канонические формы, остальное не меняется; `terms` - подсказки для модели.
- `PUT` добавляет термины или заменяет известные (ключ - язык и термин в нижнем регистре с «е» вместо «ё»).

## Индекс контрагентов

- Таблица `counterparty_entry`: одна строка - один счёт контрагента клиента. Источники: справочник клиента (`counterpartyId`) и получатели платежей за `retrieval.index.history-depth`, которых нет в справочнике (`sourceDocumentId` последнего документа). Учитываются только документы «Принят банком» и «Исполнен»: черновики и отклонённые могут содержать реквизиты, по которым никто не платил; документы без названия, УНП или счёта получателя пропускаются.
- Название нормализуется: нижний регистр, «ё» -> «е», без кавычек, знаков и организационно-правовой формы (и в латинице: `OOO`, `LLC`), латиница транслитерируется в кириллицу.
- Таблица `counterparty_index_state`: когда индекс клиента перестроен и все ли названия получили эмбеддинг.
- Обновление: `POST /index/refresh` и лениво при поиске, если индекса нет или прошло `retrieval.index.ttl`. Индекс без эмбеддингов (`llm-service` был недоступен) перестраивается через `retrieval.index.embedding-retry-interval`. Если банк временно недоступен, используется устаревший индекс; если индекса ещё нет - ошибка банка возвращается вызывающему.
- Эмбеддинг считается один раз на нормализованное название; переименованная запись теряет эмбеддинг и получает новый при следующем обновлении.
- Индексы: GIN `gin_trgm_ops` по `normalized_name`, HNSW `vector_cosine_ops` по `embedding vector(1024)`, B-tree по клиенту и счёту. Каждый запрос ограничен `client_id` и `LIMIT`.

## Поиск контрагента

1. 9 цифр - точный поиск по УНП, `BY` + 26 знаков - по счёту (пробелы игнорируются). Модели не вызываются.
2. Иначе название: кандидаты по триграммам (`similarity` и `word_similarity` не ниже `trigram-threshold`) и по близости эмбеддингов, по `candidate-pool-size` из каждого этапа, объединение по УНП.
3. Лучшие `rerank-pool-size` уходят в реранкер `llm-service`.
4. Оценка кандидата - большее из сходства названий (расстояние правки по словам с учётом падежей) и релевантности реранкера. Косинусное сходство в оценку не входит: оно не откалибровано и только приводит кандидатов в реранк.
5. В `candidates` - оценка не ниже `match-threshold`. Если таких нет, в `similar` - похожие: сходство названия не ниже `similar-threshold` или косинусное не ниже `vector-similar-threshold`.
6. `ambiguous`: оценки двух лучших отличаются не больше чем на `ambiguity-gap`, либо у лучшего контрагента несколько счетов.

Записи с одним УНП - один контрагент: все его счета в `accounts`, сначала из справочника, затем из платежей (последний документ первым). `matchedBy` - этапы, которые нашли кандидата.

Деградация: `llm-service` не ответил на эмбеддинги или реранк - ответ строится на триграммах и сходстве названий, `degraded: true`. Если `llm-service` ответил, что реранкера нет (`fallback: true`), ответ не деградирован, но кандидат, найденный только по вектору, попадает лишь в `similar`.

## Настройки

| Настройка | Переменная | По умолчанию |
|---|---|---|
| `spring.datasource.*` | `POSTGRES_HOST`, `POSTGRES_PORT`, `POSTGRES_DB`, `DB_USER`, `DB_PASSWORD` | `localhost:5432/bankagent`, `retrieval` |
| `platform.http.clients.llm-service.base-url` | `LLM_SERVICE_URL` | `http://localhost:8000`, таймауты 2 с / 10 с |
| `platform.http.clients.bank-adapter.base-url` | `BANK_ADAPTER_URL` | `http://localhost:8086`, таймауты 2 с / 20 с |
| `retrieval.index.ttl` | - | `10m` |
| `retrieval.index.embedding-retry-interval` | - | `1m` |
| `retrieval.index.embedding-batch-size` | - | `64` |
| `retrieval.index.history-depth` | - | `1y` |
| `retrieval.index.zone` | - | `Europe/Minsk` |
| `retrieval.resolve.default-limit` | - | `5` (максимум в запросе - 20) |
| `retrieval.resolve.candidate-pool-size` | - | `30` |
| `retrieval.resolve.rerank-pool-size` | - | `10` |
| `retrieval.resolve.trigram-threshold` | - | `0.25` |
| `retrieval.resolve.match-threshold` | - | `0.7` |
| `retrieval.resolve.similar-threshold` | - | `0.4` |
| `retrieval.resolve.vector-similar-threshold` | - | `0.6` |
| `retrieval.resolve.ambiguity-gap` | - | `0.1` |

## Допущения

- Размерность эмбеддинга - 1024 (`vector(1024)` в схеме). Ответ `llm-service` другой размерности считается недоступностью модели.
- Порядок документов определяется их идентификатором: банк выдаёт идентификаторы по возрастанию.
