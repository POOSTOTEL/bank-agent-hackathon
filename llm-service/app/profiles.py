"""Model profiles of config/models.yaml: which model answers an agent step and how it is called."""

import os
import re
from collections.abc import Mapping
from enum import StrEnum
from pathlib import Path
from typing import Annotated, Any

import yaml
from pydantic import BaseModel, BeforeValidator, ConfigDict, Field, SecretStr, StringConstraints
from pydantic.alias_generators import to_camel

from app.errors import ApiError, ErrorCode
from app.schemas import MONEY_PATTERN, ModelProfile, ModelProfileList, ToolMode

_ENV_REFERENCE = re.compile(r"\$\{([A-Z0-9_]+)\}")

# Prices are money: a YAML number would pass through float, so only quoted decimal strings are accepted.
PriceString = Annotated[str, StringConstraints(pattern=MONEY_PATTERN, strict=True)]


class ProviderKind(StrEnum):
    OPENAI = "openai"
    STUB = "stub"


def _upper(value: object) -> object:
    return value.upper() if isinstance(value, str) else value


class _ConfigModel(BaseModel):
    model_config = ConfigDict(alias_generator=to_camel, populate_by_name=True, extra="forbid", frozen=True)


class GenerationParams(_ConfigModel):
    temperature: float | None = None
    max_tokens: int | None = None
    # Provider-specific request fields (routing, reasoning switches) passed through as they are.
    extra_body: dict[str, Any] = Field(default_factory=dict)


class Price(_ConfigModel):
    input_per_million_tokens: PriceString
    output_per_million_tokens: PriceString
    currency: str


class ProfileConfig(_ConfigModel):
    id: Annotated[str, StringConstraints(min_length=1)]
    provider: ProviderKind = ProviderKind.OPENAI
    base_url: str = ""
    model: str = ""
    api_key_env: str | None = None
    tool_mode: Annotated[ToolMode, BeforeValidator(_upper)] = ToolMode.NATIVE
    generation: GenerationParams = GenerationParams()
    price: Price | None = None
    request_timeout_seconds: float = 20.0
    max_retries: int = 2
    # Kept below the 60 s the agent waits for a step, so that it gets a problem instead of a timeout.
    step_timeout_seconds: float = 50.0


class Profile(BaseModel):
    """A profile ready for use: environment references resolved, the key read from its variable."""

    model_config = ConfigDict(frozen=True)

    config: ProfileConfig
    api_key: SecretStr

    @property
    def id(self) -> str:
        return self.config.id

    @property
    def is_configured(self) -> bool:
        return self.config.provider is ProviderKind.STUB or bool(self.config.base_url and self.config.model)

    def describe(self) -> ModelProfile:
        price = self.config.price
        return ModelProfile(
            id=self.config.id,
            model=self.config.model,
            tool_mode=self.config.tool_mode,
            input_price_per_million_tokens=price.input_per_million_tokens if price else None,
            output_price_per_million_tokens=price.output_per_million_tokens if price else None,
            price_currency=price.currency if price else None,
        )


class ProfileRegistry:
    def __init__(self, profiles: list[Profile], default_profile: str) -> None:
        self._profiles = {profile.id: profile for profile in profiles}
        if len(self._profiles) != len(profiles):
            raise ValueError("Profile ids in the models configuration must be unique")
        if default_profile not in self._profiles:
            raise ValueError(f"Default profile '{default_profile}' is not described in the models configuration")
        self._default_profile = default_profile

    def resolve(self, profile_id: str | None) -> Profile:
        requested = profile_id or self._default_profile
        profile = self._profiles.get(requested)
        if profile is None:
            raise ApiError(
                ErrorCode.MODEL_PROFILE_NOT_FOUND, f"profile '{requested}' is not configured", profile=requested
            )
        return profile

    def uses(self, provider: ProviderKind) -> bool:
        return any(profile.config.provider is provider for profile in self._profiles.values())

    def api_keys(self) -> list[SecretStr]:
        return [profile.api_key for profile in self._profiles.values()]

    def describe(self) -> ModelProfileList:
        return ModelProfileList(
            items=[profile.describe() for profile in self._profiles.values()],
            default_profile=self._default_profile,
        )


def _expand(value: object, environment: Mapping[str, str]) -> object:
    """Replaces ${VARIABLE} in every string of the document; an unset variable becomes an empty string."""
    if isinstance(value, str):
        return _ENV_REFERENCE.sub(lambda match: environment.get(match.group(1), ""), value)
    if isinstance(value, list):
        return [_expand(item, environment) for item in value]
    if isinstance(value, dict):
        return {key: _expand(item, environment) for key, item in value.items()}
    return value


def load_profiles(
    config_path: Path, default_profile: str, environment: Mapping[str, str] | None = None
) -> ProfileRegistry:
    env = os.environ if environment is None else environment
    document = yaml.safe_load(config_path.read_text(encoding="utf-8")) or {}
    profiles = []
    for raw in document.get("profiles", []):
        config = ProfileConfig.model_validate(_expand(raw, env))
        key = env.get(config.api_key_env, "") if config.api_key_env else ""
        profiles.append(Profile(config=config, api_key=SecretStr(key)))
    return ProfileRegistry(profiles, default_profile)
