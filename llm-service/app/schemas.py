"""Request and response models of the HTTP API; the contract is contracts/openapi/llm-service.yaml."""

from datetime import date, datetime
from enum import StrEnum
from typing import Annotated, Any, Literal

from pydantic import BaseModel, ConfigDict, Field, StringConstraints
from pydantic.alias_generators import to_camel

MONEY_PATTERN = r"^-?\d+(\.\d+)?$"

Money = Annotated[str, StringConstraints(pattern=MONEY_PATTERN)]
NonEmptyStr = Annotated[str, StringConstraints(min_length=1)]


class ApiModel(BaseModel):
    model_config = ConfigDict(alias_generator=to_camel, populate_by_name=True)


class LlmRole(StrEnum):
    USER = "USER"
    ASSISTANT = "ASSISTANT"
    TOOL = "TOOL"
    SYSTEM_EVENT = "SYSTEM_EVENT"


class FinalKind(StrEnum):
    ANSWER = "ANSWER"
    CLARIFICATION = "CLARIFICATION"


class ToolMode(StrEnum):
    NATIVE = "NATIVE"
    JSON = "JSON"


class ToolCall(ApiModel):
    id: NonEmptyStr
    name: NonEmptyStr
    arguments: dict[str, Any]


class LlmMessage(ApiModel):
    role: LlmRole
    content: str | None = None
    tool_calls: list[ToolCall] = Field(default_factory=list)
    tool_call_id: str | None = None


class ToolDefinition(ApiModel):
    name: NonEmptyStr
    description: NonEmptyStr
    parameters: dict[str, Any]


class GlossaryHint(ApiModel):
    term: NonEmptyStr
    canonical: NonEmptyStr


class PendingPaymentContext(ApiModel):
    intent_id: NonEmptyStr
    expires_at: datetime


class StepContext(ApiModel):
    current_date: date
    language: NonEmptyStr
    client_name: NonEmptyStr
    glossary_hints: list[GlossaryHint] = Field(default_factory=list)
    pending_payment: PendingPaymentContext | None = None


class AgentStepRequest(ApiModel):
    profile: str | None = None
    messages: Annotated[list[LlmMessage], Field(min_length=1)]
    tools: list[ToolDefinition] = Field(default_factory=list)
    context: StepContext


class LlmFact(ApiModel):
    text: str
    step_id: str | None


class Assumption(ApiModel):
    text: str
    basis: str | None
    caveat: str | None


class DataGap(ApiModel):
    text: str
    impact: str | None


class FinalAnswer(ApiModel):
    kind: FinalKind
    text: str
    facts: list[LlmFact]
    assumptions: list[Assumption]
    gaps: list[DataGap]
    missing: list[str]
    reason: str | None


class LlmUsage(ApiModel):
    profile: str
    model: str
    prompt_version: str
    prompt_tokens: int
    completion_tokens: int
    latency_ms: int


class AgentStepResponse(ApiModel):
    tool_calls: list[ToolCall]
    final: FinalAnswer | None
    usage: LlmUsage
    raw_response: str | None


class EmbeddingsRequest(ApiModel):
    texts: Annotated[list[str], Field(min_length=1)]


class EmbeddingsResponse(ApiModel):
    model: str
    dimensions: int
    vectors: list[list[float]]


class ChatTitleRequest(ApiModel):
    user_text: Annotated[str, Field(min_length=1, max_length=2000)]
    agent_text: Annotated[str, Field(max_length=4000)]
    model_profile: str | None = None


class ChatTitleResponse(ApiModel):
    title: Annotated[str, Field(min_length=1, max_length=60)]
    usage: LlmUsage


class RerankRequest(ApiModel):
    query: NonEmptyStr
    documents: Annotated[list[str], Field(min_length=1)]
    top_n: Annotated[int, Field(ge=1)] | None = None


class RerankResult(ApiModel):
    index: int
    score: float


class RerankResponse(ApiModel):
    model: str
    results: list[RerankResult]
    fallback: bool


class TranscriptionResponse(ApiModel):
    text: str
    language: str | None
    model: str


class ModelProfile(ApiModel):
    id: str
    model: str
    tool_mode: ToolMode
    input_price_per_million_tokens: Money | None
    output_price_per_million_tokens: Money | None
    price_currency: str | None


class ModelProfileList(ApiModel):
    items: list[ModelProfile]
    default_profile: str


class Health(ApiModel):
    status: Literal["ok"]


class Problem(ApiModel):
    """RFC 9457 problem with the extensions every service of the system returns."""

    model_config = ConfigDict(alias_generator=to_camel, populate_by_name=True, extra="allow")

    type: str
    title: str
    status: int
    detail: str
    instance: str = ""
    code: Literal[
        "LLM_UNAVAILABLE",
        "LLM_INVALID_OUTPUT",
        "MODEL_PROFILE_NOT_FOUND",
        "SPEECH_NOT_RECOGNIZED",
        "VALIDATION_FAILED",
        "MALFORMED_REQUEST",
        "INTERNAL_ERROR",
    ]
    retryable: bool
    trace_id: str | None = None
