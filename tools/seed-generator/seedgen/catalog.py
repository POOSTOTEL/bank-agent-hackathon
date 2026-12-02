"""Clients and counterparties of the data set: the organizers' ones with corrections, plus the added ones."""
import json
from collections.abc import Iterable
from dataclasses import dataclass, replace
from pathlib import Path

from seedgen import iban
from seedgen.banks import SBER

BANK_NAME = SBER.name
BANK_BIC = SBER.bic

OFFICE_LANDLORD = "CP-018"
WAREHOUSE_LANDLORD = "CP-019"
TAX_OFFICE = "CP-020"
TELECOM_OPERATOR = "CP-021"
PAYROLL_BANK = "CP-022"

# The organizers list both accounts of a counterparty under one identifier; the second record gets its own.
_SECOND_ACCOUNT_IDS = {"CP-007": "CP-016", "CP-010": "CP-017"}
# The organizers left these mandatory profile fields empty for one client each.
_LEGAL_FORM_IDS = {"ИП": 2, "ЮЛ": 1}
# Accounts of the organizers' counterparties differ only by this serial (33-47); added ones continue it.
_ADDED_ACCOUNT_BBAN = "BPSB30121962750139{serial:02d}0000"


@dataclass(frozen=True)
class Counterparty:
    """A recipient of payments. Without id it is absent from the bank directory and known only from history."""

    id: str | None
    name: str
    unp: str
    account: str
    bank: str = BANK_NAME
    bic: str = BANK_BIC

    def as_directory_record(self) -> dict:
        return {"counterparty_id": self.id, "name": self.name, "unp": self.unp, "account": self.account,
                "bank": self.bank, "bic": self.bic}


def _added_account(serial: int) -> str:
    return iban.with_check_digits(_ADDED_ACCOUNT_BBAN.format(serial=serial))


# ООО Тета appears in the organizers' documents but not in their directory. It stays that way on purpose:
# the only recipient that can be found through payment history alone.
THETA = Counterparty(None, "ООО Тета", "200000108", _added_account(48))

_ADDED_TO_DIRECTORY = (
    # ООО Сигма is paid in the organizers' documents and linked as CP-011, but missing from their directory.
    Counterparty("CP-011", "ООО Сигма", "200000111", _added_account(49)),
    Counterparty(OFFICE_LANDLORD, "ООО Бизнес-центр Меридиан", "200000116", _added_account(50)),
    Counterparty(WAREHOUSE_LANDLORD, "ООО Складской комплекс Орбита", "200000117", _added_account(51)),
    Counterparty(TAX_OFFICE, "Налоговая инспекция Северного района", "200000118", _added_account(52)),
    Counterparty(TELECOM_OPERATOR, "ООО Телеком Сфера", "200000119", _added_account(53)),
    Counterparty(PAYROLL_BANK, "ОАО СБЕР БАНК, зарплатный проект", "200000120", _added_account(54)),
    Counterparty("CP-023", "ООО Вектор", "200000121", _added_account(55)),
    Counterparty("CP-024", "ООО Вектор Плюс", "200000122", _added_account(56)),
)


@dataclass(frozen=True)
class Catalog:
    """clients are profiles in the bank API shape; directory is ordered by identifier."""

    clients: tuple[dict, ...]
    directory: tuple[Counterparty, ...]
    history_only: tuple[Counterparty, ...]

    def with_added(self, clients: Iterable[dict], directory: Iterable[Counterparty]) -> "Catalog":
        """The catalog extended with clients and directory records that the organizers do not have."""
        merged = sorted((*self.directory, *directory), key=lambda counterparty: counterparty.id)
        return replace(self, clients=(*self.clients, *clients), directory=tuple(merged))

    def recipient(self, key: str) -> Counterparty:
        """Finds a recipient by directory identifier or, for a history-only one, by name."""
        for counterparty in (*self.directory, *self.history_only):
            if key in (counterparty.id, counterparty.name):
                return counterparty
        raise KeyError(f"Unknown recipient {key}")


def load(source_dir: Path) -> Catalog:
    """Reads the organizers' clients and counterparties and applies the corrections."""
    clients = tuple(_corrected_profile(profile) for profile in _read(source_dir / "clients.json"))
    directory = _corrected_directory(_read(source_dir / "counterparties.json")) + list(_ADDED_TO_DIRECTORY)
    return Catalog(clients, tuple(sorted(directory, key=lambda counterparty: counterparty.id)), (THETA,))


def _read(path: Path) -> list[dict]:
    return json.loads(path.read_text(encoding="utf-8"))


def _corrected_profile(profile: dict) -> dict:
    legal_form = profile["type"]
    branch = profile["branch"]
    return {
        **profile,
        "type": {**legal_form, "id": legal_form["id"] or _LEGAL_FORM_IDS[legal_form["nameShort"]]},
        "branch": {**branch, "bic": branch["bic"] or BANK_BIC},
        "accounts": [_with_valid_check_digits(account) for account in profile["accounts"]],
    }


def _corrected_directory(records: list[dict]) -> list[Counterparty]:
    directory: list[Counterparty] = []
    used_ids: set[str] = set()
    for record in records:
        record_id = record["counterparty_id"]
        if record_id in used_ids:
            record_id = _SECOND_ACCOUNT_IDS[record_id]
        used_ids.add(record_id)
        directory.append(Counterparty(record_id, record["name"], record["unp"],
                                      _with_valid_check_digits(record["account"]), record["bank"], record["bic"]))
    return directory


def _with_valid_check_digits(account: str) -> str:
    return iban.with_check_digits(account[4:])
