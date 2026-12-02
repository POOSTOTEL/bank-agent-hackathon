# admin-ui

Панель администратора (Vue 3, TypeScript, Vite). Раздаётся `edge` по адресу `/admin/`, API - `/api/admin/v1` (`contracts/openapi/admin.yaml`). Структура, версии и соглашения как у [web-ui](../web-ui/README.md); Pinia не подключена, пока нет разделяемого состояния.

Разделы: `overview` (`/`), `journal`, `trace` (`/turns/:turnId`), `models`, `dashboards`, `logs`. Сейчас это заглушки с заголовками, на ширине от 768 px навигация слева, на телефоне - нижняя панель.

| Задача | Команда (в `admin-ui`) |
|---|---|
| Зависимости | `npm ci` |
| Dev-сервер на `http://127.0.0.1:5173/admin/` | `npm run dev` |
| Проверка типов и тесты | `npm run typecheck && npm test` |
| Сборка | `npm run build` |

Dev-сервер проксирует `/api/admin` на `ADMIN_FACADE_URL` (по умолчанию `http://127.0.0.1:8088`). Образ собирается из `edge/Dockerfile`.
