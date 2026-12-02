# platform-commons

Общая платформа Java-сервисов: единый формат ошибок, сквозные идентификаторы, REST-клиенты, повторы, аудит, наблюдаемость. Подключается зависимостью `by.bankagent:platform-commons`; автоконфигурация `PlatformAutoConfiguration` включается сама.

Сборка и установка в локальный репозиторий Maven (из корня):

```
./mvnw -pl contracts,platform-commons -am install -DskipTests
./mvnw -f platform-commons/pom.xml test
```

Тесту `KafkaAuditDeliveryTest` нужен Docker (Testcontainers, образ `apache/kafka:4.3.2`).

## Ошибки

Сервис бросает `ApiException` с кодом, реализующим `ErrorCode`: общим из `CommonErrorCode` или из своего перечисления. Ответ формирует `ApiExceptionHandler`: `application/problem+json` с полями `type` (всегда `about:blank`: ошибки различаются по `code`), `title`, `status`, `detail`, `instance`, `code`, `retryable`, `traceId`. Набор полей сверяется со схемой `Problem` обоих OpenAPI-файлов тестом `ProblemSchemaConformanceTest`. Свой `@ControllerAdvice` в сервисе не нужен.

```java
throw new ApiException(PaymentErrorCode.OTP_INVALID)
        .withProperty(PaymentProcessorApi.PROBLEM_ATTEMPTS_LEFT, attemptsLeft);
```

- Текст ищется по ключу `error.<CODE>`: сначала в `messages_ru.properties` и `messages_en.properties` сервиса (UTF-8, корень classpath), затем в `platform-messages_*.properties`. Аргументы конструктора подставляются в `{0}`, `{1}`.
- Язык - по `Accept-Language`: `en` даёт английский, всё остальное - русский.
- Кода без текста пользователь не увидит: вернётся общий текст с кодом, а в лог попадёт `WARN` с именем недостающего ключа.
- Ошибки Bean Validation - `VALIDATION_FAILED` (422) со списком `violations[] {field, message}`; неразобранный запрос - `MALFORMED_REQUEST` (400); любое необработанное исключение - `INTERNAL_ERROR` (500) без деталей.
- Ошибка, полученная от другого нашего сервиса, пробрасывается как есть: тот же код, статус, текст и дополнительные поля.

## Контекст вызова

`CallContextFilter` кладёт в MDC `requestId`, `clientId`, `userId`, `chatId`, `turnId` из заголовков `X-Request-ID`, `X-Client-Id`, `X-User-Id`, `X-Chat-Id`, `X-Turn-Id` и возвращает `X-Request-ID` в ответе. `traceId` и `spanId` добавляет Micrometer Tracing. Значение неожиданного вида отбрасывается; отсутствующий или не-UUID `X-Request-ID` заменяется новым UUID.

Идентификаторы, которые сервис создаёт сам, привязываются вручную: `CallContext.bindClient(clientId, userId)`, `bindChat(chatId)`, `bindTurn(turnId)` (допустимы латиница, цифры и `._:-`, до 64 символов). Чтение - `CallContext.clientId()` и т.д. Для своих пулов потоков есть `CallContextTaskDecorator`: без него в фоновой задаче не будет ни MDC, ни языка запроса.

## REST-клиенты

Клиенты описываются в `application.yml`; все три настройки обязательны, без них клиент не создаётся:

```yaml
platform:
  http:
    clients:
      bank-adapter:
        base-url: ${BANK_ADAPTER_URL:http://localhost:8086}
        connect-timeout: 2s
        read-timeout: 20s
```

| Метод `RestClientFactory` | Назначение |
|---|---|
| `internalClient(name, Api.class)` | Декларативный клиент нашего сервиса по интерфейсу с `@HttpExchange` |
| `internalService(name)` | `RestClient.Builder` для вызовов, не выражаемых интерфейсом (потоковая передача аудио) |
| `externalSystem(name, codes)` | `RestClient.Builder` внешней системы (банк): без наших заголовков, разбор ошибок - на вызывающем |

Внутренний клиент пробрасывает заголовки контекста, `Accept-Language` и `traceparent`; ответ с ProblemDetail превращается в `ApiException` с кодом удалённого сервиса (`exception.hasCode(PaymentErrorCode.INTENT_EXPIRED)`), его текстом и дополнительными полями (`exception.properties()`). Ответ с ошибкой без нашего ProblemDetail - `DEPENDENCY_UNAVAILABLE`, отказ соединения - `DEPENDENCY_UNAVAILABLE`, таймаут - `DEPENDENCY_TIMEOUT` (для банка - `BANK_UNAVAILABLE` и `BANK_TIMEOUT` через `TransportErrorCodes.BANK`).

Фабрика ничего не повторяет. Клиенты работают по HTTP/1.1, тело запроса неизвестной длины передаётся потоком.

## Повторы

`TransientRetry.template(new RetrySettings(maxAttempts, initialDelay, multiplier, maxDelay))` возвращает `RetryTemplate`, который повторяет вызов, пока тот падает с `ApiException` с `retryable = true`; после последней попытки `template.invoke(...)` бросает последнее исключение. Применяет только `bank-adapter` к банку: чтение и запись с ключом идемпотентности.

## Аудит

```java
auditPublisher.publish(AuditEventType.PAYMENT_CONFIRMED, PaymentEventPayload.of(intent));
```

`AuditPublisher` дополняет событие идентификаторами из `CallContext`, `traceId`, именем сервиса (`spring.application.name`) и временем из `Clock`. Событие кладётся в очередь и отправляется в Kafka фоновым потоком: недоступный брокер не задерживает вызов, не бросает исключение и не мешает старту сервиса; недоставленные и вытесненные события видны в логе и в счётчике `audit.events{result=published|failed|dropped}`. Ключ записи - `chatId`, иначе `clientId`, иначе `eventId`.

В тестах сервиса бин `AuditTransport` заменяется записывающей реализацией либо аудит выключается: `platform.audit.enabled=false`. Формат записи топика и чтение события - `AuditEventJson`.

## Наблюдаемость

- Логи - JSON в stdout (`logstash`), поля MDC на верхнем уровне.
- Трассируется каждый запрос. Экспорт трасс, метрик и логов по OTLP включает переменная `OTEL_EXPORTER_OTLP_ENDPOINT`; без неё ничего не отправляется. Экспорт метрик выключается, только если не заданы ни `OTEL_EXPORTER_OTLP_ENDPOINT`, ни `OTEL_EXPORTER_OTLP_METRICS_ENDPOINT`, ни `management.otlp.metrics.export.url`: Spring Boot переносит переменные в свойства в постпроцессоре без порядка, и проверка только свойства выключала метрики на стенде с коллектором.
- Метрики уходят раз в минуту. Для `http.server.requests`, `http.client.requests` и метрик `agent.*` публикуются гистограммы (для p50/p95 в Grafana); верхняя граница длительности хода и шага модели - 90 с, числа шагов - 50.
- Наружу открыт только `/actuator/health`.

## Настройки

Значения по умолчанию лежат в `platform-defaults.properties` и переопределяются в `application.yml` сервиса или переменной окружения.

| Свойство | По умолчанию | Смысл |
|---|---|---|
| `platform.audit.enabled` | `true` | `false` - события молча отбрасываются |
| `platform.audit.bootstrap-servers` | нет | Брокеры Kafka; обязательно при включённом аудите (`KAFKA_BOOTSTRAP_SERVERS`) |
| `platform.audit.topic` | `audit.events.v1` | Топик событий |
| `platform.audit.queue-capacity` | `10000` | Очередь на отправку; сверх неё события отбрасываются с `WARN` |
| `platform.audit.send-timeout` | `2s` | Сколько одна отправка ждёт недоступного брокера |
| `platform.audit.shutdown-timeout` | `5s` | Сколько сервис ждёт отправки очереди при остановке |
| `platform.http.clients.<имя>.*` | нет | `base-url`, `connect-timeout`, `read-timeout` клиента |
| `management.tracing.sampling.probability` | `1.0` | Доля трассируемых запросов |
| `logging.structured.format.console` | `logstash` | Формат логов в stdout |
| `management.metrics.distribution.percentiles-histogram.*` | `http.server.requests`, `http.client.requests`, `agent` | Метрики с гистограммой |

## Допущения

- `Clock` - UTC; часовой пояс банка сервис задаёт своей настройкой.
- При недоступной Kafka события аудита теряются после `send-timeout`: на диск они не сохраняются.
- Пока коллектор OTLP недоступен, SDK пишет в лог `ERROR` о неудачном экспорте (с собственным ограничением частоты). В compose адрес коллектора задан всегда, а сам он запускается только с профилем `observability`.
- Экспорт логов, метрик и трасс проверен на `otel-lgtm` (задание T21, `docs/observability.md`).
