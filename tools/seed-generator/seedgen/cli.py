"""Shared parts of the command line scripts."""
import sys
from datetime import date, datetime, timedelta, timezone
from pathlib import Path

from seedgen import added_clients, integrity, report
from seedgen import dataset as datasets
from seedgen.catalog import THETA

REPOSITORY_ROOT = Path(__file__).resolve().parents[3]
DEFAULT_SEED_DIR = REPOSITORY_ROOT / "bank-mock" / "src" / "main" / "resources" / "seed"
DEFAULT_SOURCE_DIR = REPOSITORY_ROOT / "docs" / "source" / "data"
ADDED_CLIENT_IDS = frozenset(profile["id"] for profile in added_clients.PROFILES)

# Europe/Minsk has had no daylight saving time since 2011; the fixed offset avoids a dependency on tzdata.
_BANK_TIME_ZONE = timezone(timedelta(hours=3))


def today_at_bank() -> date:
    return datetime.now(_BANK_TIME_ZONE).date()


def use_utf8_output() -> None:
    """The Windows console defaults to a legacy code page that cannot print the report."""
    sys.stdout.reconfigure(encoding="utf-8")


def check_and_report(seed_dir: Path, source_dir: Path, today: date | None) -> int:
    """Prints the integrity report of the seed directory and returns the process exit code.

    Without the day, the set is checked against the day it was generated for.
    """
    dataset = datasets.read(seed_dir)
    history_end = today or integrity.latest_document_date(dataset)
    consistency = integrity.consistency_checks(dataset, frozenset({THETA.unp}))
    coverage = integrity.coverage_checks(dataset, history_end, datasets.read(source_dir), ADDED_CLIENT_IDS)
    print(report.render(seed_dir, history_end, consistency, coverage, dataset))
    return 1 if any(check.issues for check in consistency + coverage) else 0
