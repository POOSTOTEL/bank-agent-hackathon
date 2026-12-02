"""Section 5.2 of the specification: bank data reaches only models inside the closed contour of the stand."""

import json
import os
import subprocess
from pathlib import Path
from urllib.parse import urlparse

LLM_SERVICE_CONTAINER = os.environ.get("E2E_LLM_SERVICE_CONTAINER", "bank-agent-llm-service-1")
MODEL_ADDRESS_VARIABLES = ("LLM_BASE_URL", "EMBEDDING_BASE_URL", "RERANK_BASE_URL", "STT_BASE_URL")
REPOSITORY_ROOT = Path(__file__).resolve().parents[2]


def _docker(*arguments: str) -> str:
    return subprocess.run(["docker", *arguments], capture_output=True, text=True, check=True).stdout


def _model_addresses(container: str) -> dict[str, str]:
    """Model addresses the running llm-service uses; the keys next to them are never read out."""
    environment = json.loads(_docker("inspect", "--format", "{{json .Config.Env}}", container))
    pairs = (entry.split("=", 1) for entry in environment)
    return {name: value for name, value in pairs if name in MODEL_ADDRESS_VARIABLES and value}


def _stand_services() -> set[str]:
    """Services of docker-compose.yml in every profile: a model of a profile that is not started is still inside."""
    listed = subprocess.run(
        ["docker", "compose", "--profile", "*", "config", "--services"],
        capture_output=True, text=True, check=True, cwd=REPOSITORY_ROOT,
    ).stdout
    return {line.strip() for line in listed.splitlines() if line.strip()}


def test_models_that_receive_bank_data_run_inside_the_stand() -> None:
    services = _stand_services()

    outside = {
        name: urlparse(address).hostname
        for name, address in _model_addresses(LLM_SERVICE_CONTAINER).items()
        if urlparse(address).hostname not in services
    }

    assert not outside, f"model providers outside the stand: {outside}"
