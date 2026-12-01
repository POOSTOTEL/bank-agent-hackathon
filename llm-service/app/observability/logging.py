"""JSON logs on stdout with the trace and request identifiers in every record."""

import json
import logging
import sys
from datetime import UTC, datetime

from opentelemetry import trace

from app.observability.context import current_request_context

REDACTED = "***"


class JsonLogFormatter(logging.Formatter):
    """Renders a record as one JSON line and masks the configured secrets wherever they appear."""

    def __init__(self, secrets: list[str]) -> None:
        super().__init__()
        self._secrets = [secret for secret in secrets if secret]

    def format(self, record: logging.LogRecord) -> str:
        entry: dict[str, object] = {
            "timestamp": datetime.fromtimestamp(record.created, UTC).isoformat(timespec="milliseconds"),
            "level": record.levelname,
            "logger": record.name,
            "message": record.getMessage(),
        }
        span_context = trace.get_current_span().get_span_context()
        if span_context.is_valid:
            entry["traceId"] = f"{span_context.trace_id:032x}"
            entry["spanId"] = f"{span_context.span_id:016x}"
        entry.update(current_request_context())
        if record.exc_info:
            entry["stackTrace"] = self.formatException(record.exc_info)
        line = json.dumps(entry, ensure_ascii=False)
        for secret in self._secrets:
            line = line.replace(secret, REDACTED)
        return line


class _ServiceLogHandler(logging.StreamHandler):  # type: ignore[type-arg]
    """Marks the handler installed by this module, so that configuring twice does not duplicate the output."""


def configure_logging(secrets: list[str]) -> None:
    root = logging.getLogger()
    for installed in [handler for handler in root.handlers if isinstance(handler, _ServiceLogHandler)]:
        root.removeHandler(installed)
    handler = _ServiceLogHandler(sys.stdout)
    handler.setFormatter(JsonLogFormatter(secrets))
    root.addHandler(handler)
    root.setLevel(logging.INFO)
