# payment-processor

Поиск платежей, подготовка платежа по ссылке на источник реквизитов и его подпись в банке только после подтверждения с OTP. Порт 8083, схема PostgreSQL `payment`. API - `PaymentProcessorApi` в `contracts` (раздел 6.2 `docs/architecture.md`).

## Запуск

```
export JAVA_HOME="C:/Users/Lenovo/.jdks/openjdk-21.0.2"   # только в среде разработки на Windows
./mvnw -f payment-processor/pom.xml test                  # тесты: нужен Docker (Testcontainers PostgreSQL)
docker compose up -d --build --no-deps payment-processor  # сервис в Docker
docker compose logs -f payment-processor
```

Зависимости: PostgreSQL (схема и роль `payment`, миграции Flyway при старте), Kafka (аудит, недоступность не роняет операции), `bank-adapter`, `retrieval-processor` (только поиск по названию контрагента).

## Настройки

| Переменная / свойство | По умолчанию | Смысл |
|---|---|---|
| `POSTGRES_HOST`, `POSTGRES_PORT`, `POSTGRES_DB`, `DB_USER`, `DB_PASSWORD` | `localhost`, `5432`, `bankagent`, `payment`, `payment` | База |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Аудит |
| `BANK_ADAPTER_URL` | `http://localhost:8086` | `bank-adapter`, чтение 20 с |
| `RETRIEVAL_PROCESSOR_URL` | `http://localhost:8085` | `retrieval-processor`, чтение 30 с |
| `payment-processor.intent.time-to-live` | `5m` | Срок ожидания подтверждения |
| `payment-processor.intent.otp-attempts` | `3` | Неверных OTP до `FAILED` |
| `payment-processor.intent.signature-claim-timeout` | `60s` | Сколько намерение заблокировано идущей подписью; больше таймаута чтения `bank-adapter` |
| `payment-processor.intent.expiry-poll-interval` | `1s` | Период фоновой задачи истечения срока |
| `payment-processor.intent.expiry-batch-size` | `100` | Намерений за один проход задачи |
| `payment-processor.intent.list-limit` | `50` | Максимум намерений в списке клиента |
| `payment-processor.search.default-limit` | `20` | `limit` поиска, если не задан |
| `payment-processor.search.lookalike-suggestions` | `3` | Похожих контрагентов в предложениях |

Свойства задаются и переменными окружения по правилам Spring Boot (`PAYMENT_PROCESSOR_INTENT_TIME_TO_LIVE=10m`).

## Как устроено

- `search` - `PaymentSearch`: все документы клиента из `bank-adapter`, контрагент разрешается в УНП через `retrieval-processor`, фильтры и сортировка в `SearchCriteria`, предложения при пустом результате - `EmptyResultSuggestions` (каждое предложение подтверждено документами клиента).
- `intent` - подготовка (`PaymentPreparation`, `RequisitesAssembly`), автомат состояний (`Intent`, `IntentTransitions`, журнал переходов `payment_intent_event`), подтверждение (`PaymentConfirmation`), чтение, отмена и истечение (`PaymentIntents`, `IntentExpiryJob`), аудит (`IntentJournal`).
- Подпись: `SignatureClient` вызывается только из `PaymentConfirmation`; это проверяет `SignaturePathArchitectureTest`. Ключ идемпотентности подписи и черновика - id намерения.
- Гонка подтверждений: `IntentTransitions.claimSignature` под блокировкой строки ставит `signature_claimed_at`; второе подтверждение получает `CONFIRMATION_IN_PROGRESS` (409, retryable), а после успеха первого - тот же результат. Пока подпись в пути, намерение нельзя отменить, заменить или признать истёкшим.
- Хэш реквизитов - SHA-256 по полям `PaymentRequisites`, каждое с префиксом длины; сумма берётся в каноническом виде `Money`.
- Валюта: без `currency` платёж в валюте счёта списания (счёт документа или единственный счёт клиента). С `currency` подходят только счета клиента в этой валюте (валюта счёта - из остатков `bank-adapter`): один такой счёт выбирается сам, несколько - уточнение `PAYER_ACCOUNT` только из них, ни одного - `PAYMENT_CURRENCY_UNAVAILABLE` (422, `currency`, `accountCurrencies`) без черновика. Валюта никогда не подменяется и не конвертируется.
- Один платёж за ход диалога: запрос с `turnId` запоминает ход и отпечаток запроса (`payment_intent.turn_id`, `request_fingerprint`, уникальный индекс по клиенту и ходу). Другой запрос того же хода получает `PAYMENT_ALREADY_PREPARED_IN_TURN` (409, `intentId`) до обращения в банк; тот же запрос (повтор) - уже созданное намерение. Id намерения хода выводится из хода и отпечатка, поэтому и гонка повторов создаёт в банке один черновик. Новый ход в том же чате заменяет ожидающее намерение (`SUPERSEDED`).
- Переводы между своими счетами: у банка нет отдельной операции перевода, поэтому получатель с УНП клиента или со счётом клиента отклоняется кодом `OWN_ACCOUNT_TRANSFER_UNAVAILABLE` (422) до любого уточнения и без черновика.

## Допущения

- `X-User-Id` обязателен для подготовки и подтверждения (`MALFORMED_REQUEST` без него): банк создаёт и подписывает документ от имени пользователя.
- Ошибка банка при подписи: `SIGNATURE_REJECTED` считается неверным OTP; ошибки с `retryable=true` (`BANK_UNAVAILABLE`, `BANK_TIMEOUT`) оставляют намерение ожидающим; прочие переводят его в `FAILED` с причиной `BANK_REJECTED`.
- Истёкшее по сроку намерение показывается как `EXPIRED` при любом чтении, не дожидаясь фоновой задачи.
- Повтор отмены возвращает отменённое намерение; отмена истёкшего - `INTENT_EXPIRED`, подтверждённого - `INTENT_ALREADY_FINAL`.
- Поиск: документ без даты или суммы проходит только поиск без ограничений по периоду или сумме. Если лучший кандидат контрагента один, а `ambiguous=true` только из-за нескольких счетов, поиск идёт по его УНП без уточнения.
