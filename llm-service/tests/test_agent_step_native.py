import json

from tests.conftest import FAST_RETRY, PROVIDER_KEY, ServiceFactory, profile, step_request, user
from tests.fake_provider import FakeProvider, Reply, chat_reply

CHAT = "/chat/completions"
FINAL = {
    "kind": "ANSWER",
    "text": "Последний платёж ООО Альфа - 840.50 BYN.",
    "facts": [{"text": "Документ 501 на 840.50 BYN", "stepId": "call_1"}],
    "assumptions": [],
    "gaps": [],
    "missing": [],
    "reason": None,
}


async def test_returns_tool_calls_of_the_model_with_usage_and_raw_response(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    arguments = '{"counterparty": "Альфа", "sort": "DATE_DESC", "limit": 1}'
    provider.enqueue(CHAT, Reply(chat_reply(tool_calls=[("call_abc", "find_payments", arguments)])))

    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", json=step_request([user("Когда я платил Альфе?")]))

    assert response.status_code == 200
    body = response.json()
    assert body["toolCalls"] == [
        {
            "id": "call_abc",
            "name": "find_payments",
            "arguments": {"counterparty": "Альфа", "sort": "DATE_DESC", "limit": 1},
        }
    ]
    assert body["final"] is None
    usage = body["usage"]
    assert (usage["profile"], usage["model"], usage["promptVersion"]) == ("native", "fake-model", "agent_system_v2")
    assert (usage["promptTokens"], usage["completionTokens"]) == (100, 20)
    assert usage["latencyMs"] >= 0
    assert json.loads(body["rawResponse"])["id"] == "chatcmpl-test"


async def test_sends_system_prompt_context_history_and_native_tools_to_the_provider(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    provider.enqueue(CHAT, Reply(chat_reply(content=json.dumps(FINAL, ensure_ascii=False))))
    messages = [
        user("Когда я платил Альфе?"),
        {
            "role": "ASSISTANT",
            "content": None,
            "toolCalls": [{"id": "call_1", "name": "find_payments", "arguments": {"counterparty": "Альфа"}}],
        },
        {"role": "TOOL", "toolCallId": "call_1", "content": '{"data": {"payments": []}, "sources": []}'},
        {"role": "SYSTEM_EVENT", "content": "Платёж подтверждён"},
    ]
    context = {
        "currentDate": "2026-03-15",
        "language": "ru",
        "clientName": "ИП Синицын А.В.",
        "glossaryHints": [{"term": "платёжка", "canonical": "платёжное поручение"}],
        "pendingPayment": {"intentId": "intent-42", "expiresAt": "2026-03-15T10:05:00Z"},
    }

    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", json=step_request(messages, context=context))

    assert response.status_code == 200
    sent = provider.requests_to(CHAT)[0]
    assert sent.headers["authorization"] == f"Bearer {PROVIDER_KEY}"
    payload = sent.json
    assert payload["model"] == "fake-model"
    assert [tool["function"]["name"] for tool in payload["tools"]] == ["find_payments", "prepare_payment"]
    assert payload["tools"][0]["type"] == "function"
    assert payload["tools"][0]["function"]["parameters"]["properties"]["limit"]["maximum"] == 100
    system, first, assistant, tool, event = payload["messages"]
    assert system["role"] == "system"
    for expected in (
        "Сегодня 2026-03-15 (воскресенье)",
        "Прошлый месяц: с 2026-02-01 по 2026-02-28",
        "Начало года: 2026-01-01",
        "ИП Синицын А.В.",
        "«платёжка» - платёжное поручение",
        "В этом чате есть платёж, ожидающий подтверждения.",
        "Черновик платежа подготовлен. Подтвердите отправку.",
    ):
        assert expected in system["content"]
    assert "intent-42" not in system["content"]
    assert "2026-03-15T10:05" not in system["content"]
    assert first == {"role": "user", "content": "Когда я платил Альфе?"}
    assert assistant["tool_calls"] == [
        {
            "id": "call_1",
            "type": "function",
            "function": {"name": "find_payments", "arguments": '{"counterparty":"Альфа"}'},
        }
    ]
    assert tool["role"] == "tool"
    assert tool["tool_call_id"] == "call_1"
    assert json.loads(tool["content"]) == {"stepId": "call_1", "result": {"data": {"payments": []}, "sources": []}}
    assert event == {"role": "user", "content": "[Событие системы] Платёж подтверждён"}


async def test_returns_final_answer_written_as_json_content(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    fenced = "```json\n" + json.dumps(FINAL, ensure_ascii=False) + "\n```"
    provider.enqueue(CHAT, Reply(chat_reply(content=fenced)))

    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", json=step_request([user("Когда я платил Альфе?")]))

    body = response.json()
    assert body["toolCalls"] == []
    assert body["final"] == FINAL


async def test_fills_absent_members_of_a_clarification_with_empty_values(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    clarification = {
        "kind": "clarification",
        "text": "Кому и сколько перевести?",
        "missing": ["получатель", "сумма"],
        "reason": "Реквизиты берутся из банка по названию получателя.",
    }
    provider.enqueue(CHAT, Reply(chat_reply(content=json.dumps(clarification, ensure_ascii=False))))

    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", json=step_request([user("Переведи денег")]))

    assert response.json()["final"] == {
        "kind": "CLARIFICATION",
        "text": "Кому и сколько перевести?",
        "facts": [],
        "assumptions": [],
        "gaps": [],
        "missing": ["получатель", "сумма"],
        "reason": "Реквизиты берутся из банка по названию получателя.",
    }


async def test_repairs_arguments_off_the_tool_schema_with_one_more_request(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    provider.enqueue(
        CHAT,
        Reply(
            chat_reply(
                tool_calls=[("call_bad", "find_payments", '{"limit": 500}')], prompt_tokens=100, completion_tokens=10
            )
        ),
        Reply(
            chat_reply(
                tool_calls=[("call_good", "find_payments", '{"limit": 5}')], prompt_tokens=150, completion_tokens=12
            )
        ),
    )

    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", json=step_request([user("Покажи платежи")]))

    body = response.json()
    assert response.status_code == 200
    assert body["toolCalls"] == [{"id": "call_good", "name": "find_payments", "arguments": {"limit": 5}}]
    assert (body["usage"]["promptTokens"], body["usage"]["completionTokens"]) == (250, 22)
    first, repair = provider.requests_to(CHAT)
    rejected_reply, problems = repair.json["messages"][-2:]
    assert repair.json["messages"][:-2] == first.json["messages"]
    assert rejected_reply == {
        "role": "assistant",
        "content": '{"toolCalls": [{"name": "find_payments", "arguments": "{\\"limit\\": 500}"}]}',
    }
    assert problems["role"] == "user"
    assert "tool 'find_payments', argument 'limit': 500 is greater than the maximum of 100" in problems["content"]
    assert "не принят" in problems["content"]


async def test_repairs_a_reply_that_is_not_json(provider: FakeProvider, start_service: ServiceFactory) -> None:
    provider.enqueue(
        CHAT,
        Reply(chat_reply(content="Последний платёж был вчера.")),
        Reply(chat_reply(content=json.dumps(FINAL, ensure_ascii=False))),
    )

    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", json=step_request([user("Когда я платил Альфе?")]))

    assert response.status_code == 200
    assert response.json()["final"] == FINAL
    repair = provider.requests_to(CHAT)[1].json
    assert repair["messages"][-2] == {"role": "assistant", "content": "Последний платёж был вчера."}
    assert "the reply contains no JSON object" in repair["messages"][-1]["content"]


async def test_answers_llm_invalid_output_when_the_repair_fails_too(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    provider.enqueue(
        CHAT,
        Reply(chat_reply(tool_calls=[("call_1", "sign_payment", "{}")])),
        Reply(chat_reply(tool_calls=[("call_2", "sign_payment", "{}")])),
    )

    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", json=step_request([user("Подпиши платёж")]))

    assert response.status_code == 502
    assert response.headers["content-type"] == "application/problem+json"
    problem = response.json()
    assert (problem["code"], problem["retryable"], problem["status"]) == ("LLM_INVALID_OUTPUT", False, 502)
    assert "не удалось разобрать" in problem["detail"]
    assert len(provider.requests_to(CHAT)) == 2


async def test_retries_a_failed_provider_request_and_succeeds(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    provider.enqueue(
        CHAT,
        Reply({"error": {"message": "overloaded"}}, status=503, headers=FAST_RETRY),
        Reply(chat_reply(content=json.dumps(FINAL, ensure_ascii=False))),
    )

    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", json=step_request([user("Когда я платил Альфе?")]))

    assert response.status_code == 200
    assert response.json()["final"]["text"] == FINAL["text"]
    assert len(provider.requests_to(CHAT)) == 2


async def test_answers_llm_unavailable_after_the_allowed_retries(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    failure = Reply({"error": {"message": "overloaded"}}, status=500, headers=FAST_RETRY)
    provider.enqueue(CHAT, failure, failure, failure)

    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", json=step_request([user("Когда я платил Альфе?")]))

    assert response.status_code == 503
    problem = response.json()
    assert (problem["code"], problem["retryable"]) == ("LLM_UNAVAILABLE", True)
    assert len(provider.requests_to(CHAT)) == 2


async def test_retries_after_a_provider_timeout(provider: FakeProvider, start_service: ServiceFactory) -> None:
    provider.enqueue(
        CHAT,
        Reply(chat_reply(content="{}"), delay_seconds=1.5),
        Reply(chat_reply(content=json.dumps(FINAL, ensure_ascii=False))),
    )
    profiles = [profile(provider, "native", requestTimeoutSeconds=0.3, maxRetries=1)]

    async with start_service(profiles) as service:
        response = await service.client.post("/v1/agent/step", json=step_request([user("Когда я платил Альфе?")]))

    assert response.status_code == 200
    assert response.json()["final"]["text"] == FINAL["text"]
    assert len(provider.requests_to(CHAT)) == 2


async def test_answers_llm_unavailable_when_the_step_deadline_passes(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    provider.enqueue(CHAT, Reply(chat_reply(content="{}"), delay_seconds=1.5))
    profiles = [profile(provider, "native", requestTimeoutSeconds=5, stepTimeoutSeconds=0.3)]

    async with start_service(profiles) as service:
        response = await service.client.post("/v1/agent/step", json=step_request([user("Когда я платил Альфе?")]))

    assert response.status_code == 503
    assert response.json()["code"] == "LLM_UNAVAILABLE"


async def test_answers_llm_unavailable_for_a_profile_without_base_url(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    profiles = [{"id": "empty", "baseUrl": "${UNSET_LLM_BASE_URL}", "model": "${UNSET_LLM_MODEL}"}]

    async with start_service(profiles) as service:
        response = await service.client.post("/v1/agent/step", json=step_request([user("Привет")]))

    assert response.status_code == 503
    assert response.json()["code"] == "LLM_UNAVAILABLE"
    assert provider.requests == []


async def test_answers_model_profile_not_found_for_an_unknown_profile(start_service: ServiceFactory) -> None:
    async with start_service() as service:
        response = await service.client.post(
            "/v1/agent/step",
            json=step_request([user("Привет")], profile="gpt-unknown"),
            headers={"Accept-Language": "en"},
        )

    assert response.status_code == 404
    problem = response.json()
    assert problem["code"] == "MODEL_PROFILE_NOT_FOUND"
    assert problem["detail"] == 'Model profile "gpt-unknown" was not found. Choose one of the available profiles.'
