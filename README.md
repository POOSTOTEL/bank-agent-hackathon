# AI-агент для бизнес-банка ИП

Проект хакатона: агент, который по запросу предпринимателя на естественном языке работает с API банка. Требования и критерии оценки - в [docs/source/README.md](docs/source/README.md).

## Состав

| Каталог | Что это |
|---|---|
| [bank-mock](bank-mock/README.md) | Имитация API банка по спецификации организаторов |
| [docs/source](docs/source/README.md) | ТЗ, спецификация API и синтетические данные в сжатом виде |
| [docs/architecture.md](docs/architecture.md) | Сервисы, контракты, сценарии |
| [docs/tasks](docs/tasks/README.md) | Задания для мультиагентной реализации |
| [CLAUDE.md](CLAUDE.md) | Правила проекта и code style |

## Требования

JDK 21 и Docker с Compose. Maven ставить не нужно: используется wrapper (`mvnw`), зависимости берутся только из Maven Central (`.mvn/settings.xml`).

## Команды

Все команды выполняются из корня репозитория.

| Задача | Команда |
|---|---|
| Unit-тесты | `./mvnw test` |
| Мутационное тестирование (PIT), только вручную | `./mvnw -pl <модуль> test-compile org.pitest:pitest-maven:mutationCoverage` |
| Собрать и запустить сервисы | `docker compose up -d --build` |
| Пересобрать один сервис после правок | `docker compose up -d --build bank-mock` |
| Логи сервиса | `docker compose logs -f bank-mock` |
| Остановить | `docker compose down` |

PIT в обычную сборку не входит и запускается по решению оператора. Отчёт появляется в `<модуль>/target/pit-reports/index.html`; запуск завершается ошибкой, если доля убитых мутантов ниже порога `pitest.mutationThreshold` из корневого `pom.xml`.
