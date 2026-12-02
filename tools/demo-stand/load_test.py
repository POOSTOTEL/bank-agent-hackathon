"""Load run of the jury test: every virtual user signs in as its own demo client and pays at once.

python tools/demo-stand/load_test.py --url https://<DEMO_DOMAIN> --key <DEMO_ACCESS_KEY> [--users 15] [--report FILE]

Scenario of a user, all users start together:
  1. sign in as a free demo client, new chat;
  2. «Когда я последний раз платил <поставщик>?»;
  3. «Повтори этот платёж» (and one answer if the agent asks which account to debit);
  4. OTP 123456 for the prepared payment;
  5. sign out.
Then it checks that every payment belongs to the client of its own session, that a client in use cannot be
taken by another sign-in, and writes a Markdown report with p50/p95 of a turn.
"""
import argparse
import asyncio
import statistics
import time
from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import httpx

OTP_CODE = "123456"
# Longer than the facade's wait for the agent (75 s).
TURN_TIMEOUT = httpx.Timeout(10.0, read=90.0)
ACCESS_COOKIE = "demo_access"
FALLBACK_SUPPLIER = "Альфа"
# Suppliers in the history of each demo client, see bank-mock/README.md, section «Данные».
SUPPLIER_BY_CLIENT = {
    2000000020: "Альфа",
    2000000021: "Дельта",
    2000000022: "Дзета",
    2000000030: "Каппа",
    2000000031: "Сигма",
    2000000032: "Фобос",
    2000000040: "Пряжа Полесья",
    2000000041: "Мукомольный двор",
    2000000042: "Облачные решения",
    2000000043: "Топливная компания Магистраль",
    2000000044: "Цветочная база Флора",
    2000000045: "Автозапчасти Опт",
    2000000046: "Бумажная компания",
    2000000047: "Дентал Снаб",
    2000000048: "Кофе Импорт",
    2000000049: "Цементная компания Запад",
    2000000050: "Триколор",
    2000000051: "Триколор",
    2000000052: "Триколор",
    2000000053: "Триколор",
    2000000054: "Корма и семена",
    2000000055: "Сантехника Опт",
    2000000056: "Клининг Химия",
    2000000057: "Спорт Инвентарь",
    2000000058: "Оптика Линз",
    2000000059: "Бакалея Оптторг",
}
ACCOUNT_ANSWER = "Спиши с первого счёта"

Json = dict[str, Any]


@dataclass
class Turn:
    step: str
    seconds: float
    http_status: int
    agent_status: str


@dataclass
class UserRun:
    user: int
    client_id: int | None = None
    client_name: str = ""
    turns: list[Turn] = field(default_factory=list)
    intent_client_id: int | None = None
    confirmed: bool = False
    confirm_seconds: float | None = None
    failure: str = ""


class StandClient:
    def __init__(self, http: httpx.AsyncClient, base_url: str) -> None:
        self.http = http
        self.api = f"{base_url}/api/v1"
        self.token = ""

    @property
    def headers(self) -> dict[str, str]:
        return {"Authorization": f"Bearer {self.token}"} if self.token else {}

    async def demo_clients(self) -> list[Json]:
        response = await self.http.get(f"{self.api}/demo/clients")
        response.raise_for_status()
        return response.json()["items"]

    async def sign_in(self, client_id: int) -> httpx.Response:
        response = await self.http.post(f"{self.api}/sessions", json={"clientId": client_id})
        if response.status_code == 201:
            self.token = response.json()["token"]
        return response

    async def new_chat(self) -> str:
        response = await self.http.post(f"{self.api}/chats", json={}, headers=self.headers)
        response.raise_for_status()
        return response.json()["chatId"]

    async def say(self, chat_id: str, text: str) -> tuple[httpx.Response, float]:
        started = time.monotonic()
        response = await self.http.post(
            f"{self.api}/chats/{chat_id}/messages", json={"text": text}, headers=self.headers, timeout=TURN_TIMEOUT)
        return response, time.monotonic() - started

    async def confirm(self, intent: Json) -> tuple[httpx.Response, float]:
        started = time.monotonic()
        response = await self.http.post(
            f"{self.api}/payment-intents/{intent['intentId']}/confirm",
            json={"otp": OTP_CODE, "requisitesHash": intent["requisitesHash"]},
            headers=self.headers, timeout=TURN_TIMEOUT)
        return response, time.monotonic() - started

    async def sign_out(self) -> None:
        await self.http.delete(f"{self.api}/sessions/current", headers=self.headers)


def payment_intent(body: Json) -> Json | None:
    for action in body.get("agentMessage", {}).get("actions", []):
        if action.get("type") == "SHOW_PAYMENT_CONFIRMATION":
            return action.get("paymentIntent")
    return None


async def record_turn(stand: StandClient, run: UserRun, chat_id: str, step: str, text: str) -> Json:
    response, seconds = await stand.say(chat_id, text)
    body = response.json() if response.headers.get("content-type", "").find("json") >= 0 else {}
    run.turns.append(Turn(step, seconds, response.status_code, body.get("agentMessage", {}).get("status", "-")))
    return body


async def run_user(stand: StandClient, run: UserRun, start: asyncio.Event) -> None:
    await start.wait()
    try:
        chat_id = await stand.new_chat()
        supplier = SUPPLIER_BY_CLIENT.get(run.client_id or 0, FALLBACK_SUPPLIER)
        await record_turn(stand, run, chat_id, "search", f"Когда я последний раз платил {supplier}?")
        body = await record_turn(stand, run, chat_id, "repeat", "Повтори этот платёж")
        intent = payment_intent(body)
        if intent is None:
            body = await record_turn(stand, run, chat_id, "clarify", ACCOUNT_ANSWER)
            intent = payment_intent(body)
        if intent is None:
            run.failure = "agent did not prepare a payment"
            return
        run.intent_client_id = intent.get("clientId")
        response, run.confirm_seconds = await stand.confirm(intent)
        run.confirmed = response.status_code == 200 and response.json()["intent"]["status"] == "CONFIRMED"
        if not run.confirmed:
            run.failure = f"confirmation answered {response.status_code}: {response.text[:200]}"
    except (httpx.HTTPError, KeyError, ValueError) as error:
        run.failure = f"{type(error).__name__}: {error}"


async def sign_in_users(http: httpx.AsyncClient, base_url: str, users: int) -> tuple[list[StandClient], list[UserRun]]:
    lister = StandClient(http, base_url)
    free = [client for client in await lister.demo_clients() if not client["busy"]]
    stands: list[StandClient] = []
    runs: list[UserRun] = []
    for user in range(users):
        stand = StandClient(http, base_url)
        run = UserRun(user + 1)
        if user < len(free):
            run.client_id, run.client_name = free[user]["clientId"], free[user]["name"]
            response = await stand.sign_in(run.client_id)
            if response.status_code != 201:
                run.failure = f"sign-in answered {response.status_code}: {response.json().get('detail')}"
        else:
            run.failure = "no free demo client: the stand admits as many people as there are demo clients"
        stands.append(stand)
        runs.append(run)
    return stands, runs


async def busy_client_is_refused(http: httpx.AsyncClient, base_url: str, runs: list[UserRun]) -> str:
    taken = next((run.client_id for run in runs if run.client_id is not None and not run.failure), None)
    if taken is None:
        return "не проверено: нет ни одной открытой сессии"
    response = await StandClient(http, base_url).sign_in(taken)
    if response.status_code == 409 and response.json().get("code") == "CLIENT_BUSY":
        return f"да: вход под занятым клиентом {taken} - 409 CLIENT_BUSY"
    return f"НЕТ: вход под занятым клиентом {taken} - {response.status_code}"


def percentile(values: list[float], share: float) -> float:
    ordered = sorted(values)
    return ordered[min(len(ordered) - 1, round(share * (len(ordered) - 1)))]


def seconds_row(name: str, values: list[float]) -> str:
    if not values:
        return f"| {name} | 0 | - | - | - |"
    return (f"| {name} | {len(values)} | {statistics.median(values):.1f} | {percentile(values, 0.95):.1f} "
            f"| {max(values):.1f} |")


def report(base_url: str, users: int, runs: list[UserRun], busy_check: str, wall_seconds: float) -> str:
    turns = [turn for run in runs for turn in run.turns]
    confirms = [run.confirm_seconds for run in runs if run.confirm_seconds is not None]
    isolated = all(run.intent_client_id in (None, run.client_id) for run in runs)
    lines = [
        f"# Нагрузочный прогон QR-теста: {datetime.now(timezone.utc):%Y-%m-%d %H:%M} UTC",
        "",
        f"Стенд: `{base_url}`. Виртуальных пользователей: {users}, стартуют одновременно. "
        f"Общее время: {wall_seconds:.0f} с.",
        "",
        "## Итог",
        "",
        f"- платёж подтверждён OTP: {sum(run.confirmed for run in runs)} из {users};",
        f"- каждый платёж принадлежит клиенту своей сессии: {'да' if isolated else 'НЕТ'};",
        f"- занятого клиента нельзя выбрать: {busy_check};",
        f"- ошибок HTTP в ходах: {sum(turn.http_status != 200 for turn in turns)}.",
        "",
        "## Время хода, секунды",
        "",
        "| Шаг | Ходов | p50 | p95 | max |",
        "|---|---|---|---|---|",
        seconds_row("все ходы агента", [turn.seconds for turn in turns]),
    ]
    for step in ("search", "repeat", "clarify"):
        lines.append(seconds_row(step, [turn.seconds for turn in turns if turn.step == step]))
    lines.append(seconds_row("подтверждение OTP", confirms))
    lines += [
        "",
        "## Пользователи",
        "",
        "| # | Клиент | Ходы (с, статус) | Платёж | Проблема |",
        "|---|---|---|---|---|",
    ]
    for run in runs:
        steps = ", ".join(f"{turn.step} {turn.seconds:.1f} {turn.agent_status}" for turn in run.turns) or "-"
        client = f"{run.client_id} {run.client_name}" if run.client_id else "-"
        lines.append(f"| {run.user} | {client} | {steps} | {'подтверждён' if run.confirmed else '-'} "
                     f"| {run.failure or '-'} |")
    return "\n".join(lines) + "\n"


async def main() -> None:
    parser = argparse.ArgumentParser(description="Нагрузочный прогон сценария платежа на демо-стенде")
    parser.add_argument("--url", required=True, help="адрес стенда, например https://203-0-113-10.sslip.io")
    parser.add_argument("--key", default="", help="DEMO_ACCESS_KEY, если стенд закрыт ключом из QR-кода")
    parser.add_argument("--users", type=int, default=15, help="сколько человек одновременно")
    parser.add_argument("--report", type=Path, help="куда записать отчёт; без параметра - в консоль")
    arguments = parser.parse_args()
    base_url = arguments.url.rstrip("/")
    cookies = {ACCESS_COOKIE: arguments.key} if arguments.key else {}

    async with httpx.AsyncClient(cookies=cookies, timeout=TURN_TIMEOUT) as http:
        stands, runs = await sign_in_users(http, base_url, arguments.users)
        start = asyncio.Event()
        tasks = [run_user(stand, run, start) for stand, run in zip(stands, runs) if not run.failure]
        started = time.monotonic()
        start.set()
        await asyncio.gather(*tasks)
        wall_seconds = time.monotonic() - started
        busy_check = await busy_client_is_refused(http, base_url, runs)
        await asyncio.gather(*(stand.sign_out() for stand in stands if stand.token))

    text = report(base_url, arguments.users, runs, busy_check, wall_seconds)
    if arguments.report:
        arguments.report.write_text(text, encoding="utf-8")
    print(text)


if __name__ == "__main__":
    asyncio.run(main())
