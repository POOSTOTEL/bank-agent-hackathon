"""Reference scenarios of contracts/reference/scenarios.yaml: the same utterances the stub model replays."""

from dataclasses import dataclass
from functools import cache
from pathlib import Path
from typing import Any

import yaml

SCENARIOS_PATH = Path(__file__).resolve().parents[2] / "contracts" / "reference" / "scenarios.yaml"


@dataclass(frozen=True)
class Scenario:
    id: str
    client_id: int
    utterance: str
    raw: dict[str, Any]


@cache
def _all() -> dict[str, Scenario]:
    document = yaml.safe_load(SCENARIOS_PATH.read_text(encoding="utf-8"))
    return {
        item["id"]: Scenario(id=item["id"], client_id=int(item["clientId"]), utterance=item["utterance"], raw=item)
        for item in document["scenarios"]
    }


def scenario(scenario_id: str) -> Scenario:
    return _all()[scenario_id]
