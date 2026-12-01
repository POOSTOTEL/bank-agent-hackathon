import itertools

import pytest

from app.agent.output import InvalidOutputError, OutputParser, extract_json_object
from app.providers.chat import ChatCompletion, ProviderToolCall
from app.schemas import FinalKind, ToolDefinition
from tests.conftest import TOOLS


def parser(used_call_ids: set[str] | None = None) -> OutputParser:
    counter = itertools.count(1)
    tools = [ToolDefinition.model_validate(tool) for tool in TOOLS]
    return OutputParser(tools, used_call_ids or set(), lambda: f"generated_{next(counter)}")


def completion(content: str | None = None, calls: list[ProviderToolCall] | None = None) -> ChatCompletion:
    return ChatCompletion(content=content, tool_calls=calls or [], prompt_tokens=0, completion_tokens=0, raw="{}")


def test_extracts_the_object_after_reasoning_and_inside_a_fence() -> None:
    text = '<think>{"kind": "ignored"}</think>Вот ответ:\n```json\n{"kind": "ANSWER", "text": "Да"}\n```'

    assert extract_json_object(text) == {"kind": "ANSWER", "text": "Да"}


@pytest.mark.parametrize(
    ("text", "problem"),
    [
        ("Просто текст", "the reply contains no JSON object"),
        ('{"kind": "ANSWER", "text": ', "the reply is not valid JSON"),
    ],
)
def test_rejects_text_without_a_complete_json_object(text: str, problem: str) -> None:
    with pytest.raises(InvalidOutputError) as rejected:
        extract_json_object(text)

    assert problem in rejected.value.problems[0]


def test_tool_calls_win_over_text_content() -> None:
    output = parser().parse(completion("Сейчас поищу", [ProviderToolCall("call_1", "find_payments", "")]))

    assert [(call.id, call.name, call.arguments) for call in output.tool_calls] == [("call_1", "find_payments", {})]
    assert output.final is None


def test_drops_null_arguments_the_schema_does_not_allow() -> None:
    call = ProviderToolCall("call_1", "find_payments", '{"counterparty": "Альфа", "dateFrom": null, "limit": null}')

    output = parser().parse(completion(calls=[call]))

    assert output.tool_calls[0].arguments == {"counterparty": "Альфа"}


def test_keeps_reporting_other_errors_when_nulls_are_not_the_only_problem() -> None:
    call = ProviderToolCall("call_1", "find_payments", '{"dateFrom": null, "limit": 0}')

    with pytest.raises(InvalidOutputError) as rejected:
        parser().parse(completion(calls=[call]))

    assert any("argument 'limit': 0 is less than the minimum of 1" in problem for problem in rejected.value.problems)


def test_rejects_an_amount_given_as_a_number() -> None:
    call = ProviderToolCall("call_1", "prepare_payment", '{"basedOnDocumentId": 7, "amount": 2000}')

    with pytest.raises(InvalidOutputError) as rejected:
        parser().parse(completion(calls=[call]))

    assert rejected.value.problems == ["tool 'prepare_payment', argument 'amount': 2000 is not of type 'string'"]


def test_rejects_arguments_that_are_not_json_or_not_an_object() -> None:
    with pytest.raises(InvalidOutputError) as broken:
        parser().parse(completion(calls=[ProviderToolCall("call_1", "find_payments", '{"limit": ')]))
    with pytest.raises(InvalidOutputError) as not_object:
        parser().parse(completion(calls=[ProviderToolCall("call_1", "find_payments", "[1, 2]")]))

    assert "arguments are not valid JSON" in broken.value.problems[0]
    assert not_object.value.problems == ["tool 'find_payments': arguments must be a JSON object"]


def test_replaces_a_missing_or_repeated_provider_call_id() -> None:
    calls = [
        ProviderToolCall("", "find_payments", "{}"),
        ProviderToolCall("call_seen", "find_payments", "{}"),
        ProviderToolCall("call_new", "find_payments", "{}"),
        ProviderToolCall("call_new", "find_payments", "{}"),
    ]

    output = parser(used_call_ids={"call_seen", "generated_1"}).parse(completion(calls=calls))

    assert [call.id for call in output.tool_calls] == ["generated_2", "generated_3", "call_new", "generated_4"]


def test_rejects_an_empty_reply() -> None:
    with pytest.raises(InvalidOutputError) as rejected:
        parser().parse(completion("  \n"))

    assert rejected.value.problems == ["the reply is empty: neither a tool call nor a final answer"]


def test_rejects_an_empty_tool_call_list_in_text() -> None:
    with pytest.raises(InvalidOutputError) as rejected:
        parser().parse(completion('{"toolCalls": []}'))

    assert rejected.value.problems == ["'toolCalls' must be a non-empty list of {name, arguments} objects"]


def test_unwraps_a_final_answer_nested_under_final_and_bare_string_items() -> None:
    content = (
        '{"final": {"kind": "answer", "text": " Хватит. ",'
        ' "facts": [{"text": "Остаток 100.00 BYN", "stepId": "call_1"}],'
        ' "assumptions": ["Аренда повторится"], "gaps": null, "missing": null}}'
    )

    final = parser().parse(completion(content)).final

    assert final is not None
    assert (final.kind, final.text) == (FinalKind.ANSWER, "Хватит.")
    assert [(fact.text, fact.step_id) for fact in final.facts] == [("Остаток 100.00 BYN", "call_1")]
    assert [(item.text, item.basis, item.caveat) for item in final.assumptions] == [("Аренда повторится", None, None)]
    assert final.gaps == []
    assert final.missing == []
    assert final.reason is None


@pytest.mark.parametrize(
    ("content", "problem"),
    [
        ('{"kind": "MAYBE", "text": "Да"}', "final answer, 'kind'"),
        ('{"kind": "ANSWER", "text": "  "}', "final answer, 'text'"),
        ('{"kind": "ANSWER"}', "final answer, 'text'"),
        ('{"kind": "ANSWER", "text": "Да", "facts": [{"stepId": "call_1"}]}', "final answer, 'facts.0.text'"),
    ],
)
def test_rejects_a_final_answer_off_the_schema(content: str, problem: str) -> None:
    with pytest.raises(InvalidOutputError) as rejected:
        parser().parse(completion(content))

    assert rejected.value.problems[0].startswith(problem)
