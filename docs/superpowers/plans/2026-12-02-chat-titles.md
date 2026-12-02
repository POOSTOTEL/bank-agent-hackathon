# Названия чатов: план реализации

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** вместо «Новый чат» - мгновенный заголовок из первой реплики, затем однократное резюме в 3-6 слов от модели; в истории - группировка по датам.

**Architecture:** `llm-service` получает эндпоинт `POST /v1/chat-title` с промптом-файлом; `chat-facade` ставит запасной заголовок при первом сообщении и после первого хода асинхронно запрашивает резюме, храня источник заголовка; `web-ui` группирует список чатов по датам.

**Tech Stack:** Python 3.12/FastAPI/Pydantic v2 (`llm-service`), Java 21/Spring Boot 4.1 (`contracts`, `chat-facade`), Vue 3/TS/Vitest (`web-ui`).

**Spec:** [../specs/2026-12-02-chat-titles-design.md](../specs/2026-12-02-chat-titles-design.md)

## Global Constraints

- Правила кода - `CLAUDE.md`. PIT не запускать. Коммит только явными путями (`git commit -m ... -- <paths>`), окончание сообщения - `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`, затем `git push origin main`.
- Запасной заголовок: первая реплика, пробелы схлопнуты, обрезка по границе слова до 48 символов, при обрезке - «…».
- Резюме модели: 3-6 слов, русский, без кавычек и точки в конце, без номеров счетов, УНП, сумм с копейками и персональных данных; ответ обрезается до 60 символов.
- Модель зовётся один раз на чат, после первого хода со статусом не `FAILED`, асинхронно, таймаут 5 с; ошибка - заголовок не меняется, `WARN` в лог.
- `title_source`: `DEFAULT`, `FIRST_MESSAGE`, `MODEL`, `USER`; `USER` не перезаписывается никогда.
- Дата в заголовок не пишется; в списке - группы «Сегодня», «Вчера», `dd.MM.yyyy` и время последнего сообщения.

## Review Focus

1. Пустой или мусорный ответ модели (`""`, `"."`, одни кавычки, многострочный текст): эндпоинт отдаёт запасной заголовок из `userText`, а не пустую строку. Тест - задача 1.
2. Первая реплика - только пробелы/эмодзи/длинное слово без пробелов на 200 символов: запасной заголовок не пустой и не длиннее 48+1 символов. Тест - задача 2.
3. Два первых сообщения подряд в один чат (двойная отправка): модель зовётся не больше одного раза. Тест - задача 2.
4. Резюме модели пришло после того, как пользователь сам задал заголовок (`USER`): заголовок пользователя остаётся. Тест - задача 2.
5. Чат из прошлого года и чат «вчера» в 00:30 по Минску: группировка по локальной дате `Europe/Minsk`, а не по UTC. Тест - задача 3.

---

### Task 1: эндпоинт `POST /v1/chat-title` в `llm-service` и контракт

**Files:**
- Create: `llm-service/app/prompts/chat_title_v1.md`, `llm-service/app/title.py` (или пакет `app/title/` по образцу `app/agent`), `llm-service/tests/test_chat_title.py`
- Modify: `llm-service/app/main.py` (маршрут), `llm-service/app/schemas.py` (модели), `llm-service/app/stub/*` (ответ stub), `contracts/openapi/llm-service.yaml`, `contracts/src/main/java/by/bankagent/contracts/llm/{ChatTitleRequest.java, ChatTitleResponse.java, LlmServiceApi.java}` (путь `CHAT_TITLE = "/v1/chat-title"`), `llm-service/README.md`

**Interfaces:**
- Produces: `POST /v1/chat-title`, тело `{"userText": str (1..2000), "agentText": str (0..4000), "modelProfile": str | null}` -> `200 {"title": str (1..60), "usage": LlmUsage}`; ошибки - ProblemDetail 422 (валидация), 503 (`LLM_UNAVAILABLE`). Java: `record ChatTitleRequest(String userText, String agentText, @Nullable String modelProfile)`, `record ChatTitleResponse(String title, LlmUsage usage)`, константа `LlmServiceApi.CHAT_TITLE`.

- [ ] **Step 1: Write failing tests** в `test_chat_title.py` на поддельном провайдере (как в существующих тестах): `test_returns_model_title_cleaned` (ответ `«Последний платёж ООО Альфа».` -> `Последний платёж ООО Альфа`); `test_cuts_title_to_60_chars`; `test_falls_back_to_user_text_on_empty_or_junk_answer` (ответы `""`, `"."`, `"\"\""`, `"a\nb"` первой строкой) -> запасной заголовок из `userText` по правилу 48 символов; `test_stub_profile_returns_fallback_without_network`; `test_provider_failure_is_503`; `test_usage_reports_prompt_version_chat_title_v1`. В `contracts`: `OpenApiContractTest` проверяет схемы `ChatTitleRequest`/`ChatTitleResponse` против record (по образцу соседних).
- [ ] **Step 2: Run** `cd llm-service && .venv/Scripts/python -m pytest tests/test_chat_title.py -q` - FAIL.
- [ ] **Step 3: Implement**: промпт - системное сообщение по правилам Global Constraints + 3-4 примера; один вызов модели профиля `modelProfile` или профиля по умолчанию, `temperature` 0.2, `max_tokens` 32; очистка (первая строка, обрезка пробелов, кавычек «»"' и точки в конце, обрезка до 60). Запасной заголовок - одна функция, переиспользуется stub-ом.
- [ ] **Step 4: Run** тесты `llm-service` целиком и `./mvnw -s .mvn/settings.xml -f contracts/pom.xml test` - PASS; `./mvnw -s .mvn/settings.xml -pl contracts,platform-commons -am install -DskipTests`.
- [ ] **Step 5: Commit** `Add chat title endpoint to llm-service`, push.

### Task 2: заголовки в `chat-facade`

**Files:**
- Create: `chat-facade/src/main/resources/db/migration/V3__chat_title_source.sql`, `chat-facade/src/main/java/by/bankagent/facade/chat/{TitleSource.java, ChatTitles.java, infra/LlmTitleClient.java}`
- Modify: `chat-facade/.../chat/{Chat.java, ChatService.java, infra/ChatStore.java}`, `chat-facade/.../conversation/ConversationService.java` (после хода), `InternalClientsConfiguration.java` (клиент `llm-service` для заголовка, таймаут 5 с), `application.yml` (настройка таймаута), `chat-facade/README.md`, `contracts/openapi/facade.yaml` (в `Chat` поле `title` описать как «заголовок; до первого ответа - начало первой реплики»)
- Test: `chat-facade/src/test/java/by/bankagent/facade/chat/ChatTitleTest.java` (WireMock на `llm-service`), модульный `ChatTitlesTest.java`

**Interfaces:**
- Consumes: `LlmServiceApi.CHAT_TITLE`, `ChatTitleRequest`, `ChatTitleResponse` (задача 1).
- Produces: `enum TitleSource { DEFAULT, FIRST_MESSAGE, MODEL, USER }`; `Chat` получает поле `TitleSource titleSource`; `static String ChatTitles.fromFirstMessage(String text)`; миграция `alter table chat add column title_source text not null default 'DEFAULT'`, существующие чаты с заголовком по умолчанию остаются `DEFAULT`, созданные с явным заголовком - `USER`.

- [ ] **Step 1: Write failing tests**: `fromFirstMessageCollapsesSpacesAndCutsAtWordBoundary` (48 символов + «…»), `fromFirstMessageHandlesLongWordAndBlankText` (слово на 200 символов -> 48 символов + «…»; пустая/пробельная строка -> текст `chat.default-title`); `firstMessageSetsFirstMessageTitle`; `modelTitleReplacesFirstMessageTitleAfterFirstTurn` (WireMock отвечает `{"title":"Последний платёж ООО Альфа",...}` -> `GET /api/v1/chats` показывает его, источник `MODEL`); `failedModelKeepsFirstMessageTitle` (503 и задержка больше таймаута); `userTitleIsNeverReplaced` (чат создан с `title`); `modelIsAskedOncePerChat` (второе сообщение и двойная отправка - один запрос в WireMock); `failedTurnDoesNotAskModel` (ход `FAILED`).
- [ ] **Step 2: Run** `./mvnw -s .mvn/settings.xml -f chat-facade/pom.xml test -Dtest='ChatTitle*'` - FAIL.
- [ ] **Step 3: Implement**: запасной заголовок ставится в транзакции сохранения первого сообщения (только при `DEFAULT`); запрос резюме - после ответа агента, вне транзакции, на виртуальном потоке; обновление `update chat set title = :title, title_source = 'MODEL' where chat_id = :id and title_source in ('DEFAULT','FIRST_MESSAGE')` - условие в SQL защищает `USER` и гонку; признак «уже запрашивали» - переход `FIRST_MESSAGE` -> `MODEL` или запись попытки (выбрать так, чтобы двойная отправка не дала двух запросов). В `userText` - первая реплика, в `agentText` - текст ответа агента.
- [ ] **Step 4: Run** тесты модуля целиком - PASS; `docker compose up -d --build --no-deps chat-facade llm-service`; два новых чата с разными первыми репликами через API получают разные осмысленные заголовки (`GET /api/v1/chats`).
- [ ] **Step 5: Commit** `Title chats from the first message and a model summary`, push.

### Task 3: группировка истории по датам в `web-ui`

**Files:**
- Create: `web-ui/src/features/chat/chatGroups.ts`, `web-ui/src/features/chat/chatGroups.test.ts`
- Modify: `web-ui/src/features/chat/components/ChatList.vue`, `web-ui/src/features/chat/store/chatStore.ts` (перезагрузка списка через 2 с после ответа на первое сообщение чата и при открытии шторки истории), `web-ui/src/shared/i18n/ru.ts` (`today` «Сегодня», `yesterday` «Вчера»), `web-ui/src/fake-facade/*` (заголовки в подделке)

**Interfaces:**
- Produces: `groupChatsByDay(chats: Chat[], now: Date, timeZone = 'Europe/Minsk'): { label: string; chats: Chat[] }[]` - по `updatedAt` убыванию; метки `ru.chat.today`, `ru.chat.yesterday`, иначе `dd.MM.yyyy`.

- [ ] **Step 1: Write failing tests**: `groupsTodayYesterdayAndOlderByMinskDate` (чат в 00:30 по Минску = 21:30 UTC предыдущего дня попадает во «Вчера»/«Сегодня» по минскому календарю); `ordersChatsInsideGroupByUpdatedAtDesc`; `labelsOlderGroupWithFullDate` (чат прошлого года -> `15.11.2025`); `ChatList` показывает время `HH:mm` у каждого чата и заголовки групп.
- [ ] **Step 2: Run** `cd web-ui && npm test -- chatGroups` - FAIL.
- [ ] **Step 3: Implement** через `Intl.DateTimeFormat('ru-RU', { timeZone })`, без библиотек.
- [ ] **Step 4: Run** `npm run typecheck && npm test` - PASS; пересобрать `edge`, открыть историю в браузере на 390 px - группы и время видны, заголовки чатов разные.
- [ ] **Step 5: Commit** `Group chat history by day`, push.
