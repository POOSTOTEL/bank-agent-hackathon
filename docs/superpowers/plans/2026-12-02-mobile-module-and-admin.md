# Мобильный модуль агента и админ-панель: план реализации

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** клиентский модуль агента в визуальном языке приложения банка, готовый к встраиванию в WebView, и отдельная админ-панель (`admin-facade` + `admin-ui`) с аудитом, трассами, моделями, Grafana и логами.

**Architecture:** админ-эндпоинты переезжают из `chat-facade` в новый Java-сервис `admin-facade` (8088, без БД), который ходит в `audit-service` и `agent-processor`. `edge` раздаёт две статики: `web-ui` (стартовая страница `/`, модуль `/app`) и `admin-ui` (`/admin/`), проксирует `/api/v1` в `chat-facade`, `/api/admin/v1` в `admin-facade`, `/grafana/` в `otel-lgtm` только на чтение.

**Tech Stack:** Java 21, Spring Boot 4.1.3, Maven wrapper, WireMock; Vue 3.5 + TypeScript strict, Vite 8, Pinia 4, Vue Router 5, Vitest 5; nginx 1.30; Grafana из `grafana/otel-lgtm:0.41.2`; pytest + Playwright/Chrome в `e2e`.

**Spec:** [docs/superpowers/specs/2026-12-02-mobile-module-and-admin-design.md](../specs/2026-12-02-mobile-module-and-admin-design.md); референсы стиля - [../specs/references](../specs/references).

## Global Constraints

- Правила кода - `CLAUDE.md` целиком (Java: record, конструкторное внедрение, `@ConfigurationProperties` на record, `ApiException` + `ErrorCode`, `RestClient` из фабрики `platform-commons` с таймаутами; фронтенд: `<script setup lang="ts">`, без `any`, без UI-библиотек, токены в `src/shared/styles/tokens.css`, тексты в `src/shared/i18n/ru.ts`).
- Перед Maven: `export JAVA_HOME="C:/Users/Lenovo/.jdks/openjdk-21.0.2"`; Maven только с `-s .mvn/settings.xml`.
- PIT не запускать.
- Подтверждение платежа отправляется только из обработчика кнопки окна OTP.
- Порт `admin-facade` - 8088; API - `/api/admin/v1`; адреса `edge`: `/`, `/app`, `/admin/`, `/api/v1/*`, `/api/admin/v1/*`, `/grafana/*`.
- Эталон модуля - ширина 375-430 px; на 768 px и шире модуль - колонка до 480 px по центру. Админка - desktop first, на телефоне одна колонка.
- Бренд банка (логотип, название, фирменные иллюстрации) не переносится, только визуальный язык; иконки - собственные SVG.
- Grafana: анонимная роль Viewer, вход и изменения невозможны; Explore не используется.
- Приёмка после всех задач - не ниже 96 из 100, отчёт новым файлом в `docs/acceptance/`.
- Коммиты - с `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`, отправка в `origin main` после каждой задачи.

## Review Focus

1. **Журнал админки без фильтров** читает все клиенты сразу: страница не больше 200 событий, курсор работает, `limit=201` - 400 с понятным текстом. Тест - в задаче 2.
2. **Grafana не запущена** (стенд без профиля `observability`): разделы «Дашборды» и «Логи» и панели «Обзора» показывают «Наблюдаемость не включена», журнал, трассы и модели работают. Тест - в задаче 7.
3. **Чужой `postMessage`**: сообщение с origin не из `VITE_HOST_ORIGINS` или `host.init` без токена игнорируются, модуль не логинится. Тест - в задаче 10.
4. **Открытая экранная клавиатура на телефоне**: поле ввода остаётся видимым, кнопки «Подтвердить» карточки и «Отправить» окна OTP достижимы на 375x667. Тест - в задаче 11 (e2e на 375x667).
5. **Трасса хода, события которого ещё не дошли до аудита** (задержка Kafka) или неизвестный `turnId`: в первом случае трасса с шагами и `auditPending: true`, во втором - 404 с понятным текстом. Тест - в задаче 2.
6. **Один сервис лежит**: `GET /services/health` отвечает 200, у этого сервиса `DOWN`, остальные `UP`. Тест - в задаче 1.

---

### Task 1: каркас `admin-facade` и состояние сервисов

**Files:**
- Create: `admin-facade/pom.xml` (по образцу `forecast-processor/pom.xml`), `admin-facade/Dockerfile` (по образцу `forecast-processor/Dockerfile`), `admin-facade/README.md`
- Create: `admin-facade/src/main/java/by/bankagent/admin/AdminFacadeApplication.java`, `.../admin/AdminProperties.java`, `.../admin/health/ServiceHealthProbe.java`, `.../admin/health/api/ServiceHealthController.java`
- Create: `admin-facade/src/main/resources/application.yml`, `messages_ru.properties`, `messages_en.properties`
- Modify: корневой `pom.xml` (модуль `admin-facade`); все `*/Dockerfile` Java-сервисов (строка `COPY admin-facade/pom.xml admin-facade/` рядом с остальными POM - иначе сборка любого образа падает); `docker-compose.yml` (сервис `admin-facade`, порт `8088:8088`, healthcheck `/actuator/health`, `depends_on` `audit-service`, `agent-processor`); `edge/nginx.conf` (`location /api/admin/` -> `http://admin-facade:8088`, переменная + `resolver`, как у `chat-facade`); `docs/architecture.md` (разделы 3, 6, 13)
- Test: `admin-facade/src/test/java/by/bankagent/admin/health/ServiceHealthApiTest.java`

**Interfaces:**
- Produces: `GET /api/admin/v1/services/health` -> `List<ServiceHealth>`; `record ServiceHealth(String service, HealthState state, long latencyMs)`; `enum HealthState { UP, DOWN }`; `record AdminProperties(Map<String, URI> services, Duration healthTimeout)` с префиксом `admin-facade` (`services`: `chat-facade`, `agent-processor`, `payment-processor`, `forecast-processor`, `retrieval-processor`, `bank-adapter`, `audit-service`, `llm-service`; адреса из `*_URL` переменных; `healthTimeout` 2 с).

- [ ] **Step 1: Write the failing test** `reportsDownServiceWithoutFailingTheWholeAnswer`: два WireMock-сервиса, один отвечает `{"status":"UP"}` на `/actuator/health` (у `llm-service` - `/health`), второй 503; ответ 200, `state` = `UP` и `DOWN` соответственно, порядок как в настройке. Второй тест `reportsTimeoutAsDown`: задержка ответа больше `healthTimeout` -> `DOWN`.
- [ ] **Step 2: Run** `./mvnw -s .mvn/settings.xml -f admin-facade/pom.xml test` - FAIL (нет класса/модуля).
- [ ] **Step 3: Implement** приложение, свойства, `ServiceHealthProbe.check(): List<ServiceHealth>` (вызовы параллельно через виртуальные потоки, клиент из фабрики `platform-commons` с таймаутом `healthTimeout`), тонкий контроллер; сборочные правки из списка Files.
- [ ] **Step 4: Run** тесты модуля - PASS; `docker compose up -d --build admin-facade edge`; `curl -s http://localhost/api/admin/v1/services/health` - 8 записей `UP`.
- [ ] **Step 5: Commit** `Add admin-facade with service health`, push.

### Task 2: журнал аудита и трасса хода в `admin-facade`

**Files:**
- Create: `admin-facade/src/main/java/by/bankagent/admin/journal/{AuditServiceClient.java, AdminJournal.java, api/AdminJournalController.java}`; `.../admin/trace/{AgentTurnClient.java, TurnTraceAssembler.java, TurnTrace.java, api/TurnTraceController.java}`; `.../admin/AdminErrorCode.java`
- Test: `admin-facade/src/test/java/by/bankagent/admin/journal/AdminJournalApiTest.java`, `.../trace/TurnTraceApiTest.java`

**Interfaces:**
- Consumes: `AuditServiceApi.EVENTS` с параметрами `clientId`, `chatId`, `turnId`, `type`, `from`, `to`, `traceId`, `cursor`, `limit` (все необязательные, `MAX_LIMIT` 200); `AgentProcessorApi.TURN` (тот же тип ответа, что читает `chat-facade` `AgentProcessorClient`).
- Produces: `GET /api/admin/v1/audit/events?clientId&chatId&turnId&type&from&to&traceId&cursor&limit` -> `AuditEventPage` (по умолчанию `limit` 50); `GET /api/admin/v1/turns/{turnId}/trace` -> `record TurnTrace(String turnId, String chatId, long clientId, String status, List<TurnStep> steps, List<AuditEvent> calls, boolean auditPending)`; `calls` - события `LLM_CALL`, `TOOL_CALL`, `BANK_API_CALL` хода по возрастанию `occurredAt`.

- [ ] **Step 1: Write failing tests**: `readsJournalOfAllClientsWithoutClientFilter` (запрос в `audit-service` без `clientId`); `passesEveryFilterThrough` (все 8 фильтров доходят до WireMock); `rejectsLimitAboveTwoHundred` (`limit=201` -> 400, `code` = `VALIDATION_FAILED`); `rejectsUnknownEventType` (400 с именем поля `type`, текст из `messages_ru`); `assemblesTraceFromStepsAndCallEvents` (шаги из `agent-processor` + 3 события по порядку, прочие типы отброшены); `marksTraceAuditPendingWhenNoEventsYet` (`auditPending=true`, шаги на месте); `answers404ForUnknownTurn` (404 от `agent-processor` -> 404 `code` = `TURN_NOT_FOUND`, текст на русском).
- [ ] **Step 2: Run** - FAIL.
- [ ] **Step 3: Implement** клиенты `@HttpExchange`, `AdminJournal.events(...)` (разбор текстовых фильтров как в `chat-facade/.../journal/AuditJournal.java`), `TurnTraceAssembler.trace(String turnId): TurnTrace` (события читаются фильтром `turnId`, до 200 записей), `AdminErrorCode.TURN_NOT_FOUND` (404, не `retryable`).
- [ ] **Step 4: Run** - PASS; на стенде: ход в чате, затем `curl /api/admin/v1/turns/<turnId>/trace` - есть `LLM_CALL` с `model` и `promptVersion`.
- [ ] **Step 5: Commit** `Add audit journal and turn trace to admin-facade`, push.

### Task 3: модели и сравнение в `admin-facade`, контракт `admin.yaml`

**Files:**
- Create: `admin-facade/src/main/java/by/bankagent/admin/models/{AgentModelsClient.java, api/ModelController.java}`; `contracts/openapi/admin.yaml`
- Modify: `contracts/src/test/java/by/bankagent/contracts/openapi/OpenApiContractTest.java` (загрузка и проверка `admin.yaml`)
- Test: `admin-facade/src/test/java/by/bankagent/admin/models/ModelApiTest.java`

**Interfaces:**
- Consumes: `AgentProcessorApi.MODEL_PROFILES`, `EVALS`, `EVAL` (как в `chat-facade/.../models/api/ModelController.java`).
- Produces: `GET /api/admin/v1/models`, `POST /api/admin/v1/evals` (202), `GET /api/admin/v1/evals`, `GET /api/admin/v1/evals/{runId}` с теми же телами, что сейчас у `/api/v1`; `admin.yaml` описывает все пути задач 1-3.

- [ ] **Step 1: Write failing tests**: `proxiesModelProfiles`, `startsEvalRunAndAnswers202`, `readsEvalRun`; в `OpenApiContractTest` - `adminContractListsEveryAdminEndpoint` (пути `admin.yaml` = набор маппингов `admin-facade`, по образцу проверки `facade.yaml`).
- [ ] **Step 2: Run** обоих модулей - FAIL.
- [ ] **Step 3: Implement** клиент и контроллер; написать `admin.yaml` (схемы `AuditEventPage`, `AuditEvent`, `EvalRun` и др. - `$ref` на те же определения, что в `facade.yaml`, копией).
- [ ] **Step 4: Run** `contracts` и `admin-facade` - PASS.
- [ ] **Step 5: Commit** `Move model comparison API to admin-facade`, push.

### Task 4: убрать админ-функции из `chat-facade`

**Files:**
- Delete: `chat-facade/src/main/java/by/bankagent/facade/journal/**`, `.../facade/models/**`, тесты `chat-facade/src/test/java/by/bankagent/facade/journal/**`
- Modify: `chat-facade/.../agent/AgentProcessorClient.java` (убрать методы моделей и прогонов), `InternalClientsConfiguration.java` (клиент `audit-service`), `application.yml` (`AUDIT_SERVICE_URL`), `docker-compose.yml` (у `chat-facade` убрать `AUDIT_SERVICE_URL` и зависимость от `audit-service`), `messages_*.properties` (ключи `journal.*`), `contracts/openapi/facade.yaml` (пути `/audit/events`, `/models`, `/evals*`, теги `audit`, `models`), `e2e/support/stand.py` (`audit_events` ходит в `/api/admin/v1/audit/events` с `clientId` сессии), `docs/architecture.md` (раздел 6.1)
- Test: существующие тесты `chat-facade`, `contracts`, `e2e/api`

**Interfaces:**
- Produces: `chat-facade` отвечает 404 на `/api/v1/audit/events`, `/api/v1/models`, `/api/v1/evals`.

- [ ] **Step 1: Write the failing test** `adminEndpointsAreNotServedByClientFacade` в `chat-facade` (три пути -> 404).
- [ ] **Step 2: Run** - FAIL (пути ещё отвечают).
- [ ] **Step 3: Remove** пакеты и правки из списка Files.
- [ ] **Step 4: Run** тесты `contracts`, `chat-facade` - PASS; пересобрать `chat-facade`, `e2e`: `.venv/Scripts/python -m pytest api` - все тесты зелёные (`test_audit_journal.py`, `test_trace.py` через новый путь).
- [ ] **Step 5: Commit** `Remove admin endpoints from chat-facade`, push.

### Task 5: Grafana для встраивания и дашборд логов

**Files:**
- Create: `infra/grafana/dashboards/logs.json` (uid `bank-agent-logs`, источник Loki, переменные `traceId` (textbox), `service` (query по label `service_name`), `level`; панель логов с фильтром по всем трём)
- Modify: `docker-compose.yml` (`otel-lgtm.environment`: `GF_SERVER_ROOT_URL=%(protocol)s://%(domain)s/grafana/`, `GF_SERVER_SERVE_FROM_SUB_PATH=true`, `GF_AUTH_ANONYMOUS_ENABLED=true`, `GF_AUTH_ANONYMOUS_ORG_ROLE=Viewer`, `GF_AUTH_DISABLE_LOGIN_FORM=true`, `GF_AUTH_BASIC_ENABLED=false`, `GF_SECURITY_ALLOW_EMBEDDING=true`, `GF_USERS_VIEWERS_CAN_EDIT=false`), `edge/nginx.conf` (`location /grafana/` -> `http://otel-lgtm:3000`, переменная + `resolver`, `proxy_set_header Host $host`, поддержка WebSocket для live), `deploy/vps/compose.vps.yml` и `deploy/vps/README.md` (профиль `observability` включён, доступ к Grafana через `edge` за ключом стенда), `infra/README.md`
- Test: `e2e/api/test_grafana_readonly.py`

**Interfaces:**
- Produces: дашборды по адресам `/grafana/d/<uid>?kiosk`, uid: `bank-agent-services`, `bank-agent-agent-llm`, `bank-agent-audit`, `bank-agent-logs`; логи хода - `/grafana/d/bank-agent-logs?var-traceId=<traceId>&kiosk`; проверка доступности - `GET /grafana/api/health`.

- [ ] **Step 0: Проверить** реальные uid трёх существующих дашбордов (`grep '"uid"' infra/grafana/dashboards/*.json` - верхний `uid`) и поправить Interfaces, если отличаются; проверить, что переменные окружения образа `otel-lgtm` перекрывают его роль Admin по умолчанию (запуск, `curl /grafana/api/user` без входа).
- [ ] **Step 1: Write the failing test** (пропускается, если `/grafana/api/health` не 200): `test_anonymous_viewer_can_read_dashboards` (`GET /grafana/api/dashboards/uid/bank-agent-logs` - 200); `test_anonymous_viewer_cannot_save_dashboards` (`POST /grafana/api/dashboards/db` - 401 или 403); `test_login_is_disabled` (`POST /grafana/login` - не 200); `test_grafana_allows_embedding` (у `/grafana/d/bank-agent-services` нет `X-Frame-Options: deny`).
- [ ] **Step 2: Run** `pytest api/test_grafana_readonly.py` на стенде с `--profile observability` - FAIL.
- [ ] **Step 3: Implement** правки из списка Files.
- [ ] **Step 4: Run** - PASS; в браузере `/grafana/d/bank-agent-logs?var-traceId=<id>` показывает строки этого хода.
- [ ] **Step 5: Commit** `Serve read-only Grafana under edge for the admin panel`, push.

### Task 6: каркас `admin-ui` и сборка `edge` из двух приложений

**Files:**
- Create: `admin-ui/` (по образцу `web-ui`: `package.json` с теми же версиями, `vite.config.ts` с `base: '/admin/'`, `tsconfig*.json`, `index.html`, `src/main.ts`, `src/app/{App.vue, AdminLayout.vue, router.ts}`, `src/shared/{api/http.ts, api/types.ts, i18n/ru.ts, styles/tokens.css, styles/base.css}`, `README.md`)
- Create: `edge/Dockerfile` (стадии `web-ui-build`, `admin-ui-build` - в каждой `npm ci`, `typecheck`, `test`, `build`; итог: `web-ui/dist` -> `/usr/share/nginx/html`, `admin-ui/dist` -> `/usr/share/nginx/html/admin`)
- Delete: `web-ui/Dockerfile`
- Modify: `docker-compose.yml` (`edge.build.dockerfile: edge/Dockerfile`), `edge/nginx.conf` (`location /admin/ { try_files $uri $uri/ /admin/index.html; }` и кэш `/admin/assets/`), `README.md` (таблица состава)
- Test: `admin-ui/src/app/router.test.ts`

**Interfaces:**
- Produces: маршруты `admin-ui` (имена в `ROUTE`): `overview` (`/`), `journal` (`/journal`), `trace` (`/turns/:turnId`), `models` (`/models`), `dashboards` (`/dashboards`), `logs` (`/logs`); `http.get<T>(path: string, query?: Record<string, string | number | undefined>): Promise<T>` и `http.post<T>` с базой `/api/admin/v1` и разбором ProblemDetail в `ApiError { code: string; message: string; status: number }`; `AdminLayout` - боковая навигация на ширине от 768 px, нижняя панель на телефоне.

- [ ] **Step 1: Write the failing test** `routerResolvesEverySection` (6 путей с базой `/admin/` -> ожидаемые имена; неизвестный путь -> `overview`) и `httpTurnsProblemDetailIntoApiError`.
- [ ] **Step 2: Run** `npm test` в `admin-ui` - FAIL.
- [ ] **Step 3: Implement** каркас, разделы-заглушки с заголовками, сборку `edge`.
- [ ] **Step 4: Run** `npm run typecheck && npm test` - PASS; `docker compose up -d --build edge`; `http://localhost/admin/` открывает каркас, `http://localhost/` - прежний `web-ui`.
- [ ] **Step 5: Commit** `Add admin-ui shell and build edge from both apps`, push.

### Task 7: разделы админки

**Files:**
- Create: `admin-ui/src/features/journal/{api/journalApi.ts, store/journalStore.ts, components/JournalView.vue, components/EventDetails.vue}` (перенос из `web-ui/src/features/audit`, плюс фильтры клиента, хода, `traceId`); `admin-ui/src/features/trace/{api/traceApi.ts, components/TraceView.vue}`; `admin-ui/src/features/models/**` (перенос из `web-ui/src/features/models` на API `/api/admin/v1`); `admin-ui/src/features/health/{api/healthApi.ts, components/OverviewView.vue}`; `admin-ui/src/features/grafana/{grafanaAvailability.ts, components/GrafanaFrame.vue, components/DashboardsView.vue, components/LogsView.vue}`
- Test: `journalStore.test.ts`, `TraceView.test.ts`, `grafanaAvailability.test.ts`, `GrafanaFrame.test.ts`, перенесённые тесты моделей

**Interfaces:**
- Consumes: API задач 1-3; адреса Grafana задачи 5.
- Produces: из записи журнала ссылки «Трасса хода» -> `/admin/turns/<turnId>` и «Логи» -> `/admin/logs?traceId=<traceId>`; `useGrafanaAvailability(): { available: Ref<boolean | null> }` (один запрос `/grafana/api/health` на загрузку приложения); `GrafanaFrame` (props `uid: string`, `vars?: Record<string, string>`) - `iframe` с `kiosk`, при `available === false` - заглушка с текстом `ru.grafana.disabled` = «Наблюдаемость не включена: запустите стенд с профилем observability».

- [ ] **Step 1: Write failing tests**: `journalStoreLoadsNextPageByCursor`, `journalStoreSendsAllFilters`, `traceViewShowsModelPromptVersionAndLatencyOfLlmCalls`, `traceViewShowsAuditPendingNotice`, `grafanaFrameShowsPlaceholderWhenGrafanaIsDown`, `grafanaFrameBuildsKioskUrlWithVariables`, тесты моделей - на новом пути API.
- [ ] **Step 2: Run** - FAIL.
- [ ] **Step 3: Implement** разделы: «Обзор» - таблица состояния сервисов и четыре панели `GrafanaFrame` (ходы в минуту, p95 хода, ошибки, токены - `d-solo` панели дашбордов `bank-agent-services` и `bank-agent-agent-llm`); «Дашборды» - переключатель трёх дашбордов; «Логи» - `bank-agent-logs` с `traceId` из запроса.
- [ ] **Step 4: Run** `npm run typecheck && npm test` - PASS; на стенде без профиля `observability` журнал, трасса и модели работают, Grafana-разделы показывают заглушку; с профилем - панели видны.
- [ ] **Step 5: Commit** `Add journal, trace, models, dashboards and logs to admin-ui`, push.

### Task 8: стартовая страница и вход клиента в `web-ui`, удаление админ-разделов

**Files:**
- Create: `web-ui/src/features/entry/components/{LandingView.vue, ClientPickerView.vue}` (выбор клиента переносится из `features/session/components/LoginView.vue`, логика занятости из ветки QR-теста сохраняется)
- Delete: `web-ui/src/features/audit/**`, `web-ui/src/features/models/**`, `LoginView.vue`
- Modify: `web-ui/src/app/router.ts` (маршруты `landing` `/`, `clients` `/app/clients`, `module` `/app`; модуль требует сессию, иначе `/app/clients`), `web-ui/src/app/AppLayout.vue` (без навигации по разделам), `src/shared/api/types.ts`, `src/shared/i18n/ru.ts`, `src/fake-facade/**` (убрать `audit`, `models`), `deploy/vps/Caddyfile` (после ключа - редирект на `/`), `e2e/ui/test_payment_ui.py` (вход через `/app/clients`)
- Test: `web-ui/src/app/router.test.ts`, `ClientPickerView.test.ts`

**Interfaces:**
- Produces: `ROUTE = { landing, clients, module }`; стартовая страница - две карточки-ссылки: «Клиентское приложение» -> `/app/clients`, «Админ-панель» -> `/admin/` (обычная ссылка, не маршрут), строка `ru.landing.syntheticData` = «Все данные синтетические».

- [ ] **Step 1: Write failing tests**: `landingLinksToClientAppAndAdminPanel`, `moduleRedirectsToClientPickerWithoutSession`, `pickerDisablesBusyClients`, `pickingClientOpensModule`.
- [ ] **Step 2: Run** - FAIL.
- [ ] **Step 3: Implement** правки из списка Files.
- [ ] **Step 4: Run** `npm run typecheck && npm test` в `web-ui` - PASS; `pytest ui` - PASS.
- [ ] **Step 5: Commit** `Add landing and client picker, drop admin sections from web-ui`, push.

### Task 9: визуальный язык банка и мобильные экраны модуля

**Files:**
- Modify: `web-ui/src/shared/styles/tokens.css` (светлая и тёмная темы по референсам: бирюзовая гамма, белые карточки радиус 16-20 px, фон с мягким градиентом, сегментированный переключатель, тени), `base.css`
- Create: `web-ui/src/shared/ui/{BottomSheet.vue, SegmentedControl.vue, Amount.vue, StatusDot.vue, icons/*.vue}`; `web-ui/src/features/chat/components/{ModuleHeader.vue, SuggestionChips.vue}`; `web-ui/src/features/overview/components/AccountsSheet.vue` (шторка «Мои счета» поверх `OverviewPanel`)
- Modify: `features/chat/components/{ChatView.vue, EmptyChat.vue, MessageFeed.vue, AgentMessage.vue, AnswerBasis.vue, UserMessage.vue, ChatComposer.vue, ChatList.vue (в шторку истории), TurnSteps.vue}`, `features/payment/components/{PaymentCard.vue, OtpDialog.vue (на BottomSheet)}`, `src/shared/i18n/ru.ts`
- Test: `BottomSheet.test.ts`, `Amount.test.ts`, `OtpDialog.test.ts`, `PaymentCard.test.ts`, `SuggestionChips.test.ts`

**Interfaces:**
- Produces: `Amount` (props `value: string` decimal-строка, `currency: string`) - целая часть с пробелами-разделителями тысяч, запятая, валюта мелким шрифтом (`500 000,00 BYN`), без перевода в number; `BottomSheet` (props `open: boolean`, `title: string`; emits `close`) - ручка сверху, фокус внутри, Escape и тап по фону закрывают, кроме случая `persistent`; `SuggestionChips` (props `suggestions: string[]`; emits `pick(text)`); подсказки пустого чата - `ru.chat.suggestions`: «Когда я последний раз платил Альфе?», «Повтори последний платёж», «Хватит ли денег до конца месяца?», «Сколько у меня на счетах?».

- [ ] **Step 1: Write failing tests**: `amountFormatsDecimalStringWithoutFloat` (`'500000.00'` -> `500 000,00`, `'-1535.5'` -> `−1 535,50`); `bottomSheetTrapsFocusAndClosesOnEscape`; `otpSheetSendsOnlyFromButton` (ввод 6 цифр не отправляет, клик отправляет один раз, повторный клик во время запроса не отправляет); `otpInputUsesNumericOneTimeCode` (`inputmode="numeric"`, `autocomplete="one-time-code"`, `maxlength=6`); `paymentCardShowsAllRequisites` (сумма, получатель, УНП, счёт получателя, назначение, счёт списания); `suggestionChipsSendPickedText`.
- [ ] **Step 2: Run** - FAIL.
- [ ] **Step 3: Implement** токены и экраны из спецификации (раздел «Клиентский модуль», пункт 3); поле ввода - `position: sticky` внизу с `env(safe-area-inset-bottom)` и подстройкой под `visualViewport`; на 768 px и шире - колонка до 480 px по центру.
- [ ] **Step 4: Run** `npm run typecheck && npm test` - PASS; в браузере на 375, 390, 430, 768, 1280 px: нет горизонтальной прокрутки, сценарий платежа проходит; скриншоты четырёх экранов (пустой чат, ответ с фактами, карточка платежа, шторка OTP) - в `docs/superpowers/specs/screens/` для ревью дизайнера.
- [ ] **Step 5: Commit** `Restyle the agent module after the bank app`, push.

### Task 10: режим встраивания и контракт WebView

**Files:**
- Create: `web-ui/src/features/embed/{hostBridge.ts, embedMode.ts}`, `web-ui/EMBEDDING.md`
- Modify: `web-ui/src/app/router.ts` (в режиме встраивания нет `landing` и `clients`), `features/chat/components/ModuleHeader.vue` (кнопка закрытия шлёт `module.close`), `web-ui/.env.example` или `vite.config.ts` (`VITE_HOST_ORIGINS`, список через запятую)
- Test: `hostBridge.test.ts`, `embedMode.test.ts`

**Interfaces:**
- Produces: `isEmbedded(url: URL): boolean` (`embed=1`); `createHostBridge(allowedOrigins: string[], target: Window): HostBridge` с `onInit(handler: (init: HostInit) => void)`, `ready()`, `close()`, `navigate(target: 'documents' | 'payments', documentId?: string)`; `type HostInit = { type: 'host.init'; token: string; theme: 'light' | 'dark'; locale: 'ru'; safeArea: { top: number; bottom: number } }`; модуль -> хост: `{type: 'module.ready'}`, `{type: 'module.close'}`, `{type: 'module.navigate', target, documentId?}`.

- [ ] **Step 1: Write failing tests**: `ignoresMessagesFromUnknownOrigin`; `ignoresInitWithoutToken`; `appliesThemeAndSafeAreaFromInit` (CSS-переменные `--safe-area-top/bottom`, класс темы); `sendsReadyOnceMounted`; `closeButtonPostsModuleCloseWhenEmbedded`; `embeddedModeSkipsLandingAndPicker`.
- [ ] **Step 2: Run** - FAIL.
- [ ] **Step 3: Implement** мост и режим; `EMBEDDING.md` - запуск, сообщения в обе стороны с примерами JSON, список origin, что делает банк с токеном (вне объёма), тестовая страница-хост `web-ui/public/embed-demo.html` с iframe модуля для проверки руками.
- [ ] **Step 4: Run** тесты - PASS; `embed-demo.html` открывает модуль, кнопка закрытия выводит событие на странице-хосте.
- [ ] **Step 5: Commit** `Add WebView embedding mode and contract`, push.

### Task 11: сквозные тесты, документация, приёмка

**Files:**
- Create: `e2e/ui/test_admin_ui.py`, `docs/acceptance/2026-12-0X-run5-openrouter.md` (дата прогона)
- Modify: `e2e/ui/test_payment_ui.py` (окно 375x667, мобильная эмуляция), `e2e/README.md`, `README.md`, `docs/architecture.md` (сервисы, API, раздел 12 «Интерфейс»), `docs/demo.md` (путь жюри через стартовую страницу и админку), `docs/pitch/README.md` и `docs/pitch/diagrams/03-components.puml`, `08-deployment.puml` (новый сервис, `/admin`, `/grafana`; перерисовать SVG), `docs/acceptance/README.md`
- Test: e2e целиком

**Interfaces:**
- Consumes: всё выше.

- [ ] **Step 1: Write failing tests**: в `test_payment_ui.py` `test_payment_flow_on_phone` на 375x667: от стартовой страницы до «Принят банком», кнопки «Подтвердить» и «Отправить» в видимой области при открытом поле ввода; `test_admin_ui.py`: `test_journal_shows_events_of_the_turn_just_made` (ход в модуле -> событие в журнале админки за два клика со стартовой страницы), `test_trace_opens_from_journal`, `test_logs_open_with_trace_id` (пропуск без Grafana).
- [ ] **Step 2: Run** `pytest ui` - FAIL до правок окон и путей.
- [ ] **Step 3: Implement** правки тестов и документации; пересобрать стенд целиком (`docker compose --profile observability up -d --build`).
- [ ] **Step 4: Run** все тесты: `./mvnw -s .mvn/settings.xml test`, `npm test` в `web-ui` и `admin-ui`, `uv run pytest` в `llm-service`, `pytest` в `e2e` - все зелёные. Затем приёмка T22 на OpenRouter отдельным агентом по `docs/tasks/T22-acceptance.md`; оценка не ниже 96 (при просадке - разбор по правилу спецификации).
- [ ] **Step 5: Commit** `Update e2e, docs and acceptance for module and admin split`, push.
