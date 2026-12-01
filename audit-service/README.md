# audit-service

Журнал операций: читает события аудита из Kafka (`audit.events.v1`), хранит их в PostgreSQL (схема `audit`) только на вставку и отдаёт по внутреннему API. Порт 8087.

## Запуск

| Задача | Команда (из корня репозитория) |
|---|---|
| Тесты | `./mvnw -f audit-service/pom.xml test` |
| Сервис в Docker | `docker compose up -d --build --no-deps audit-service` |
| Состояние | `curl http://127.0.0.1:8087/actuator/health` |

Тестам нужен запущенный Docker: Testcontainers поднимает PostgreSQL и Kafka из тех же образов, что и стенд (`pgvector/pgvector:0.8.7-pg17`, `apache/kafka:4.3.2`), а базу инициализирует скриптом стенда `infra/postgres/init/01-roles-and-schemas.sql`. Сервису нужны PostgreSQL с ролью и схемой `audit` и Kafka с топиками `audit.events.v1` и `audit.events.v1.dlt` - всё это создаёт `docker compose up -d postgres kafka`.

Проверка вручную: отправить событие в топик и прочитать его через API.

```
echo 'chat-1@@{"eventId":"0b6f0a5e-0000-4000-8000-000000000001","occurredAt":"<текущее время, ISO-8601, UTC>","service":"manual","type":"USER_MESSAGE","clientId":2000000020,"chatId":"chat-1","payload":{"messageId":"m-1","text":"test","channel":"TEXT"}}' \
  | MSYS_NO_PATHCONV=1 docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh \
      --bootstrap-server localhost:9092 --topic audit.events.v1 --property parse.key=true --property key.separator=@@
curl 'http://127.0.0.1:8087/internal/v1/events?chatId=chat-1'
```

## API (`/internal/v1`)

| Метод | URI | Ответ |
|---|---|---|
| GET | `/events` | `AuditEventPage`: события от новых к старым и `nextCursor` (на последней странице `null`) |
| GET | `/events/{eventId}` | `AuditEvent`; неизвестный идентификатор - 404 `NOT_FOUND` |

Параметры `/events` (все необязательные, фильтры складываются по «И»): `clientId`, `chatId`, `turnId`, `type`, `traceId`, `from` (включительно) и `to` (не включая) - моменты ISO-8601, `cursor` - значение `nextCursor` предыдущей страницы, `limit` - от 1 до 200, по умолчанию 50. Порядок - `occurredAt`, затем `eventId`, оба по убыванию; курсор хранит обе величины, поэтому события одного момента не теряются и не повторяются на границе страниц.

Ошибки - ProblemDetail общего обработчика: параметр не того формата (в том числе испорченный курсор) - 400 `MALFORMED_REQUEST`, `limit` вне диапазона - 422 `VALIDATION_FAILED`. Методов изменения и удаления нет: остальные HTTP-методы получают 405.

## Чтение топика

- Группа потребителей `audit-service`, новая группа читает топик с начала. Пакет до 500 записей пишется одним `INSERT ... ON CONFLICT DO NOTHING`: повторная доставка дублей не создаёт.
- Смещения фиксируются после записи пакета. Если пакет записать не удалось (недоступна база или брокер), он повторяется без ограничения числа попыток с паузой от 1 до 30 секунд: события ждут в Kafka, чтение остальных партиций этого экземпляра на это время приостановлено.
- В `audit.events.v1.dlt` уходит запись, которая никогда не станет строкой журнала, чтение при этом продолжается:
  - значение не разбирается как `AuditEvent` (не JSON, неизвестный `type`, нет обязательного поля, пустое значение);
  - `occurredAt` старше `audit.journal.max-event-age` или позже конца следующего месяца;
  - база отказывается хранить содержимое (например, символ NUL в тексте).
- Запись в DLT сохраняет ключ, значение и номер партиции; причина - в заголовках `kafka_dlt-exception-message`, `kafka_dlt-original-topic`, `kafka_dlt-original-partition`, `kafka_dlt-original-offset`.
- Метрика `audit.ingest.events` с тегом `result`: `stored`, `duplicate`, `dead_letter`.

## Хранение

Миграции Flyway - `src/main/resources/db/migration`.

- `audit_event` партиционирована по месяцу `occurred_at` (UTC), партиции называются `audit_event_<год>_<месяц>`. Партиции текущего и следующего месяца создаются сразу после старта и затем каждые `audit.journal.partition-check-interval`; партиция более раннего месяца создаётся, когда приходит его событие. Несколько экземпляров сервиса создают партицию согласованно (advisory lock).
- Триггеры запрещают `UPDATE`, `DELETE` и `TRUNCATE` таблицы и каждой партиции. Удалить старые данные можно только осознанным DDL (`DROP TABLE` партиции) под ролью-владельцем.
- Первичный ключ - `(occurred_at, event_id)`: уникальный индекс партиционированной таблицы обязан включать ключ партиционирования.
- Индексы: `(client_id, occurred_at)`, `(chat_id, occurred_at)`, `(type, occurred_at)` из раздела 8 архитектуры и дополнительно `(event_id)`, `(turn_id)`, `(trace_id)` - для чтения по идентификатору и фильтров по ходу и трассе.
- `payload` - JSONB в форме record из `contracts`; время хранится с точностью до микросекунды.
- Представление `audit.v_confirmations` - события `PAYMENT_CONFIRMED`, `PAYMENT_CANCELLED`, `CONFIRMATION_EXPIRED` с колонками `event_id`, `occurred_at`, `type`, `client_id`, `user_id`, `chat_id`, `turn_id`, `trace_id`, `intent_id`, `document_id`, `amount` (numeric), `currency`, `recipient_name`, `recipient_unp`, `recipient_account`, `payer_account`, `purpose`, `requisites_hash`, `status`, `close_reason`, `bank_reference`.
- Роль `grafana_reader` читает таблицу, партиции и представление без действий сервиса: права по умолчанию выданы скриптом инициализации базы.

## Настройки

| Переменная или свойство | По умолчанию | Смысл |
|---|---|---|
| `POSTGRES_HOST`, `POSTGRES_PORT`, `POSTGRES_DB` | `localhost`, `5432`, `bankagent` | База |
| `DB_USER`, `DB_PASSWORD` | `audit`, `audit` | Роль-владелец схемы `audit`; её `search_path` должен начинаться с `audit` |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Брокеры Kafka |
| `OTEL_EXPORTER_OTLP_ENDPOINT` | не задан | Приёмник телеметрии; без него экспорт выключен |
| `audit.journal.max-event-age` | `31d` | Событие старше этого возраста уходит в DLT |
| `audit.journal.partition-check-interval` | `6h` | Период проверки партиций текущего и следующего месяца |
| `spring.kafka.consumer.max-poll-records` | `500` | Размер пакета записи |
| `spring.kafka.listener.concurrency` | 1 | Число потоков чтения в одном экземпляре; у топика 6 партиций |

## Допущения

- Повторная доставка несёт то же `occurredAt`, что и первая, поэтому дубли отсекает пара `(occurred_at, event_id)`. Событие с тем же `eventId` и другим временем считается другим событием; `GET /events/{eventId}` вернёт самое раннее.
- `eventId` хранится как текст: контракт объявляет его строкой, формат UUID не проверяется.
- Топик хранит события 14 дней, поэтому событие старше 31 дня - ошибка издателя. Событие позже конца следующего месяца - тоже: для такой даты нет партиции.
- Если пакет повторяется после частичной обработки, запись, уже отправленная в DLT, попадёт туда ещё раз; в журнале дублей при этом нет.
- Запрос без фильтров и запрос только по периоду читают первичный ключ `(occurred_at, event_id)`.
- Сам сервис событий аудита не публикует.
