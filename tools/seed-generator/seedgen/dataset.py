"""The seed directory of bank-mock: five kinds of JSON files."""
import json
from dataclasses import dataclass
from pathlib import Path

_CLIENTS = "clients.json"
_BALANCES = "balances.json"
_COUNTERPARTIES = "counterparties.json"
_CLIENT_COUNTERPARTIES = "client_counterparties.json"
_DOCUMENTS = "documents"


@dataclass(frozen=True)
class Dataset:
    """Bank data in the shape of the seed files; documents are grouped by client identifier."""

    clients: list[dict]
    balances: list[dict]
    counterparties: list[dict]
    client_counterparties: list[dict]
    documents: dict[int, list[dict]]


def read(directory: Path) -> Dataset:
    documents = {int(path.stem): _load(path) for path in sorted((directory / _DOCUMENTS).glob("*.json"))}
    return Dataset(_load(directory / _CLIENTS), _load(directory / _BALANCES), _load(directory / _COUNTERPARTIES),
                   _load(directory / _CLIENT_COUNTERPARTIES), documents)


def write(dataset: Dataset, directory: Path) -> None:
    """Replaces the seed files; document files of clients that no longer have documents are removed."""
    documents_dir = directory / _DOCUMENTS
    documents_dir.mkdir(parents=True, exist_ok=True)
    for stale in documents_dir.glob("*.json"):
        stale.unlink()
    _dump(directory / _CLIENTS, dataset.clients)
    _dump(directory / _BALANCES, dataset.balances)
    _dump(directory / _COUNTERPARTIES, dataset.counterparties)
    _dump(directory / _CLIENT_COUNTERPARTIES, dataset.client_counterparties)
    for client_id, documents in dataset.documents.items():
        _dump(documents_dir / f"{client_id}.json", documents)


def _load(path: Path) -> list[dict]:
    return json.loads(path.read_text(encoding="utf-8"))


def _dump(path: Path, content: list[dict]) -> None:
    # Fixed line endings keep the files identical on Windows and Linux.
    with path.open("w", encoding="utf-8", newline="\n") as file:
        file.write(json.dumps(content, ensure_ascii=False, indent=2) + "\n")
