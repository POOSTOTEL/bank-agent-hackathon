"""Application assembly: configuration, model clients, routes, error handling and telemetry."""

from collections.abc import AsyncIterator
from contextlib import asynccontextmanager
from typing import Annotated, Any

import httpx
from fastapi import FastAPI, Query, Request
from fastapi.openapi.utils import get_openapi
from opentelemetry.instrumentation.fastapi import FastAPIInstrumentor

from app.agent.prompt import PromptLibrary
from app.agent.step import AgentStepService
from app.errors import PROBLEM_MEDIA_TYPE, ApiError, ErrorCode, install_error_handlers
from app.observability.context import HEALTH_PATH, RequestContextMiddleware
from app.observability.logging import configure_logging
from app.observability.telemetry import LlmMetrics, Telemetry, otlp_telemetry
from app.profiles import ProfileRegistry, ProviderKind, load_profiles
from app.providers.chat import ChatProvider
from app.providers.embeddings import EmbeddingService
from app.providers.rerank import RerankService
from app.providers.transcription import TranscriptionService, is_supported_audio
from app.schemas import (
    AgentStepRequest,
    AgentStepResponse,
    ChatTitleRequest,
    ChatTitleResponse,
    EmbeddingsRequest,
    EmbeddingsResponse,
    Health,
    ModelProfileList,
    Problem,
    RerankRequest,
    RerankResponse,
    TranscriptionResponse,
)
from app.settings import Settings
from app.stub.model import StubModel
from app.title import ChatTitleService

API_TITLE = "llm-service"
API_VERSION = "1.0.0"
AUDIO_MEDIA_TYPES = ("audio/webm", "audio/ogg", "audio/mp4", "audio/mpeg", "audio/wav")

_AUDIO_BODY = {
    "required": True,
    "content": {media_type: {"schema": {"type": "string", "format": "binary"}} for media_type in AUDIO_MEDIA_TYPES},
}


def _problems(*statuses: int) -> dict[int | str, dict[str, Any]]:
    return {status: {"model": Problem} for status in statuses}


def _secrets(settings: Settings, profiles: ProfileRegistry) -> list[str]:
    keys = [settings.embedding_api_key, settings.rerank_api_key, settings.stt_api_key, *profiles.api_keys()]
    return [key.get_secret_value() for key in keys]


def _stub_model(settings: Settings, profiles: ProfileRegistry) -> StubModel | None:
    return StubModel.load(settings.stub_scenarios_path) if profiles.uses(ProviderKind.STUB) else None


def create_app(settings: Settings | None = None, telemetry: Telemetry | None = None) -> FastAPI:
    settings = settings or Settings()
    telemetry = telemetry or otlp_telemetry()
    profiles = load_profiles(settings.models_config_path, settings.llm_default_profile)
    configure_logging(_secrets(settings, profiles), telemetry.logger_provider)

    metrics = LlmMetrics(telemetry.meter)
    tracer = telemetry.tracer
    http_client = httpx.AsyncClient()
    chat = ChatProvider()
    embeddings = EmbeddingService(settings, metrics, tracer)
    reranker = RerankService(settings, http_client, embeddings, metrics, tracer)
    transcriber = TranscriptionService(settings, http_client, metrics, tracer)
    agent_steps = AgentStepService(
        profiles, PromptLibrary.load(), chat, _stub_model(settings, profiles), metrics, tracer
    )

    chat_titles = ChatTitleService(profiles, chat, metrics, tracer)

    @asynccontextmanager
    async def lifespan(_: FastAPI) -> AsyncIterator[None]:
        yield
        await chat.close()
        await embeddings.close()
        await http_client.aclose()
        telemetry.shutdown()

    app = FastAPI(title=API_TITLE, version=API_VERSION, lifespan=lifespan, docs_url=None, redoc_url=None)

    @app.post("/v1/agent/step", operation_id="agentStep", responses=_problems(404, 422, 502, 503))
    async def agent_step(request: AgentStepRequest) -> AgentStepResponse:
        return await agent_steps.step(request)

    @app.post("/v1/chat-title", operation_id="chatTitle", responses=_problems(404, 422, 503))
    async def chat_title(request: ChatTitleRequest) -> ChatTitleResponse:
        return await chat_titles.title(request)

    @app.post("/v1/embeddings", operation_id="embeddings", responses=_problems(422, 503))
    async def embed(request: EmbeddingsRequest) -> EmbeddingsResponse:
        vectors = await embeddings.embed(request.texts)
        return EmbeddingsResponse(model=embeddings.model, dimensions=settings.embedding_dimensions, vectors=vectors)

    @app.post("/v1/rerank", operation_id="rerank", responses=_problems(422, 503))
    async def rerank(request: RerankRequest) -> RerankResponse:
        return await reranker.rerank(request)

    @app.post(
        "/v1/transcriptions",
        operation_id="transcribe",
        responses=_problems(422, 503),
        openapi_extra={"requestBody": _AUDIO_BODY},
    )
    async def transcribe(request: Request, language: Annotated[str, Query()] = "") -> TranscriptionResponse:
        content_type = request.headers.get("content-type", "")
        if not is_supported_audio(content_type):
            raise ApiError(ErrorCode.MALFORMED_REQUEST, f"unsupported audio type '{content_type}'")
        return await transcriber.transcribe(request.stream(), content_type, language or None)

    @app.get("/v1/models", operation_id="listModels")
    async def list_models() -> ModelProfileList:
        return profiles.describe()

    @app.get(HEALTH_PATH, operation_id="health")
    async def health() -> Health:
        return Health(status="ok")

    install_error_handlers(app)
    app.add_middleware(RequestContextMiddleware)
    FastAPIInstrumentor.instrument_app(
        app,
        tracer_provider=telemetry.tracer_provider,
        meter_provider=telemetry.meter_provider,
        excluded_urls=HEALTH_PATH,
    )
    app.openapi = lambda: _openapi(app)  # type: ignore[method-assign]
    return app


def _openapi(app: FastAPI) -> dict[str, Any]:
    """The generated schema with error responses declared as application/problem+json, as they are sent."""
    if app.openapi_schema is None:
        schema = get_openapi(title=app.title, version=app.version, routes=app.routes)
        for path_item in schema["paths"].values():
            for operation in path_item.values():
                for response in operation["responses"].values():
                    content = response.get("content", {})
                    if content.get("application/json", {}).get("schema", {}).get("$ref", "").endswith("/Problem"):
                        content[PROBLEM_MEDIA_TYPE] = content.pop("application/json")
        app.openapi_schema = schema
    return app.openapi_schema
