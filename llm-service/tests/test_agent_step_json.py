import json

from tests.conftest import ServiceFactory, step_request, user
from tests.fake_provider import FakeProvider, Reply, chat_reply

CHAT = "/chat/completions"


async def test_reads_tool_calls_from_json_text_and_assigns_call_ids(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    reply = {
        "toolCalls": [
            {"name": "find_payments", "arguments": {"counterparty": "Бета", "limit": 1}},
            {"name": "prepare_payment", "arguments": {"basedOnDocumentId": 77, "amount": "2000.00"}},
        ]
    }
    provider.enqueue(CHAT, Reply(chat_reply(content=json.dumps(reply, ensure_ascii=False))))

    async with start_service() as service:
        response = await service.client.post(
            "/v1/agent/step", json=step_request([user("Оплати Бете как в прошлый раз")], profile="json")
        )

    assert response.status_code == 200
    body = response.json()
    first, second = body["toolCalls"]
    assert (first["name"], first["arguments"]) == ("find_payments", {"counterparty": "Бета", "limit": 1})
    assert (second["name"], second["arguments"]) == ("prepare_payment", {"basedOnDocumentId": 77, "amount": "2000.00"})
    assert first["id"].startswith("call_")
    assert second["id"].startswith("call_")
    assert first["id"] != second["id"]
    assert body["final"] is None
    assert body["usage"]["profile"] == "json"


async def test_describes_tools_in_the_prompt_instead_of_the_provider_tools_field(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    final = {"kind": "ANSWER", "text": "Платежей не нашлось.", "gaps": ["Нет платежей за период"]}
    provider.enqueue(CHAT, Reply(chat_reply(content=json.dumps(final, ensure_ascii=False))))
    messages = [
        user("Покажи платежи Бете"),
        {
            "role": "ASSISTANT",
            "toolCalls": [{"id": "call_7", "name": "find_payments", "arguments": {"counterparty": "Бета"}}],
        },
        {"role": "TOOL", "toolCallId": "call_7", "content": '{"data": {"payments": []}}'},
    ]

    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", json=step_request(messages, profile="json"))

    assert response.json()["final"] == {
        "kind": "ANSWER",
        "text": "Платежей не нашлось.",
        "facts": [],
        "assumptions": [],
        "gaps": [{"text": "Нет платежей за период", "impact": None}],
        "missing": [],
        "reason": None,
    }
    payload = provider.requests_to(CHAT)[0].json
    assert "tools" not in payload
    system, _, assistant, tool_result = payload["messages"]
    assert '{"toolCalls": [{"name": "имя_инструмента", "arguments": {}}]}' in system["content"]
    assert '"name":"find_payments"' in system["content"]
    assert '"name":"prepare_payment"' in system["content"]
    assert '"maximum":100' in system["content"]
    assert assistant == {
        "role": "assistant",
        "content": '{"toolCalls":[{"id":"call_7","name":"find_payments","arguments":{"counterparty":"Бета"}}]}',
    }
    assert tool_result == {
        "role": "user",
        "content": '[Результат инструмента] {"stepId":"call_7","result":{"data":{"payments":[]}}}',
    }


async def test_repairs_a_json_mode_call_of_an_unknown_tool(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    provider.enqueue(
        CHAT,
        Reply(chat_reply(content='{"toolCalls": [{"name": "send_money", "arguments": {}}]}')),
        Reply(chat_reply(content='{"toolCalls": [{"name": "find_payments", "arguments": {}}]}')),
    )

    async with start_service() as service:
        response = await service.client.post(
            "/v1/agent/step", json=step_request([user("Отправь деньги")], profile="json")
        )

    assert response.status_code == 200
    assert [call["name"] for call in response.json()["toolCalls"]] == ["find_payments"]
    repair = provider.requests_to(CHAT)[1].json["messages"][-1]["content"]
    assert "unknown tool 'send_money'; available tools: find_payments, prepare_payment" in repair
