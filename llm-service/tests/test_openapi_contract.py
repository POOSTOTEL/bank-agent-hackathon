"""The OpenAPI document the service generates must describe the same API as contracts/openapi/llm-service.yaml."""

from typing import Any

import pytest
import yaml

from app.settings import SERVICE_ROOT
from tests.conftest import ServiceFactory

CONTRACT_PATH = SERVICE_ROOT.parent / "contracts" / "openapi" / "llm-service.yaml"
_DOCUMENTATION_KEYS = {"title", "description", "examples", "default"}
_NULL = {"type": "null"}


def _resolve(schema: dict[str, Any], document: dict[str, Any]) -> dict[str, Any]:
    while "$ref" in schema:
        schema = document["components"]["schemas"][schema["$ref"].rsplit("/", 1)[1]]
    return schema


def normalized(schema: dict[str, Any], document: dict[str, Any]) -> dict[str, Any]:
    """A schema with references inlined, documentation dropped and the spellings of "nullable" unified."""
    schema = {key: value for key, value in _resolve(schema, document).items() if key not in _DOCUMENTATION_KEYS}
    nullable = False
    for union in ("anyOf", "oneOf"):
        members = schema.get(union)
        if members and _NULL in members and len(members) == 2:
            other = next(member for member in members if member != _NULL)
            schema = {key: value for key, value in schema.items() if key != union} | normalized(other, document)
            nullable = True
    if isinstance(schema.get("type"), list):
        types = [item for item in schema["type"] if item != "null"]
        nullable = nullable or len(types) != len(schema["type"])
        schema["type"] = types[0]
    if "const" in schema:
        schema["enum"] = [schema.pop("const")]
    if schema.get("type") in ("number", "integer"):
        schema.pop("format", None)
    if "properties" in schema:
        schema["properties"] = {name: normalized(value, document) for name, value in schema["properties"].items()}
    if isinstance(schema.get("items"), dict):
        schema["items"] = normalized(schema["items"], document)
    if isinstance(schema.get("additionalProperties"), dict):
        schema["additionalProperties"] = normalized(schema["additionalProperties"], document)
    schema["required"] = sorted(schema.get("required", []))
    schema["nullable"] = nullable or schema.pop("nullable", False)
    return schema


def _content(content: dict[str, Any], document: dict[str, Any]) -> dict[str, Any]:
    return {media_type: normalized(item["schema"], document) for media_type, item in content.items()}


def described_api(document: dict[str, Any]) -> dict[str, Any]:
    api = {}
    for path, path_item in document["paths"].items():
        for method, operation in path_item.items():
            body = operation.get("requestBody")
            api[f"{method.upper()} {path}"] = {
                "operationId": operation["operationId"],
                "parameters": [
                    {
                        "name": parameter["name"],
                        "in": parameter["in"],
                        "required": parameter.get("required", False),
                        "schema": normalized(parameter["schema"], document),
                    }
                    for parameter in operation.get("parameters", [])
                ],
                "requestBody": body
                and {"required": body.get("required", False), "content": _content(body["content"], document)},
                "responses": {
                    str(status): _content(response.get("content", {}), document)
                    for status, response in operation["responses"].items()
                },
            }
    return api


@pytest.fixture
async def service_document(start_service: ServiceFactory) -> dict[str, Any]:
    async with start_service() as service:
        return (await service.client.get("/openapi.json")).json()


@pytest.fixture
def contract_document() -> dict[str, Any]:
    return yaml.safe_load(CONTRACT_PATH.read_text(encoding="utf-8"))


def test_service_describes_the_operations_of_the_contract(
    service_document: dict[str, Any], contract_document: dict[str, Any]
) -> None:
    service_api = described_api(service_document)
    contract_api = described_api(contract_document)

    assert sorted(service_api) == sorted(contract_api)
    for operation, contract in contract_api.items():
        assert service_api[operation] == contract, operation


def test_service_names_its_schemas_as_the_contract_does(
    service_document: dict[str, Any], contract_document: dict[str, Any]
) -> None:
    # Money is a constrained string that pydantic inlines; its pattern is compared with the operations.
    contract_names = set(contract_document["components"]["schemas"]) - {"Money"}

    assert set(service_document["components"]["schemas"]) == contract_names


def test_normalization_keeps_real_differences() -> None:
    document: dict[str, Any] = {"components": {"schemas": {}}}
    nullable = normalized({"type": ["string", "null"], "minLength": 1}, document)
    union = normalized({"anyOf": [{"type": "string", "minLength": 1}, {"type": "null"}], "title": "X"}, document)

    assert nullable == union
    assert nullable != normalized({"type": "string", "minLength": 1}, document)
    assert nullable != normalized({"type": ["string", "null"]}, document)
    assert normalized({"type": "object", "required": ["a"]}, document) != normalized({"type": "object"}, document)
