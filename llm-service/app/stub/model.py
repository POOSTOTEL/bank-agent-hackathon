"""Deterministic stand-in for a model: replays the chains of contracts/reference/scenarios.yaml without a network.

A test double for end-to-end scenarios and model comparison, not product logic.
"""

import json
import re
from dataclasses import dataclass
from pathlib import Path
from typing import Any

import yaml

from app.agent.calendar import CalendarPoints
from app.agent.output import StepOutput
from app.schemas import (
    AgentStepRequest,
    Assumption,
    DataGap,
    FinalAnswer,
    FinalKind,
    LlmFact,
    LlmMessage,
    LlmRole,
    ToolCall,
)
from app.stub.references import ReferenceResolver, UnresolvedReferenceError

STUB_PROMPT_VERSION = "stub_scenarios_v1"

_TRAILING_PUNCTUATION = ".!?… "
_WORD = re.compile(r"[\w-]+")
_RESULT_PREVIEW_LENGTH = 400

_UNKNOWN_UTTERANCE_TEXT = (
    "Профиль stub воспроизводит только эталонные реплики из набора сценариев; этой реплики в наборе нет."
)
_UNKNOWN_UTTERANCE_GAP = DataGap(
    text="Реплика не входит в эталонный набор сценариев.", impact="Тестовый профиль не может на неё ответить."
)
_CAPABILITIES_TEXT = (
    "Я могу показать счета и остатки, найти платёж или контрагента, подготовить черновик платежа "
    "и оценить, хватит ли денег на предстоящие списания."
)
_CLARIFICATION_REASON = "Без этих данных действие выполнить нельзя."
_NOTHING_FOUND_TEXT = "По запросу ничего не нашлось."
_NOTHING_FOUND_GAP = "Инструмент не вернул данных."
_TOOL_FAILED_TEXT = "Не удалось выполнить запрос"
_TOOL_FAILED_IMPACT = "Ответ неполный: шаг не выполнен."
_DATA_RECEIVED_TEXT = "Запрос выполнен, данные получены."


@dataclass(frozen=True)
class _Scenario:
    utterance: str
    needs_pending_payment: bool
    chain: list[dict[str, Any]]


@dataclass(frozen=True)
class _Turn:
    utterance: str
    call_ids: list[str]
    results: list[dict[str, Any]]


def _normalized(utterance: str) -> str:
    return " ".join(utterance.casefold().split()).rstrip(_TRAILING_PUNCTUATION)


def _concrete_argument(matcher: object, utterance: str) -> object:
    """Turns an argument matcher of `expected` into a value that satisfies it."""
    if isinstance(matcher, dict) and set(matcher) == {"contains"}:
        fragment = str(matcher["contains"]).casefold()
        words = [word for word in _WORD.findall(utterance) if fragment in word.casefold()]
        return words[0] if words else matcher["contains"]
    if isinstance(matcher, dict) and set(matcher) == {"anyOf"}:
        return matcher["anyOf"][0]
    if isinstance(matcher, dict):
        return {key: _concrete_argument(item, utterance) for key, item in matcher.items()}
    if isinstance(matcher, list):
        return [_concrete_argument(item, utterance) for item in matcher]
    return matcher


def _first_step(expected: dict[str, Any], utterance: str) -> dict[str, Any]:
    """The step a scenario without `chain` implies: the expected tool call or a generic final answer."""
    if "tool" in expected:
        return {"tool": expected["tool"], "arguments": _concrete_argument(expected.get("arguments", {}), utterance)}
    missing = expected.get("missing", [])
    if expected["final"] == FinalKind.CLARIFICATION:
        text = f"Уточните, пожалуйста: {', '.join(missing)}." if missing else "Уточните, пожалуйста, запрос."
        return {"final": {"kind": "CLARIFICATION", "text": text, "missing": missing, "reason": _CLARIFICATION_REASON}}
    return {"final": {"kind": "ANSWER", "text": _CAPABILITIES_TEXT}}


def _parse_scenario(raw: dict[str, Any]) -> _Scenario:
    chain = raw.get("chain") or [_first_step(raw["expected"], raw["utterance"])]
    return _Scenario(
        utterance=_normalized(raw["utterance"]),
        needs_pending_payment=bool(raw.get("when", {}).get("pendingPayment", False)),
        chain=chain,
    )


def _tool_result(message: LlmMessage) -> dict[str, Any]:
    try:
        result = json.loads(message.content or "")
    except json.JSONDecodeError:
        return {}
    return result if isinstance(result, dict) else {}


def _current_turn(messages: list[LlmMessage]) -> _Turn | None:
    """The last user message and the tool results received after it."""
    user_positions = [index for index, message in enumerate(messages) if message.role is LlmRole.USER]
    if not user_positions:
        return None
    start = user_positions[-1]
    tool_messages = [message for message in messages[start + 1 :] if message.role is LlmRole.TOOL]
    return _Turn(
        utterance=messages[start].content or "",
        call_ids=[message.tool_call_id or "" for message in tool_messages],
        results=[_tool_result(message) for message in tool_messages],
    )


def _final(
    kind: FinalKind,
    text: str,
    facts: list[LlmFact] | None = None,
    assumptions: list[Assumption] | None = None,
    gaps: list[DataGap] | None = None,
    missing: list[str] | None = None,
    reason: str | None = None,
) -> StepOutput:
    answer = FinalAnswer(
        kind=kind,
        text=text,
        facts=facts or [],
        assumptions=assumptions or [],
        gaps=gaps or [],
        missing=missing or [],
        reason=reason,
    )
    return StepOutput(tool_calls=[], final=answer)


def _is_empty(data: object) -> bool:
    if not data:
        return True
    if isinstance(data, dict):
        lists = [value for value in data.values() if isinstance(value, list)]
        return bool(lists) and not any(lists)
    return False


def _final_from_result(turn: _Turn) -> StepOutput:
    """The answer when the chain cannot go on: says what the last tool returned instead of inventing data."""
    result = turn.results[-1]
    error = result.get("error")
    if isinstance(error, dict):
        message = str(error.get("message") or "инструмент вернул ошибку")
        advice = " Попробуйте повторить запрос позже." if error.get("retryable") else ""
        return _final(
            FinalKind.ANSWER,
            f"{_TOOL_FAILED_TEXT}: {message}{advice}",
            gaps=[DataGap(text=message, impact=_TOOL_FAILED_IMPACT)],
        )
    data = result.get("data")
    if _is_empty(data):
        suggestions = [item.get("text") for item in result.get("suggestions", []) if isinstance(item, dict)]
        advice = f" {suggestions[0]}" if suggestions and suggestions[0] else ""
        return _final(
            FinalKind.ANSWER, f"{_NOTHING_FOUND_TEXT}{advice}", gaps=[DataGap(text=_NOTHING_FOUND_GAP, impact=None)]
        )
    preview = json.dumps(data, ensure_ascii=False)[:_RESULT_PREVIEW_LENGTH]
    return _final(
        FinalKind.ANSWER,
        _DATA_RECEIVED_TEXT,
        facts=[LlmFact(text=f"Результат шага: {preview}", step_id=turn.call_ids[-1] or None)],
    )


def _assumption(item: object) -> Assumption:
    if isinstance(item, dict):
        return Assumption(text=str(item.get("text", "")), basis=item.get("basis"), caveat=item.get("caveat"))
    return Assumption(text=str(item), basis=None, caveat=None)


def _gap(item: object) -> DataGap:
    if isinstance(item, dict):
        return DataGap(text=str(item.get("text", "")), impact=item.get("impact"))
    return DataGap(text=str(item), impact=None)


def _copied_list(resolver: ReferenceResolver, path: str | None) -> list[Any]:
    if path is None:
        return []
    try:
        value = resolver.lookup_path(path)
    except UnresolvedReferenceError:
        return []
    return value if isinstance(value, list) else []


class StubModel:
    def __init__(self, scenarios: list[_Scenario]) -> None:
        self._scenarios = scenarios

    @classmethod
    def load(cls, scenarios_path: Path) -> "StubModel":
        document = yaml.safe_load(scenarios_path.read_text(encoding="utf-8"))
        return cls([_parse_scenario(raw) for raw in document["scenarios"]])

    def step(self, request: AgentStepRequest) -> StepOutput:
        last = request.messages[-1]
        if last.role is LlmRole.SYSTEM_EVENT:
            return _final(FinalKind.ANSWER, last.content or "")
        turn = _current_turn(request.messages)
        scenario = None if turn is None else self._match(turn.utterance, request.context.pending_payment is not None)
        if turn is None or scenario is None:
            return _final(FinalKind.ANSWER, _UNKNOWN_UTTERANCE_TEXT, gaps=[_UNKNOWN_UTTERANCE_GAP])
        position = len(turn.results)
        if position >= len(scenario.chain):
            return _final_from_result(turn)
        resolver = ReferenceResolver(CalendarPoints(request.context.current_date), turn.results)
        step = scenario.chain[position]
        try:
            if "tool" in step:
                arguments = resolver.resolve(step.get("arguments", {}))
                call = ToolCall(id=self._call_id(request.messages), name=step["tool"], arguments=arguments)
                return StepOutput(tool_calls=[call], final=None)
            return self._scripted_final(step["final"], resolver, turn)
        except UnresolvedReferenceError:
            return _final_from_result(turn)

    def _match(self, utterance: str, has_pending_payment: bool) -> _Scenario | None:
        """Scenarios may share a reply ("Да"): the one whose pending-payment condition holds wins."""
        candidates = [scenario for scenario in self._scenarios if scenario.utterance == _normalized(utterance)]
        exact = [scenario for scenario in candidates if scenario.needs_pending_payment == has_pending_payment]
        return next(iter(exact or candidates), None)

    @staticmethod
    def _call_id(messages: list[LlmMessage]) -> str:
        used = {call.id for message in messages for call in message.tool_calls}
        number = len(used) + 1
        while f"stub-call-{number}" in used:
            number += 1
        return f"stub-call-{number}"

    @staticmethod
    def _scripted_final(script: dict[str, Any], resolver: ReferenceResolver, turn: _Turn) -> StepOutput:
        facts = [
            LlmFact(
                text=str(resolver.resolve(fact["text"])),
                step_id=(turn.call_ids[fact["step"]] or None) if fact["step"] < len(turn.call_ids) else None,
            )
            for fact in script.get("facts", [])
        ]
        assumptions = [_assumption(item) for item in _copied_list(resolver, script.get("assumptionsFrom"))]
        gaps = [_gap(resolver.resolve(item)) for item in script.get("gaps", [])]
        gaps += [_gap(item) for item in _copied_list(resolver, script.get("gapsFrom"))]
        return _final(
            FinalKind(script["kind"]),
            str(resolver.resolve(script["text"])),
            facts=facts,
            assumptions=assumptions,
            gaps=gaps,
            missing=script.get("missing", []),
            reason=script.get("reason"),
        )
