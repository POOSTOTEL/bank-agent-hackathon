# bank-adapter

Антикоррупционный слой к API банка ([сводка спецификации](../docs/source/api.md)). Единственный сервис, который знает формат банка: отдаёт остальным типизированные DTO из `contracts` (`by.bankagent.contracts.bankadapter`), повторяет вызовы при сбоях банка и приводит оба формата его ошибок к общим кодам. Хранилища и кэша нет.

## Запуск

Из корня репозитория:

```
./mvnw -f bank-adapter/pom.xml test
docker compose up -d --build --no-deps bank-adapter
curl http://127.0.0.1:8086/actuator/health
```

Сервис слушает порт 8086. Тестам Docker не нужен: банк подменяется WireMock, аудит - записывающим транспортом.

## Внутренний API (`/internal/v1`)

| Метод | URI | Ответ |
|---|---|---|
| GET | `/clients/{clientId}` | `ClientProfile` |
| GET | `/clients/{clientId}/balances` | `BalancesResponse` |
| GET | `/clients/{clientId}/counterparties?name&unp` | `CounterpartyList` |
| GET | `/clients/{clientId}/payments?dateFrom&dateTo&statusCode&favorite` | `PaymentList` |
| GET | `/clients/{clientId}/payments/{documentId}` | `Payment` |
| POST | `/clients/{clientId}/payment-drafts` | `Payment` в статусе `READY_TO_SIGN` |
| POST | `/clients/{clientId}/payments/{documentId}/signature` | `Payment` после подписи |

Оба `POST` требуют заголовки `X-Idempotency-Key` (ключ вызывающего, любая непустая строка) и `X-User-Id` (пользователь банка: уходит как `customerCreatorId` и `signerId`). Без них - `MALFORMED_REQUEST`.

Поведение по методам:

- `balances`: счета берутся из профиля, остаток запрашивается по каждому. Сбой по счёту не роняет ответ: счёт попадает в `unavailable` с кодом причины и локализованным текстом, в `totals` он не входит. Сбой профиля - ошибка всего запроса.
- `payments`: читаются все страницы документов `PAYDOCBY` (`limit` = `bank-adapter.document-page-size`, пока страница полная). Фильтры уходят в банк: `statusCode` (имя `PaymentStatus`) превращается в `statusId`, `favorite` - в `isFavorite`. `statusCode=UNKNOWN` - `MALFORMED_REQUEST`.
- `payments/{documentId}`: документ ищется в полном списке клиента; нет - `DOCUMENT_NOT_FOUND`.
- `payment-drafts`: создание документа и заполнение всех 15 редактируемых реквизитов одним вызовом. Если после заполнения документ не «Готов к подписанию» - `REQUISITE_INVALID`, в поле `missingRequisites` имена незаполненных реквизитов (как в `Payment`: `amount`, `recipientAccount`). Отказ банка заполнять (422) - тоже `REQUISITE_INVALID`; причина банка входит в `detail`.
- `signature`: подпись типом `OTP_SMS`, одноразовый пароль передаётся банку как `signature`. В логи и аудит пароль не попадает.

## Что уходит в банк

| Заголовок | Значение |
|---|---|
| `Authorization` | `Bearer <JWT>`: HS256, claims `clientId`, `iat`, `exp`. Токен выпускается на каждый вызов |
| `X-Request-ID` | `X-Request-ID` входящего запроса; если он не UUID или его нет - новый UUID. Одинаков для всех попыток вызова |
| `X-Idempotency-Key` | Только создание и подпись: UUID, выведенный из строки `<clientId>:<операция>:<ключ вызывающего>` (UUID версии 3). Тот же ключ вызывающего даёт тот же UUID; у создания и подписи они разные |

Внутренние заголовки (`X-Client-Id`, `X-User-Id`, `X-Chat-Id`, `X-Turn-Id`) в банк не передаются.

Реквизиты черновика, которые адаптер подставляет сам:

| Реквизит | Значение |
|---|---|
| Вид платежа, очерёдность, код комиссии, страна банка получателя | Из запроса; если не переданы или пустые - из `bank-adapter.draft-defaults` |
| Номер документа | Из запроса, иначе идентификатор документа в банке: при повторе с тем же ключом номер не меняется |
| Дата документа | Сегодня в часовом поясе банка |
| Код валюты | `bank-adapter.draft-defaults.currency-code` (933) |

## Типизация документа

Атрибуты EAV читаются по `enumName` (`PaymentAttribute`). Отсутствующий, `null` или пустой атрибут - `null` в `Payment`. Сумма - `Money` (в JSON строка), `double` нигде не используется. Дата документа `DD.MM.YYYY` - `LocalDate`; моменты `DD.MM.YYYY HH:mm:ss` считаются временем банка (`bank-adapter.bank-zone`) и отдаются как `Instant`. Числовой код валюты переводится в буквенный (933 - `BYN`).

В лог уровня `WARN` пишутся: неизвестный атрибут (имя, без значения), значение, которое не удалось разобрать (реквизит остаётся пустым), неизвестный код статуса (документ отдаётся со статусом `UNKNOWN`).

## Ошибки

Тело ошибки банка читается в обоих форматах (общий - поле `message`; метод баланса - объект `error {code, message}`), код и текст банка пишутся в лог. Код ответа адаптера определяется HTTP-статусом и методом банка:

| Статус банка | Метод банка | Код адаптера |
|---|---|---|
| 504 | любой | `BANK_TIMEOUT` (504) |
| остальные 5xx | любой | `BANK_UNAVAILABLE` (502) |
| нет ответа: таймаут | любой | `BANK_TIMEOUT` |
| нет ответа: обрыв соединения, нечитаемый ответ | любой | `BANK_UNAVAILABLE` |
| 403 | любой | `ACCESS_DENIED` |
| 404 | профиль, контрагенты, список и создание документа | `CLIENT_NOT_FOUND` |
| 404 | баланс | `ACCOUNT_NOT_FOUND` |
| 404 | заполнение, подпись | `DOCUMENT_NOT_FOUND` |
| 409 | заполнение, подпись | `DOCUMENT_STATE_CONFLICT` |
| 422 | заполнение | `REQUISITE_INVALID` |
| 422 | подпись | `SIGNATURE_REJECTED` |
| остальные 4xx (400, 401, 409 при создании) | любой | `BANK_REJECTED_REQUEST` (502, без повтора) |

Тексты - общие из `platform-commons`; текст `REQUISITE_INVALID` переопределён в `messages_ru.properties` и `messages_en.properties`, чтобы показать причину банка.

## Повторы и аудит

Каждый метод банка вызывается до `bank-adapter.retry.max-attempts` раз с экспоненциальной паузой, пока результат - `BANK_UNAVAILABLE` или `BANK_TIMEOUT`. Отказ 4xx не повторяется. Повторяются чтения, создание и подпись (с ключом идемпотентности) и заполнение: `PATCH` присваивает те же значения, ключа у банка для него нет.

На каждую попытку публикуется событие аудита `BANK_API_CALL`: операция, HTTP-метод, шаблон URI, статус банка (`null`, если ответа не было), длительность, номер попытки, код ошибки.

## Настройки

| Свойство | По умолчанию | Смысл |
|---|---|---|
| `platform.http.clients.bank.base-url` | `${BANK_BASE_URL:http://localhost:8090}` | Адрес банка |
| `platform.http.clients.bank.connect-timeout`, `.read-timeout` | `2s`, `5s` | Таймауты одного вызова банка |
| `platform.audit.bootstrap-servers` | `${KAFKA_BOOTSTRAP_SERVERS:localhost:9092}` | Kafka для аудита |
| `bank-adapter.bank-zone` | `Europe/Minsk` | Часовой пояс дат документов |
| `bank-adapter.token.signing-secret` | синтетическое значение | Ключ HMAC для JWT; в настоящем контуре задаётся переменной `BANK_ADAPTER_TOKEN_SIGNINGSECRET` |
| `bank-adapter.token.ttl` | `5m` | Срок жизни токена |
| `bank-adapter.retry.max-attempts` | `3` | Всего попыток вызова |
| `bank-adapter.retry.initial-delay`, `.multiplier`, `.max-delay` | `200ms`, `2.0`, `2s` | Пауза перед повтором |
| `bank-adapter.document-page-size` | `100` | Размер страницы списка документов (у банка максимум 100) |
| `bank-adapter.status-ids.*` | 17001, 17010, 17015, 17020, 17041, 17050 | Коды статусов банка по именам `PaymentStatus` |
| `bank-adapter.draft-defaults.*` | `INTERNET_CLIENT`, `1`, `21`, `1`, `112`, `933` | Канал, вид платежа, очерёдность, код комиссии, страна банка, код валюты |

Любое свойство переопределяется переменной окружения по правилам Spring Boot (`BANK_ADAPTER_RETRY_MAXATTEMPTS`).

## Допущения и ограничения

- Спецификация банка не описывает выдачу JWT: адаптер выпускает токен сам. `bank-mock` подпись не проверяет, поэтому ключ по умолчанию - не секрет.
- Коды статусов 17001 «Черновик» и 17050 «Отклонен» - допущение `bank-mock`, поэтому вынесены в настройки.
- Одноразовый пароль передаётся в `signature` как есть, без Base64: так его ждёт `bank-mock`.
- Дата документа и код валюты отправляются при заполнении всегда, хотя `bank-mock` проставляет их сам при создании.
- Отказ 409 при создании документа (тот же ключ идемпотентности с другим телом) считается дефектом на нашей стороне: `BANK_REJECTED_REQUEST`.
- При отказе заполнения пустой черновик остаётся в банке: метода удаления у банка нет.
- Балансы запрашиваются последовательно. При полном молчании банка ответ `balances` занимает до `(число счетов + 1) x попытки x read-timeout`.
- HTTP-клиент JDK сам повторяет `GET` при обрыве соединения; в аудите такая серия видна как одна попытка.
- `payments/{documentId}` читает весь список документов клиента: метода получения одного документа у банка нет.
