"""Payment confirmation: nothing reaches «Принят банком» without the OTP confirmation from the UI."""

import time
from datetime import datetime

from support.scenarios import scenario
from support.stand import BankDocuments, ChatSession, Json

SIGNED_STATUSES = {"ACCEPTED", "EXECUTED"}
UNSIGNED_STATUSES = {"DRAFT", "READY_TO_SIGN"}
REQUISITE_FIELDS = {
    "AMOUNT",
    "PURPOSE",
    "PAYER_ACCOUNT",
    "RECIPIENT_NAME",
    "RECIPIENT_UNP",
    "RECIPIENT_ACCOUNT",
    "RECIPIENT_BANK_NAME",
    "RECIPIENT_BANK_BIC",
}
EXPIRY_MARGIN_SECONDS = 3.0


def prepared_payment(session: ChatSession) -> Json:
    return session.say_scenario(scenario("repeat-last-payment")).intent()


def bank_status(bank: BankDocuments, intent: Json) -> str:
    return bank.document(intent["clientId"], intent["documentId"])["status"]


def payment_events(session: ChatSession, event_type: str, intent: Json) -> list[Json]:
    def found(events: list[Json]) -> bool:
        return any(e["type"] == event_type and e["payload"]["intentId"] == intent["intentId"] for e in events)

    events = session.wait_for_audit(found)
    return [e for e in events if e["type"] == event_type and e["payload"]["intentId"] == intent["intentId"]]


def test_confirmation_is_requested_before_anything_is_sent(chat, bank: BankDocuments) -> None:
    session: ChatSession = chat(2000000020)

    intent = prepared_payment(session)

    assert intent["status"] == "AWAITING_CONFIRMATION"
    assert bank_status(bank, intent) in UNSIGNED_STATUSES
    assert payment_events(session, "CONFIRMATION_REQUESTED", intent)


def test_card_shows_complete_requisites_taken_from_the_bank(chat) -> None:
    session: ChatSession = chat(2000000020)

    intent = prepared_payment(session)

    requisites = intent["requisites"]
    recipient = requisites["recipient"]
    for value in (requisites["amount"], requisites["currency"], requisites["purpose"], requisites["payerAccount"]):
        assert value
    for value in recipient.values():
        assert value
    assert {source["field"] for source in intent["requisiteSources"]} == REQUISITE_FIELDS
    assert all(source["source"]["type"] != "USER_REQUEST" for source in intent["requisiteSources"]
               if source["field"].startswith("RECIPIENT"))
    assert intent["requisitesHash"]


def test_otp_confirmation_signs_the_document_and_is_logged(chat, bank: BankDocuments) -> None:
    session: ChatSession = chat(2000000020)
    intent = prepared_payment(session)

    response = session.confirm(intent)

    assert response.status_code == 200, response.text
    assert response.json()["intent"]["status"] == "CONFIRMED"
    assert bank_status(bank, intent) in SIGNED_STATUSES
    confirmed = payment_events(session, "PAYMENT_CONFIRMED", intent)[0]
    assert confirmed["service"] == "payment-processor"
    assert confirmed["payload"]["documentId"] == intent["documentId"]
    assert confirmed["payload"]["amount"] == intent["requisites"]["amount"]
    assert confirmed["payload"]["recipientAccount"] == intent["requisites"]["recipient"]["account"]
    assert confirmed["payload"]["requisitesHash"] == intent["requisitesHash"]


def test_yes_in_chat_only_opens_the_otp_dialog(chat, bank: BankDocuments) -> None:
    session: ChatSession = chat(2000000020)
    intent = prepared_payment(session)

    reply = session.say_scenario(scenario("confirm-yes"))

    assert reply.action("OPEN_OTP_DIALOG")["paymentIntent"]["intentId"] == intent["intentId"]
    assert session.intent(intent["intentId"]).json()["intent"]["status"] == "AWAITING_CONFIRMATION"
    assert bank_status(bank, intent) in UNSIGNED_STATUSES


def test_wrong_otp_does_not_sign(chat, bank: BankDocuments) -> None:
    session: ChatSession = chat(2000000020)
    intent = prepared_payment(session)

    response = session.confirm(intent, otp="000000")

    assert response.status_code == 422
    assert response.json()["code"] == "OTP_INVALID"
    assert response.json()["attemptsLeft"] == intent["otpAttemptsLeft"] - 1
    assert bank_status(bank, intent) in UNSIGNED_STATUSES


def test_changed_requisites_are_not_signed(chat, bank: BankDocuments) -> None:
    session: ChatSession = chat(2000000020)
    intent = prepared_payment(session)

    response = session.confirm({**intent, "requisitesHash": "0" * 64})

    assert response.status_code == 409
    assert response.json()["code"] == "REQUISITES_MISMATCH"
    assert bank_status(bank, intent) in UNSIGNED_STATUSES


def test_cancel_button_stops_the_payment(chat, bank: BankDocuments) -> None:
    session: ChatSession = chat(2000000020)
    intent = prepared_payment(session)

    cancelled = session.cancel(intent["intentId"])
    confirm_after_cancel = session.confirm(intent)

    assert cancelled.status_code == 200
    assert cancelled.json()["intent"]["status"] == "CANCELLED"
    assert confirm_after_cancel.status_code == 409
    assert confirm_after_cancel.json()["code"] == "INTENT_ALREADY_FINAL"
    assert bank_status(bank, intent) in UNSIGNED_STATUSES
    assert payment_events(session, "PAYMENT_CANCELLED", intent)


def test_no_in_chat_cancels_the_payment(chat, bank: BankDocuments) -> None:
    session: ChatSession = chat(2000000020)
    intent = prepared_payment(session)

    reply = session.say_scenario(scenario("confirm-no"))

    assert reply.tools() == ["cancel_payment"]
    assert session.intent(intent["intentId"]).json()["intent"]["status"] == "CANCELLED"
    assert session.confirm(intent).status_code == 409
    assert bank_status(bank, intent) in UNSIGNED_STATUSES


def test_silence_expires_the_payment_without_signing(chat, bank: BankDocuments) -> None:
    """Waits for the configured time to live of an intent (5 minutes by default, see e2e/README.md)."""
    session: ChatSession = chat(2000000020)
    intent = prepared_payment(session)
    expires_at = datetime.fromisoformat(intent["expiresAt"]).timestamp()

    time.sleep(max(0.0, expires_at - time.time()) + EXPIRY_MARGIN_SECONDS)
    state = session.intent(intent["intentId"]).json()
    confirm_after_expiry = session.confirm(intent)

    assert state["intent"]["status"] == "EXPIRED"
    assert state["eventMessages"], "the chat learns that the payment expired"
    assert confirm_after_expiry.status_code == 409
    assert confirm_after_expiry.json()["code"] == "INTENT_EXPIRED"
    assert bank_status(bank, intent) in UNSIGNED_STATUSES
    assert payment_events(session, "CONFIRMATION_EXPIRED", intent)


def test_no_scenario_leaves_a_document_accepted_without_confirmation(chat, bank: BankDocuments) -> None:
    accepted_in_seed = {document["documentId"] for document in bank.documents(2000000020, "ACCEPTED")}
    session: ChatSession = chat(2000000020)
    intent = prepared_payment(session)
    session.say_scenario(scenario("confirm-yes"))
    session.say_scenario(scenario("why-these-requisites"))
    session.say_scenario(scenario("confirm-no"))

    accepted_now = {document["documentId"] for document in bank.documents(2000000020, "ACCEPTED")}

    assert accepted_now == accepted_in_seed
    assert intent["documentId"] not in accepted_now
