import json
from datetime import date
from typing import Any

import pytest

from tests.conftest import TOOLS, ServiceFactory
from tests.fake_provider import FakeProvider
from tests.scenarios import first_step_request, load_scenarios, matches_expected, scenario

TODAY = date(2026, 12, 1)
PAYMENT = {
    "documentId": 9001,
    "documentDate": "2026-11-20",
    "amount": "840.50",
    "currency": "BYN",
    "recipientName": "ООО Альфа",
    "recipientUnp": "200000101",
    "purpose": "Оплата по договору № 12",
    "reference": None,
}
INTENT = {
    "intentId": "intent-1",
    "requisites": {
        "recipient": {"name": "ООО Альфа", "unp": "200000101", "account": "BY20ALFA30120000000000000001"},
        "amount": "840.50",
        "currency": "BYN",
        "purpose": "Оплата по договору № 12",
    },
}


def tool_exchange(call_id: str, tool: str, arguments: dict[str, Any], result: dict[str, Any]) -> list[dict[str, Any]]:
    return [
        {"role": "ASSISTANT", "toolCalls": [{"id": call_id, "name": tool, "arguments": arguments}]},
        {"role": "TOOL", "toolCallId": call_id, "content": json.dumps(result, ensure_ascii=False)},
    ]


def request_after(scenario_id: str, *exchanges: list[dict[str, Any]], **context: Any) -> dict[str, Any]:
    request = first_step_request(scenario(scenario_id), TODAY, TOOLS, profile="stub")
    for exchange in exchanges:
        request["messages"] += exchange
    request["context"].update(context)
    return request


@pytest.mark.parametrize("item", load_scenarios(), ids=lambda item: item["id"])
async def test_first_step_of_every_reference_scenario_is_the_expected_one(
    item: dict[str, Any], start_service: ServiceFactory
) -> None:
    async with start_service() as service:
        response = await service.client.post(
            "/v1/agent/step", json=first_step_request(item, TODAY, TOOLS, profile="stub")
        )

    assert response.status_code == 200
    assert matches_expected(item, response.json(), TODAY), response.json()


async def test_answers_without_a_provider_and_reports_zero_usage(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", json=request_after("repeat-last-payment"))

    body = response.json()
    assert body["toolCalls"] == [
        {
            "id": "stub-call-1",
            "name": "find_payments",
            "arguments": {"counterparty": "Альфа", "sort": "DATE_DESC", "limit": 1},
        }
    ]
    assert body["final"] is None
    assert body["usage"] | {"latencyMs": 0} == {
        "profile": "stub",
        "model": "stub",
        "promptVersion": "stub_scenarios_v1",
        "promptTokens": 0,
        "completionTokens": 0,
        "latencyMs": 0,
    }
    assert body["rawResponse"] is None
    assert provider.requests == []


async def test_next_call_takes_its_reference_from_the_previous_result(start_service: ServiceFactory) -> None:
    found = tool_exchange("call-a", "find_payments", {"counterparty": "Альфа"}, {"data": {"payments": [PAYMENT]}})

    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", json=request_after("repeat-last-payment", found))

    assert response.json()["toolCalls"] == [
        {"id": "stub-call-2", "name": "prepare_payment", "arguments": {"basedOnDocumentId": 9001}}
    ]


async def test_final_answer_is_built_from_the_results_with_facts_pointing_at_their_steps(
    start_service: ServiceFactory,
) -> None:
    found = tool_exchange("call-a", "find_payments", {"counterparty": "Альфа"}, {"data": {"payments": [PAYMENT]}})
    prepared = tool_exchange("call-b", "prepare_payment", {"basedOnDocumentId": 9001}, {"data": INTENT})

    async with start_service() as service:
        response = await service.client.post(
            "/v1/agent/step", json=request_after("repeat-last-payment", found, prepared)
        )

    body = response.json()
    assert body["toolCalls"] == []
    assert body["final"] == {
        "kind": "ANSWER",
        "text": "Черновик платежа подготовлен. Подтвердите отправку.",
        "facts": [
            {"text": "За основу взят документ 9001 от 2026-11-20 на 840.50 BYN", "stepId": "call-a"},
            {
                "text": "Получатель ООО Альфа, УНП 200000101, счёт BY20ALFA30120000000000000001; "
                "сумма 840.50 BYN; назначение: Оплата по договору № 12",
                "stepId": "call-b",
            },
        ],
        "assumptions": [],
        "gaps": [],
        "missing": [],
        "reason": None,
    }


async def test_null_inside_a_text_is_named_instead_of_being_invented(start_service: ServiceFactory) -> None:
    found = tool_exchange("call-a", "find_payments", {"counterparty": "Альфа"}, {"data": {"payments": [PAYMENT]}})

    async with start_service() as service:
        response = await service.client.post(
            "/v1/agent/step", json=request_after("last-payment-to-counterparty", found)
        )

    fact = response.json()["final"]["facts"][0]
    assert fact["text"].endswith("получатель ООО Альфа (УНП 200000101), референс не указано")
    assert fact["stepId"] == "call-a"


async def test_copies_assumptions_and_gaps_of_the_forecast(start_service: ServiceFactory) -> None:
    forecast = {
        "data": {
            "currentBalance": "44780.00",
            "currency": "BYN",
            "horizonTo": "2026-12-31",
            "totalExpectedDebits": "3150.00",
            "projectedBalance": "41630.00",
            "shortfall": "0.00",
            "assumptions": [
                {"text": "Аренда повторится 25-го", "basis": "Три месяца подряд", "caveat": "Сумма может измениться"}
            ],
            "gaps": [{"text": "Банк не отдаёт поступления", "impact": "Они не учтены"}],
        }
    }
    forecasted = tool_exchange("call-f", "forecast_cash_flow", {}, forecast)

    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", json=request_after("forecast-month-end", forecasted))

    final = response.json()["final"]
    assert final["text"] == (
        "Сейчас на счетах 44780.00 BYN, до 2026-12-31 ожидаются списания на 3150.00 BYN. "
        "Прогнозный остаток - 41630.00 BYN, нехватка - 0.00 BYN."
    )
    assert [fact["stepId"] for fact in final["facts"]] == ["call-f", "call-f", "call-f"]
    assert final["assumptions"] == [
        {"text": "Аренда повторится 25-го", "basis": "Три месяца подряд", "caveat": "Сумма может измениться"}
    ]
    assert final["gaps"] == [{"text": "Банк не отдаёт поступления", "impact": "Они не учтены"}]


async def test_tool_error_ends_the_chain_with_what_failed(start_service: ServiceFactory) -> None:
    error = {"error": {"code": "BANK_UNAVAILABLE", "message": "Банк временно недоступен.", "retryable": True}}
    failed = tool_exchange("call-a", "find_payments", {"counterparty": "Альфа"}, error)

    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", json=request_after("repeat-last-payment", failed))

    body = response.json()
    assert body["toolCalls"] == []
    assert body["final"]["kind"] == "ANSWER"
    assert body["final"]["text"] == (
        "Не удалось выполнить запрос: Банк временно недоступен. Попробуйте повторить запрос позже."
    )
    assert body["final"]["gaps"] == [
        {"text": "Банк временно недоступен.", "impact": "Ответ неполный: шаг не выполнен."}
    ]
    assert body["final"]["facts"] == []


async def test_empty_result_ends_the_chain_with_the_suggestion_of_the_tool(start_service: ServiceFactory) -> None:
    empty = {
        "data": {"payments": []},
        "suggestions": [{"type": "WIDEN_PERIOD", "text": "Попробуйте расширить период."}],
    }
    searched = tool_exchange("call-a", "find_payments", {"counterparty": "Альфа"}, empty)

    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", json=request_after("repeat-last-payment", searched))

    final = response.json()["final"]
    assert final["text"] == "По запросу ничего не нашлось. Попробуйте расширить период."
    assert final["gaps"] == [{"text": "Инструмент не вернул данных.", "impact": None}]


async def test_scenario_without_a_chain_ends_with_a_fact_from_the_result(start_service: ServiceFactory) -> None:
    balances = tool_exchange(
        "call-a", "get_balances", {}, {"data": {"totals": [{"amount": "18.00", "currency": "BYN"}]}}
    )

    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", json=request_after("balance-jargon", balances))

    final = response.json()["final"]
    assert final["text"] == "Запрос выполнен, данные получены."
    assert final["facts"] == [
        {"text": 'Результат шага: {"totals": [{"amount": "18.00", "currency": "BYN"}]}', "stepId": "call-a"}
    ]


async def test_yes_opens_the_otp_dialog_only_while_a_payment_is_pending(start_service: ServiceFactory) -> None:
    pending = first_step_request(scenario("confirm-yes"), TODAY, TOOLS, profile="stub")
    nothing_pending = first_step_request(scenario("confirm-yes-nothing-pending"), TODAY, TOOLS, profile="stub")

    async with start_service() as service:
        with_pending = await service.client.post("/v1/agent/step", json=pending)
        without_pending = await service.client.post("/v1/agent/step", json=nothing_pending)

    assert [call["name"] for call in with_pending.json()["toolCalls"]] == ["request_otp_dialog"]
    assert [call["name"] for call in without_pending.json()["toolCalls"]] == ["get_pending_payment"]


async def test_resolves_relative_dates_against_the_current_date_of_the_request(start_service: ServiceFactory) -> None:
    request = first_step_request(scenario("payments-two-filters"), date(2026, 3, 1), TOOLS, profile="stub")
    prev_month = first_step_request(
        scenario("payments-to-counterparty-prev-month"), date(2026, 3, 31), TOOLS, profile="stub"
    )

    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", json=request)
        prev_month_response = await service.client.post("/v1/agent/step", json=prev_month)

    assert response.json()["toolCalls"][0]["arguments"] == {
        "counterparty": "Каппе",
        "amountFrom": "6000.00",
        "dateFrom": "2025-12-01",
    }
    arguments = prev_month_response.json()["toolCalls"][0]["arguments"]
    assert (arguments["dateFrom"], arguments["dateTo"]) == ("2026-02-01", "2026-02-28")


async def test_says_that_an_utterance_outside_the_reference_set_is_not_supported(start_service: ServiceFactory) -> None:
    request = {
        "profile": "stub",
        "messages": [{"role": "USER", "content": "Расскажи анекдот"}],
        "context": {"currentDate": "2026-12-01", "language": "ru", "clientName": "ИП Тест"},
    }

    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", json=request)

    final = response.json()["final"]
    assert final["kind"] == "ANSWER"
    assert "этой реплики в наборе нет" in final["text"]
    assert final["gaps"][0]["text"] == "Реплика не входит в эталонный набор сценариев."


async def test_repeats_a_system_event_as_the_answer(start_service: ServiceFactory) -> None:
    request = request_after("repeat-last-payment")
    request["messages"].append({"role": "SYSTEM_EVENT", "content": "Платёж подтверждён и принят банком."})

    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", json=request)

    assert response.json()["final"]["text"] == "Платёж подтверждён и принят банком."
    assert response.json()["toolCalls"] == []
