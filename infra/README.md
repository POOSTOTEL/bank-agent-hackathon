# Инфраструктура

Состав стенда описан в `docker-compose.yml` в корне. Здесь - файлы, которые он монтирует в контейнеры, и правила, которым должны следовать образы сервисов.

| Путь | Назначение |
|---|---|
| `postgres/init/01-roles-and-schemas.sql` | Расширения, схемы и роли базы `bankagent` |
| `kafka/start-with-topics.sh` | Запуск брокера и создание топиков аудита |
| `grafana/provisioning/datasources/audit-postgres.yaml` | Источник данных Grafana для журнала аудита |
| `grafana/provisioning/dashboards/bank-agent.yaml` | Подключение дашбордов из `grafana/dashboards` |
| `grafana/dashboards/` | JSON-файлы дашбордов (задание T21) |
| `../edge/nginx.conf` | Конфигурация nginx сервиса `edge` |

## Запуск

Перед первым запуском нужен файл `.env` в корне: `cp .env.example .env`, затем заполнить ключи моделей. Без обязательной переменной `docker compose` останавливается с её именем.

| Задача | Команда |
|---|---|
| Только инфраструктура | `docker compose up -d postgres redis kafka` |
| Вся система | `docker compose up -d --build` |
| Один сервис без зависимостей | `docker compose up -d --build --no-deps <сервис>` |
| Система с локальными моделями (закрытый контур) | `docker compose --profile local-llm up -d --build` |
| Система с наблюдаемостью (в `.env` `OTEL_EXPORTER_OTLP_ENDPOINT=http://otel-lgtm:4318`) | `docker compose --profile observability up -d --build` |
| Система с локальным распознаванием речи | `docker compose --profile voice up -d --build` |
| Состояние | `docker compose ps` |

Профили складываются: `--profile observability --profile voice`.

Профиль `local-llm`: `llm-local` (Qwen3-4B, llama.cpp CUDA 12.4, нужен GPU NVIDIA с драйвером 550+) и `embedding-local` (bge-m3 на CPU). При первом старте модели (около 3 ГБ) скачиваются с Hugging Face в том `llm-models`, healthcheck зеленеет после загрузки. Без GPU уберите у `llm-local` блок `deploy` и `--n-gpu-layers`: модель заработает на CPU, но шаг агента займёт минуты. Ход агента должен уложиться в 60 секунд: первый шаг - около 5 600 токенов промпта и инструментов. Скорость модели проверяется ответом `timings` llama.cpp (`prompt_per_second`, `predicted_per_second`); ноутбучный GPU в энергосберегающем режиме (лимит мощности ниже штатного, см. `nvidia-smi -q -d POWER,PERFORMANCE`) даёт единицы токенов в секунду, и ход не укладывается в предел.

Проверка инфраструктуры - топики, схемы с владельцами, `search_path` ролей, расширения, права `grafana_reader`, настройки памяти Redis:

```
docker compose exec kafka sh -c 'cd /opt/kafka && bin/kafka-topics.sh --bootstrap-server localhost:9092 --describe'
docker compose exec postgres psql -U postgres -d bankagent -c '\dn' -c '\drds' -c '\dx' -c '\ddp'
docker compose exec redis redis-cli config get 'maxmemory*'
```

## Порты на машине разработчика

| Порт | Сервис |
|---|---|
| 80 | `edge` |
| 8081-8087 | Java-сервисы, как в разделе 3 `docs/architecture.md` |
| 8000 | `llm-service` |
| 8090 | `bank-mock` |
| 5432 | PostgreSQL |
| 6379 | Redis |
| 9092 | Kafka для процессов вне Docker; контейнеры обращаются к `kafka:9092` |
| 3000, 4317, 4318 | Grafana (путь `/grafana/`) и приём OTLP (профиль `observability`) |

## PostgreSQL

Образ `pgvector/pgvector` на PostgreSQL 17. Базу `bankagent` создаёт сам образ по `POSTGRES_DB`, остальное - скрипт инициализации:

- расширения `vector` и `pg_trgm` в схеме `public`;
- схемы `facade`, `agent`, `payment`, `retrieval`, `audit`, у каждой роль-владелец с тем же именем и `search_path = <схема>, public`;
- роль `grafana_reader`: `USAGE` на схему `audit` и `SELECT` на все таблицы и представления, которые роль `audit` создаст в ней позже.

Пароли ролей скрипт читает из переменных окружения контейнера (`FACADE_DB_PASSWORD` и остальные из `.env`).

Скрипт выполняется один раз, на пустом томе `postgres-data`. Чтобы сменить пароль роли на работающем стенде, нужен `ALTER ROLE`; чтобы пересоздать базу с нуля - `docker compose down` и `docker volume rm bank-agent_postgres-data`.

## Kafka

Один узел в режиме KRaft, данные в томе `kafka-data`. При старте создаются `audit.events.v1` и `audit.events.v1.dlt`: 6 партиций, хранение 14 дней. Контейнер становится здоровым только после появления обоих топиков.

Автосоздание топиков выключено: новый топик добавляется в `kafka/start-with-topics.sh`, после правки - `docker compose up -d --force-recreate --no-deps kafka`. Если топик создать не удалось, скрипт останавливает брокер, и контейнер перезапускается.

## Redis

Кэш без сохранения на диск: предел памяти 256 МБ, вытеснение `allkeys-lru`. Перезапуск контейнера очищает данные; сервисы восстанавливают их из PostgreSQL.

## Grafana (профиль `observability`)

Образ `grafana/otel-lgtm`: Grafana на `http://localhost:3000/grafana/` и через `edge` на `http://localhost/grafana/` (вход не требуется: анонимный просмотр, правка и сохранение дашбордов запрещены, встраивание в iframe разрешено), приём OTLP на 4317 и 4318. Без профиля сервисы работают, но телеметрию отправлять некуда.

Источники данных: `prometheus`, `loki`, `tempo` подключает сам образ, `audit-postgres` (имя `Audit`) - файл из `grafana/provisioning`. Последний ходит в базу под ролью `grafana_reader`.

Дашборды: JSON-файл, положенный в `grafana/dashboards`, появляется в папке `Bank Agent`. Файлы читаются при старте Grafana, поэтому после добавления или правки нужен `docker compose --profile observability restart otel-lgtm`.

Дашборды открываются по адресам `/grafana/d/<uid>?kiosk`: `bank-agent-services`, `bank-agent-agent-llm`, `bank-agent-audit`, `bank-agent-logs`. Логи одного хода: `/grafana/d/bank-agent-logs?var-traceId=<traceId>&kiosk`; пустой `traceId` показывает все записи, фильтры `service` и `level` складываются с ним. Проверка доступности: `GET /grafana/api/health`. Explore отключён (`GF_EXPLORE_ENABLED=false`). Анонимный зритель через панели всё же запрашивает источник `Audit` (роль `grafana_reader`, только чтение): это те же данные, что показывает админ-панель; на VPS доступ к `/grafana/` закрыт ключом стенда в `caddy`. `edge` проксирует `/grafana/` на `otel-lgtm:3000`, адрес разрешается по имени при каждом запросе, поэтому `edge` стартует и без профиля.

Метрики, логи и трассы хранятся внутри контейнера и пропадают при его пересоздании.

## Распознавание речи (профиль `voice`)

Сервис `whisper` - сервер Speaches на faster-whisper с OpenAI-совместимым `/v1/audio/transcriptions`. Разовое задание `whisper-model` просит его скачать модель в том `whisper-models`; `whisper` становится здоровым, когда модель установлена. Первый запуск скачивает образ (около 0,9 ГБ в сжатом виде) и модель (около 0,5 ГБ).

`llm-service` обращается к `whisper`, когда `STT_BASE_URL` в `.env` пуст; имя модели берётся из `STT_MODEL`, по умолчанию `Systran/faster-whisper-small`.

Профиль на стенде не запускался. По реестру образов и исходному коду Speaches 0.8.3 сверено: тег образа существует, в образе есть `curl`, каталог тома принадлежит пользователю контейнера, `POST /v1/models/<модель>` скачивает модель, `GET /v1/models/<модель>` отвечает 404 до её установки. Проверка после первого запуска:

```
docker compose --profile voice up -d whisper whisper-model
docker compose --profile voice ps -a
docker compose --profile voice exec whisper curl -s http://localhost:8000/v1/audio/transcriptions -F file=@<файл.wav> -F model=Systran/faster-whisper-small
```

## Сервис `edge`

`edge/nginx.conf` - полная конфигурация nginx. Что она делает:

- раздаёт статику из `/usr/share/nginx/html`; неизвестный путь отдаёт `index.html` (маршруты SPA);
- `index.html` отдаётся с `Cache-Control: no-cache`, файлы из `/assets/` - с кэшем на год;
- `/api/` проксирует в `chat-facade:8081`; заголовки клиента, включая `X-Request-ID` и `traceparent`, уходят без изменений, сам nginx их не создаёт;
- ждёт ответа фасада 90 секунд, тело запроса ограничено 15 МБ;
- `/api/v1/chats/<id>/voice` передаёт тело фасаду потоком, без буферизации;
- сжимает текстовые ответы gzip;
- пишет журнал доступа в stdout в формате JSON с полями `requestId` и `traceparent`;
- отвечает 204 на `/healthz` для healthcheck.

Имя `chat-facade` разрешается при каждом запросе, поэтому `edge` не нужно перезапускать после пересборки фасада.

Проверка конфигурации без `web-ui` и `chat-facade`: стандартный образ nginx с его страницей-заглушкой, а под именем `chat-facade` - отдельный экземпляр `bank-mock` на порту 8081.

```
docker network create edge-check
docker run --rm -d --name edge-check-facade --network edge-check --network-alias chat-facade -e SERVER_PORT=8081 bank-agent/bank-mock:dev
MSYS_NO_PATHCONV=1 docker run --rm -d --name edge-check --network edge-check -p 8088:80 -v "$PWD/edge/nginx.conf:/etc/nginx/nginx.conf:ro" nginx:1.30.8-alpine
curl -i http://127.0.0.1:8088/
curl -i -H 'Authorization: Bearer edge-check' -H 'X-Request-ID: 3f2b8c1e-7a44-4f0b-9d5e-2c6a1b7e9f10' http://127.0.0.1:8088/api/v1/clients/2000000020
docker rm -f edge-check edge-check-facade
docker network rm edge-check
```

Первый запрос отдаёт страницу nginx с `Cache-Control: no-cache`. Второй - клиента из `bank-mock` и тот же `X-Request-ID` в ответе; без этого заголовка `bank-mock` отвечает 400, потому что nginx его не создаёт. Пока `bank-mock` стартует, второй запрос возвращает 502.

`MSYS_NO_PATHCONV=1` нужен в Git Bash на Windows: без него путь тома искажается, и nginx молча стартует со своей конфигурацией по умолчанию.

## Что compose ждёт от образов сервисов

| Сервис | Требование |
|---|---|
| Java-сервисы | Слушают порт из раздела 3 архитектуры; в образе есть `wget` (как в `eclipse-temurin:21-jre-alpine`); `/actuator/health` отвечает 200 |
| `llm-service` | Слушает 8000; `python` доступен в `PATH`; `GET /health` отвечает 200 |
| `edge` (`web-ui/Dockerfile`) | Образ nginx на Alpine (нужен `wget`); `edge/nginx.conf` скопирован в `/etc/nginx/nginx.conf`, статика - в `/usr/share/nginx/html`; файлы с хэшем в имени лежат в `/assets/` (поведение Vite по умолчанию); nginx слушает 80 |

## Допущения

- Адреса внутри сети compose (`postgres`, `kafka:9092`, `http://<сервис>:<порт>`) записаны в `docker-compose.yml` и из `.env` не читаются. В `.env` - только секреты, настройки моделей и демо-входа.
- Сверх таблицы раздела 13 архитектуры добавлены `POSTGRES_PASSWORD` (суперпользователь) и `GRAFANA_READER_DB_PASSWORD`.
- От `otel-lgtm` и `whisper` никто не зависит через `depends_on`: сервис из выключенного профиля не должен мешать запуску остальных.
- `audit.events.v1.dlt` создан с теми же 6 партициями, что и основной топик.
