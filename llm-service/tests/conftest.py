from collections.abc import AsyncIterator, Callable, Iterator
from contextlib import AbstractAsyncContextManager, asynccontextmanager
from dataclasses import dataclass
from pathlib import Path
from typing import Any

import httpx
import pytest
import yaml
from opentelemetry.sdk._logs.export import InMemoryLogRecordExporter, SimpleLogRecordProcessor
from opentelemetry.sdk.metrics.export import InMemoryMetricReader
from opentelemetry.sdk.trace.export import SimpleSpanProcessor
from opentelemetry.sdk.trace.export.in_memory_span_exporter import InMemorySpanExporter

from app.main import create_app
from app.observability.telemetry import build_telemetry
from app.settings import Settings
from tests.fake_provider import FakeProvider

PROVIDER_KEY = "sk-test-provider-key-7f3a9c"
# The SDK waits at least half a second before a retry unless the provider names a shorter pause.
FAST_RETRY = {"retry-after-ms": "1"}

STEP_CONTEXT = {"currentDate": "2026-12-01", "language": "ru", "clientName": "ИП Синицын А.В."}

FIND_PAYMENTS_TOOL = {
    "name": "find_payments",
    "description": "Ищет платежи клиента по получателю, периоду, сумме и назначению.",
    "parameters": {
        "type": "object",
        "properties": {
            "counterparty": {"type": "string"},
            "dateFrom": {"type": "string", "format": "date"},
            "limit": {"type": "integer", "minimum": 1, "maximum": 100},
            "sort": {"type": "string", "enum": ["DATE_DESC", "DATE_ASC", "AMOUNT_DESC", "AMOUNT_ASC"]},
        },
        "additionalProperties": False,
    },
}
PREPARE_PAYMENT_TOOL = {
    "name": "prepare_payment",
    "description": "Готовит черновик платежа по ссылке на документ или запись справочника.",
    "parameters": {
        "type": "object",
        "properties": {
            "basedOnDocumentId": {"type": "integer"},
            "counterpartyId": {"type": "string"},
            "amount": {"type": "string", "pattern": r"^-?\d+(\.\d+)?$"},
            "purpose": {"type": "string"},
        },
        "additionalProperties": False,
    },
}
TOOLS = [FIND_PAYMENTS_TOOL, PREPARE_PAYMENT_TOOL]


@dataclass
class ServiceUnderTest:
    client: httpx.AsyncClient
    spans: InMemorySpanExporter
    metrics: InMemoryMetricReader
    logs: InMemoryLogRecordExporter


@pytest.fixture(scope="session")
def provider_server() -> Iterator[FakeProvider]:
    provider = FakeProvider()
    provider.start()
    yield provider
    provider.stop()


@pytest.fixture
def provider(provider_server: FakeProvider) -> FakeProvider:
    provider_server.reset()
    return provider_server


def profile(provider: FakeProvider, profile_id: str, **overrides: Any) -> dict[str, Any]:
    return {
        "id": profile_id,
        "baseUrl": provider.base_url,
        "model": "fake-model",
        "apiKeyEnv": "TEST_LLM_API_KEY",
        "requestTimeoutSeconds": 2,
        "maxRetries": 1,
        **overrides,
    }


ServiceFactory = Callable[..., AbstractAsyncContextManager[ServiceUnderTest]]


@pytest.fixture
def start_service(provider: FakeProvider, tmp_path: Path, monkeypatch: pytest.MonkeyPatch) -> ServiceFactory:
    """Starts the application against the fake provider; keyword arguments override the settings."""
    monkeypatch.setenv("TEST_LLM_API_KEY", PROVIDER_KEY)

    @asynccontextmanager
    async def start(profiles: list[dict[str, Any]] | None = None, **settings: Any) -> AsyncIterator[ServiceUnderTest]:
        described = profiles or [
            profile(provider, "native", toolMode="native"),
            profile(provider, "json", toolMode="json"),
            {"id": "stub", "provider": "stub", "model": "stub"},
        ]
        config_path = tmp_path / "models.yaml"
        config_path.write_text(yaml.safe_dump({"profiles": described}, allow_unicode=True), encoding="utf-8")
        spans = InMemorySpanExporter()
        metrics = InMemoryMetricReader()
        logs = InMemoryLogRecordExporter()
        options = {"llm_default_profile": described[0]["id"], "models_config_path": config_path, **settings}
        telemetry = build_telemetry([SimpleSpanProcessor(spans)], [metrics], [SimpleLogRecordProcessor(logs)])
        app = create_app(Settings(**options), telemetry)
        async with (
            app.router.lifespan_context(app),
            httpx.AsyncClient(
                transport=httpx.ASGITransport(app=app, raise_app_exceptions=False), base_url="http://llm-service"
            ) as client,
        ):
            yield ServiceUnderTest(client, spans, metrics, logs)

    return start


def step_request(messages: list[dict[str, Any]], **fields: Any) -> dict[str, Any]:
    return {"messages": messages, "tools": TOOLS, "context": STEP_CONTEXT, **fields}


def user(text: str) -> dict[str, Any]:
    return {"role": "USER", "content": text}
