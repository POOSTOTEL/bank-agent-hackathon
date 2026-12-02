"""Prompt files of app/prompts and the system message assembled from them."""

import json
from dataclasses import dataclass
from pathlib import Path

from app.agent.calendar import CalendarPoints
from app.schemas import StepContext, ToolDefinition, ToolMode

PROMPTS_DIR = Path(__file__).resolve().parent.parent / "prompts"
AGENT_PROMPT_VERSION = "agent_system_v2"

_WEEKDAYS = ("понедельник", "вторник", "среда", "четверг", "пятница", "суббота", "воскресенье")
_NO_PENDING_PAYMENT = "Платежа, ожидающего подтверждения, в этом чате нет."
# The intent id and the deadline are not shown: the tools find the intent by the chat, and the model
# would only copy a UUID and a UTC timestamp into the answer.
_PENDING_PAYMENT = "В этом чате есть платёж, ожидающий подтверждения."


def _read(name: str) -> str:
    return (PROMPTS_DIR / f"{name}.md").read_text(encoding="utf-8").strip()


def _fill(template: str, values: dict[str, str]) -> str:
    for name, value in values.items():
        template = template.replace("{{" + name + "}}", value)
    return template


@dataclass(frozen=True)
class PromptLibrary:
    system: str
    native_protocol: str
    json_protocol: str
    context: str
    repair: str
    version: str = AGENT_PROMPT_VERSION

    @classmethod
    def load(cls) -> "PromptLibrary":
        return cls(
            system=_read(AGENT_PROMPT_VERSION),
            native_protocol=_read("agent_protocol_native_v1"),
            json_protocol=_read("agent_protocol_json_v1"),
            context=_read("agent_context_v1"),
            repair=_read("agent_repair_v1"),
        )

    def system_message(self, context: StepContext, tools: list[ToolDefinition], tool_mode: ToolMode) -> str:
        if tool_mode is ToolMode.NATIVE:
            protocol = self.native_protocol
        else:
            protocol = _fill(self.json_protocol, {"TOOLS": _tool_catalog(tools)})
        return "\n\n".join((self.system, protocol, self._context_block(context)))

    def repair_message(self, problems: list[str]) -> str:
        return _fill(self.repair, {"PROBLEMS": "\n".join(f"- {problem}" for problem in problems)})

    def _context_block(self, context: StepContext) -> str:
        calendar = CalendarPoints(context.current_date)
        values = {
            "TODAY": calendar.today.isoformat(),
            "WEEKDAY": _WEEKDAYS[calendar.today.weekday()],
            "YESTERDAY": calendar.days_ago(1).isoformat(),
            "DAYS_AGO_7": calendar.days_ago(7).isoformat(),
            "DAYS_AGO_30": calendar.days_ago(30).isoformat(),
            "DAYS_AGO_90": calendar.days_ago(90).isoformat(),
            "MONTH_START": calendar.month_start.isoformat(),
            "MONTH_END": calendar.month_end.isoformat(),
            "PREV_MONTH_START": calendar.prev_month_start.isoformat(),
            "PREV_MONTH_END": calendar.prev_month_end.isoformat(),
            "YEAR_START": calendar.year_start.isoformat(),
            "LANGUAGE": context.language,
            "CLIENT_NAME": context.client_name,
            "GLOSSARY": _glossary_line(context),
            "PENDING_PAYMENT": _NO_PENDING_PAYMENT if context.pending_payment is None else _PENDING_PAYMENT,
        }
        return _fill(self.context, values)


def _glossary_line(context: StepContext) -> str:
    if not context.glossary_hints:
        return "Подсказок словаря к последнему сообщению нет."
    hints = "; ".join(f"«{hint.term}» - {hint.canonical}" for hint in context.glossary_hints)
    return f"Словарь к последнему сообщению пользователя (жаргон - термин): {hints}."


def _tool_catalog(tools: list[ToolDefinition]) -> str:
    if not tools:
        return "Инструментов в этом запросе нет: дай финальный ответ."
    return "\n".join(
        json.dumps(tool.model_dump(by_alias=True), ensure_ascii=False, separators=(",", ":")) for tool in tools
    )
