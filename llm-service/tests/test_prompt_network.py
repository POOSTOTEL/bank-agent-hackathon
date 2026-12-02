"""Prompt checks on a real model: the first step of every reference scenario.

Run manually with the LLM_* variables set: `uv run pytest -m network`. The profile is LLM_DEFAULT_PROFILE.
"""

import os
from collections.abc import AsyncIterator
from datetime import date
from typing import Any

import httpx
import pytest

from app.main import create_app
from app.observability.telemetry import build_telemetry
from app.settings import Settings
from tests.agent_tools import AGENT_TOOLS
from tests.scenarios import first_step_request, load_scenarios, matches_expected

pytestmark = pytest.mark.network

TODAY = date(2026, 12, 1)
STEP_TIMEOUT_SECONDS = 90


@pytest.fixture
async def real_service() -> AsyncIterator[httpx.AsyncClient]:
    if not os.environ.get("LLM_BASE_URL"):
        pytest.skip("LLM_BASE_URL is not set")
    app = create_app(Settings(), build_telemetry([], [], []))
    async with (
        app.router.lifespan_context(app),
        httpx.AsyncClient(
            transport=httpx.ASGITransport(app=app), base_url="http://llm-service", timeout=STEP_TIMEOUT_SECONDS
        ) as client,
    ):
        yield client


@pytest.mark.parametrize("item", load_scenarios(), ids=lambda item: item["id"])
async def test_model_takes_the_expected_first_step(item: dict[str, Any], real_service: httpx.AsyncClient) -> None:
    response = await real_service.post("/v1/agent/step", json=first_step_request(item, TODAY, AGENT_TOOLS))

    assert response.status_code == 200, response.text
    step = response.json()
    assert matches_expected(item, step, TODAY), {"toolCalls": step["toolCalls"], "final": step["final"]}
