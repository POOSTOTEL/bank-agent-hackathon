"""Parses what the model returned into tool calls or a final answer and checks it against the schemas."""

import json
import re
from collections.abc import Callable
from dataclasses import dataclass
from typing import Annotated, Any

from jsonschema import Draft202012Validator
from pydantic import BaseModel, BeforeValidator, ConfigDict, StringConstraints, ValidationError
from pydantic.alias_generators import to_camel

from app.providers.chat import ChatCompletion
from app.schemas import Assumption, DataGap, FinalAnswer, FinalKind, LlmFact, ToolCall, ToolDefinition

# Reasoning models put their thoughts into the content before the answer.
_THINK_BLOCK = re.compile(r"<think>.*?</think>", re.DOTALL)


class InvalidOutputError(Exception):
    """The model's output breaks the protocol; `problems` are worded for the repair request."""

    def __init__(self, problems: list[str]) -> None:
        super().__init__("; ".join(problems))
        self.problems = problems


@dataclass(frozen=True)
class StepOutput:
    tool_calls: list[ToolCall]
    final: FinalAnswer | None


def _text_object(value: object) -> object:
    """Models often give a list item as a bare string where an object with `text` is expected."""
    return {"text": value} if isinstance(value, str) else value


def _list_of_objects(value: object) -> object:
    if value is None:
        return []
    return [_text_object(item) for item in value] if isinstance(value, list) else value


def _upper(value: object) -> object:
    return value.upper() if isinstance(value, str) else value


class _Draft(BaseModel):
    model_config = ConfigDict(alias_generator=to_camel, populate_by_name=True)


class _FactDraft(_Draft):
    text: str
    step_id: str | None = None


class _AssumptionDraft(_Draft):
    text: str
    basis: str | None = None
    caveat: str | None = None


class _GapDraft(_Draft):
    text: str
    impact: str | None = None


class _FinalDraft(_Draft):
    """The final answer as models write it: optional members may be absent or null."""

    kind: Annotated[FinalKind, BeforeValidator(_upper)]
    text: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1)]
    facts: Annotated[list[_FactDraft], BeforeValidator(_list_of_objects)] = []
    assumptions: Annotated[list[_AssumptionDraft], BeforeValidator(_list_of_objects)] = []
    gaps: Annotated[list[_GapDraft], BeforeValidator(_list_of_objects)] = []
    missing: Annotated[list[str], BeforeValidator(lambda value: [] if value is None else value)] = []
    reason: str | None = None

    def to_final(self) -> FinalAnswer:
        return FinalAnswer(
            kind=self.kind,
            text=self.text,
            facts=[LlmFact(text=fact.text, step_id=fact.step_id) for fact in self.facts],
            assumptions=[Assumption(text=item.text, basis=item.basis, caveat=item.caveat) for item in self.assumptions],
            gaps=[DataGap(text=gap.text, impact=gap.impact) for gap in self.gaps],
            missing=self.missing,
            reason=self.reason,
        )


def extract_json_object(text: str) -> dict[str, Any]:
    """The first JSON object of the text; Markdown fences and words around it are tolerated."""
    cleaned = _THINK_BLOCK.sub("", text)
    start = cleaned.find("{")
    if start < 0:
        raise InvalidOutputError(["the reply contains no JSON object"])
    try:
        value, _ = json.JSONDecoder().raw_decode(cleaned, start)
    except json.JSONDecodeError as error:
        raise InvalidOutputError([f"the reply is not valid JSON: {error.msg} at position {error.pos}"]) from error
    if not isinstance(value, dict):
        raise InvalidOutputError(["the reply must be a JSON object"])
    return value


class OutputParser:
    def __init__(self, tools: list[ToolDefinition], used_call_ids: set[str], new_call_id: Callable[[], str]) -> None:
        self._tools = {tool.name: tool for tool in tools}
        self._used_call_ids = set(used_call_ids)
        self._new_call_id = new_call_id

    def parse(self, completion: ChatCompletion) -> StepOutput:
        if completion.tool_calls:
            calls = [
                (call.id, call.name, self._decoded_arguments(call.name, call.arguments))
                for call in completion.tool_calls
            ]
            return StepOutput(tool_calls=self._checked_calls(calls), final=None)
        if not (completion.content or "").strip():
            raise InvalidOutputError(["the reply is empty: neither a tool call nor a final answer"])
        reply = extract_json_object(completion.content or "")
        if "toolCalls" in reply:
            return StepOutput(tool_calls=self._checked_calls(self._text_calls(reply["toolCalls"])), final=None)
        return StepOutput(tool_calls=[], final=self._final(reply))

    @staticmethod
    def _decoded_arguments(tool_name: str, arguments: str) -> object:
        if not arguments.strip():
            return {}
        try:
            return json.loads(arguments)
        except json.JSONDecodeError as error:
            raise InvalidOutputError([f"tool '{tool_name}': arguments are not valid JSON: {error.msg}"]) from error

    @staticmethod
    def _text_calls(value: object) -> list[tuple[str, object, object]]:
        if not isinstance(value, list) or not value:
            raise InvalidOutputError(["'toolCalls' must be a non-empty list of {name, arguments} objects"])
        calls = []
        for item in value:
            if not isinstance(item, dict):
                raise InvalidOutputError(["every item of 'toolCalls' must be an object with 'name' and 'arguments'"])
            calls.append(("", item.get("name"), item.get("arguments", {})))
        return calls

    def _checked_calls(self, calls: list[tuple[str, object, object]]) -> list[ToolCall]:
        problems: list[str] = []
        checked: list[ToolCall] = []
        for provider_id, name, arguments in calls:
            tool = self._tools.get(name) if isinstance(name, str) else None
            if tool is None:
                problems.append(f"unknown tool '{name}'; available tools: {', '.join(self._tools) or 'none'}")
                continue
            if not isinstance(arguments, dict):
                problems.append(f"tool '{tool.name}': arguments must be a JSON object")
                continue
            accepted, argument_problems = self._checked_arguments(tool, arguments)
            problems.extend(argument_problems)
            checked.append(ToolCall(id=self._call_id(provider_id), name=tool.name, arguments=accepted))
        if problems:
            raise InvalidOutputError(problems)
        return checked

    @staticmethod
    def _checked_arguments(tool: ToolDefinition, arguments: dict[str, Any]) -> tuple[dict[str, Any], list[str]]:
        validator = Draft202012Validator(tool.parameters)
        errors = list(validator.iter_errors(arguments))
        if not errors:
            return arguments, []
        # An explicit null for an optional parameter means the same as leaving it out.
        without_nulls = {name: value for name, value in arguments.items() if value is not None}
        if len(without_nulls) != len(arguments) and validator.is_valid(without_nulls):
            return without_nulls, []
        problems = [
            f"tool '{tool.name}', argument '{'.'.join(str(part) for part in error.absolute_path) or '(root)'}': "
            f"{error.message}"
            for error in errors
        ]
        return arguments, problems

    def _call_id(self, provider_id: str) -> str:
        """Keeps the provider's id while it is unique within the conversation: facts refer to steps by it."""
        call_id = provider_id
        while not call_id or call_id in self._used_call_ids:
            call_id = self._new_call_id()
        self._used_call_ids.add(call_id)
        return call_id

    @staticmethod
    def _final(reply: dict[str, Any]) -> FinalAnswer:
        candidate = reply["final"] if isinstance(reply.get("final"), dict) and "kind" not in reply else reply
        try:
            return _FinalDraft.model_validate(candidate).to_final()
        except ValidationError as error:
            problems = [
                f"final answer, '{'.'.join(str(part) for part in item['loc'])}': {item['msg']}"
                for item in error.errors()
            ]
            raise InvalidOutputError(problems) from error
