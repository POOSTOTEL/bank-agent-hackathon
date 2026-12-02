# Нагрузочный прогон QR-теста, 2026-12-02

Где: локальный стенд ветки `feature/jury-qr-test` в конфигурации VPS (`deploy/vps/compose.vps.yml`: `caddy` с HTTPS и ключом доступа, остальные порты закрыты), ноутбук 16 ГБ RAM. Модель шага агента - `deepseek/deepseek-v4.1-flash-1017` через OpenRouter. Команда - [tools/demo-stand/README.md](../../tools/demo-stand/README.md). Прогон на VPS - после открытия SSH; результат дописывается сюда.

Выводы:

- 15 человек одновременно стенд не пускает по решению оператора: каждый работает под своим клиентом, клиентов в `DEMO_CLIENT_IDS` 10. Пользователи 11-15 получили «нет свободного клиента», в интерфейсе они видят все карточки клиентов помеченными «Сейчас занят другим участником».
- Все 6 клиентов с историей платежей прошли сценарий до подписи OTP; 4 клиента без платежей (2000000023, 2000000024, 2000000033, 2000000034) повторять нечего, агент честно просит уточнить.
- Пересечения данных нет: каждый подготовленный платёж принадлежит клиенту своей сессии; вход под занятым клиентом - 409 `CLIENT_BUSY`.
- Лимит сессий проверен на запущенном стенде с `MAX_ACTIVE_SESSIONS=2`: третий вход - 503 «Со стендом сейчас работают 2 человек - это предел демо. Попробуйте войти через пару минут.»
- Холодный стенд (первые ходы после запуска) отвечает на первый вопрос около 16 с; прогретый - p50 5,7 с, p95 10 с. Перед защитой стенд прогревается нагрузочным прогоном, затем `reset-demo.sh`.

## Прогон 1: сразу после запуска стенда


- платёж подтверждён OTP: 6 из 15;
- каждый платёж принадлежит клиенту своей сессии: да;
- занятого клиента нельзя выбрать: да: вход под занятым клиентом 2000000020 - 409 CLIENT_BUSY;
- ошибок HTTP в ходах: 0.

## Время хода, секунды

| Шаг | Ходов | p50 | p95 | max |
|---|---|---|---|---|
| все ходы агента | 24 | 8.6 | 16.5 | 16.7 |
| search | 10 | 16.3 | 16.7 | 16.7 |
| repeat | 10 | 7.7 | 10.2 | 10.2 |
| clarify | 4 | 7.3 | 8.7 | 8.7 |
| подтверждение OTP | 6 | 0.2 | 0.6 | 0.6 |

## Пользователи

| # | Клиент | Ходы (с, статус) | Платёж | Проблема |
|---|---|---|---|---|
| 1 | 2000000020 Индивидуальный предприниматель Васин Александр Сергеевич | search 16.7 COMPLETED, repeat 8.0 COMPLETED | подтверждён | - |
| 2 | 2000000021 Индивидуальный предприниматель Петров Петр Сергеевич | search 16.2 COMPLETED, repeat 6.2 COMPLETED | подтверждён | - |
| 3 | 2000000022 Индивидуальный предприниматель Белый Александр Александрович | search 16.3 COMPLETED, repeat 7.8 COMPLETED | подтверждён | - |
| 4 | 2000000023 Индивидуальный предприниматель Хмурый Виктор Александрович | search 16.3 COMPLETED, repeat 5.2 NEEDS_CLARIFICATION, clarify 5.9 NEEDS_CLARIFICATION | - | agent did not prepare a payment |
| 5 | 2000000024 Индивидуальный предприниматель Краснов Семен Иванович | search 16.2 COMPLETED, repeat 10.2 NEEDS_CLARIFICATION, clarify 8.7 NEEDS_CLARIFICATION | - | agent did not prepare a payment |
| 6 | 2000000030 ОАО НЕФТЕХИМ | search 16.4 COMPLETED, repeat 7.4 COMPLETED | подтверждён | - |
| 7 | 2000000031 ОАО МотоДеталь | search 16.5 COMPLETED, repeat 8.6 COMPLETED | подтверждён | - |
| 8 | 2000000032 РУП Минскэнерго | search 16.2 COMPLETED, repeat 8.4 COMPLETED | подтверждён | - |
| 9 | 2000000033 ОАО Пожснаб | search 16.2 COMPLETED, repeat 4.0 NEEDS_CLARIFICATION, clarify 6.3 NEEDS_CLARIFICATION | - | agent did not prepare a payment |
| 10 | 2000000034 ОАО БМЗ | search 16.3 COMPLETED, repeat 7.5 NEEDS_CLARIFICATION, clarify 8.2 NEEDS_CLARIFICATION | - | agent did not prepare a payment |
| 11 | - | - | - | no free demo client: the stand admits as many people as there are demo clients |
| 12 | - | - | - | no free demo client: the stand admits as many people as there are demo clients |
| 13 | - | - | - | no free demo client: the stand admits as many people as there are demo clients |
| 14 | - | - | - | no free demo client: the stand admits as many people as there are demo clients |
| 15 | - | - | - | no free demo client: the stand admits as many people as there are demo clients |

## Прогон 2: прогретый стенд


- платёж подтверждён OTP: 6 из 15;
- каждый платёж принадлежит клиенту своей сессии: да;
- занятого клиента нельзя выбрать: да: вход под занятым клиентом 2000000020 - 409 CLIENT_BUSY;
- ошибок HTTP в ходах: 0.

## Время хода, секунды

| Шаг | Ходов | p50 | p95 | max |
|---|---|---|---|---|
| все ходы агента | 24 | 5.7 | 10.0 | 18.0 |
| search | 10 | 5.8 | 18.0 | 18.0 |
| repeat | 10 | 4.8 | 8.6 | 8.6 |
| clarify | 4 | 8.8 | 10.0 | 10.0 |
| подтверждение OTP | 6 | 0.1 | 0.2 | 0.2 |

## Пользователи

| # | Клиент | Ходы (с, статус) | Платёж | Проблема |
|---|---|---|---|---|
| 1 | 2000000020 Индивидуальный предприниматель Васин Александр Сергеевич | search 5.2 COMPLETED, repeat 6.7 COMPLETED | подтверждён | - |
| 2 | 2000000021 Индивидуальный предприниматель Петров Петр Сергеевич | search 5.8 COMPLETED, repeat 3.5 COMPLETED | подтверждён | - |
| 3 | 2000000022 Индивидуальный предприниматель Белый Александр Александрович | search 5.5 COMPLETED, repeat 5.0 COMPLETED | подтверждён | - |
| 4 | 2000000023 Индивидуальный предприниматель Хмурый Виктор Александрович | search 4.0 COMPLETED, repeat 5.0 NEEDS_CLARIFICATION, clarify 4.8 NEEDS_CLARIFICATION | - | agent did not prepare a payment |
| 5 | 2000000024 Индивидуальный предприниматель Краснов Семен Иванович | search 6.8 COMPLETED, repeat 4.0 NEEDS_CLARIFICATION, clarify 10.0 NEEDS_CLARIFICATION | - | agent did not prepare a payment |
| 6 | 2000000030 ОАО НЕФТЕХИМ | search 6.6 COMPLETED, repeat 8.6 COMPLETED | подтверждён | - |
| 7 | 2000000031 ОАО МотоДеталь | search 6.6 COMPLETED, repeat 6.5 COMPLETED | подтверждён | - |
| 8 | 2000000032 РУП Минскэнерго | search 5.8 COMPLETED, repeat 4.7 COMPLETED | подтверждён | - |
| 9 | 2000000033 ОАО Пожснаб | search 4.5 COMPLETED, repeat 3.2 NEEDS_CLARIFICATION, clarify 8.1 NEEDS_CLARIFICATION | - | agent did not prepare a payment |
| 10 | 2000000034 ОАО БМЗ | search 18.0 NEEDS_CLARIFICATION, repeat 3.7 NEEDS_CLARIFICATION, clarify 9.5 NEEDS_CLARIFICATION | - | agent did not prepare a payment |
| 11 | - | - | - | no free demo client: the stand admits as many people as there are demo clients |
| 12 | - | - | - | no free demo client: the stand admits as many people as there are demo clients |
| 13 | - | - | - | no free demo client: the stand admits as many people as there are demo clients |
| 14 | - | - | - | no free demo client: the stand admits as many people as there are demo clients |
| 15 | - | - | - | no free demo client: the stand admits as many people as there are demo clients |
