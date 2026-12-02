# admin-facade

Служебное API администратора (`/api/admin/v1`), отдельное от пользовательского `chat-facade`. Своего хранилища нет. Сейчас отдаёт состояние сервисов; журнал аудита, трасса хода и сравнение моделей добавляются следующими задачами.

## Запуск

Из корня репозитория:

```
./mvnw -f admin-facade/pom.xml test
docker compose up -d --build admin-facade edge
```

Сервис слушает `http://localhost:8088`, проверка готовности - `GET /actuator/health`. Через `edge` API доступно по `http://localhost/api/admin/`. Тестам Docker не нужен: проверяемые сервисы заменены WireMock.

## API

`GET /api/admin/v1/services/health` - список `{service, state, latencyMs}` в порядке `admin-facade.services`. `state` - `UP`, если сервис ответил 2xx за `health-timeout`, иначе `DOWN` (ошибка, 5xx, недоступность, таймаут); сам ответ при этом 200. `latencyMs` - время до ответа или до отказа от ожидания.

```
curl -s http://localhost/api/admin/v1/services/health
```

## Настройки

Раздел `admin-facade` в `application.yml`.

| Свойство | По умолчанию | Смысл |
|---|---|---|
| `admin-facade.services.<имя>` | `<СЕРВИС>_URL` плюс `/actuator/health` (у `llm-service` - `/health`) | Полный адрес проверки состояния. Базовые адреса: `CHAT_FACADE_URL`, `AGENT_PROCESSOR_URL`, `PAYMENT_PROCESSOR_URL`, `FORECAST_PROCESSOR_URL`, `RETRIEVAL_PROCESSOR_URL`, `BANK_ADAPTER_URL`, `AUDIT_SERVICE_URL`, `LLM_SERVICE_URL` |
| `admin-facade.health-timeout` | `2s` | Таймаут соединения и ответа одной проверки |

## Допущения

- Сервисы проверяются параллельно (виртуальные потоки); время ответа администратору - самая медленная проверка, не дольше `health-timeout` плюс время соединения.
- Состояние определяется только кодом ответа, тело `{"status": ...}` не разбирается.
- Авторизации нет: как и пользовательский API, сервис рассчитан на демо-стенд.
