import math

import pytest

from app.providers.embeddings import cut_and_normalize
from app.providers.errors import ProviderUnavailableError
from tests.conftest import FAST_RETRY, PROVIDER_KEY, ServiceFactory
from tests.fake_provider import FakeProvider, RecordedRequest, Reply, embeddings_reply

EMBEDDINGS = "/embeddings"
RERANK = "/rerank"


def embedding_settings(provider: FakeProvider, **overrides: object) -> dict[str, object]:
    return {
        "embedding_base_url": provider.base_url,
        "embedding_api_key": PROVIDER_KEY,
        "embedding_model": "fake-embedding",
        "embedding_dimensions": 2,
        "embedding_max_retries": 1,
        **overrides,
    }


def rerank_settings(provider: FakeProvider) -> dict[str, object]:
    return {"rerank_base_url": provider.base_url, "rerank_api_key": PROVIDER_KEY, "rerank_model": "fake-reranker"}


def vector_per_text(vectors: dict[str, list[float]]) -> Reply:
    def compute(request: RecordedRequest) -> object:
        return embeddings_reply([vectors[text] for text in request.json["input"]])

    return Reply(compute=compute)


def test_cuts_to_the_dimension_and_scales_to_unit_length() -> None:
    assert cut_and_normalize([3.0, 4.0, 100.0], 2) == [0.6, 0.8]
    assert cut_and_normalize([0.0, 0.0, 5.0], 2) == [0.0, 0.0]
    assert cut_and_normalize([0.0, -2.0], 2) == [0.0, -1.0]


def test_refuses_a_vector_shorter_than_the_dimension() -> None:
    with pytest.raises(ProviderUnavailableError, match="has 2 dimensions, 3 are required"):
        cut_and_normalize([1.0, 2.0], 3)


async def test_returns_cut_normalized_vectors_in_request_order_over_batches(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    vectors = {
        "a": [3.0, 4.0, 9.0],
        "b": [0.0, 5.0, 9.0],
        "c": [1.0, 0.0, 9.0],
        "d": [6.0, 8.0, 9.0],
        "e": [0.0, 2.0, 9.0],
    }
    provider.enqueue(EMBEDDINGS, *(vector_per_text(vectors) for _ in range(3)))

    async with start_service(**embedding_settings(provider, embedding_batch_size=2)) as service:
        response = await service.client.post("/v1/embeddings", json={"texts": ["a", "b", "c", "d", "e"]})

    assert response.status_code == 200
    body = response.json()
    assert (body["model"], body["dimensions"]) == ("fake-embedding", 2)
    assert body["vectors"] == [[0.6, 0.8], [0.0, 1.0], [1.0, 0.0], [0.6, 0.8], [0.0, 1.0]]
    sent = provider.requests_to(EMBEDDINGS)
    assert [request.json["input"] for request in sent] == [["a", "b"], ["c", "d"], ["e"]]
    assert sent[0].json["model"] == "fake-embedding"
    assert sent[0].json["encoding_format"] == "float"
    assert sent[0].headers["authorization"] == f"Bearer {PROVIDER_KEY}"


async def test_embeddings_are_unavailable_when_not_configured(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    async with start_service() as service:
        response = await service.client.post("/v1/embeddings", json={"texts": ["a"]})

    assert response.status_code == 503
    assert response.json()["code"] == "LLM_UNAVAILABLE"
    assert provider.requests == []


async def test_embeddings_are_unavailable_after_provider_failures(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    failure = Reply({"error": {"message": "down"}}, status=502, headers=FAST_RETRY)
    provider.enqueue(EMBEDDINGS, failure, failure, failure)

    async with start_service(**embedding_settings(provider)) as service:
        response = await service.client.post("/v1/embeddings", json={"texts": ["a"]})

    assert response.status_code == 503
    assert response.json()["code"] == "LLM_UNAVAILABLE"
    assert len(provider.requests_to(EMBEDDINGS)) == 2


async def test_embeddings_are_unavailable_when_the_provider_vector_is_too_short(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    provider.enqueue(EMBEDDINGS, Reply(embeddings_reply([[1.0]])))

    async with start_service(**embedding_settings(provider)) as service:
        response = await service.client.post("/v1/embeddings", json={"texts": ["a"]})

    assert response.status_code == 503


async def test_rejects_an_empty_text_list(provider: FakeProvider, start_service: ServiceFactory) -> None:
    async with start_service(**embedding_settings(provider)) as service:
        response = await service.client.post("/v1/embeddings", json={"texts": []})

    assert response.status_code == 422
    assert response.json()["code"] == "VALIDATION_FAILED"
    assert response.json()["violations"][0]["field"] == "texts"


async def test_ranks_with_the_provider_best_first_and_keeps_top_n(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    results = [
        {"index": 0, "relevance_score": 0.2},
        {"index": 1, "relevance_score": 0.9},
        {"index": 2, "relevance_score": 1.7},
        {"index": 3, "relevance_score": 0.2},
    ]
    provider.enqueue(RERANK, Reply({"results": results}))

    async with start_service(**rerank_settings(provider)) as service:
        response = await service.client.post(
            "/v1/rerank", json={"query": "альфа", "documents": ["а", "б", "в", "г"], "topN": 3}
        )

    assert response.status_code == 200
    assert response.json() == {
        "model": "fake-reranker",
        "results": [{"index": 2, "score": 1.0}, {"index": 1, "score": 0.9}, {"index": 0, "score": 0.2}],
        "fallback": False,
    }
    sent = provider.requests_to(RERANK)[0]
    assert sent.json == {"model": "fake-reranker", "query": "альфа", "documents": ["а", "б", "в", "г"]}
    assert sent.headers["authorization"] == f"Bearer {PROVIDER_KEY}"


async def test_ranks_by_embedding_similarity_when_no_reranker_is_configured(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    vectors = {"запрос": [1.0, 0.0], "поперёк": [0.0, 1.0], "вдоль": [2.0, 0.0], "против": [-1.0, 0.0]}
    provider.enqueue(EMBEDDINGS, vector_per_text(vectors))

    async with start_service(**embedding_settings(provider)) as service:
        response = await service.client.post(
            "/v1/rerank", json={"query": "запрос", "documents": ["поперёк", "вдоль", "против"]}
        )

    body = response.json()
    assert response.status_code == 200
    assert (body["model"], body["fallback"]) == ("fake-embedding", True)
    assert body["results"] == [{"index": 1, "score": 1.0}, {"index": 0, "score": 0.5}, {"index": 2, "score": 0.0}]
    assert provider.requests_to(RERANK) == []


async def test_falls_back_to_embeddings_when_the_reranker_keeps_failing(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    provider.enqueue(RERANK, Reply({"error": "down"}, status=500), Reply({"error": "down"}, status=500))
    provider.enqueue(EMBEDDINGS, vector_per_text({"q": [1.0, 0.0], "x": [0.0, 1.0], "y": [1.0, 1.0]}))
    settings = embedding_settings(provider) | rerank_settings(provider)

    async with start_service(**settings) as service:
        response = await service.client.post("/v1/rerank", json={"query": "q", "documents": ["x", "y"], "topN": 1})

    body = response.json()
    assert body["fallback"] is True
    assert [result["index"] for result in body["results"]] == [1]
    assert math.isclose(body["results"][0]["score"], (1 / math.sqrt(2) + 1) / 2, rel_tol=1e-6)
    assert len(provider.requests_to(RERANK)) == 2


async def test_does_not_retry_a_reranker_that_rejects_the_request(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    provider.enqueue(RERANK, Reply({"error": "no such route"}, status=404))
    provider.enqueue(EMBEDDINGS, vector_per_text({"q": [1.0, 0.0], "x": [1.0, 0.0]}))
    settings = embedding_settings(provider) | rerank_settings(provider)

    async with start_service(**settings) as service:
        response = await service.client.post("/v1/rerank", json={"query": "q", "documents": ["x"]})

    assert response.json()["fallback"] is True
    assert len(provider.requests_to(RERANK)) == 1


async def test_rerank_is_unavailable_when_neither_reranker_nor_embeddings_work(start_service: ServiceFactory) -> None:
    async with start_service() as service:
        response = await service.client.post("/v1/rerank", json={"query": "q", "documents": ["x"]})

    assert response.status_code == 503
    assert response.json()["code"] == "LLM_UNAVAILABLE"
