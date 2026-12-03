# Демо-стенд на VPS для QR-теста жюри

Стенд на публичном VPS: члены жюри сканируют QR-код на iPad и работают с агентом со своих телефонов. Наружу открыт только `caddy`: HTTPS с сертификатом Let's Encrypt и доступ только по ссылке с ключом. Остальные порты `docker-compose.yml` в [compose.vps.yml](compose.vps.yml) сняты: `/mock/*`, сервисы (в том числе `admin-facade`), БД, Kafka и Grafana напрямую снаружи недоступны. Grafana доступна только через `edge` по адресу `/grafana/` и только с ключом стенда.

| Файл | Назначение |
|---|---|
| [compose.vps.yml](compose.vps.yml) | Надстройка над `docker-compose.yml`: `caddy` на 80/443, внутренние порты закрыты, Grafana без своего порта - только через `edge` |
| [Caddyfile](Caddyfile) | HTTPS и проверка ключа: `/?k=<ключ>` кладёт ключ в cookie на сутки, без cookie - страница [access-denied.html](access-denied.html) с кодом 403 |
| [prepare-env.sh](prepare-env.sh) | Готовит `.env` стенда: домен, случайные пароли БД, ключ сессий, ключ ссылки |
| [check-stand.sh](check-stand.sh) | Проверка снаружи: сертификат, доступ только с ключом, закрытые порты |
| [reset-demo.sh](reset-demo.sh) | Сброс перед защитой: данные банка из сидов, без чатов и платежей репетиций, все клиенты свободны. Журнал аудита только дополняется и события репетиций сохраняет |
| [../../tools/demo-stand](../../tools/demo-stand/README.md) | QR-код ссылки и нагрузочный прогон |

## Сколько человек одновременно

- Каждый член жюри входит под своим демо-клиентом. Клиент, с которым работает одна сессия, на экране входа помечен «Сейчас занят другим участником» и для других недоступен.
- Клиент освобождается по кнопке «Выйти» или через `SESSION_IDLE_TIMEOUT` (10 минут) без запросов. Сессия, чей клиент за это время не понадобился другим, продолжает работать.
- Одновременно работают не больше `MAX_ACTIVE_SESSIONS` (30) сессий; следующий получает «Со стендом сейчас работают 30 человек - это предел демо».
- Фактический предел - число клиентов в `DEMO_CLIENT_IDS`: сейчас их 30, столько же, сколько сессий. `.env`, скопированный со старого стенда, хранит прежний список из 10 клиентов: замените его строкой из [.env.example](../../.env.example). Сценарий «Когда я последний раз платил Альфе?» есть только у ИП Васина (2000000020). У остальных клиентов свои поставщики (таблица в [bank-mock/README.md](../../bank-mock/README.md#данные)); для четырёх исходно пустых профилей генератор демостенда добавляет синтетическую историю платежей.

## Требования к VPS

- Ubuntu 24.04 LTS, 8 vCPU, 16 ГБ RAM, 60 ГБ SSD. Минимум - 4 vCPU и 8 ГБ без голосового ввода и Grafana. Модели работают через OpenRouter, GPU не нужен; голосовой ввод распознаёт локальный whisper на CPU.
- Публичный IPv4. Входящие TCP 22, 80, 443 и UDP 443 открыты в группе безопасности облака: порт 80 нужен Let's Encrypt для выпуска сертификата.
- Домен не нужен: имя `<ip-через-дефисы>.sslip.io` указывает на IP само, например `62-84-125-17.sslip.io`.

## Первый деплой

Команды на ноутбуке выполняются в Git Bash из корня репозитория. `VPS` - адрес для SSH, ключ - `~/.ssh/bank_agent_vps`.

```bash
VPS=sasha@62.84.125.17
DOMAIN=62-84-125-17.sslip.io
SSH="ssh -i ~/.ssh/bank_agent_vps $VPS"
```

1. Docker на VPS (официальный репозиторий Docker; нужен Compose 2.24 или новее):

   ```bash
   $SSH 'sudo apt-get update && sudo apt-get install -y ca-certificates curl openssl python3 &&
     sudo install -m 0755 -d /etc/apt/keyrings &&
     sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc &&
     echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo $VERSION_CODENAME) stable" |
       sudo tee /etc/apt/sources.list.d/docker.list >/dev/null &&
     sudo apt-get update && sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-compose-plugin &&
     sudo usermod -aG docker $USER'
   ```

2. Код ветки и `.env` с ключами моделей. Git и доступ к репозиторию на VPS не нужны; ключи не попадают в историю команд:

   ```bash
   git archive --format=tar HEAD | $SSH 'mkdir -p bank-agent && tar -x -C bank-agent'
   scp -i ~/.ssh/bank_agent_vps .env $VPS:bank-agent/.env
   $SSH "cd bank-agent && deploy/vps/prepare-env.sh $DOMAIN"
   ```

   `prepare-env.sh` заменяет пароли и ключ сессий из `.env.example` случайными, создаёт `DEMO_ACCESS_KEY` и ставит `chmod 600`. Повторный запуск уже заданные значения не меняет: пароли БД применяются один раз, при создании тома `postgres-data`.

3. Свежие сиды (история отсчитывается от дня генерации, набор устаревает на следующий день) и запуск:

   ```bash
   $SSH 'cd bank-agent && python3 tools/seed-generator/extend_demo_history.py --out bank-mock/src/main/resources/seed &&
     docker compose -f docker-compose.yml -f deploy/vps/compose.vps.yml --profile voice --profile observability up -d --build'
   ```

   Первая сборка - 15-25 минут. Сертификат `caddy` получает при первом запуске, если порт 80 доступен снаружи.

4. Проверка и QR-код - раздел «Проверка перед защитой».

## Обновление кода

```bash
git archive --format=tar HEAD | $SSH 'tar -x -C bank-agent'
$SSH 'cd bank-agent && docker compose -f docker-compose.yml -f deploy/vps/compose.vps.yml --profile voice --profile observability up -d --build'
```

## Переменные `.env` стенда

Сверх [.env.example](../../.env.example):

| Переменная | Кто задаёт | Смысл |
|---|---|---|
| `DEMO_DOMAIN` | `prepare-env.sh` | Имя стенда, на него выпускается сертификат |
| `DEMO_ACCESS_KEY` | `prepare-env.sh` | Ключ в ссылке QR-кода; без него стенд отвечает 403 |
| `MAX_ACTIVE_SESSIONS` | по желанию, по умолчанию 30 | Сколько сессий работают одновременно |
| `SESSION_IDLE_TIMEOUT` | по желанию, по умолчанию `10m` | Через сколько без запросов клиент освобождается |

Модели - как на стенде разработки (OpenRouter). Для демо заведите отдельный ключ OpenRouter с лимитом расходов и проверьте лимит запросов в минуту выбранной модели: 30 человек дают до 30 ходов одновременно, по несколько вызовов модели в каждом.

## Проверка перед защитой

В день защиты, за час до выступления:

1. Свежие сиды и сброс репетиций:

   ```bash
   $SSH 'cd bank-agent && python3 tools/seed-generator/extend_demo_history.py --out bank-mock/src/main/resources/seed &&
     docker compose -f docker-compose.yml -f deploy/vps/compose.vps.yml --profile voice --profile observability up -d --build bank-mock &&
     deploy/vps/reset-demo.sh'
   ```

   Журнал аудита после этого сброса хранит события репетиций. Чтобы в журнале жюри были только свои действия, начните с пустой базы (пароли из `.env` применятся к новому тому заново, стенд стартует 2-3 минуты):

   ```bash
   $SSH 'cd bank-agent && docker compose -f docker-compose.yml -f deploy/vps/compose.vps.yml --profile voice --profile observability down &&
     docker volume rm bank-agent_postgres-data &&
     docker compose -f docker-compose.yml -f deploy/vps/compose.vps.yml --profile voice --profile observability up -d'
   ```

2. Ключ ссылки (в консоль, не в чат и не в репозиторий) и проверка снаружи:

   ```bash
   KEY=$($SSH 'grep ^DEMO_ACCESS_KEY= bank-agent/.env | cut -d= -f2')
   deploy/vps/check-stand.sh $DOMAIN $KEY
   ```

   Ожидается `Stand is ready`.

3. Нагрузочный прогон, затем снова сброс: прогон оставляет чаты и платежи.

   ```bash
   python tools/demo-stand/load_test.py --url https://$DOMAIN --key $KEY --users 30 --report load-report.md
   $SSH 'cd bank-agent && deploy/vps/reset-demo.sh'
   ```

4. QR-код для iPad: `python tools/demo-stand/make_qr.py --domain $DOMAIN --key $KEY --out qr`, открыть `qr/qr.png` на весь экран.
5. С телефона: отсканировать код, войти под клиентом, сказать голосом «Когда я последний раз платил Альфе?» (микрофон работает только по HTTPS), повторить платёж, ввести `123456`, нажать «Выйти».
6. Запасной путь: стенд на ноутбуке и видео сценария платежа ([docs/pitch/README.md](../../docs/pitch/README.md)).

## Наблюдение во время теста

Чтобы в Grafana появились метрики, логи и трассы, в `.env` на VPS задайте `OTEL_EXPORTER_OTLP_ENDPOINT=http://otel-lgtm:4318`. Grafana работает для анонимного просмотра без правки дашбордов; вход отключён.

| Что | Команда |
|---|---|
| Состояние контейнеров | `$SSH 'cd bank-agent && docker compose -f docker-compose.yml -f deploy/vps/compose.vps.yml ps'` |
| Входы и занятые клиенты | `$SSH 'cd bank-agent && docker compose -f docker-compose.yml -f deploy/vps/compose.vps.yml logs -f chat-facade' \| grep -i occupied` |
| Нагрузка VPS | `$SSH 'docker stats --no-stream'` |
| Grafana (профиль `observability` включён в командах выше) | `https://$DOMAIN/grafana/` в браузере, открывшем ссылку с ключом; логи хода: `/grafana/d/bank-agent-logs?var-traceId=<traceId>` |

## После защиты

Ссылка из QR-кода остаётся действующей, пока стенд запущен. Остановить: `$SSH 'cd bank-agent && docker compose -f docker-compose.yml -f deploy/vps/compose.vps.yml --profile voice --profile observability down'`. Перед повторным показом смените ключ: удалите строку `DEMO_ACCESS_KEY` из `.env` на VPS, запустите `prepare-env.sh` и `up -d caddy`.
