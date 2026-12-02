"""Clients of the running stand: the chat-facade API behind edge, the bank mock and bank-adapter for checks."""

import os
import time
from collections.abc import Callable
from dataclasses import dataclass, field
from typing import Any

import httpx

from support.scenarios import Scenario

EDGE_URL = os.environ.get("E2E_EDGE_URL", "http://127.0.0.1")
BANK_MOCK_URL = os.environ.get("E2E_BANK_MOCK_URL", "http://127.0.0.1:8090")
BANK_ADAPTER_URL = os.environ.get("E2E_BANK_ADAPTER_URL", "http://127.0.0.1:8086")
MODEL_PROFILE = os.environ.get("E2E_MODEL_PROFILE", "stub")
OTP_CODE = os.environ.get("E2E_OTP_CODE", "123456")

# Longer than the facade's wait for the agent (75 s), so a slow turn shows up as the facade's answer.
TURN_TIMEOUT = httpx.Timeout(10.0, read=90.0)
POLL_INTERVAL_SECONDS = 0.5

Json = dict[str, Any]


class BankMock:
    """Test controls of bank-mock: reset and faults."""

    def __init__(self, http: httpx.Client) -> None:
        self._http = http

    def reset(self) -> None:
        self._http.post(f"{BANK_MOCK_URL}/mock/reset").raise_for_status()

    def fail(self, operation: str, status: int, times: int | None = None) -> None:
        body: Json = {"status": status}
        if times is not None:
            body["times"] = times
        self._http.put(f"{BANK_MOCK_URL}/mock/faults/{operation}", json=body).raise_for_status()

    def clear_faults(self) -> None:
        self._http.delete(f"{BANK_MOCK_URL}/mock/faults").raise_for_status()


class BankDocuments:
    """Reads documents as the bank holds them, through bank-adapter, to check what really reached the bank."""

    def __init__(self, http: httpx.Client) -> None:
        self._http = http

    def document(self, client_id: int, document_id: int) -> Json:
        response = self._http.get(f"{BANK_ADAPTER_URL}/internal/v1/clients/{client_id}/payments/{document_id}")
        response.raise_for_status()
        return response.json()

    def documents(self, client_id: int, status: str | None = None) -> list[Json]:
        params = {"statusCode": status} if status else {}
        response = self._http.get(f"{BANK_ADAPTER_URL}/internal/v1/clients/{client_id}/payments", params=params)
        response.raise_for_status()
        return response.json()["items"]


@dataclass
class Exchange:
    """One reply of the facade to a user message."""

    status_code: int
    body: Json

    @property
    def agent(self) -> Json:
        return self.body["agentMessage"]

    @property
    def status(self) -> str:
        return self.agent["status"]

    @property
    def text(self) -> str:
        return self.agent["text"]

    def tool_steps(self) -> list[Json]:
        return [step for step in self.agent["steps"] if step["type"] == "TOOL_CALL"]

    def tools(self) -> list[str]:
        return [step["tool"] for step in self.tool_steps()]

    def action(self, action_type: str) -> Json:
        actions = [action for action in self.agent["actions"] if action["type"] == action_type]
        assert actions, f"no {action_type} action in the reply: {self.agent['actions']}"
        return actions[0]

    def intent(self) -> Json:
        return self.action("SHOW_PAYMENT_CONFIRMATION")["paymentIntent"]


@dataclass
class ChatSession:
    """A demo client signed in through the facade, with one chat."""

    http: httpx.Client
    client_id: int
    token: str
    chat_id: str
    profile: str = MODEL_PROFILE
    exchanges: list[Exchange] = field(default_factory=list)

    @property
    def headers(self) -> dict[str, str]:
        return {"Authorization": f"Bearer {self.token}"}

    def say(self, text: str) -> Exchange:
        response = self.http.post(
            f"{EDGE_URL}/api/v1/chats/{self.chat_id}/messages",
            json={"text": text, "modelProfile": self.profile},
            headers=self.headers,
            timeout=TURN_TIMEOUT,
        )
        exchange = Exchange(response.status_code, response.json())
        assert response.status_code == 200, f"facade answered {response.status_code}: {exchange.body}"
        self.exchanges.append(exchange)
        return exchange

    def say_scenario(self, scenario: Scenario) -> Exchange:
        assert scenario.client_id == self.client_id, f"{scenario.id} is written for client {scenario.client_id}"
        return self.say(scenario.utterance)

    def intent(self, intent_id: str) -> httpx.Response:
        return self.http.get(f"{EDGE_URL}/api/v1/payment-intents/{intent_id}", headers=self.headers)

    def confirm(self, intent: Json, otp: str = OTP_CODE) -> httpx.Response:
        return self.http.post(
            f"{EDGE_URL}/api/v1/payment-intents/{intent['intentId']}/confirm",
            json={"otp": otp, "requisitesHash": intent["requisitesHash"]},
            headers=self.headers,
            timeout=TURN_TIMEOUT,
        )

    def cancel(self, intent_id: str) -> httpx.Response:
        return self.http.post(
            f"{EDGE_URL}/api/v1/payment-intents/{intent_id}/cancel", headers=self.headers, timeout=TURN_TIMEOUT
        )

    def messages(self) -> list[Json]:
        response = self.http.get(f"{EDGE_URL}/api/v1/chats/{self.chat_id}/messages", headers=self.headers)
        response.raise_for_status()
        return response.json()["items"]

    def overview(self) -> Json:
        response = self.http.get(f"{EDGE_URL}/api/v1/overview", headers=self.headers)
        response.raise_for_status()
        return response.json()

    def audit_events(self, **filters: str) -> list[Json]:
        response = self.http.get(
            f"{EDGE_URL}/api/admin/v1/audit/events",
            params={"clientId": str(self.client_id), "chatId": self.chat_id, "limit": "200", **filters},
        )
        response.raise_for_status()
        return response.json()["items"]

    def wait_for_audit(self, condition: Callable[[list[Json]], bool], timeout_seconds: float = 20.0) -> list[Json]:
        """Audit events travel through Kafka, so they appear in the journal shortly after the call."""
        deadline = time.monotonic() + timeout_seconds
        events = self.audit_events()
        while not condition(events) and time.monotonic() < deadline:
            time.sleep(POLL_INTERVAL_SECONDS)
            events = self.audit_events()
        return events


def sign_in(http: httpx.Client, client_id: int) -> ChatSession:
    session = http.post(f"{EDGE_URL}/api/v1/sessions", json={"clientId": client_id})
    assert session.status_code == 201, session.text
    token = session.json()["token"]
    chat = http.post(f"{EDGE_URL}/api/v1/chats", json={}, headers={"Authorization": f"Bearer {token}"})
    assert chat.status_code == 201, chat.text
    return ChatSession(http=http, client_id=client_id, token=token, chat_id=chat.json()["chatId"])
