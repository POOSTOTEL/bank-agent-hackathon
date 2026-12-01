"""Dates of payments inside the history window."""
import calendar
from datetime import date, timedelta

from seedgen.dice import Dice

HISTORY_MONTHS = 6
MAX_DAY_SHIFT = 1
# A monthly payment keeps this distance from the previous one, otherwise it stops looking regular
# to the forecast (docs/tasks/T13-forecast-processor.md: step of 28-31 days).
MIN_MONTHLY_STEP_DAYS = 28
MAX_MONTHLY_STEP_DAYS = 31
# A shifted payment must stay inside its own month, February included.
FIRST_REGULAR_DAY = 1 + MAX_DAY_SHIFT
LAST_REGULAR_DAY = 28 - MAX_DAY_SHIFT


def history_window(today: date) -> tuple[date, date]:
    """First and last day of executed history: six months back from today, up to yesterday."""
    return _months_before(today, HISTORY_MONTHS), today - timedelta(days=1)


def monthly_dates(first_day: date, last_day: date, day_of_month: int, dice: Dice) -> list[date]:
    """One date per month near the given day, shifted by at most a day without breaking the monthly rhythm."""
    if not FIRST_REGULAR_DAY <= day_of_month <= LAST_REGULAR_DAY:
        raise ValueError(
            f"Day of month must be between {FIRST_REGULAR_DAY} and {LAST_REGULAR_DAY}: {day_of_month}")
    dates: list[date] = []
    for nominal in _nominal_days(first_day, last_day, day_of_month):
        candidates = [
            shifted
            for shifted in (nominal + timedelta(days=shift) for shift in range(-MAX_DAY_SHIFT, MAX_DAY_SHIFT + 1))
            if first_day <= shifted <= last_day and (not dates or _keeps_rhythm(dates[-1], shifted))
        ]
        if candidates:
            dates.append(dice.pick(candidates))
    return dates


def scattered_dates(first_day: date, last_day: date, count: int, dice: Dice) -> list[date]:
    """Distinct days of the window in ascending order."""
    days_in_window = (last_day - first_day).days + 1
    if count > days_in_window:
        raise ValueError(f"Cannot place {count} payments on {days_in_window} days")
    chosen: set[date] = set()
    while len(chosen) < count:
        chosen.add(first_day + timedelta(days=dice.between(0, days_in_window - 1)))
    return sorted(chosen)


def _months_before(day: date, months: int) -> date:
    month_index = day.year * 12 + day.month - 1 - months
    year, month = divmod(month_index, 12)
    last_day_of_month = calendar.monthrange(year, month + 1)[1]
    return date(year, month + 1, min(day.day, last_day_of_month))


def _nominal_days(first_day: date, last_day: date, day_of_month: int) -> list[date]:
    days = []
    month_start = first_day.replace(day=1)
    while month_start <= last_day:
        nominal = month_start.replace(day=day_of_month)
        if first_day <= nominal <= last_day:
            days.append(nominal)
        month_start += timedelta(days=calendar.monthrange(month_start.year, month_start.month)[1])
    return days


def _keeps_rhythm(previous: date, current: date) -> bool:
    return MIN_MONTHLY_STEP_DAYS <= (current - previous).days <= MAX_MONTHLY_STEP_DAYS
