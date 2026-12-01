"""One step of the agent: asks the profile's model what to do next and returns checked tool calls or a final answer."""

import asyncio
import json
import logging
import time
import uuid
from collections.abc import Callable
from dataclasses import dataclass

from opentelemetry.trace import Tracer

from app.agent.conversation import ChatMessage, chat_messages, native_tools
from app.agent.output import InvalidOutputError, OutputParser, StepOutput
from app.agent.prompt import PromptLibrary
from app.errors import ApiError, ErrorCode
from app.observability.telemetry import OUTCOME_ERROR, OUTCOME_OK, LlmMetrics
from app.profiles import Profile, ProfileRegistry, ProviderKind
from app.providers.chat import ChatCompletion, ChatProvider
from app.providers.errors import ProviderUnavailableError
from app.schemas import AgentStepRequest, AgentStepResponse, LlmUsage, ToolMode
from app.stub.model import STUB_PROMPT_VERSION, StubModel

log = logging.getLogger(__name__)

OPERATION = "agent_step"
_CALL_ID_LENGTH = 12
_LOGGED_OUTPUT_LENGTH = 2000


def new_call_id() -> str:
    return f"call_{uuid.uuid4().hex[:_CALL_ID_LENGTH]}"


@dataclass
class _ModelAnswer:
    output: StepOutput
    prompt_tokens: int
    completion_tokens: int
    raw_response: str | None
    prompt_version: str


class AgentStepService:
    def __init__(
        self,
        profiles: ProfileRegistry,
        prompts: PromptLibrary,
        chat: ChatProvider,
        stub: StubModel | None,
        metrics: LlmMetrics,
        tracer: Tracer,
        call_id_factory: Callable[[], str] = new_call_id,
    ) -> None:
        self._profiles = profiles
        self._prompts = prompts
        self._chat = chat
        self._stub = stub
        self._metrics = metrics
        self._tracer = tracer
        self._call_id_factory = call_id_factory

    async def step(self, request: AgentStepRequest) -> AgentStepResponse:
        profile = self._profiles.resolve(request.profile)
        model = profile.config.model
        started = time.monotonic()
        attributes = {"llm.profile": profile.id, "llm.model": model}
        with self._tracer.start_as_current_span("llm.agent_step", attributes=attributes):
            try:
                answer = await self._answer(profile, request)
            except ApiError:
                self._metrics.record_request(OPERATION, profile.id, model, OUTCOME_ERROR, time.monotonic() - started)
                raise
        elapsed = time.monotonic() - started
        self._metrics.record_request(OPERATION, profile.id, model, OUTCOME_OK, elapsed)
        self._metrics.record_tokens(OPERATION, profile.id, model, answer.prompt_tokens, answer.completion_tokens)
        return AgentStepResponse(
            tool_calls=answer.output.tool_calls,
            final=answer.output.final,
            usage=LlmUsage(
                profile=profile.id,
                model=model,
                prompt_version=answer.prompt_version,
                prompt_tokens=answer.prompt_tokens,
                completion_tokens=answer.completion_tokens,
                latency_ms=round(elapsed * 1000),
            ),
            raw_response=answer.raw_response,
        )

    async def _answer(self, profile: Profile, request: AgentStepRequest) -> _ModelAnswer:
        if profile.config.provider is ProviderKind.STUB:
            if self._stub is None:
                raise ApiError(ErrorCode.LLM_UNAVAILABLE, "the stub model is not loaded")
            return _ModelAnswer(self._stub.step(request), 0, 0, None, STUB_PROMPT_VERSION)
        if not profile.is_configured:
            raise ApiError(ErrorCode.LLM_UNAVAILABLE, f"profile '{profile.id}' has no base URL or model")
        try:
            async with asyncio.timeout(profile.config.step_timeout_seconds):
                return await self._ask_model(profile, request)
        except TimeoutError as error:
            raise ApiError(ErrorCode.LLM_UNAVAILABLE, f"profile '{profile.id}': step deadline exceeded") from error
        except ProviderUnavailableError as error:
            raise ApiError(ErrorCode.LLM_UNAVAILABLE, f"profile '{profile.id}': {error}") from error

    async def _ask_model(self, profile: Profile, request: AgentStepRequest) -> _ModelAnswer:
        tool_mode = profile.config.tool_mode
        system_message = self._prompts.system_message(request.context, request.tools, tool_mode)
        messages = chat_messages(system_message, request.messages, tool_mode)
        tools = native_tools(request.tools) if tool_mode is ToolMode.NATIVE else []
        used_call_ids = {call.id for message in request.messages for call in message.tool_calls}
        parser = OutputParser(request.tools, used_call_ids, self._call_id_factory)

        completion = await self._chat.complete(profile, messages, tools)
        answer = _ModelAnswer(
            StepOutput([], None),
            completion.prompt_tokens,
            completion.completion_tokens,
            completion.raw,
            self._prompts.version,
        )
        try:
            answer.output = parser.parse(completion)
            return answer
        except InvalidOutputError as rejected:
            log.warning(
                "Profile %s returned an invalid step, asking to repair it: %s; output: %s",
                profile.id,
                rejected,
                completion.raw[:_LOGGED_OUTPUT_LENGTH],
            )
            repair_messages = [*messages, *self._repair_request(completion, rejected)]

        completion = await self._chat.complete(profile, repair_messages, tools)
        answer.prompt_tokens += completion.prompt_tokens
        answer.completion_tokens += completion.completion_tokens
        answer.raw_response = completion.raw
        try:
            answer.output = parser.parse(completion)
        except InvalidOutputError as rejected:
            log.warning(
                "Profile %s returned an invalid step after the repair: %s; output: %s",
                profile.id,
                rejected,
                completion.raw[:_LOGGED_OUTPUT_LENGTH],
            )
            raise ApiError(ErrorCode.LLM_INVALID_OUTPUT, f"profile '{profile.id}': {rejected}") from rejected
        return answer

    def _repair_request(self, completion: ChatCompletion, rejected: InvalidOutputError) -> list[ChatMessage]:
        """The rejected reply as the model wrote it, followed by what is wrong with it."""
        rejected_reply = completion.content or ""
        if completion.tool_calls:
            calls = [{"name": call.name, "arguments": call.arguments} for call in completion.tool_calls]
            rejected_reply = json.dumps({"toolCalls": calls}, ensure_ascii=False)
        echo = [{"role": "assistant", "content": rejected_reply}] if rejected_reply.strip() else []
        return [*echo, {"role": "user", "content": self._prompts.repair_message(rejected.problems)}]
