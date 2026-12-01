"""Text report of the integrity check for the console."""
from collections import Counter
from datetime import date
from decimal import Decimal
from pathlib import Path

from seedgen import documents, integrity
from seedgen.dataset import Dataset
from seedgen.integrity import Check

_PASSED = "[ok]  "
_FAILED = "[FAIL]"
_CLIENT_COLUMNS = ("клиент", "счетов", "остаток BYN", "справочник", "документов", "регулярных", "статусы документов")


def render(seed_dir: Path, today: date, consistency: list[Check], coverage: list[Check], dataset: Dataset) -> str:
    issues = sum(len(check.issues) for check in consistency + coverage)
    lines = [f"Набор: {seed_dir}", f"История до: {documents.bank_date(today)}", ""]
    lines += _section("Согласованность данных (виды расхождений из docs/source/data.md)", consistency)
    lines += _section("Состав набора по заданию T02", coverage)
    lines += ["Клиенты", *_client_table(dataset), "", f"Найдено расхождений: {issues}"]
    return "\n".join(lines)


def _section(title: str, checks: list[Check]) -> list[str]:
    lines = [title]
    for check in checks:
        lines.append(f"  {_FAILED if check.issues else _PASSED} {check.title}")
        lines += [f"         - {issue}" for issue in check.issues]
    return lines + [""]


def _client_table(dataset: Dataset) -> list[str]:
    rows = [_CLIENT_COLUMNS] + [_client_row(dataset, client) for client in dataset.clients]
    widths = [max(len(row[column]) for row in rows) for column in range(len(_CLIENT_COLUMNS))]
    return ["  " + "  ".join(cell.ljust(width) for cell, width in zip(row, widths)).rstrip() for row in rows]


def _client_row(dataset: Dataset, client: dict) -> tuple[str, ...]:
    client_id = client["id"]
    client_documents = dataset.documents.get(client_id, [])
    balance = sum((Decimal(row["balance"]) for row in dataset.balances if row["clientId"] == client_id), Decimal(0))
    directory = sum(1 for link in dataset.client_counterparties if link["clientId"] == client_id)
    statuses = Counter(document["status"]["name"] for document in client_documents)
    return (
        str(client_id),
        str(len(client["accounts"])),
        str(balance) if client["accounts"] else "-",
        str(directory),
        str(len(client_documents)),
        str(len(integrity.regular_recipients(client_documents))),
        ", ".join(f"{name} {count}" for name, count in sorted(statuses.items())) or "-",
    )
