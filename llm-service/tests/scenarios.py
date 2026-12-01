"""Reference scenarios of the contracts module and the comparison of a model step with their expectations."""

from datetime import date
from decimal import Decimal, InvalidOperation
from typing import Any

import yaml

from app.agent.calendar import CalendarPoints
from app.settings import REFERENCE_SCENARIOS_PATH
from app.stub.references import ReferenceResolver

_HISTORY_ROLES = {"USER": "USER", "AGENT": "ASSISTANT", "SYSTEM_EVENT": "SYSTEM_EVENT"}
PENDING_PAYMENT = {"intentId": "intent-reference", "expiresAt": "2026-12-01T12:05:00Z"}


def load_scenarios() -> list[dict[str, Any]]:
    return yaml.safe_load(REFERENCE_SCENARIOS_PATH.read_text(encoding="utf-8"))["scenarios"]


def scenario(scenario_id: str) -> dict[str, Any]:
    return next(item for item in load_scenarios() if item["id"] == scenario_id)


def first_step_request(item: dict[str, Any], today: date, tools: list[dict[str, Any]], **fields: Any) -> dict[str, Any]:
    """The step request a scenario describes: its history, the utterance and the pending payment condition."""
    history = [{"role": _HISTORY_ROLES[entry["role"]], "content": entry["text"]} for entry in item.get("history", [])]
    context: dict[str, Any] = {"currentDate": today.isoformat(), "language": "ru", "clientName": "ООО Ромашка-Тест"}
    if item.get("when", {}).get("pendingPayment"):
        context["pendingPayment"] = PENDING_PAYMENT
    messages = [*history, {"role": "USER", "content": item["utterance"]}]
    return {"messages": messages, "tools": tools, "context": context, **fields}


def _same_scalar(expected: object, actual: object) -> bool:
    if isinstance(expected, str) and isinstance(actual, str):
        if expected.strip().casefold() == actual.strip().casefold():
            return True
        try:
            return Decimal(expected) == Decimal(actual)
        except InvalidOperation:
            return False
    return expected == actual


def _argument_matches(expected: object, actual: object) -> bool:
    if isinstance(expected, dict) and set(expected) == {"contains"}:
        return isinstance(actual, str) and str(expected["contains"]).casefold() in actual.casefold()
    if isinstance(expected, dict) and set(expected) == {"anyOf"}:
        return any(_argument_matches(option, actual) for option in expected["anyOf"])
    if isinstance(expected, dict):
        return isinstance(actual, dict) and all(
            _argument_matches(value, actual.get(key)) for key, value in expected.items()
        )
    if isinstance(expected, list):
        return (
            isinstance(actual, list)
            and len(expected) == len(actual)
            and all(_argument_matches(item, other) for item, other in zip(expected, actual, strict=True))
        )
    return _same_scalar(expected, actual)


def _matches(expected: dict[str, Any], step: dict[str, Any], resolver: ReferenceResolver) -> bool:
    if "tool" in expected:
        calls = step["toolCalls"]
        arguments = resolver.resolve(expected.get("arguments", {}))
        return (
            bool(calls) and calls[0]["name"] == expected["tool"] and _argument_matches(arguments, calls[0]["arguments"])
        )
    final = step["final"]
    if final is None or final["kind"] != expected["final"]:
        return False
    named = " ".join(final["missing"]).casefold()
    return all(item.casefold() in named for item in expected.get("missing", []))


def matches_expected(item: dict[str, Any], step: dict[str, Any], today: date) -> bool:
    """True when the step is the scenario's expected first move or one of its alternatives."""
    resolver = ReferenceResolver(CalendarPoints(today), [])
    expected = item["expected"]
    options = [expected, *expected.get("alternatives", [])]
    return any(_matches(option, step, resolver) for option in options)
