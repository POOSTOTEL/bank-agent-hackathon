"""OpenTelemetry providers and the service's own metrics."""

import os
from dataclasses import dataclass

from opentelemetry.exporter.otlp.proto.http._log_exporter import OTLPLogExporter
from opentelemetry.exporter.otlp.proto.http.metric_exporter import OTLPMetricExporter
from opentelemetry.exporter.otlp.proto.http.trace_exporter import OTLPSpanExporter
from opentelemetry.metrics import Meter
from opentelemetry.sdk._logs import LoggerProvider, LogRecordProcessor
from opentelemetry.sdk._logs.export import BatchLogRecordProcessor
from opentelemetry.sdk.metrics import MeterProvider
from opentelemetry.sdk.metrics.export import MetricReader, PeriodicExportingMetricReader
from opentelemetry.sdk.resources import SERVICE_NAME, Resource
from opentelemetry.sdk.trace import SpanProcessor, TracerProvider
from opentelemetry.sdk.trace.export import BatchSpanProcessor
from opentelemetry.trace import Tracer

SERVICE = "llm-service"
OTLP_ENDPOINT_VARIABLE = "OTEL_EXPORTER_OTLP_ENDPOINT"

OUTCOME_OK = "ok"
OUTCOME_ERROR = "error"


@dataclass(frozen=True)
class Telemetry:
    tracer_provider: TracerProvider
    meter_provider: MeterProvider
    logger_provider: LoggerProvider

    @property
    def tracer(self) -> Tracer:
        return self.tracer_provider.get_tracer(SERVICE)

    @property
    def meter(self) -> Meter:
        return self.meter_provider.get_meter(SERVICE)

    def shutdown(self) -> None:
        self.tracer_provider.shutdown()
        self.meter_provider.shutdown()
        self.logger_provider.shutdown()


def build_telemetry(
    span_processors: list[SpanProcessor], metric_readers: list[MetricReader], log_processors: list[LogRecordProcessor]
) -> Telemetry:
    resource = Resource.create({SERVICE_NAME: SERVICE})
    tracer_provider = TracerProvider(resource=resource)
    for processor in span_processors:
        tracer_provider.add_span_processor(processor)
    logger_provider = LoggerProvider(resource=resource)
    for log_processor in log_processors:
        logger_provider.add_log_record_processor(log_processor)
    meter_provider = MeterProvider(resource=resource, metric_readers=metric_readers)
    return Telemetry(tracer_provider, meter_provider, logger_provider)


def otlp_telemetry() -> Telemetry:
    """Exports traces, metrics and logs over OTLP to OTEL_EXPORTER_OTLP_ENDPOINT; without it nothing is exported."""
    if not os.environ.get(OTLP_ENDPOINT_VARIABLE):
        return build_telemetry([], [], [])
    return build_telemetry(
        [BatchSpanProcessor(OTLPSpanExporter())],
        [PeriodicExportingMetricReader(OTLPMetricExporter())],
        [BatchLogRecordProcessor(OTLPLogExporter())],
    )


class LlmMetrics:
    """Latency and token usage of model calls, by operation and profile."""

    def __init__(self, meter: Meter) -> None:
        self._duration = meter.create_histogram(
            "llm.request.duration", unit="s", description="Duration of a model operation including retries"
        )
        self._tokens = meter.create_counter("llm.tokens", unit="{token}", description="Tokens spent on model calls")

    def record_request(self, operation: str, profile: str, model: str, outcome: str, seconds: float) -> None:
        attributes = {"operation": operation, "profile": profile, "model": model, "outcome": outcome}
        self._duration.record(seconds, attributes)

    def record_tokens(self, operation: str, profile: str, model: str, prompt: int, completion: int) -> None:
        attributes = {"operation": operation, "profile": profile, "model": model}
        self._tokens.add(prompt, {**attributes, "direction": "prompt"})
        self._tokens.add(completion, {**attributes, "direction": "completion"})
