"""Embeddings of an OpenAI-compatible provider, cut to the configured size and L2-normalized."""

import math
import time

import openai
from opentelemetry.trace import Tracer

from app.errors import ApiError, ErrorCode
from app.observability.telemetry import OUTCOME_ERROR, OUTCOME_OK, LlmMetrics
from app.providers.errors import ProviderUnavailableError
from app.settings import Settings, provider_key

OPERATION = "embeddings"
METRICS_PROFILE = "embedding"


def cut_and_normalize(vector: list[float], dimensions: int) -> list[float]:
    """First `dimensions` components scaled to unit length; a zero vector stays zero."""
    if len(vector) < dimensions:
        raise ProviderUnavailableError(f"the embedding has {len(vector)} dimensions, {dimensions} are required")
    cut = vector[:dimensions]
    norm = math.sqrt(math.fsum(component * component for component in cut))
    return cut if norm == 0 else [component / norm for component in cut]


class EmbeddingService:
    def __init__(self, settings: Settings, metrics: LlmMetrics, tracer: Tracer) -> None:
        self._settings = settings
        self._metrics = metrics
        self._tracer = tracer
        self._client: openai.AsyncOpenAI | None = None

    @property
    def model(self) -> str:
        return self._settings.embedding_model

    async def embed(self, texts: list[str]) -> list[list[float]]:
        """Vectors in the order of `texts`; raises LLM_UNAVAILABLE when the provider is not set up or fails."""
        if not (self._settings.embedding_base_url and self._settings.embedding_model):
            raise ApiError(ErrorCode.LLM_UNAVAILABLE, "the embedding provider is not configured")
        started = time.monotonic()
        with self._tracer.start_as_current_span("llm.embeddings", attributes={"llm.model": self.model}):
            try:
                vectors = await self._embed_in_batches(texts)
            except ProviderUnavailableError as error:
                self._record(OUTCOME_ERROR, started)
                raise ApiError(ErrorCode.LLM_UNAVAILABLE, f"embeddings: {error}") from error
        self._record(OUTCOME_OK, started)
        return vectors

    async def close(self) -> None:
        if self._client is not None:
            await self._client.close()

    async def _embed_in_batches(self, texts: list[str]) -> list[list[float]]:
        size = self._settings.embedding_batch_size
        vectors: list[list[float]] = []
        for start in range(0, len(texts), size):
            vectors.extend(await self._embed_batch(texts[start : start + size]))
        return vectors

    async def _embed_batch(self, batch: list[str]) -> list[list[float]]:
        try:
            response = await self._provider().embeddings.create(
                model=self._settings.embedding_model, input=batch, encoding_format="float"
            )
        except openai.APIError as error:
            raise ProviderUnavailableError(f"{type(error).__name__}: {error}") from error
        items = sorted(response.data or [], key=lambda item: item.index)
        if len(items) != len(batch):
            raise ProviderUnavailableError(f"asked for {len(batch)} embeddings, received {len(items)}")
        if response.usage:
            self._metrics.record_tokens(OPERATION, METRICS_PROFILE, self.model, response.usage.prompt_tokens, 0)
        return [cut_and_normalize(item.embedding, self._settings.embedding_dimensions) for item in items]

    def _provider(self) -> openai.AsyncOpenAI:
        if self._client is None:
            self._client = openai.AsyncOpenAI(
                api_key=provider_key(self._settings.embedding_api_key),
                base_url=self._settings.embedding_base_url,
                timeout=self._settings.embedding_timeout_seconds,
                max_retries=self._settings.embedding_max_retries,
            )
        return self._client

    def _record(self, outcome: str, started: float) -> None:
        self._metrics.record_request(OPERATION, METRICS_PROFILE, self.model, outcome, time.monotonic() - started)
