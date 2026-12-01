# contracts

Контракты между сервисами: record-DTO внутренних API, коды ошибок, события аудита, параметры инструментов агента, OpenAPI внешних для Java сторон и эталонные сценарии. Jar без Spring: зависит только от Bean Validation, JSpecify и аннотаций Jackson.

На время параллельной разработки сервисов модуль заморожен: пробел или неудобство в контракте описывается в отчёте задания, а не исправляется на месте.

```
./mvnw -pl contracts,platform-commons -am install -DskipTests
./mvnw -f contracts/pom.xml test
```

## Состав

| Пакет `by.bankagent.contracts.*` | Содержимое |
|---|---|
| `common` | `Money`, `ErrorCode` и `CommonErrorCode`, `HeaderNames`, `ProblemProperties`, `SourceRef`, `Fact`, `Assumption`, `DataGap`, `Suggestion`, `BankOperation` |
| `bankadapter` | Профиль, балансы, контрагенты, платежи, черновик, подпись |
| `payment` | Поиск платежей, подготовка и состояние намерения, подтверждение, `PaymentErrorCode` |
| `forecast` | Запрос и результат прогноза, `ForecastErrorCode` |
| `retrieval` | Нормализация текста, поиск контрагента, словарь |
| `agent` | Ход, ответ агента, шаги трассы, события диалога, сравнение моделей, `AgentErrorCode` |
| `agent.tool` | `AgentTool` (имя, record параметров, тип данных результата), `ToolResult`, `ToolError` |
| `audit` | `AuditEvent`, `AuditEventType` и record `payload` на каждый тип |
| `llm` | DTO `llm-service`, `LlmErrorCode` |

В каждом пакете сервиса есть класс `*Api` с путями, именами query-параметров и дополнительных полей ProblemDetail.

| Файл | Кто читает |
|---|---|
| `openapi/facade.yaml` | `chat-facade`, `web-ui` |
| `openapi/llm-service.yaml` | `llm-service`; схемы совпадают с пакетом `llm` |
| `reference/scenarios.yaml` | `agent-processor` (сравнение моделей), `llm-service` (профиль `stub`), сквозные тесты |

Оба каталога попадают в jar: `openapi/*.yaml` и `reference/*.yaml` доступны как ресурсы classpath.

## Правила формата

- Имена полей в JSON равны именам компонентов record (camelCase), в том числе у `llm-service`; исключение - `AgentStepResponse.final`.
- Деньги - `Money`: в JSON десятичная строка (`"1250.00"`), не число. Знак и число знаков не ограничены: это бизнес-правило принимающего сервиса.
- Даты - ISO (`LocalDate`), моменты - ISO-8601 в UTC (`Instant`).
- Поле с `@Nullable` может отсутствовать или быть `null`; остальные обязательны. В запросах обязательность дополнительно задана Bean Validation.
- Списки в ответах не бывают `null`; в запросах отсутствующий список читается как пустой там, где это указано в Javadoc.
- `AuditEvent.payload` в JSON - обычный объект без признака типа: тип определяется полем `type`. Читать событие нужно через `AuditEventJson` из `platform-commons`.
- Запросы с OTP (`ConfirmPaymentRequest`, `SignPaymentRequest`) скрывают код в `toString()`.

## Что проверяют тесты

Формат `Money`; коды и HTTP-статусы ошибок; соответствие схем OpenAPI записям и перечислениям; отсутствие реквизитов получателя в запросе подготовки платежа и параметрах `prepare_payment`; отсутствие инструмента подписи; структуру `scenarios.yaml` (не меньше 40 сценариев, все 7 операций, не меньше 12 полных цепочек, ссылки между шагами, формулировка ответа после подготовки платежа).
