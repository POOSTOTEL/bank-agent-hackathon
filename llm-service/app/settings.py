"""Settings read from environment variables (docs/architecture.md, section 13)."""

from pathlib import Path

from pydantic import SecretStr
from pydantic_settings import BaseSettings, SettingsConfigDict

SERVICE_ROOT = Path(__file__).resolve().parent.parent
# The scenarios file belongs to the contracts module; the image keeps the same relative layout.
REFERENCE_SCENARIOS_PATH = SERVICE_ROOT.parent / "contracts" / "reference" / "scenarios.yaml"

# OpenAI-compatible SDKs refuse an empty key, while local model servers need none.
KEY_PLACEHOLDER = "not-required"


class Settings(BaseSettings):
    """An empty variable means "not set": docker compose passes every variable, filled or not."""

    model_config = SettingsConfigDict(env_ignore_empty=True, extra="ignore")

    llm_default_profile: str = "default"
    models_config_path: Path = SERVICE_ROOT / "config" / "models.yaml"
    stub_scenarios_path: Path = REFERENCE_SCENARIOS_PATH

    embedding_base_url: str = ""
    embedding_api_key: SecretStr = SecretStr("")
    embedding_model: str = ""
    embedding_dimensions: int = 1024
    embedding_batch_size: int = 64
    embedding_timeout_seconds: float = 20.0
    embedding_max_retries: int = 2

    rerank_base_url: str = ""
    rerank_api_key: SecretStr = SecretStr("")
    rerank_model: str = ""
    rerank_timeout_seconds: float = 15.0
    rerank_max_retries: int = 1

    stt_base_url: str = ""
    stt_api_key: SecretStr = SecretStr("")
    stt_model: str = ""
    stt_timeout_seconds: float = 60.0


def provider_key(key: SecretStr) -> str:
    return key.get_secret_value() or KEY_PLACEHOLDER
