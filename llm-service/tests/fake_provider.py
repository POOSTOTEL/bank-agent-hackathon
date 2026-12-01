"""A real HTTP server that plays an OpenAI-compatible provider: records requests and answers from a script."""

import asyncio
import json
import threading
from collections import deque
from collections.abc import Callable
from dataclasses import dataclass, field
from typing import Any

import uvicorn
from starlette.applications import Starlette
from starlette.requests import Request
from starlette.responses import JSONResponse, Response
from starlette.routing import Route

_START_TIMEOUT_SECONDS = 10


@dataclass
class RecordedRequest:
    path: str
    headers: dict[str, str]
    body: bytes
    chunk_count: int

    @property
    def json(self) -> Any:
        return json.loads(self.body)


@dataclass
class Reply:
    body: Any = None
    status: int = 200
    delay_seconds: float = 0.0
    headers: dict[str, str] = field(default_factory=dict)
    compute: Callable[[RecordedRequest], Any] | None = None


class FakeProvider:
    def __init__(self) -> None:
        self.requests: list[RecordedRequest] = []
        self.first_chunk_received = threading.Event()
        self._replies: dict[str, deque[Reply]] = {}
        self._server: uvicorn.Server | None = None
        self._thread: threading.Thread | None = None

    @property
    def base_url(self) -> str:
        assert self._server is not None
        port = self._server.servers[0].sockets[0].getsockname()[1]
        return f"http://127.0.0.1:{port}/v1"

    def enqueue(self, path: str, *replies: Reply) -> None:
        self._replies.setdefault(path, deque()).extend(replies)

    def requests_to(self, path: str) -> list[RecordedRequest]:
        return [request for request in self.requests if request.path == path]

    def reset(self) -> None:
        self.requests.clear()
        self._replies.clear()
        self.first_chunk_received.clear()

    def start(self) -> None:
        app = Starlette(routes=[Route("/v1/{path:path}", self._handle, methods=["POST"])])
        self._server = uvicorn.Server(uvicorn.Config(app, host="127.0.0.1", port=0, log_level="warning"))
        self._thread = threading.Thread(target=self._server.run, daemon=True)
        self._thread.start()
        deadline = threading.Event()
        for _ in range(_START_TIMEOUT_SECONDS * 100):
            if self._server.started:
                return
            deadline.wait(0.01)
        raise RuntimeError("The fake provider did not start")

    def stop(self) -> None:
        assert self._server is not None
        assert self._thread is not None
        self._server.should_exit = True
        self._thread.join(_START_TIMEOUT_SECONDS)

    async def _handle(self, request: Request) -> Response:
        chunks = []
        async for chunk in request.stream():
            if chunk:
                chunks.append(chunk)
                self.first_chunk_received.set()
        path = "/" + request.path_params["path"]
        recorded = RecordedRequest(path, dict(request.headers), b"".join(chunks), len(chunks))
        self.requests.append(recorded)
        queue = self._replies.get(path)
        if not queue:
            return JSONResponse({"error": {"message": f"no scripted reply for {path}"}}, status_code=500)
        reply = queue.popleft()
        if reply.delay_seconds:
            await asyncio.sleep(reply.delay_seconds)
        body = reply.compute(recorded) if reply.compute else reply.body
        return JSONResponse(body, status_code=reply.status, headers=reply.headers)


def chat_reply(
    content: str | None = None,
    tool_calls: list[tuple[str, str, str]] | None = None,
    prompt_tokens: int = 100,
    completion_tokens: int = 20,
) -> dict[str, Any]:
    """A chat completion body; `tool_calls` are (id, name, arguments JSON text)."""
    message: dict[str, Any] = {"role": "assistant", "content": content}
    if tool_calls:
        message["tool_calls"] = [
            {"id": call_id, "type": "function", "function": {"name": name, "arguments": arguments}}
            for call_id, name, arguments in tool_calls
        ]
    return {
        "id": "chatcmpl-test",
        "object": "chat.completion",
        "created": 1,
        "model": "fake-model",
        "choices": [{"index": 0, "message": message, "finish_reason": "tool_calls" if tool_calls else "stop"}],
        "usage": {
            "prompt_tokens": prompt_tokens,
            "completion_tokens": completion_tokens,
            "total_tokens": prompt_tokens + completion_tokens,
        },
    }


def embeddings_reply(vectors: list[list[float]]) -> dict[str, Any]:
    return {
        "object": "list",
        "model": "fake-embedding",
        "data": [{"object": "embedding", "index": index, "embedding": vector} for index, vector in enumerate(vectors)],
        "usage": {"prompt_tokens": 7, "total_tokens": 7},
    }
