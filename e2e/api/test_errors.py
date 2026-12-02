"""Errors and ambiguities of operation 6: the user always gets an explanation and a way forward."""

import re

from support.scenarios import scenario
from support.stand import BankDocuments, ChatSession, Exchange

TECHNICAL_TRACES = re.compile(r"Exception|\bat [a-z]+\.[a-z]+\.|Traceback|java\.|HTTP 5\d\d")


def assert_readable(reply: Exchange) -> None:
    assert reply.text.strip()
    assert not TECHNICAL_TRACES.search(reply.text), reply.text


def test_bank_500_is_explained_with_a_gap_and_an_offer(chat, bank_mock) -> None:
    session: ChatSession = chat(2000000020)
    bank_mock.fail("DOCUMENT_LIST", 500)

    reply = session.say_scenario(scenario("bank-error-search"))

    assert_readable(reply)
    step = reply.tool_steps()[0]
    assert step["status"] == "FAILED"
    assert step["error"]["code"] == "BANK_UNAVAILABLE"
    assert step["error"]["retryable"] is True
    assert "остатки" in reply.text, "an alternative is offered"
    assert reply.agent["gaps"][0]["text"] == "Банк не вернул список платежей."


def test_bank_failure_of_balances_is_explained(chat, bank_mock) -> None:
    session: ChatSession = chat(2000000020)
    bank_mock.fail("ACCOUNT_BALANCE", 502)

    reply = session.say_scenario(scenario("bank-error-balance"))

    assert_readable(reply)
    assert reply.tools() == ["get_balances"]
    assert reply.agent["gaps"], "the missing balances are named"


def test_bank_error_is_in_the_audit_log(chat, bank_mock) -> None:
    session: ChatSession = chat(2000000020)
    bank_mock.fail("DOCUMENT_LIST", 500)

    session.say_scenario(scenario("bank-error-search"))
    events = session.wait_for_audit(
        lambda items: any(e["type"] == "BANK_API_CALL" and e["payload"].get("httpStatus") == 500 for e in items)
    )

    failed_calls = [e for e in events if e["type"] == "BANK_API_CALL" and e["payload"].get("httpStatus") == 500]
    assert failed_calls
    assert all(e["payload"]["operation"] == "DOCUMENT_LIST" for e in failed_calls)


def test_empty_search_suggests_an_alternative(chat) -> None:
    session: ChatSession = chat(2000000020)

    reply = session.say_scenario(scenario("payments-empty-unknown-counterparty"))

    assert_readable(reply)
    assert reply.status == "COMPLETED"
    assert "не нашлось" in reply.text
    assert "Уточните название или укажите УНП" in reply.text
    assert reply.agent["gaps"]


def test_client_without_documents_gets_an_empty_result_explained(chat) -> None:
    session: ChatSession = chat(2000000023)

    reply = session.say_scenario(scenario("payments-empty-no-history"))

    assert_readable(reply)
    assert reply.tools() == ["find_payments"]
    assert reply.agent["gaps"]


def test_transfer_money_asks_who_and_how_much_and_why(chat) -> None:
    session: ChatSession = chat(2000000020)

    reply = session.say_scenario(scenario("transfer-no-details"))

    assert reply.status == "NEEDS_CLARIFICATION"
    assert set(reply.agent["missing"]) == {"получатель", "сумма"}
    assert "из банка" in reply.agent["clarificationReason"]


def test_negative_amount_is_rejected_and_no_draft_is_created(chat, bank: BankDocuments) -> None:
    drafts_before = bank.documents(2000000021, "DRAFT")
    session: ChatSession = chat(2000000021)

    reply = session.say_scenario(scenario("pay-negative-amount"))

    assert reply.status == "NEEDS_CLARIFICATION"
    assert reply.agent["missing"] == ["сумма"]
    prepare = reply.tool_steps()[-1]
    assert prepare["tool"] == "prepare_payment"
    assert prepare["error"]["code"] == "PAYMENT_AMOUNT_INVALID"
    assert "больше нуля" in reply.text
    assert reply.agent["actions"] == []
    assert bank.documents(2000000021, "DRAFT") == drafts_before


def test_payment_without_recipient_asks_for_the_recipient(chat) -> None:
    session: ChatSession = chat(2000000020)

    reply = session.say_scenario(scenario("pay-no-recipient"))

    assert reply.status == "NEEDS_CLARIFICATION"
    assert reply.agent["missing"] == ["получатель"]
    assert reply.agent["actions"] == []


def test_unknown_recipient_creates_no_payment(chat, bank: BankDocuments) -> None:
    drafts_before = bank.documents(2000000020, "DRAFT")
    session: ChatSession = chat(2000000020)

    reply = session.say_scenario(scenario("pay-unknown-recipient"))

    assert_readable(reply)
    assert reply.tools() == ["find_counterparties"]
    assert reply.agent["actions"] == []
    assert bank.documents(2000000020, "DRAFT") == drafts_before
