"""Turns the contract's conversation into chat messages of an OpenAI-compatible API."""

import json
from typing import Any

from app.schemas import LlmMessage, LlmRole, ToolCall, ToolDefinition, ToolMode

SYSTEM_EVENT_MARK = "[Событие системы]"
TOOL_RESULT_MARK = "[Результат инструмента]"

ChatMessage = dict[str, Any]


def _json(value: object) -> str:
    return json.dumps(value, ensure_ascii=False, separators=(",", ":"))


def _tool_result(message: LlmMessage) -> str:
    """Wraps the result with its step id, so that the model can refer to the step in the facts."""
    content = message.content or ""
    try:
        result: object = json.loads(content)
    except json.JSONDecodeError:
        result = content
    return _json({"stepId": message.tool_call_id, "result": result})


def _native_tool_call(call: ToolCall) -> dict[str, Any]:
    return {"id": call.id, "type": "function", "function": {"name": call.name, "arguments": _json(call.arguments)}}


def _to_native(message: LlmMessage) -> ChatMessage:
    match message.role:
        case LlmRole.USER:
            return {"role": "user", "content": message.content or ""}
        case LlmRole.SYSTEM_EVENT:
            return {"role": "user", "content": f"{SYSTEM_EVENT_MARK} {message.content or ''}"}
        case LlmRole.TOOL:
            return {"role": "tool", "tool_call_id": message.tool_call_id or "", "content": _tool_result(message)}
        case LlmRole.ASSISTANT:
            if not message.tool_calls:
                return {"role": "assistant", "content": message.content or ""}
            return {
                "role": "assistant",
                "content": message.content,
                "tool_calls": [_native_tool_call(call) for call in message.tool_calls],
            }


def _to_json_protocol(message: LlmMessage) -> ChatMessage:
    match message.role:
        case LlmRole.USER:
            return {"role": "user", "content": message.content or ""}
        case LlmRole.SYSTEM_EVENT:
            return {"role": "user", "content": f"{SYSTEM_EVENT_MARK} {message.content or ''}"}
        case LlmRole.TOOL:
            return {"role": "user", "content": f"{TOOL_RESULT_MARK} {_tool_result(message)}"}
        case LlmRole.ASSISTANT:
            if not message.tool_calls:
                return {"role": "assistant", "content": message.content or ""}
            calls = [call.model_dump(by_alias=True) for call in message.tool_calls]
            return {"role": "assistant", "content": _json({"toolCalls": calls})}


def chat_messages(system_message: str, messages: list[LlmMessage], tool_mode: ToolMode) -> list[ChatMessage]:
    convert = _to_native if tool_mode is ToolMode.NATIVE else _to_json_protocol
    return [{"role": "system", "content": system_message}, *(convert(message) for message in messages)]


def native_tools(tools: list[ToolDefinition]) -> list[dict[str, Any]]:
    return [
        {
            "type": "function",
            "function": {"name": tool.name, "description": tool.description, "parameters": tool.parameters},
        }
        for tool in tools
    ]
