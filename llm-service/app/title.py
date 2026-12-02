"""Chat title: a short model summary of the first exchange, with a title cut from the user's text as the safety net."""

import asyncio
import logging
import re
import time

from opentelemetry.trace import Tracer

from app.agent.prompt import PROMPTS_DIR
from app.errors import ApiError, ErrorCode
from app.observability.telemetry import OUTCOME_ERROR, OUTCOME_OK, LlmMetrics
from app.profiles import GenerationParams, Profile, ProfileRegistry, ProviderKind
from app.providers.chat import ChatProvider
from app.providers.errors import ProviderUnavailableError
from app.schemas import ChatTitleRequest, ChatTitleResponse, LlmUsage
from app.stub.model import STUB_PROMPT_VERSION

log = logging.getLogger(__name__)

OPERATION = "chat_title"
TITLE_PROMPT_VERSION = "chat_title_v1"
MAX_TITLE_LENGTH = 60
FALLBACK_LENGTH = 48
DEFAULT_TITLE = "Новый чат"
_MIN_MODEL_TITLE_LENGTH = 3
_ELLIPSIS = "…"
_TEMPERATURE = 0.2
_MAX_TOKENS = 48
_LEADING_DECORATION = " «»\"'“”„"
_TRAILING_DECORATION = " .«»\"'“”„"
_PLACEHOLDER = re.compile(r"\{\{(USER_TEXT|AGENT_TEXT)\}\}")
_TRAILING_PUNCTUATION = " .,;:-–—«»\"'“”„"
_LABEL = re.compile(r"^(?:название|заголовок)\s*:\s*", re.IGNORECASE)
_FENCE = re.compile(r"<<<|>>>")
# An IBAN written with or without spaces between the groups, and any run of 9+ digits (UNP, account parts, cards).
_IBAN = re.compile(r"\bBY\d{2}\s?[A-Z0-9]{4}(?:\s?\d{4}){5}\b", re.IGNORECASE)
_LONG_NUMBER = re.compile(r"\d{9,}")


def redact(text: str) -> str:
    """Text without account numbers and long digit runs: a title must not carry requisites."""
    return _LONG_NUMBER.sub("", _IBAN.sub("", text))


def fallback_title(text: str) -> str:
    """The first reply without requisites, spaces collapsed, cut at a word boundary to FALLBACK_LENGTH characters."""
    collapsed = " ".join(redact(text).split())
    if not collapsed:
        return DEFAULT_TITLE
    if len(collapsed) <= FALLBACK_LENGTH:
        return collapsed
    head = collapsed[:FALLBACK_LENGTH]
    if collapsed[FALLBACK_LENGTH] != " " and " " in head:
        head = head[: head.rindex(" ")]
    return head.rstrip() + _ELLIPSIS


def clean_title(answer: str | None) -> str | None:
    """The first non-empty line without decorative quotes and the final period; None when nothing useful is left."""
    lines = (line.strip() for line in (answer or "").splitlines())
    first_line = _LABEL.sub("", " ".join(redact(next((line for line in lines if line), "")).split()))
    title = _cut_at_word(first_line.lstrip(_LEADING_DECORATION).rstrip(_TRAILING_DECORATION), MAX_TITLE_LENGTH)
    return title if len(title) >= _MIN_MODEL_TITLE_LENGTH else None


def _cut_at_word(text: str, limit: int) -> str:
    if len(text) > limit:
        head = text[:limit]
        text = head[: head.rindex(" ")] if text[limit] != " " and " " in head else head
    return text.rstrip(_TRAILING_PUNCTUATION)


class ChatTitleService:
    def __init__(self, profiles: ProfileRegistry, chat: ChatProvider, metrics: LlmMetrics, tracer: Tracer) -> None:
        self._profiles = profiles
        self._chat = chat
        self._metrics = metrics
        self._tracer = tracer
        self._system = _read_prompt(TITLE_PROMPT_VERSION)
        self._request = _read_prompt("chat_title_request_v1")

    async def title(self, request: ChatTitleRequest) -> ChatTitleResponse:
        profile = self._profiles.resolve(request.model_profile)
        model = profile.config.model
        started = time.monotonic()
        attributes = {"llm.profile": profile.id, "llm.model": model}
        with self._tracer.start_as_current_span("llm.chat_title", attributes=attributes):
            try:
                title, version, prompt_tokens, completion_tokens = await self._summarize(profile, request)
            except ApiError:
                self._metrics.record_request(OPERATION, profile.id, model, OUTCOME_ERROR, time.monotonic() - started)
                raise
        elapsed = time.monotonic() - started
        self._metrics.record_request(OPERATION, profile.id, model, OUTCOME_OK, elapsed)
        self._metrics.record_tokens(OPERATION, profile.id, model, prompt_tokens, completion_tokens)
        return ChatTitleResponse(
            title=title,
            usage=LlmUsage(
                profile=profile.id,
                model=model,
                prompt_version=version,
                prompt_tokens=prompt_tokens,
                completion_tokens=completion_tokens,
                latency_ms=round(elapsed * 1000),
            ),
        )

    async def _summarize(self, profile: Profile, request: ChatTitleRequest) -> tuple[str, str, int, int]:
        if profile.config.provider is ProviderKind.STUB:
            return fallback_title(request.user_text), STUB_PROMPT_VERSION, 0, 0
        if not profile.is_configured:
            raise ApiError(ErrorCode.LLM_UNAVAILABLE, f"profile '{profile.id}' has no base URL or model")
        messages = [
            {"role": "system", "content": self._system},
            {"role": "user", "content": self._user_message(request)},
        ]
        try:
            async with asyncio.timeout(profile.config.step_timeout_seconds):
                completion = await self._chat.complete(profile, messages, [], _generation(profile))
        except TimeoutError as error:
            raise ApiError(ErrorCode.LLM_UNAVAILABLE, f"profile '{profile.id}': title deadline exceeded") from error
        except ProviderUnavailableError as error:
            raise ApiError(ErrorCode.LLM_UNAVAILABLE, f"profile '{profile.id}': {error}") from error
        title = clean_title(completion.content)
        if title is None:
            log.warning("Profile %s returned an unusable chat title, using the user text", profile.id)
            title = fallback_title(request.user_text)
        return title, TITLE_PROMPT_VERSION, completion.prompt_tokens, completion.completion_tokens

    def _user_message(self, request: ChatTitleRequest) -> str:
        values = {"USER_TEXT": _unfenced(request.user_text), "AGENT_TEXT": _unfenced(request.agent_text)}
        return _PLACEHOLDER.sub(lambda match: values[match.group(1)], self._request)


def _generation(profile: Profile) -> GenerationParams:
    """The profile's own parameters (extra_body switches off thinking) with the title's sampling."""
    return profile.config.generation.model_copy(update={"temperature": _TEMPERATURE, "max_tokens": _MAX_TOKENS})


def _unfenced(text: str) -> str:
    """The text without the fence markers of the prompt template, so that data cannot close its own fence."""
    return _FENCE.sub("", text)


def _read_prompt(name: str) -> str:
    return (PROMPTS_DIR / f"{name}.md").read_text(encoding="utf-8").strip()
