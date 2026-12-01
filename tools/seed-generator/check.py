"""Checks the integrity of a seed directory of bank-mock.

python tools/seed-generator/check.py [DIR] [--today YYYY-MM-DD] [--source DIR]
"""
import argparse
import sys
from datetime import date
from pathlib import Path

from seedgen import cli


def main() -> int:
    parser = argparse.ArgumentParser(description="Проверка целостности синтетических данных bank-mock")
    parser.add_argument("seed_dir", type=Path, nargs="?", default=cli.DEFAULT_SEED_DIR, help="каталог сидов")
    parser.add_argument("--today", type=date.fromisoformat,
                        help="день, которым должна заканчиваться история (по умолчанию дата последнего документа)")
    parser.add_argument("--source", type=Path, default=cli.DEFAULT_SOURCE_DIR,
                        help="каталог с данными организаторов")
    arguments = parser.parse_args()
    cli.use_utf8_output()
    return cli.check_and_report(arguments.seed_dir, arguments.source, arguments.today)


if __name__ == "__main__":
    sys.exit(main())
