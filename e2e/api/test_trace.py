"""One trace per request: every service that took part writes its audit events with the same traceId."""

from support.scenarios import scenario
from support.stand import ChatSession, Json

TURN_SERVICES = {"chat-facade", "agent-processor", "payment-processor", "bank-adapter"}
CONFIRMATION_SERVICES = {"payment-processor", "bank-adapter"}


def test_a_turn_has_one_trace_across_all_services(chat) -> None:
    session: ChatSession = chat(2000000020)
    reply = session.say_scenario(scenario("repeat-last-payment"))
    turn_id = reply.agent["turnId"]

    events = session.wait_for_audit(
        lambda items: {e["service"] for e in items if e["turnId"] == turn_id} >= TURN_SERVICES
    )

    of_turn = [e for e in events if e["turnId"] == turn_id]
    assert {e["service"] for e in of_turn} >= TURN_SERVICES
    assert {e["type"] for e in of_turn} >= {"LLM_CALL", "TOOL_CALL", "BANK_API_CALL", "PAYMENT_DRAFT_PREPARED"}
    trace_ids = {e["traceId"] for e in of_turn}
    assert len(trace_ids) == 1, sorted((e["service"], e["type"], e["traceId"]) for e in of_turn)
    assert None not in trace_ids


def test_a_confirmation_has_one_trace_from_payment_to_bank(chat) -> None:
    session: ChatSession = chat(2000000020)
    intent: Json = session.say_scenario(scenario("repeat-last-payment")).intent()
    session.confirm(intent)

    def confirmation_trace(items: list[Json]) -> list[Json]:
        confirmed = [e for e in items if e["type"] == "PAYMENT_CONFIRMED"]
        if not confirmed:
            return []
        return [e for e in items if e["traceId"] == confirmed[0]["traceId"]]

    events = session.wait_for_audit(
        lambda items: {e["service"] for e in confirmation_trace(items)} >= CONFIRMATION_SERVICES
    )

    traced = confirmation_trace(events)
    assert {e["service"] for e in traced} >= CONFIRMATION_SERVICES
    assert any(e["type"] == "BANK_API_CALL" and e["payload"]["operation"] == "DOCUMENT_SIGN" for e in traced)
