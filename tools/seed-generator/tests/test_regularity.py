import unittest
from datetime import date
from decimal import Decimal

from seedgen import regularity


def payments(*rows: tuple[str, str]) -> list[tuple[date, Decimal]]:
    return [(date.fromisoformat(day), Decimal(amount)) for day, amount in rows]


class RegularSeriesTest(unittest.TestCase):

    def test_three_monthly_payments_of_close_amounts_are_regular(self) -> None:
        series = payments(("2026-09-05", "1450.00"), ("2026-10-06", "1460.00"), ("2026-11-05", "1440.00"))

        self.assertTrue(regularity.is_regular_series(series))

    def test_two_payments_are_not_enough(self) -> None:
        series = payments(("2026-10-05", "1450.00"), ("2026-11-05", "1450.00"))

        self.assertFalse(regularity.is_regular_series(series))

    def test_step_borders_are_28_and_31_days(self) -> None:
        shortest = payments(("2026-02-01", "100.00"), ("2026-03-01", "100.00"), ("2026-03-29", "100.00"))
        longest = payments(("2026-07-01", "100.00"), ("2026-08-01", "100.00"), ("2026-09-01", "100.00"))
        too_short = payments(("2026-02-01", "100.00"), ("2026-03-01", "100.00"), ("2026-03-28", "100.00"))
        too_long = payments(("2026-07-01", "100.00"), ("2026-08-01", "100.00"), ("2026-09-02", "100.00"))

        self.assertTrue(regularity.is_regular_series(shortest))
        self.assertTrue(regularity.is_regular_series(longest))
        self.assertFalse(regularity.is_regular_series(too_short))
        self.assertFalse(regularity.is_regular_series(too_long))

    def test_amount_spread_border_is_fifteen_percent_of_median(self) -> None:
        at_border = payments(("2026-09-05", "100.00"), ("2026-10-05", "107.50"), ("2026-11-05", "116.12"))
        over_border = payments(("2026-09-05", "100.00"), ("2026-10-05", "107.50"), ("2026-11-05", "116.13"))

        self.assertTrue(regularity.is_regular_series(at_border))
        self.assertFalse(regularity.is_regular_series(over_border))

    def test_order_of_payments_does_not_matter(self) -> None:
        series = payments(("2026-11-05", "100.00"), ("2026-09-05", "100.00"), ("2026-10-05", "100.00"))

        self.assertTrue(regularity.is_regular_series(series))


class RegularRunTest(unittest.TestCase):

    def test_finds_monthly_run_inside_irregular_history(self) -> None:
        history = payments(("2026-06-02", "900.00"), ("2026-09-05", "100.00"), ("2026-10-05", "100.00"),
                           ("2026-11-05", "100.00"))

        self.assertFalse(regularity.is_regular_series(history))
        self.assertTrue(regularity.contains_regular_run(history))

    def test_scattered_payments_have_no_run(self) -> None:
        history = payments(("2026-06-02", "900.00"), ("2026-06-20", "400.00"), ("2026-09-05", "100.00"),
                           ("2026-11-05", "650.00"))

        self.assertFalse(regularity.contains_regular_run(history))


if __name__ == "__main__":
    unittest.main()
