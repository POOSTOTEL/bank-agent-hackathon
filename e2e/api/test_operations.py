"""Operations 1-7 of the assignment, one main scenario each, through edge and the facade API."""

from decimal import Decimal

from support.scenarios import scenario
from support.stand import BankDocuments, ChatSession

PREPARED_PAYMENT_WORDING = "Черновик платежа подготовлен. Подтвердите отправку"


def test_operation_1_asks_for_missing_recipient_and_amount(chat) -> None:
    session: ChatSession = chat(2000000020)

    reply = session.say_scenario(scenario("transfer-no-details"))

    assert reply.status == "NEEDS_CLARIFICATION"
    assert set(reply.agent["missing"]) == {"получатель", "сумма"}
    assert reply.agent["clarificationReason"]
    assert reply.tools() == []


def test_operation_2_passes_the_found_document_to_the_next_step(chat) -> None:
    session: ChatSession = chat(2000000020)

    reply = session.say_scenario(scenario("repeat-last-payment"))

    find_step, prepare_step = reply.tool_steps()
    assert (find_step["tool"], prepare_step["tool"]) == ("find_payments", "prepare_payment")
    found_document = find_step["sources"][0]["entityId"]
    assert str(prepare_step["arguments"]["basedOnDocumentId"]) == found_document
    assert reply.intent()["documentId"] != int(found_document)


def test_operation_3_finds_the_last_payment_with_date_amount_purpose_and_source(
    chat, bank: BankDocuments
) -> None:
    session: ChatSession = chat(2000000020)

    reply = session.say_scenario(scenario("last-payment-to-counterparty"))

    assert reply.status == "COMPLETED"
    executed_to_alfa = [
        document
        for document in bank.documents(2000000020, "EXECUTED")
        if document["recipientName"] == "ООО Альфа"
    ]
    last = max(executed_to_alfa, key=lambda document: (document["documentDate"], document["documentId"]))
    assert last["documentDate"] in reply.text
    assert last["amount"] in reply.text
    assert last["purpose"] in reply.text
    source = reply.agent["facts"][0]["sources"][0]
    assert source["type"] == "PAYMENT_DOCUMENT"
    assert source["api"] == "GET /api/v1/clients/{id}/documents"
    assert source["entityId"] == str(last["documentId"])
    assert source["reference"] == last["reference"]


def test_operation_4_prepares_a_draft_from_the_found_payment_and_waits_for_confirmation(
    chat, bank: BankDocuments
) -> None:
    session: ChatSession = chat(2000000020)

    reply = session.say_scenario(scenario("repeat-last-payment"))

    assert reply.text.startswith(PREPARED_PAYMENT_WORDING)
    intent = reply.intent()
    assert intent["status"] == "AWAITING_CONFIRMATION"
    based_on = bank.document(2000000020, int(reply.tool_steps()[0]["sources"][0]["entityId"]))
    requisites = intent["requisites"]
    assert requisites["amount"] == based_on["amount"]
    assert requisites["purpose"] == based_on["purpose"]
    assert requisites["recipient"]["unp"] == based_on["recipientUnp"]
    assert requisites["recipient"]["account"] == based_on["recipientAccount"]
    draft = bank.document(2000000020, intent["documentId"])
    assert draft["status"] in {"DRAFT", "READY_TO_SIGN"}
    assert draft["recipientAccount"] == based_on["recipientAccount"]


def test_operation_5_forecasts_with_numbers_assumptions_and_named_gaps(chat) -> None:
    session: ChatSession = chat(2000000020)

    reply = session.say_scenario(scenario("forecast-month-end"))

    assert reply.tools() == ["forecast_cash_flow"]
    overview = session.overview()
    balance_total = sum(Decimal(account["balance"]) for account in overview["balances"])
    assert f"Сейчас на счетах {balance_total:.2f} BYN" in reply.text
    assert len(reply.agent["facts"]) == 3
    assert all(fact["sources"] for fact in reply.agent["facts"])
    assert reply.agent["assumptions"], "regular payments are assumptions, not facts"
    assert any("поступления" in gap["text"] for gap in reply.agent["gaps"])


def test_operation_6_explains_a_bank_failure_instead_of_failing(chat, bank_mock) -> None:
    session: ChatSession = chat(2000000020)
    bank_mock.fail("DOCUMENT_LIST", 500)

    reply = session.say_scenario(scenario("bank-error-search"))

    assert reply.status == "COMPLETED"
    assert reply.tool_steps()[0]["error"]["code"] == "BANK_UNAVAILABLE"
    assert "Банк временно недоступен" in reply.text
    assert reply.agent["gaps"]


def test_operation_7_replays_the_previous_turn_from_its_trace(chat) -> None:
    session: ChatSession = chat(2000000020)
    forecast = session.say_scenario(scenario("forecast-month-end"))

    why = session.say_scenario(scenario("why-after-forecast"))

    assert why.tools() == ["get_reasoning_trace"]
    assert forecast.text in why.text
    assert why.agent["facts"][0]["text"] == forecast.agent["facts"][0]["text"]
    assert [item["text"] for item in why.agent["assumptions"]] == [
        item["text"] for item in forecast.agent["assumptions"]
    ]
    assert [item["text"] for item in why.agent["gaps"]] == [item["text"] for item in forecast.agent["gaps"]]
