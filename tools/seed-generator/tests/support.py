"""Shared fixtures of generator tests."""
import copy
from datetime import date
from pathlib import Path

from seedgen import generator, integrity
from seedgen.catalog import THETA
from seedgen.cli import ADDED_CLIENT_IDS  # noqa: F401 - shared with the tests
from seedgen.dataset import Dataset

ORGANIZERS_DIR = Path(__file__).resolve().parents[3] / "docs" / "source" / "data"
TODAY = date(2026, 12, 1)
HISTORY_ONLY = frozenset({THETA.unp})

VASIN = 2000000020
PETROV = 2000000021
BELY = 2000000022
KHMURY = 2000000023
NEFTEKHIM = 2000000030
MOTODETAL = 2000000031
MINSKENERGO = 2000000032
POZHSNAB = 2000000033
TRICOLOR = 2000000040
FLORIST = 2000000044
SEWING_WORKSHOP = 2000000050
# Clients for edge scenarios: without documents.
WITHOUT_HISTORY = (KHMURY, 2000000024, POZHSNAB, 2000000034)
# Clients whose balance is below a month of regular payments.
SHORT_OF_MONEY = (BELY, MINSKENERGO, FLORIST)


def generated(today: date = TODAY) -> Dataset:
    return generator.generate(today, ORGANIZERS_DIR)


def editable_copy(dataset: Dataset) -> Dataset:
    return copy.deepcopy(dataset)


def value(document: dict, name: str) -> str | None:
    return integrity.requisites(document).get(name)


def set_value(document: dict, name: str, new_value: str) -> None:
    for attribute in document["attributes"]:
        if attribute["enumName"] == name:
            attribute["value"] = new_value


def paid_to(dataset: Dataset, client_id: int, recipient_name: str) -> list[dict]:
    return [document for document in dataset.documents[client_id]
            if value(document, "COMMON_COLUMNS_CONTRAGENT") == recipient_name]


def with_status(dataset: Dataset, client_id: int, status_name: str) -> list[dict]:
    return [document for document in dataset.documents[client_id] if document["status"]["name"] == status_name]
