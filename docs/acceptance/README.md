# Приёмка по ТЗ

Отчёты задания T22, по одному на прогон. Прошлые отчёты не перезаписываются.

| Прогон | Дата | Модель шага агента | Оценка | Отчёт |
|---|---|---|---|---|
| 1 | 02.12.2026 | `deepseek/deepseek-v4.1-flash-1017` (OpenRouter) | 93 | [2026-12-02-run1-openrouter.md](2026-12-02-run1-openrouter.md) |
| 2 | 02.12.2026 | `deepseek/deepseek-v4.1-flash-1017` (OpenRouter) | 94 | [2026-12-02-run2-openrouter.md](2026-12-02-run2-openrouter.md) |
| 3 | 02.12.2026 | `qwen3-4b` (локально, `local-llm`, GPU ограничен 40 Вт) | 27 | [2026-12-02-run3-local-qwen3-4b.md](2026-12-02-run3-local-qwen3-4b.md) |
| 4 | 02.12.2026 | `deepseek/deepseek-v4.1-flash-1017` (OpenRouter) | 96 | [2026-12-02-run4-openrouter.md](2026-12-02-run4-openrouter.md) |
| 5 | 02.12.2026 | `deepseek/deepseek-v4.1-flash-1017` (OpenRouter) | 97 | [2026-12-02-run5-openrouter.md](2026-12-02-run5-openrouter.md) |

Прогоны 1-2 считали OpenRouter регуляторным блокером, прогон 3 из-за этого шёл на локальной модели. Это ошибка приёмки: раздел 5.2 ТЗ допускает внешний провайдер с явного разрешения, и автор ТЗ его дала. Рабочая конфигурация стенда - OpenRouter.
