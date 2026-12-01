from pathlib import Path

import pytest
from pydantic import ValidationError

from app.errors import ApiError, ErrorCode
from app.profiles import load_profiles
from tests.conftest import ServiceFactory, step_request, user

MODELS_YAML = """
profiles:
  - id: default
    baseUrl: ${LLM_BASE_URL}
    model: ${LLM_MODEL}
    apiKeyEnv: LLM_API_KEY
    toolMode: json
    generation: {temperature: 0, maxTokens: 500}
    price: {inputPerMillionTokens: "0.28", outputPerMillionTokens: "1.10", currency: USD}
  - id: stub
    provider: stub
    model: stub
"""
ENVIRONMENT = {"LLM_BASE_URL": "http://models.local/v1", "LLM_MODEL": "qwen/test", "LLM_API_KEY": "sk-from-env"}


def write(tmp_path: Path, text: str) -> Path:
    path = tmp_path / "profiles.yaml"
    path.write_text(text, encoding="utf-8")
    return path


def test_error_codes_carry_the_status_and_retryability_of_the_contract() -> None:
    assert {code.code: (code.http_status, code.retryable) for code in ErrorCode} == {
        "LLM_UNAVAILABLE": (503, True),
        "LLM_INVALID_OUTPUT": (502, False),
        "MODEL_PROFILE_NOT_FOUND": (404, False),
        "SPEECH_NOT_RECOGNIZED": (422, False),
        "VALIDATION_FAILED": (422, False),
        "MALFORMED_REQUEST": (400, False),
        "INTERNAL_ERROR": (500, False),
    }


def test_profile_is_assembled_from_environment_variables(tmp_path: Path) -> None:
    registry = load_profiles(write(tmp_path, MODELS_YAML), "default", ENVIRONMENT)

    profile = registry.resolve(None)
    assert (profile.id, profile.config.base_url, profile.config.model) == (
        "default",
        "http://models.local/v1",
        "qwen/test",
    )
    assert profile.api_key.get_secret_value() == "sk-from-env"
    assert "sk-from-env" not in repr(profile)
    assert (profile.config.generation.temperature, profile.config.generation.max_tokens) == (0, 500)
    assert profile.is_configured
    assert registry.resolve("stub").is_configured
    assert registry.describe().model_dump(by_alias=True) == {
        "items": [
            {
                "id": "default",
                "model": "qwen/test",
                "toolMode": "JSON",
                "inputPricePerMillionTokens": "0.28",
                "outputPricePerMillionTokens": "1.10",
                "priceCurrency": "USD",
            },
            {
                "id": "stub",
                "model": "stub",
                "toolMode": "NATIVE",
                "inputPricePerMillionTokens": None,
                "outputPricePerMillionTokens": None,
                "priceCurrency": None,
            },
        ],
        "defaultProfile": "default",
    }


def test_profile_without_its_variables_is_listed_but_not_configured(tmp_path: Path) -> None:
    registry = load_profiles(write(tmp_path, MODELS_YAML), "stub", {})

    assert not registry.resolve("default").is_configured
    assert registry.resolve("default").api_key.get_secret_value() == ""
    assert registry.resolve(None).id == "stub"


def test_unknown_profile_is_reported_with_its_name(tmp_path: Path) -> None:
    registry = load_profiles(write(tmp_path, MODELS_YAML), "default", ENVIRONMENT)

    with pytest.raises(ApiError) as error:
        registry.resolve("missing")

    assert error.value.code is ErrorCode.MODEL_PROFILE_NOT_FOUND
    assert error.value.params == {"profile": "missing"}


def test_default_profile_must_be_described(tmp_path: Path) -> None:
    with pytest.raises(ValueError, match="Default profile 'fast' is not described"):
        load_profiles(write(tmp_path, MODELS_YAML), "fast", ENVIRONMENT)


def test_profile_ids_must_be_unique(tmp_path: Path) -> None:
    duplicated = "profiles:\n  - {id: a, provider: stub}\n  - {id: a, provider: stub}\n"

    with pytest.raises(ValueError, match="must be unique"):
        load_profiles(write(tmp_path, duplicated), "a", {})


def test_price_written_as_a_number_is_refused(tmp_path: Path) -> None:
    as_number = MODELS_YAML.replace('"0.28"', "0.28")

    with pytest.raises(ValidationError, match="inputPerMillionTokens"):
        load_profiles(write(tmp_path, as_number), "default", ENVIRONMENT)


def test_shipped_configuration_builds_the_default_profile_from_llm_variables() -> None:
    from app.settings import Settings

    registry = load_profiles(Settings().models_config_path, "default", ENVIRONMENT)

    described = {item.id: item for item in registry.describe().items}
    assert sorted(described) == ["default", "default-json", "stub"]
    assert (described["default"].model, described["default"].tool_mode) == ("qwen/test", "NATIVE")
    assert described["default-json"].tool_mode == "JSON"
    assert registry.resolve("default").config.base_url == "http://models.local/v1"
    assert registry.resolve("default").api_key.get_secret_value() == "sk-from-env"


async def test_lists_profiles_and_health(start_service: ServiceFactory) -> None:
    async with start_service() as service:
        models = await service.client.get("/v1/models")
        health = await service.client.get("/health")

    assert health.status_code == 200
    assert health.json() == {"status": "ok"}
    assert models.json()["defaultProfile"] == "native"
    assert [(item["id"], item["toolMode"]) for item in models.json()["items"]] == [
        ("native", "NATIVE"),
        ("json", "JSON"),
        ("stub", "NATIVE"),
    ]
    assert "sk-" not in models.text


async def test_validation_problem_lists_the_violated_fields(start_service: ServiceFactory) -> None:
    request = {"messages": [], "context": {"currentDate": "2026-12-01", "language": "ru"}}

    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", json=request)

    assert response.status_code == 422
    assert response.headers["content-type"] == "application/problem+json"
    problem = response.json()
    assert problem["type"] == "about:blank"
    assert problem["title"] == "Unprocessable Entity"
    assert problem["status"] == 422
    assert problem["code"] == "VALIDATION_FAILED"
    assert problem["retryable"] is False
    assert problem["instance"] == "/v1/agent/step"
    assert problem["detail"] == "Некоторые поля запроса заполнены неверно. Исправьте их и повторите."
    assert sorted(violation["field"] for violation in problem["violations"]) == ["context.clientName", "messages"]


async def test_broken_json_is_a_malformed_request_in_the_asked_language(start_service: ServiceFactory) -> None:
    headers = {"Content-Type": "application/json", "Accept-Language": "en-US,en;q=0.9"}

    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", content=b'{"messages": [', headers=headers)

    assert response.status_code == 400
    assert response.json()["code"] == "MALFORMED_REQUEST"
    assert response.json()["detail"] == "The request is malformed. Check the data format and try again."


async def test_unknown_path_is_a_problem_too(start_service: ServiceFactory) -> None:
    async with start_service() as service:
        response = await service.client.get("/v1/unknown")

    assert response.status_code == 404
    assert response.headers["content-type"] == "application/problem+json"
    assert (response.json()["status"], response.json()["title"]) == (404, "Not Found")


async def test_unexpected_failure_is_an_internal_error_without_details(
    start_service: ServiceFactory, monkeypatch: pytest.MonkeyPatch
) -> None:
    def explode(*_: object, **__: object) -> None:
        raise RuntimeError("secret internals")

    monkeypatch.setattr("app.stub.model.StubModel.step", explode)

    async with start_service() as service:
        response = await service.client.post("/v1/agent/step", json=step_request([user("Привет")], profile="stub"))

    assert response.status_code == 500
    assert response.json()["code"] == "INTERNAL_ERROR"
    assert "secret internals" not in response.text
    assert "Traceback" not in response.text
