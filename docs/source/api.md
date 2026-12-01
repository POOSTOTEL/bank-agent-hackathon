# Mock API банка (сводка спецификаций)

Сжато из шести файлов `API *.docx`. Формулировки сценариев ошибок сохранены, примеры тел сокращены до одного на тип.

## Общее

- База: `https://api.bank.by` (в примерах), JSON UTF-8, аутентификация JWT (`Authorization: Bearer <token>`).
- `X-Request-ID` (UUID) обязателен во всех запросах; его отсутствие даёт 400.
- `X-Idempotency-Key` (UUID) обязателен для `POST .../documents` и `POST .../sign`.
- Суммы передаются строкой с точкой и двумя знаками (`"5000.00"`).
- Даты в атрибутах документа: `DD.MM.YYYY` и `DD.MM.YYYY HH:mm:ss`; в query-параметрах: `YYYY-MM-DD`.

| # | Метод | URI | Назначение |
|---|---|---|---|
| 1 | GET | `/api/v1/clients/{id}` | Профиль клиента и список его счетов |
| 2 | GET | `/api/v1/accounts/{accountNumber}/balance` | Остаток по счёту |
| 3 | GET | `/api/v1/clients/{id}/counterparties` | Справочник контрагентов клиента |
| 4 | GET | `/api/v1/clients/{id}/documents` | Документы (платежи) клиента |
| 5 | POST | `/api/v1/clients/{id}/documents` | Создать пустой черновик |
| 6 | PATCH | `/api/v1/clients/{id}/documents/{documentId}` | Заполнить реквизиты черновика |
| 7 | POST | `/api/v1/clients/{id}/documents/{documentId}/sign` | Подписать и отправить в АБС |

### Форматы ошибок

Эндпоинты 1, 3-7:

```json
{"timestamp": "2026-11-23T06:30:00Z", "status": 404, "error": "Not Found",
 "message": "Клиент с id=2000000020 не найден", "path": "/api/v1/clients/2000000020/documents"}
```

Эндпоинт 2 (баланс) отвечает в другом формате:

```json
{"timestamp": "2026-11-24T01:16:00+03:00", "requestId": "8f14e45f-...",
 "error": {"code": "ACCOUNT_NOT_FOUND", "message": "Счет BY02... не найден"}}
```

Общие коды для всех: 401 - токен отсутствует/невалиден/истёк; 403 - нет прав на данные клиента.

## 1. GET /clients/{id}

`id` - integer. Ошибки: 400 (id не число, нет `X-Request-ID`), 404 (клиент не найден), 500 (внутренняя ошибка или таймаут смежных систем).

| Поле | Тип | Обяз. | Описание |
|---|---|---|---|
| `Id` (в данных `id`) | int64 | да | Идентификатор клиента |
| `name` | string | да | Полное наименование ЮЛ/ИП |
| `branch.id` / `.bic` / `.nameBic` | int / string / string | да | Обслуживающий филиал, БИК (8 симв.), название по справочнику БИК |
| `unp` | string | да | УНП, 9 цифр |
| `type.id` / `.nameShort` / `.description` | int32 / string / string | да | ОПФ: `1`/ЮЛ, `2`/ИП |
| `lawAddress.address` / `.country` | string | да | Адрес (допускается `\n`), страна в верхнем регистре |
| `lawAddress.region` / `.zip` | string | нет | Область, индекс (6 симв.) |
| `contacts.chiefName` / `.chiefPhone` | string | нет | ФИО руководителя, телефон без `+` (12 цифр) |
| `accounts` | string[] | да | IBAN-ы клиента (28 симв.), может быть `[]` |

## 2. GET /accounts/{accountNumber}/balance

`accountNumber` - IBAN, 28 символов.

Ответ 200: `accountNumber`, `clientId` (int), `currency.code` (`"933"`, `"840"`, `"978"`, `"643"`), `currency.alphaCode` (`"BYN"`, `"USD"`, `"EUR"`, `"RUB"`), `balance` (decimal-строка, `"15420.50"`).

Ошибки: 400 (IBAN не по маске BY или неверная контрольная сумма), 403 (счёт другого клиента), 404 (`ACCOUNT_NOT_FOUND`), 502 (АБС недоступна или ответ нераспознан), 504 (таймаут АБС). Кода 500 у этого метода нет.

## 3. GET /clients/{id}/counterparties

Query: `unp` (точное совпадение), `name` (частичное, регистронезависимое). Оба необязательны.

Ответ 200 - массив (пустой `[]`, если никого нет): `counterparty_id` (`"CP-007"`), `name`, `unp`, `account` (IBAN), `bank`, `bic`. Поля в snake_case, в отличие от остальных методов.

Ошибки: 400 (формат id, невалидные query, нет `X-Request-ID`), 404 (клиент не найден), 500.

## 4. GET /clients/{id}/documents

Query (все необязательны): `docType` (`PAYDOCBY`), `statusId` (int), `dateFrom`, `dateTo` (`YYYY-MM-DD`), `isFavorite` (bool), `limit` (20 по умолчанию, макс. 100), `offset` (0).

Фильтра по контрагенту, сумме или назначению нет: отбор по контрагенту выполняется на нашей стороне.

Ответ 200 - массив документов (пустой `[]`, если нет). Ошибки: 400 (формат id, невалидные даты, нет `X-Request-ID`), 404 (клиент не найден), 500 (ошибка ДБО или таймаут АБС).

### Объект документа

Используется в ответах методов 4, 6, 7.

| Поле | Тип | Обяз. | Описание |
|---|---|---|---|
| `id` | int64 | да | Идентификатор документа в ДБО |
| `docType` | string | да | `PAYDOCBY` - платёжное поручение в BYN |
| `attributes[]` | `{enumName, value}` | да | Реквизиты в формате EAV; `value` - string или null |
| `status.id` / `.name` | int32 / string | да | Код и название статуса |
| `status.businessDescription` | string/null | нет | Причина отказа либо перечень незаполненных полей черновика |
| `status.iconName` / `.statusColor` | string | нет | `Success`, `Warning`, `Error`, `InProgress`; HEX-цвет |
| `customerCreatorId` | int64 | да | Пользователь, создавший документ |
| `postClientCreatorId` | int64 | нет | Должность/роль создателя |
| `serviceType` | enum | да | `MOBILE_CLIENT`, `INTERNET_CLIENT` |
| `isFavorite` | bool | да | Признак «Избранное» (шаблон) |

### Атрибуты PAYDOCBY

RW - можно менять через PATCH (перечислены в спецификации метода 6); RO - проставляет система.

| enumName | Доступ | Формат | Описание |
|---|---|---|---|
| `PAYMENT_TYPE` | RW | код | Вид платежа (`"1"`) |
| `PAYMENT_URGENCY` | RW | код | Очерёдность платежа (`"21"`) |
| `CHARGES_TYPE` | RW | код | Код оплаты комиссий (`"1"`) |
| `COMMON_COLUMNS_DOC_DATE` | RW | `DD.MM.YYYY` | Дата документа |
| `COMMON_COLUMNS_DOC_NUMBER` | RW | string | Номер документа, присвоенный клиентом |
| `COMMON_COLUMNS_CUSTOMER_ACCOUNT` | RW | IBAN | Счёт списания |
| `COMMON_COLUMNS_CUSTOMER_CURRENCY_CODE` | RW | string | Код валюты (`"933"` - BYN) |
| `COMMON_COLUMNS_AMOUNT` | RW | decimal-строка | Сумма |
| `PAYMENT_PURPOSE` | RW | string | Назначение платежа |
| `COMMON_COLUMNS_CONTRAGENT` | RW | string | Наименование получателя |
| `COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER` | RW | string | УНП получателя |
| `COMMON_COLUMNS_CONTRAGENT_ACCOUNT` | RW | IBAN | Счёт получателя |
| `CONTRAGENT_BANK_NAME` | RW | string | Банк получателя |
| `COMMON_COLUMNS_CONTRAGENT_BANK_BIC` | RW | string | БИК банка получателя |
| `COMMON_COLUMNS_CONTRAGENT_BANK_COUNTRY_CODE` | RW | ISO 3166-1 num | Страна банка (`"112"` - Беларусь) |
| `COMMON_COLUMNS_CUSTOMER_UNP` | RO | 9 цифр | УНП плательщика |
| `COMMON_COLUMNS_DOC_REFERENCE` | RO | string | Референс проводки в АБС (`IFT0000020095191`) |
| `COMMON_COLUMNS_DATE_RECEIVED` | RO | `DD.MM.YYYY HH:mm:ss` | Поступление в банк (появляется после подписи) |
| `COMMON_COLUMNS_DATE_EXECUTION` | RO | `DD.MM.YYYY HH:mm:ss` | Фактическое исполнение |

### Статусы

| id | Название | Источник |
|---|---|---|
| не указан | Черновик | `Статусы документов.docx` |
| 17010 | Готов к подписанию | пример ответа PATCH (`InProgress`, `#F5A623`) |
| 17015 | Ожидает вторую подпись | описание ответа sign |
| 17020 | Принят банком | пример ответа sign (`InProgress`, `#2B7DE9`) |
| 17041 | Исполнен | данные и пример (`Success`, `#21A19A`) |
| не указан | Отклонен | `Статусы документов.docx` |

`Статусы документов.docx` перечисляет только четыре: Черновик, Принят банком, Исполнен, Отклонен. В тексте 409 у PATCH упомянуты ещё «Подписан» и «На исполнении в АБС» без кодов.

## 5. POST /clients/{id}/documents

Тело: `docType` (`"PAYDOCBY"`), `serviceType` (`MOBILE_CLIENT` | `INTERNET_CLIENT`), `customerCreatorId` (int64). Реквизиты платежа здесь не передаются.

Ответ 201: заголовок `Location: /api/v1/clients/{id}/documents/{documentId}`, тело `{"id": 20095192}`.

Ошибки: 400 (синтаксис JSON, неверный `docType`/`serviceType`, нет обязательного заголовка), 403 (у `customerCreatorId` нет прав создавать `docType`), 404 (клиент или `customerCreatorId` не найдены), 409 (тот же `X-Idempotency-Key` с другим телом), 500.

## 6. PATCH /clients/{id}/documents/{documentId}

Тело: `attributes[]` (обязательно; `{enumName, value}`, `null` или `""` очищает значение), `isFavorite` (необязательно, без него значение сохраняется).

Ответ 200 - полный объект документа; при заполнении всех обязательных полей статус меняется с «Черновик» на «Готов к подписанию» (17010), иначе `status.businessDescription` перечисляет незаполненные поля.

Ошибки: 400 (синтаксис JSON, повтор `enumName` в запросе, попытка изменить RO-атрибут), 404 (клиент или документ не найдены, либо документ чужой), 409 (документ в финальном или заблокированном статусе), 422 (валидация: неверный ключ IBAN, отрицательная сумма и т.д.), 500.

## 7. POST /clients/{id}/documents/{documentId}/sign

| Поле | Тип | Обяз. | Описание |
|---|---|---|---|
| `signerId` | int64 | да | Идентификатор подписанта |
| `signType` | enum | да | `GOS_ECP` (сертификат ГосСУОК) или `OTP_SMS` (одноразовый пароль) |
| `signature` | string (Base64) | да | Откреплённая ЭЦП CMS/PKCS#7 либо код подтверждения |
| `certificateSerial` | string | нет | Обязателен для `GOS_ECP` и `MOBILE_ECP` |
| `postClientSignerId` | int64 | ? | Есть только в примере запроса, в таблице полей отсутствует |

Ответ 200 - объект документа со статусом 17020 «Принят банком» либо 17015 «Ожидает вторую подпись», добавлен `COMMON_COLUMNS_DATE_RECEIVED` (и `COMMON_COLUMNS_DOC_REFERENCE`, когда придёт от АБС).

Ошибки: 400 (структура JSON, нет заголовка, неверный Base64), 403 (нет права подписи или превышен лимит суммы по роли), 404, 409 (уже подписан этим пользователем, некорректный статус - например неполный черновик или исполнен, конфликт `X-Idempotency-Key`), 422 (ЭЦП не прошла проверку, сертификат отозван или истёк), 500 (ДБО, криптопровайдер, шлюз АБС).

## Чего в спецификации нет

- Получения одного документа по id (`GET .../documents/{documentId}`), хотя `Location` на него ссылается.
- Источника предстоящих списаний, регулярных платежей и поступлений: только баланс и история исходящих платежей.
- Выписки по счёту и входящих операций.
- Удаления или отмены черновика.
- Выдачи JWT и связи пользователя (`customerCreatorId`) с клиентом.
