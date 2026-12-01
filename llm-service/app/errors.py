"""Errors of the service and their rendering as RFC 9457 problems, in the shape the Java services use."""

import json
import logging
from enum import Enum
from http import HTTPStatus
from pathlib import Path
from typing import Any

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from opentelemetry import trace
from starlette.exceptions import HTTPException as StarletteHTTPException

log = logging.getLogger(__name__)

PROBLEM_MEDIA_TYPE = "application/problem+json"
DEFAULT_LANGUAGE = "ru"
_MESSAGES_DIR = Path(__file__).parent / "messages"
_JSON_SYNTAX_ERROR_TYPE = "json_invalid"
_SERVER_ERROR_THRESHOLD = 500


class ErrorCode(Enum):
    """Codes of contracts' LlmErrorCode and the common codes this service can answer with."""

    LLM_UNAVAILABLE = ("LLM_UNAVAILABLE", 503, True)
    LLM_INVALID_OUTPUT = ("LLM_INVALID_OUTPUT", 502, False)
    MODEL_PROFILE_NOT_FOUND = ("MODEL_PROFILE_NOT_FOUND", 404, False)
    SPEECH_NOT_RECOGNIZED = ("SPEECH_NOT_RECOGNIZED", 422, False)
    VALIDATION_FAILED = ("VALIDATION_FAILED", 422, False)
    MALFORMED_REQUEST = ("MALFORMED_REQUEST", 400, False)
    INTERNAL_ERROR = ("INTERNAL_ERROR", 500, False)

    def __init__(self, code: str, http_status: int, retryable: bool) -> None:
        self.code = code
        self.http_status = http_status
        self.retryable = retryable


class ApiError(Exception):
    """A failure the caller is told about; `params` fill the placeholders of the localized text."""

    def __init__(self, code: ErrorCode, reason: str, **params: str) -> None:
        super().__init__(f"{code.code}: {reason}")
        self.code = code
        self.reason = reason
        self.params = params


def _load_messages() -> dict[str, dict[str, str]]:
    return {
        language: json.loads((_MESSAGES_DIR / f"errors_{language}.json").read_text(encoding="utf-8"))
        for language in ("ru", "en")
    }


_MESSAGES = _load_messages()


def _language(request: Request) -> str:
    """First supported language of Accept-Language; quality values are ignored: clients send a single language."""
    header = request.headers.get("accept-language", "")
    for part in header.split(","):
        tag = part.split(";")[0].strip().lower()[:2]
        if tag in _MESSAGES:
            return tag
    return DEFAULT_LANGUAGE


def _current_trace_id() -> str | None:
    context = trace.get_current_span().get_span_context()
    return f"{context.trace_id:032x}" if context.is_valid else None


def _problem(
    request: Request,
    code: ErrorCode,
    status: int,
    params: dict[str, str] | None = None,
    extensions: dict[str, Any] | None = None,
) -> JSONResponse:
    detail = _MESSAGES[_language(request)][code.code].format(**(params or {}))
    body: dict[str, Any] = {
        "type": "about:blank",
        "title": HTTPStatus(status).phrase,
        "status": status,
        "detail": detail,
        "instance": request.url.path,
        "code": code.code,
        "retryable": code.retryable,
        "traceId": _current_trace_id(),
    }
    body.update(extensions or {})
    return JSONResponse(body, status_code=status, media_type=PROBLEM_MEDIA_TYPE)


async def _handle_api_error(request: Request, error: ApiError) -> JSONResponse:
    if error.code.http_status >= _SERVER_ERROR_THRESHOLD:
        log.warning("Request %s %s failed: %s", request.method, request.url.path, error)
    else:
        log.info("Request %s %s rejected: %s", request.method, request.url.path, error)
    return _problem(request, error.code, error.code.http_status, error.params)


async def _handle_validation_error(request: Request, error: RequestValidationError) -> JSONResponse:
    errors = error.errors()
    if any(item["type"] == _JSON_SYNTAX_ERROR_TYPE for item in errors):
        return _problem(request, ErrorCode.MALFORMED_REQUEST, ErrorCode.MALFORMED_REQUEST.http_status)
    violations = [{"field": ".".join(str(part) for part in item["loc"][1:]), "message": item["msg"]} for item in errors]
    return _problem(
        request,
        ErrorCode.VALIDATION_FAILED,
        ErrorCode.VALIDATION_FAILED.http_status,
        extensions={"violations": violations},
    )


async def _handle_http_exception(request: Request, error: StarletteHTTPException) -> JSONResponse:
    """Framework errors (unknown path, wrong method): the status is the framework's, the text is ours."""
    code = ErrorCode.INTERNAL_ERROR if error.status_code >= _SERVER_ERROR_THRESHOLD else ErrorCode.MALFORMED_REQUEST
    return _problem(request, code, error.status_code)


async def _handle_unexpected(request: Request, error: Exception) -> JSONResponse:
    log.error("Unexpected failure while handling %s %s", request.method, request.url.path, exc_info=error)
    return _problem(request, ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.http_status)


def install_error_handlers(app: FastAPI) -> None:
    app.add_exception_handler(ApiError, _handle_api_error)  # type: ignore[arg-type]
    app.add_exception_handler(RequestValidationError, _handle_validation_error)  # type: ignore[arg-type]
    app.add_exception_handler(StarletteHTTPException, _handle_http_exception)  # type: ignore[arg-type]
    app.add_exception_handler(Exception, _handle_unexpected)
