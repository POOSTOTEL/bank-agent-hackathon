"""Chat completions of an OpenAI-compatible provider, one SDK client per profile."""

from dataclasses import dataclass
from typing import Any

import openai

from app.profiles import GenerationParams, Profile
from app.providers.errors import ProviderUnavailableError
from app.settings import KEY_PLACEHOLDER


@dataclass(frozen=True)
class ProviderToolCall:
    id: str
    name: str
    arguments: str


@dataclass(frozen=True)
class ChatCompletion:
    content: str | None
    tool_calls: list[ProviderToolCall]
    prompt_tokens: int
    completion_tokens: int
    raw: str


class ChatProvider:
    def __init__(self) -> None:
        self._clients: dict[str, openai.AsyncOpenAI] = {}

    async def complete(
        self,
        profile: Profile,
        messages: list[dict[str, Any]],
        tools: list[dict[str, Any]],
        generation: GenerationParams | None = None,
    ) -> ChatCompletion:
        """One completion; transient provider failures are retried by the SDK up to the profile's limit.

        `generation` replaces the profile's sampling parameters for calls that need their own.
        """
        generation = generation or profile.config.generation
        params: dict[str, Any] = {"model": profile.config.model, "messages": messages}
        if tools:
            params["tools"] = tools
        if generation.temperature is not None:
            params["temperature"] = generation.temperature
        if generation.max_tokens is not None:
            params["max_tokens"] = generation.max_tokens
        if generation.extra_body:
            params["extra_body"] = generation.extra_body
        try:
            response = await self._client(profile).chat.completions.with_raw_response.create(**params)
            completion = response.parse()
        except openai.APIError as error:
            raise ProviderUnavailableError(f"chat completion failed: {type(error).__name__}: {error}") from error
        if not completion.choices:
            raise ProviderUnavailableError("chat completion has no choices")
        message = completion.choices[0].message
        usage = completion.usage
        return ChatCompletion(
            content=message.content,
            tool_calls=[
                ProviderToolCall(id=call.id or "", name=call.function.name, arguments=call.function.arguments)
                for call in message.tool_calls or []
                if call.type == "function"
            ],
            prompt_tokens=usage.prompt_tokens if usage else 0,
            completion_tokens=usage.completion_tokens if usage else 0,
            raw=response.text,
        )

    async def close(self) -> None:
        for client in self._clients.values():
            await client.close()

    def _client(self, profile: Profile) -> openai.AsyncOpenAI:
        client = self._clients.get(profile.id)
        if client is None:
            client = openai.AsyncOpenAI(
                api_key=profile.api_key.get_secret_value() or KEY_PLACEHOLDER,
                base_url=profile.config.base_url,
                timeout=profile.config.request_timeout_seconds,
                max_retries=profile.config.max_retries,
            )
            self._clients[profile.id] = client
        return client
