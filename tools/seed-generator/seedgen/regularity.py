"""What the data set calls a regular monthly payment.

Mirrors the default thresholds of the forecast (docs/tasks/T13-forecast-processor.md): at least three executed
payments to one recipient, about a month apart, with amounts within 15%.
"""
from collections.abc import Sequence
from datetime import date
from decimal import Decimal
from statistics import median

from seedgen.schedule import MAX_MONTHLY_STEP_DAYS, MIN_MONTHLY_STEP_DAYS

MIN_PAYMENTS = 3
MAX_AMOUNT_SPREAD = Decimal("0.15")

Payment = tuple[date, Decimal]


def is_regular_series(payments: Sequence[Payment]) -> bool:
    """Whether all payments to one recipient together form a monthly rhythm."""
    if len(payments) < MIN_PAYMENTS:
        return False
    ordered = sorted(payments)
    days = [day for day, _ in ordered]
    amounts = [amount for _, amount in ordered]
    monthly = all(MIN_MONTHLY_STEP_DAYS <= (later - earlier).days <= MAX_MONTHLY_STEP_DAYS
                  for earlier, later in zip(days, days[1:]))
    return monthly and max(amounts) - min(amounts) <= MAX_AMOUNT_SPREAD * median(amounts)


def contains_regular_run(payments: Sequence[Payment]) -> bool:
    """Whether some consecutive payments could be mistaken for a regular one."""
    ordered = sorted(payments)
    return any(is_regular_series(ordered[start:start + MIN_PAYMENTS])
               for start in range(len(ordered) - MIN_PAYMENTS + 1))
