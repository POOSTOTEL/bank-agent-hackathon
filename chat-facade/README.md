# chat-facade

Единственный API для `web-ui` (`/api/v1`, контракт - `contracts/openapi/facade.yaml`): демо-вход, чаты и история, текстовые и голосовые сообщения, карточка платежа с подтверждением OTP, обзор для боковой панели, журнал аудита, профили и сравнение моделей. Бизнес-решений не принимает: ход диалога делает `agent-processor`, платёж - `payment-processor`, данные банка - `bank-adapter`.

Порт 8081, healthcheck - `GET /actuator/health`.

## Запуск

```bash
export JAVA_HOME="C:/Users/Lenovo/.jdks/openjdk-21.0.2"
./mvnw -f chat-facade/pom.xml test                  # тесты: нужен Docker (PostgreSQL и Redis в Testcontainers)
docker compose up -d --build --no-deps chat-facade  # сервис на стенде
```

Для тестов соседи заменены поддельными HTTP-серверами (WireMock, а распознавание речи - собственный сервер `FakeSpeechService`, читающий тело потоком).

## Настройки

Адреса соседей и таймауты - `platform.http.clients.*` (`AGENT_PROCESSOR_URL`, `PAYMENT_PROCESSOR_URL`, `BANK_ADAPTER_URL`, `AUDIT_SERVICE_URL`, `LLM_SERVICE_URL`). Таймаут `agent-processor` - 75 с.

| Настройка | Переменная | Смысл |
|---|---|---|
| `chat-facade.session-token-secret` | `SESSION_TOKEN_SECRET` | Ключ HMAC-SHA256 токенов сессии |
| `chat-facade.demo-client-ids` | `DEMO_CLIENT_IDS` | Клиенты экрана входа; профили читаются из `bank-adapter`, неизвестные банку пропускаются |
| `chat-facade.demo-user-id` | `DEMO_USER_ID` | Пользователь банка в каждой сессии (`X-User-Id`) |
| `chat-facade.session-ttl` | - | Срок жизни токена, 12 ч |
| `chat-facade.context.size`, `.ttl` | - | Горячий контекст в Redis: 50 сообщений, 24 ч |
| `chat-facade.max-audio-size` | - | Предел записи, 10 МБ (в nginx - 15 МБ) |
| `chat-facade.overview.recent-payments-limit`, `.recent-payments-period` | - | Последние платежи в обзоре: 10 штук за 90 дней |
| `chat-facade.bank-zone` | - | Часовой пояс банка для «сегодня», `Europe/Minsk` |

## Устройство

- Сессия - токен `v1.<clientId>.<userId>.<expiresAt>.<HMAC>`, на сервере не хранится. Перехватчик проверяет его на всём `/api/**`, кроме `GET /demo/clients` и `POST /sessions`, и кладёт клиента и пользователя в контекст вызова; заголовки `X-Client-Id`, `X-Chat-Id` и т.п. от браузера отбрасываются. Чужой чат и чужое намерение отвечают 404, как несуществующие.
- БД - схема `facade`: `chat`, `chat_message` (партиции по месяцу `created_at` создаются функцией `ensure_chat_message_partition` перед первой вставкой месяца; индекс `(chat_id, created_at desc, seq desc)`; курсор `before` - момент и номер последнего показанного сообщения), `payment_intent_watch`.
- Redis - `chat:{chatId}:context`, список последних сообщений. Промах читается из PostgreSQL и кладётся обратно. Ошибка Redis - промах, после неё Redis не трогается 10 с; healthcheck от Redis не зависит.
- Ход: события по намерениям чата -> контекст -> реплика пользователя (`USER_MESSAGE`) -> `POST /internal/v1/turns` -> ответ агента (`AGENT_REPLY`). Ошибка, таймаут или нечитаемый ответ агента сохраняются сообщением со статусом `FAILED`, понятным текстом и `error.code`.
- Голос: тело запроса передаётся в `llm-service` потоком; объявленный размер больше предела - 413 до чтения, растущая без `Content-Length` запись обрывается на пределе. Пустая запись или пустой распознанный текст - 422 `SPEECH_NOT_RECOGNIZED`, агент не вызывается.
- Намерения: фасад проверяет владельца, передаёт подтверждение (OTP и `requisitesHash` из запроса UI) или отмену в `payment-processor`, затем отправляет событие в `POST /internal/v1/events` и сохраняет ответ агента сообщением `SYSTEM_EVENT`. Об истечении, замене и сбое фасад узнаёт при `GET /payment-intents/{id}` и перед каждым ходом (намерения, показанные агентом карточкой, запоминаются в `payment_intent_watch`). Строка `payment_intent_watch` закрывается одним запросом атомарно - так одно намерение даёт одно событие. Если агент не ответил на событие, в чат пишется текст фасада (`event.*` в `messages_*.properties`), повторной отправки нет. OTP не логируется и не сохраняется.
- Обзор: остатки и последние платежи в статусах «Принят», «Исполнен», «Отклонён»; недоступный раздел перечисляется в `unavailableSections`, ответ остаётся 200.
- Журнал аудита, профили моделей и прогоны сравнения проксируются из `audit-service` и `agent-processor`; журнал всегда фильтруется по клиенту из токена.

## Допущения

- Отмена намерения самим агентом (`cancel_payment`, причина `USER_CANCELLED`, увиденная не из кнопки карточки) события не порождает: агент уже знает о ней.
- Отказ подтверждения (`OTP_INVALID`, конфликт) возвращается UI как ProblemDetail без события; `CONFIRMATION_FAILED` после исчерпания попыток сообщается при следующем чтении намерения или ходе.
- Голосовая реплика проходит обычный ход с каналом `VOICE`; подсказка языка для распознавания - язык из `Accept-Language`.
