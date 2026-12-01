"""Ranking of candidates: a provider with a /rerank API, or cosine similarity of embeddings when it is not available."""

import asyncio
import logging
import math
import time
from typing import Any

import httpx
from opentelemetry.trace import Tracer

from app.observability.telemetry import OUTCOME_OK, LlmMetrics
from app.providers.embeddings import EmbeddingService
from app.providers.errors import ProviderUnavailableError
from app.schemas import RerankRequest, RerankResponse, RerankResult
from app.settings import Settings, provider_key

log = logging.getLogger(__name__)

OPERATION = "rerank"
METRICS_PROFILE = "rerank"
_RETRY_BASE_DELAY_SECONDS = 0.2
_RETRYABLE_STATUSES = frozenset({408, 409, 429})
_SERVER_ERROR_THRESHOLD = 500


def _best_first(results: list[RerankResult], top_n: int | None) -> list[RerankResult]:
    ordered = sorted(results, key=lambda result: (-result.score, result.index))
    return ordered if top_n is None else ordered[:top_n]


def _unit_score(score: float) -> float:
    return min(1.0, max(0.0, score))


class RerankService:
    def __init__(
        self,
        settings: Settings,
        http_client: httpx.AsyncClient,
        embeddings: EmbeddingService,
        metrics: LlmMetrics,
        tracer: Tracer,
    ) -> None:
        self._settings = settings
        self._http_client = http_client
        self._embeddings = embeddings
        self._metrics = metrics
        self._tracer = tracer

    async def rerank(self, request: RerankRequest) -> RerankResponse:
        started = time.monotonic()
        with self._tracer.start_as_current_span("llm.rerank") as span:
            response = await self._ranked(request)
            span.set_attribute("llm.model", response.model)
            span.set_attribute("llm.rerank.fallback", response.fallback)
        self._metrics.record_request(OPERATION, METRICS_PROFILE, response.model, OUTCOME_OK, time.monotonic() - started)
        return response

    async def _ranked(self, request: RerankRequest) -> RerankResponse:
        if self._settings.rerank_base_url and self._settings.rerank_model:
            try:
                results = await self._ranked_by_provider(request)
                return RerankResponse(
                    model=self._settings.rerank_model, results=_best_first(results, request.top_n), fallback=False
                )
            except ProviderUnavailableError as error:
                log.warning("Rerank provider failed, ranking by embedding similarity instead: %s", error)
        results = await self._ranked_by_embeddings(request)
        return RerankResponse(model=self._embeddings.model, results=_best_first(results, request.top_n), fallback=True)

    async def _ranked_by_provider(self, request: RerankRequest) -> list[RerankResult]:
        payload = {"model": self._settings.rerank_model, "query": request.query, "documents": request.documents}
        body = await self._post_with_retries(payload)
        items = body.get("results") if isinstance(body, dict) else None
        if not isinstance(items, list):
            raise ProviderUnavailableError("the rerank response has no 'results' list")
        results = []
        for item in items:
            try:
                index, score = int(item["index"]), float(item["relevance_score"])
            except (KeyError, TypeError, ValueError) as error:
                raise ProviderUnavailableError("a rerank result has no index or relevance_score") from error
            if not 0 <= index < len(request.documents):
                raise ProviderUnavailableError(f"a rerank result refers to document {index} that was not sent")
            results.append(RerankResult(index=index, score=_unit_score(score)))
        return results

    async def _post_with_retries(self, payload: dict[str, Any]) -> object:
        url = f"{self._settings.rerank_base_url.rstrip('/')}/rerank"
        headers = {"Authorization": f"Bearer {provider_key(self._settings.rerank_api_key)}"}
        attempts = self._settings.rerank_max_retries + 1
        failure = "no attempt was made"
        for attempt in range(attempts):
            if attempt:
                await asyncio.sleep(_RETRY_BASE_DELAY_SECONDS * 2 ** (attempt - 1))
            try:
                response = await self._http_client.post(
                    url, json=payload, headers=headers, timeout=self._settings.rerank_timeout_seconds
                )
            except httpx.HTTPError as error:
                failure = f"{type(error).__name__}: {error}"
                continue
            if response.is_success:
                try:
                    return response.json()
                except ValueError as error:
                    raise ProviderUnavailableError("the rerank response is not JSON") from error
            failure = f"HTTP {response.status_code}"
            if response.status_code < _SERVER_ERROR_THRESHOLD and response.status_code not in _RETRYABLE_STATUSES:
                break
        raise ProviderUnavailableError(f"rerank request failed: {failure}")

    async def _ranked_by_embeddings(self, request: RerankRequest) -> list[RerankResult]:
        """Cosine similarity of unit vectors, moved from [-1, 1] to the [0, 1] range of a relevance score."""
        query_vector, *document_vectors = await self._embeddings.embed([request.query, *request.documents])
        return [
            RerankResult(
                index=index,
                score=_unit_score((math.fsum(a * b for a, b in zip(query_vector, vector, strict=True)) + 1) / 2),
            )
            for index, vector in enumerate(document_vectors)
        ]
