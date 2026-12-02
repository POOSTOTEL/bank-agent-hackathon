"""The audit journal: structured events of the operations, visible only to the client they belong to."""

from support.scenarios import scenario
from support.stand import ChatSession


def test_journal_records_api_calls_results_and_the_draft_as_structured_events(chat) -> None:
    session: ChatSession = chat(2000000020)
    intent = session.say_scenario(scenario("repeat-last-payment")).intent()

    events = session.wait_for_audit(lambda items: any(e["type"] == "PAYMENT_DRAFT_PREPARED" for e in items))

    tool_calls = [e for e in events if e["type"] == "TOOL_CALL"]
    assert {e["payload"]["tool"] for e in tool_calls} == {"find_payments", "prepare_payment"}
    assert {e["payload"]["status"] for e in tool_calls} == {"SUCCEEDED"}
    bank_operations = {e["payload"]["operation"] for e in events if e["type"] == "BANK_API_CALL"}
    assert {"DOCUMENT_LIST", "DOCUMENT_CREATE", "DOCUMENT_FILL"} <= bank_operations
    draft = next(e for e in events if e["type"] == "PAYMENT_DRAFT_PREPARED")
    assert draft["payload"]["intentId"] == intent["intentId"]
    assert draft["payload"]["recipientUnp"] == intent["requisites"]["recipient"]["unp"]
    assert all(e["clientId"] == 2000000020 and e["chatId"] == session.chat_id for e in events)


def test_another_client_does_not_see_the_journal_of_a_chat(chat) -> None:
    owner: ChatSession = chat(2000000020)
    owner.say_scenario(scenario("balance-now"))
    owner.wait_for_audit(lambda items: any(e["type"] == "AGENT_REPLY" for e in items))
    stranger: ChatSession = chat(2000000021)

    seen_by_stranger = stranger.audit_events(chatId=owner.chat_id)

    assert seen_by_stranger == []
