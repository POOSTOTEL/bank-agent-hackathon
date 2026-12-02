"""JSON logs on stdout and OTLP log records, both with the trace and request identifiers in every record."""

import json
import logging
import sys
from datetime import UTC, datetime

from opentelemetry import trace
from opentelemetry._logs import LoggerProvider, LogRecord, SeverityNumber

from app.observability.context import current_request_context

REDACTED = "***"

# Python level -> OTLP severity, as in the log data model of the OpenTelemetry specification.
_SEVERITIES = {
    logging.DEBUG: ("DEBUG", SeverityNumber.DEBUG),
    logging.INFO: ("INFO", SeverityNumber.INFO),
    logging.WARNING: ("WARN", SeverityNumber.WARN),
    logging.ERROR: ("ERROR", SeverityNumber.ERROR),
    logging.CRITICAL: ("FATAL", SeverityNumber.FATAL),
}
# A failed export is logged by the SDK; exporting that record would fail and be logged again.
_EXPORTER_LOGGER_PREFIX = "opentelemetry."


class SecretMasker:
    def __init__(self, secrets: list[str]) -> None:
        self._secrets = [secret for secret in secrets if secret]

    def mask(self, text: str) -> str:
        for secret in self._secrets:
            text = text.replace(secret, REDACTED)
        return text


def _trace_identifiers() -> dict[str, str]:
    span_context = trace.get_current_span().get_span_context()
    if not span_context.is_valid:
        return {}
    return {"traceId": f"{span_context.trace_id:032x}", "spanId": f"{span_context.span_id:016x}"}


class JsonLogFormatter(logging.Formatter):
    """Renders a record as one JSON line and masks the configured secrets wherever they appear."""

    def __init__(self, secrets: list[str]) -> None:
        super().__init__()
        self._masker = SecretMasker(secrets)

    def format(self, record: logging.LogRecord) -> str:
        entry: dict[str, object] = {
            "timestamp": datetime.fromtimestamp(record.created, UTC).isoformat(timespec="milliseconds"),
            "level": record.levelname,
            "logger": record.name,
            "message": record.getMessage(),
        }
        entry.update(_trace_identifiers())
        entry.update(current_request_context())
        if record.exc_info:
            entry["stackTrace"] = self.formatException(record.exc_info)
        return self._masker.mask(json.dumps(entry, ensure_ascii=False))


class OtlpLogHandler(logging.Handler):
    """Sends records to the OpenTelemetry log pipeline (Loki on the stand) with the same fields as the JSON line."""

    def __init__(self, logger_provider: LoggerProvider, secrets: list[str]) -> None:
        super().__init__()
        self._logger_provider = logger_provider
        self._masker = SecretMasker(secrets)

    def emit(self, record: logging.LogRecord) -> None:
        if record.name.startswith(_EXPORTER_LOGGER_PREFIX):
            return
        attributes: dict[str, str] = {"logger": record.name, **_trace_identifiers(), **current_request_context()}
        if record.exc_info:
            attributes["exception.stacktrace"] = self._masker.mask(logging.Formatter().formatException(record.exc_info))
        severity_text, severity_number = _SEVERITIES.get(record.levelno, (record.levelname, SeverityNumber.UNSPECIFIED))
        self._logger_provider.get_logger(record.name).emit(
            LogRecord(
                timestamp=int(record.created * 1e9),
                severity_text=severity_text,
                severity_number=severity_number,
                body=self._masker.mask(record.getMessage()),
                attributes=attributes,
            )
        )


class _ServiceLogHandler(logging.StreamHandler):  # type: ignore[type-arg]
    """Marks the handler installed by this module, so that configuring twice does not duplicate the output."""


class _ServiceOtlpLogHandler(OtlpLogHandler):
    """Marks the OTLP handler installed by this module, for the same reason."""


def configure_logging(secrets: list[str], logger_provider: LoggerProvider) -> None:
    root = logging.getLogger()
    for installed in [h for h in root.handlers if isinstance(h, _ServiceLogHandler | _ServiceOtlpLogHandler)]:
        root.removeHandler(installed)
    handler = _ServiceLogHandler(sys.stdout)
    handler.setFormatter(JsonLogFormatter(secrets))
    root.addHandler(handler)
    root.addHandler(_ServiceOtlpLogHandler(logger_provider, secrets))
    root.setLevel(logging.INFO)
