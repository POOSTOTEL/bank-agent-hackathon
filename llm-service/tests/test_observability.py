import json
import logging

import pytest
from opentelemetry._logs import SeverityNumber
from opentelemetry.trace import SpanKind

from app.observability.logging import JsonLogFormatter
from tests.conftest import PROVIDER_KEY, ServiceFactory, step_request, user
from tests.fake_provider import FakeProvider, Reply, chat_reply

CHAT = "/chat/completions"
TRACE_ID = "0af7651916cd43dd8448eb211c80319c"
TRACEPARENT = f"00-{TRACE_ID}-b7ad6b7169203331-01"
HEADERS = {
    "traceparent": TRACEPARENT,
    "X-Request-ID": "3f2b8c1e-7a44-4f0b-9d5e-2c6a1b7e9f10",
    "X-Client-Id": "2000000020",
    "X-User-Id": "30700047",
    "X-Chat-Id": "chat-1",
    "X-Turn-Id": "turn-9",
}
FINAL = '{"kind": "ANSWER", "text": "Готово"}'


def logged_lines(output: str) -> list[dict[str, object]]:
    return [json.loads(line) for line in output.splitlines() if line.startswith("{")]


def metric_points(service_metrics: object, name: str) -> list[object]:
    data = service_metrics.get_metrics_data()  # type: ignore[attr-defined]
    return [
        point
        for resource in data.resource_metrics
        for scope in resource.scope_metrics
        for metric in scope.metrics
        if metric.name == name
        for point in metric.data.data_points
    ]


async def test_continues_the_incoming_trace_and_names_it_in_the_problem(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    provider.enqueue(CHAT, Reply(chat_reply(content=FINAL)))

    async with start_service() as service:
        ok = await service.client.post("/v1/agent/step", json=step_request([user("Привет")]), headers=HEADERS)
        failed = await service.client.post(
            "/v1/agent/step", json=step_request([user("Привет")], profile="missing"), headers=HEADERS
        )
        spans = service.spans.get_finished_spans()

    assert ok.status_code == 200
    assert failed.json()["traceId"] == TRACE_ID
    step_span = next(span for span in spans if span.name == "llm.agent_step")
    assert f"{step_span.context.trace_id:032x}" == TRACE_ID
    assert dict(step_span.attributes or {}) == {"llm.profile": "native", "llm.model": "fake-model"}
    server_span = next(span for span in spans if span.kind == SpanKind.SERVER and span.parent is not None)
    assert f"{server_span.parent.span_id:016x}" == "b7ad6b7169203331"


async def test_log_records_are_json_with_trace_and_dialog_identifiers(
    provider: FakeProvider, start_service: ServiceFactory, capsys: pytest.CaptureFixture[str]
) -> None:
    provider.enqueue(CHAT, Reply(chat_reply(content=FINAL)))

    async with start_service() as service:
        await service.client.post("/v1/agent/step", json=step_request([user("Привет")]), headers=HEADERS)
        await service.client.get("/health")

    records = logged_lines(capsys.readouterr().out)
    completed = next(record for record in records if record["message"].startswith("POST /v1/agent/step -> 200"))  # type: ignore[union-attr]
    assert completed["level"] == "INFO"
    assert completed["traceId"] == TRACE_ID
    assert len(str(completed["spanId"])) == 16
    assert completed["requestId"] == "3f2b8c1e-7a44-4f0b-9d5e-2c6a1b7e9f10"
    assert (completed["clientId"], completed["userId"]) == ("2000000020", "30700047")
    assert (completed["chatId"], completed["turnId"]) == ("chat-1", "turn-9")
    assert "timestamp" in completed
    own = [record for record in records if record["logger"] == "app.observability.context"]
    assert not any("/health" in str(record["message"]) for record in own)


async def test_records_latency_and_tokens_by_profile(provider: FakeProvider, start_service: ServiceFactory) -> None:
    provider.enqueue(CHAT, Reply(chat_reply(content=FINAL, prompt_tokens=321, completion_tokens=45)))

    async with start_service() as service:
        await service.client.post("/v1/agent/step", json=step_request([user("Привет")]))
        await service.client.post("/v1/agent/step", json=step_request([user("Привет")], profile="json"))
        durations = metric_points(service.metrics, "llm.request.duration")
        tokens = metric_points(service.metrics, "llm.tokens")

    by_outcome = {(point.attributes["profile"], point.attributes["outcome"]): point for point in durations}  # type: ignore[attr-defined]
    assert sorted(by_outcome) == [("json", "error"), ("native", "ok")]
    succeeded = by_outcome[("native", "ok")]
    assert (succeeded.attributes["operation"], succeeded.attributes["model"]) == ("agent_step", "fake-model")  # type: ignore[attr-defined]
    assert succeeded.count == 1  # type: ignore[attr-defined]
    spent = {(point.attributes["profile"], point.attributes["direction"]): point.value for point in tokens}  # type: ignore[attr-defined]
    assert spent == {("native", "prompt"): 321, ("native", "completion"): 45}


async def test_exports_log_records_with_trace_and_dialog_identifiers(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    provider.enqueue(CHAT, Reply(chat_reply(content=FINAL)))

    async with start_service() as service:
        await service.client.post("/v1/agent/step", json=step_request([user("Привет")]), headers=HEADERS)
        exported = [readable.log_record for readable in service.logs.get_finished_logs()]

    completed = next(record for record in exported if str(record.body).startswith("POST /v1/agent/step -> 200"))
    assert f"{completed.trace_id:032x}" == TRACE_ID
    assert completed.severity_text == "INFO"
    assert completed.severity_number == SeverityNumber.INFO
    attributes = dict(completed.attributes or {})
    assert attributes["requestId"] == "3f2b8c1e-7a44-4f0b-9d5e-2c6a1b7e9f10"
    assert (attributes["clientId"], attributes["userId"]) == ("2000000020", "30700047")
    assert (attributes["chatId"], attributes["turnId"]) == ("chat-1", "turn-9")
    assert attributes["traceId"] == TRACE_ID
    assert attributes["logger"] == "app.observability.context"


async def test_exported_records_mask_secrets_and_skip_the_exporter_itself(start_service: ServiceFactory) -> None:
    async with start_service() as service:
        logging.getLogger("app.test").warning("Authorization: Bearer %s", PROVIDER_KEY)
        logging.getLogger("opentelemetry.exporter.otlp").error("export failed")
        exported = [readable.log_record for readable in service.logs.get_finished_logs()]

    bodies = [str(record.body) for record in exported]
    assert "Authorization: Bearer ***" in bodies
    assert not any(PROVIDER_KEY in body for body in bodies)
    assert "export failed" not in bodies
    warning = next(record for record in exported if record.body == "Authorization: Bearer ***")
    assert (warning.severity_text, warning.severity_number) == ("WARN", SeverityNumber.WARN)


def test_formatter_masks_configured_secrets_and_ignores_empty_ones() -> None:
    formatter = JsonLogFormatter(["sk-very-secret", ""])
    record = logging.LogRecord(
        "test", logging.WARNING, __file__, 1, "Authorization: Bearer %s", ("sk-very-secret",), None
    )

    entry = json.loads(formatter.format(record))

    assert entry["message"] == "Authorization: Bearer ***"
    assert entry["level"] == "WARNING"


async def test_provider_key_never_reaches_the_logs(
    provider: FakeProvider, start_service: ServiceFactory, capsys: pytest.CaptureFixture[str]
) -> None:
    failure = Reply({"error": {"message": f"invalid key {PROVIDER_KEY}"}}, status=401)
    provider.enqueue(CHAT, Reply(chat_reply(content=FINAL)), failure)

    async with start_service() as service:
        logging.getLogger().setLevel(logging.DEBUG)
        try:
            await service.client.post("/v1/agent/step", json=step_request([user("Привет")]))
            rejected = await service.client.post("/v1/agent/step", json=step_request([user("Привет")]))
        finally:
            logging.getLogger().setLevel(logging.INFO)

    output = capsys.readouterr().out
    assert provider.requests_to(CHAT)[0].headers["authorization"] == f"Bearer {PROVIDER_KEY}"
    assert rejected.status_code == 503
    assert PROVIDER_KEY not in rejected.text
    assert len(logged_lines(output)) > 2
    assert "invalid key ***" in output
    assert PROVIDER_KEY not in output
