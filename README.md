# AI-агент для бизнес-банка ИП

Проект хакатона: агент, который по запросу предпринимателя на естественном языке работает с API банка. Требования и критерии оценки - в [docs/source/README.md](docs/source/README.md), устройство системы - в [docs/architecture.md](docs/architecture.md).

## Состав

| Каталог | Что это | Порт на хосте |
|---|---|---|
| [web-ui](web-ui/README.md) | Стартовая страница и модуль клиента (Vue 3), режим встраивания в WebView банка ([EMBEDDING.md](web-ui/EMBEDDING.md)); статика входит в образ `edge` | - |
| [admin-ui](admin-ui/README.md) | Панель администратора (Vue 3); статика входит в образ `edge`, адрес `/admin/` | - |
| `edge` | nginx: раздаёт модуль клиента и панель администратора, проксирует `/api` в `chat-facade`, `/api/admin` в `admin-facade`, `/grafana/` в Grafana; конфигурация - [edge/nginx.conf](edge/nginx.conf) | 80 |
| [chat-facade](chat-facade/README.md) | Единственная точка входа модуля клиента: сессии, чаты, подтверждение платежа | 8081 |
| [admin-facade](admin-facade/README.md) | Служебное API панели администратора: состояние сервисов, журнал, трасса, сравнение моделей | 8088 |
| [agent-processor](agent-processor/README.md) | Цикл агента, инструменты, трасса, сравнение моделей | 8082 |
| [payment-processor](payment-processor/README.md) | Поиск платежей, черновик, подтверждение с OTP | 8083 |
| [forecast-processor](forecast-processor/README.md) | Прогноз достаточности средств | 8084 |
| [retrieval-processor](retrieval-processor/README.md) | Словарь жаргона, поиск контрагента | 8085 |
| [bank-adapter](bank-adapter/README.md) | Слой к API банка: типизация, повторы, единые ошибки | 8086 |
| [audit-service](audit-service/README.md) | Журнал аудита из Kafka | 8087 |
| [llm-service](llm-service/README.md) | Промпты и вызовы моделей (Python) | 8000 |
| [bank-mock](bank-mock/README.md) | Имитация API банка на синтетических данных | 8090 |
| [contracts](contracts/README.md), [platform-commons](platform-commons/README.md) | Общие DTO и платформа Java-сервисов | - |
| [infra](infra/README.md) | PostgreSQL, Redis, Kafka, Grafana: настройки и профили compose | 5432, 6379, 9092, 3000 |
| [e2e](e2e/README.md) | Сквозные тесты через `edge` и браузер | - |
| [docs/tasks](docs/tasks/README.md) | Задания для мультиагентной реализации | - |

## Требования

JDK 21, Docker с Compose, Python 3.11+ для сквозных тестов, Google Chrome для браузерного теста. Maven ставить не нужно: используется wrapper (`mvnw`), зависимости берутся только из Maven Central (`.mvn/settings.xml`).

Перед первым запуском создайте `.env` по образцу [.env.example](.env.example): пароли БД, секрет сессий, демо-клиенты, адреса моделей. Стенд разработки и демо работает через OpenRouter: автор ТЗ разрешила внешний провайдер (раздел 5.2 ТЗ). Пустые адреса моделей - закрытый контур, локальные серверы профиля `local-llm`. Без работающей модели агент отвечает понятной ошибкой «модель недоступна»; профиль `stub` (`LLM_DEFAULT_PROFILE=stub` в `.env`, затем `docker compose up -d llm-service`) работает без сети.

## Запуск

Все команды выполняются из корня репозитория.

| Задача | Команда |
|---|---|
| Собрать и запустить систему | `docker compose up -d --build` |
| С локальными моделями (закрытый контур, GPU NVIDIA) | `docker compose --profile local-llm up -d --build` |
| С наблюдаемостью (Grafana на 3000), в `.env` `OTEL_EXPORTER_OTLP_ENDPOINT=http://otel-lgtm:4318` | `docker compose --profile observability up -d --build` |
| С локальным распознаванием речи | `docker compose --profile voice up -d --build` |
| Обновить один сервис | `docker compose up -d --build <сервис>` |
| Логи сервиса | `docker compose logs -f <сервис>` |
| Остановить | `docker compose down` |

Стартовая страница - http://localhost: «Приложение клиента» (выбор демо-клиента, модуль `/app`) и «Панель администратора» (`/admin/`: журнал, трасса, модели, дашборды Grafana, логи). Код подтверждения платежа в `bank-mock` - `123456`.

## Демо-стенд на VPS (QR-тест жюри)

Публичный стенд для жюри: HTTPS (Let's Encrypt на `<ip>.sslip.io`), вход только по ссылке из QR-кода, наружу открыт один `caddy`, каждый член жюри работает под своим демо-клиентом. Деплой, переменные `.env` и проверка перед защитой - [deploy/vps/README.md](deploy/vps/README.md); QR-код и нагрузочный прогон - [tools/demo-stand/README.md](tools/demo-stand/README.md).

| Задача | Команда (на VPS, из каталога стенда) |
|---|---|
| Запустить | `docker compose -f docker-compose.yml -f deploy/vps/compose.vps.yml --profile voice up -d --build` |
| Сбросить данные перед защитой | `deploy/vps/reset-demo.sh` |
| Проверить снаружи (с ноутбука) | `deploy/vps/check-stand.sh <DEMO_DOMAIN> <DEMO_ACCESS_KEY>` |

## Тесты

| Задача | Команда |
|---|---|
| Тесты Java-модулей | `./mvnw test` |
| Тесты одного модуля | `./mvnw -f <модуль>/pom.xml test` |
| Тесты `llm-service` | в каталоге `llm-service`: `uv run pytest` |
| Тесты `web-ui` и `admin-ui` | в каталоге приложения: `npm test` |
| Сквозные тесты (стенд поднят) | в каталоге `e2e`: `.venv/Scripts/python -m pytest`, подготовка - [e2e/README.md](e2e/README.md) |
| Мутационное тестирование (PIT), только вручную | `./mvnw -pl <модуль> test-compile org.pitest:pitest-maven:mutationCoverage` |

PIT в обычную сборку не входит и запускается по решению оператора. Отчёт появляется в `<модуль>/target/pit-reports/index.html`; запуск завершается ошибкой, если доля убитых мутантов ниже порога `pitest.mutationThreshold` из корневого `pom.xml`.
