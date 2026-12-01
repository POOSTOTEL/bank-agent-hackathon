"""Calendar reference points the prompt and the reference scenarios resolve relative periods against."""

from dataclasses import dataclass
from datetime import date, timedelta


@dataclass(frozen=True)
class CalendarPoints:
    today: date

    def days_ago(self, days: int) -> date:
        return self.today - timedelta(days=days)

    def days_ahead(self, days: int) -> date:
        return self.today + timedelta(days=days)

    @property
    def month_start(self) -> date:
        return self.today.replace(day=1)

    @property
    def month_end(self) -> date:
        next_month_start = (self.month_start + timedelta(days=31)).replace(day=1)
        return next_month_start - timedelta(days=1)

    @property
    def prev_month_end(self) -> date:
        return self.month_start - timedelta(days=1)

    @property
    def prev_month_start(self) -> date:
        return self.prev_month_end.replace(day=1)

    @property
    def year_start(self) -> date:
        return self.today.replace(month=1, day=1)
