"""«Почему ты так решил?»: the answer comes from the saved trace of the previous turn, without new bank calls."""

from support.scenarios import scenario
from support.stand import ChatSession, Exchange

BANK_TOOLS = {"get_client_profile", "get_balances", "find_payments", "find_counterparties", "forecast_cash_flow"}


def bank_calls_of(session: ChatSession, reply: Exchange) -> list[dict]:
    turn_id = reply.agent["turnId"]
    events = session.wait_for_audit(lambda items: any(e["type"] == "AGENT_REPLY" and e["turnId"] == turn_id
                                                       for e in items))
    return [e for e in events if e["type"] == "BANK_API_CALL" and e["turnId"] == turn_id]


def test_explains_a_forecast_with_its_numbers_assumptions_and_gaps(chat) -> None:
    session: ChatSession = chat(2000000020)
    forecast = session.say_scenario(scenario("forecast-month-end"))

    why = session.say_scenario(scenario("why-after-forecast"))

    assert why.tools() == ["get_reasoning_trace"]
    assert "forecast_cash_flow" not in why.tools()
    assert forecast.text in why.text
    assert why.agent["facts"][0]["text"] == forecast.agent["facts"][0]["text"]
    assert why.agent["assumptions"] == forecast.agent["assumptions"]
    assert why.agent["gaps"] == forecast.agent["gaps"]
    assert bank_calls_of(session, why) == []


def test_explains_a_bank_error(chat, bank_mock) -> None:
    session: ChatSession = chat(2000000020)
    bank_mock.fail("DOCUMENT_LIST", 500)
    failed = session.say_scenario(scenario("bank-error-search"))
    bank_mock.clear_faults()

    why = session.say_scenario(scenario("why-after-bank-error"))

    error = failed.tool_steps()[0]["error"]
    assert why.tools() == ["get_reasoning_trace"]
    assert "find_payments" in why.text
    assert error["message"] in why.text
    assert why.agent["facts"][0]["text"].endswith(error["code"])
    assert why.agent["gaps"] == failed.agent["gaps"]
    assert bank_calls_of(session, why) == []


def test_explains_why_it_asked_a_question(chat) -> None:
    session: ChatSession = chat(2000000020)
    question = session.say_scenario(scenario("transfer-no-details"))

    why = session.say_scenario(scenario("why-after-clarification"))

    assert why.tools() == ["get_reasoning_trace"]
    assert "уточняющий вопрос" in why.text
    assert question.agent["clarificationReason"] in why.text


def test_explains_where_the_numbers_of_a_search_come_from(chat) -> None:
    session: ChatSession = chat(2000000020)
    search = session.say_scenario(scenario("last-payment-to-counterparty"))

    why = session.say_scenario(scenario("why-data-source"))

    assert why.tools() == ["get_reasoning_trace"]
    assert not BANK_TOOLS & set(why.tools())
    assert search.agent["facts"][0]["text"] in why.agent["facts"][0]["text"] or search.text in str(why.agent)
