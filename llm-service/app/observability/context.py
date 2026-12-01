"""Cross-cutting identifiers of the current request (docs/architecture.md, section 6.3) and the access log."""

import logging
import time
from contextvars import ContextVar

from starlette.datastructures import Headers
from starlette.types import ASGIApp, Message, Receive, Scope, Send

log = logging.getLogger(__name__)

# Log field name -> header that carries it; the names repeat the MDC keys of the Java services.
CONTEXT_HEADERS = {
    "requestId": "x-request-id",
    "clientId": "x-client-id",
    "userId": "x-user-id",
    "chatId": "x-chat-id",
    "turnId": "x-turn-id",
}

_request_context: ContextVar[dict[str, str] | None] = ContextVar("request_context", default=None)

HEALTH_PATH = "/health"
_SERVER_ERROR_THRESHOLD = 500


def current_request_context() -> dict[str, str]:
    return _request_context.get() or {}


class RequestContextMiddleware:
    """Exposes the identifiers to every log record of the request and logs its completion."""

    def __init__(self, app: ASGIApp) -> None:
        self._app = app

    async def __call__(self, scope: Scope, receive: Receive, send: Send) -> None:
        if scope["type"] != "http":
            await self._app(scope, receive, send)
            return
        headers = Headers(scope=scope)
        identifiers = {field: headers[header] for field, header in CONTEXT_HEADERS.items() if header in headers}
        token = _request_context.set(identifiers)
        started = time.monotonic()
        status = _SERVER_ERROR_THRESHOLD

        async def send_with_status(message: Message) -> None:
            nonlocal status
            if message["type"] == "http.response.start":
                status = message["status"]
            await send(message)

        try:
            await self._app(scope, receive, send_with_status)
        finally:
            duration_ms = round((time.monotonic() - started) * 1000)
            level = logging.DEBUG if scope["path"] == HEALTH_PATH else logging.INFO
            log.log(level, "%s %s -> %s in %s ms", scope["method"], scope["path"], status, duration_ms)
            _request_context.reset(token)
