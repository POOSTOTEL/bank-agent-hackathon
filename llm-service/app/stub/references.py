"""Placeholders of contracts/reference/scenarios.yaml: dates relative to today and values of earlier step results."""

import json
import re
from typing import Any

from app.agent.calendar import CalendarPoints

_PLACEHOLDER = re.compile(r"\$\{([^}]+)\}")
_RELATIVE_DAY = re.compile(r"today([+-])(\d+)d")
_PATH_PART = re.compile(r"([A-Za-z_][A-Za-z0-9_]*)|\[(\d+)\]")
_STEPS_ROOT = "steps"
_MISSING_VALUE_TEXT = "не указано"


class UnresolvedReferenceError(Exception):
    """A step result has no value at the referenced path: the tool failed or returned less than the chain expects."""


class ReferenceResolver:
    def __init__(self, calendar: CalendarPoints, step_results: list[dict[str, Any]]) -> None:
        self._calendar = calendar
        self._step_results = step_results

    def resolve(self, value: object) -> object:
        """A string that is one placeholder gets the referenced value with its type; inside a text it is rendered."""
        if isinstance(value, dict):
            return {key: self.resolve(item) for key, item in value.items()}
        if isinstance(value, list):
            return [self.resolve(item) for item in value]
        if not isinstance(value, str):
            return value
        whole = _PLACEHOLDER.fullmatch(value)
        if whole:
            return self._lookup(whole.group(1))
        return _PLACEHOLDER.sub(lambda match: self._as_text(self._lookup(match.group(1), allow_null=True)), value)

    def lookup_path(self, path: str) -> object:
        return self._step_value(path, allow_null=False)

    def _lookup(self, expression: str, allow_null: bool = False) -> object:
        if expression.startswith(_STEPS_ROOT):
            return self._step_value(expression, allow_null)
        return self._date(expression)

    def _date(self, expression: str) -> str:
        calendar = self._calendar
        fixed = {
            "today": calendar.today,
            "monthStart": calendar.month_start,
            "monthEnd": calendar.month_end,
            "prevMonthStart": calendar.prev_month_start,
            "prevMonthEnd": calendar.prev_month_end,
            "yearStart": calendar.year_start,
        }
        if expression in fixed:
            return fixed[expression].isoformat()
        relative = _RELATIVE_DAY.fullmatch(expression)
        if relative is None:
            raise ValueError(f"Unknown placeholder in the reference scenarios: ${{{expression}}}")
        days = int(relative.group(2))
        day = calendar.days_ahead(days) if relative.group(1) == "+" else calendar.days_ago(days)
        return day.isoformat()

    def _step_value(self, path: str, allow_null: bool) -> object:
        current: object = {_STEPS_ROOT: self._step_results}
        for name, index in _PATH_PART.findall(path):
            try:
                current = current[name] if name else current[int(index)]  # type: ignore[index]
            except (KeyError, IndexError, TypeError) as error:
                raise UnresolvedReferenceError(path) from error
        if current is None and not allow_null:
            raise UnresolvedReferenceError(path)
        return current

    @staticmethod
    def _as_text(value: object) -> str:
        if value is None:
            return _MISSING_VALUE_TEXT
        if isinstance(value, str):
            return value
        return json.dumps(value, ensure_ascii=False)
