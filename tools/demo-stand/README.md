# demo-stand

Инструменты QR-теста жюри: QR-код ссылки на стенд и нагрузочный прогон сценария платежа. Деплой стенда - [deploy/vps/README.md](../../deploy/vps/README.md).

Python 3.11+, зависимости:

```
python -m venv tools/demo-stand/.venv
tools/demo-stand/.venv/Scripts/pip install -r tools/demo-stand/requirements.txt
```

## QR-код

```
tools/demo-stand/.venv/Scripts/python tools/demo-stand/make_qr.py --domain <DEMO_DOMAIN> --key <DEMO_ACCESS_KEY> --out qr
```

Пишет `qr/qr.svg` (для слайда) и `qr/qr.png` (на весь экран iPad) и печатает ссылку `https://<DEMO_DOMAIN>/?k=<ключ>`. Каталог `qr` не коммитится: в нём ключ доступа.

## Нагрузочный прогон

```
tools/demo-stand/.venv/Scripts/python tools/demo-stand/load_test.py --url https://<DEMO_DOMAIN> --key <DEMO_ACCESS_KEY> --users 15 --report load-report.md
```

Каждый виртуальный пользователь входит под своим свободным демо-клиентом, и все одновременно проходят сценарий:

1. «Когда я последний раз платил <поставщик>?» - поставщик из истории этого клиента (Альфа у 2000000020, Дельта у 2000000021 и т. д.), у клиентов без платежей - Альфа;
2. «Повтори этот платёж», при вопросе о счёте списания - «Спиши с первого счёта»;
3. подтверждение OTP `123456`;
4. выход.

Отчёт: сколько платежей подтверждено, принадлежит ли каждый платёж клиенту своей сессии, отказывает ли стенд во входе под занятым клиентом, p50/p95/max хода агента по шагам и по каждому пользователю. Пользователи сверх числа свободных клиентов отмечаются «no free demo client»: стенд пускает столько человек, сколько клиентов в `DEMO_CLIENT_IDS`.

Прогон создаёт настоящие платежи в `bank-mock` и чаты; после него на стенде выполняется `deploy/vps/reset-demo.sh`. Без `--key` прогон идёт к стенду без `caddy`, например `--url http://localhost`.

Последний отчёт: [docs/acceptance/2026-12-02-jury-load-test.md](../../docs/acceptance/2026-12-02-jury-load-test.md).
