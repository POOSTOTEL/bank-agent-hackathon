"""Generates synthetic bank data for bank-mock and checks its integrity.

python tools/seed-generator/generate.py [--today YYYY-MM-DD] [--out DIR] [--source DIR]
"""
import argparse
import sys
from datetime import date
from pathlib import Path

from seedgen import cli, generator
from seedgen import dataset as datasets


def main() -> int:
    parser = argparse.ArgumentParser(description="Генерация синтетических данных банка для bank-mock")
    parser.add_argument("--today", type=date.fromisoformat, default=cli.today_at_bank(),
                        help="день, которым заканчивается история (по умолчанию сегодня по времени Минска)")
    parser.add_argument("--out", type=Path, default=cli.DEFAULT_SEED_DIR, help="каталог сидов bank-mock")
    parser.add_argument("--source", type=Path, default=cli.DEFAULT_SOURCE_DIR,
                        help="каталог с данными организаторов")
    arguments = parser.parse_args()
    cli.use_utf8_output()
    datasets.write(generator.generate(arguments.today, arguments.source), arguments.out)
    return cli.check_and_report(arguments.out, arguments.source, arguments.today)


if __name__ == "__main__":
    sys.exit(main())
