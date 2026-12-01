import unittest
from datetime import date

from seedgen import schedule
from seedgen.dice import Dice


def steps(dates: list[date]) -> list[int]:
    return [(later - earlier).days for earlier, later in zip(dates, dates[1:])]


class HistoryWindowTest(unittest.TestCase):

    def test_starts_six_months_before_today_and_ends_yesterday(self) -> None:
        self.assertEqual(schedule.history_window(date(2026, 12, 1)), (date(2026, 6, 1), date(2026, 11, 30)))

    def test_crosses_year_boundary(self) -> None:
        self.assertEqual(schedule.history_window(date(2027, 3, 15)), (date(2026, 9, 15), date(2027, 3, 14)))

    def test_clips_day_missing_in_the_start_month(self) -> None:
        self.assertEqual(schedule.history_window(date(2026, 8, 31))[0], date(2026, 2, 28))


class MonthlyDatesTest(unittest.TestCase):

    def test_pays_once_in_every_month_of_the_window(self) -> None:
        dates = schedule.monthly_dates(date(2026, 6, 1), date(2026, 11, 30), 5, Dice("rent"))

        self.assertEqual([(day.year, day.month) for day in dates],
                         [(2026, 6), (2026, 7), (2026, 8), (2026, 9), (2026, 10), (2026, 11)])

    def test_keeps_every_payment_within_one_day_of_the_nominal_day(self) -> None:
        for key in range(50):
            dates = schedule.monthly_dates(date(2026, 6, 1), date(2026, 11, 30), 12, Dice("shift", key))

            self.assertTrue(all(11 <= day.day <= 13 for day in dates), dates)

    def test_shifts_some_payments_from_the_nominal_day(self) -> None:
        days = set()
        for key in range(50):
            dates = schedule.monthly_dates(date(2026, 6, 1), date(2026, 11, 30), 12, Dice("shift", key))
            days.update(day.day for day in dates)

        self.assertEqual(days, {11, 12, 13})

    def test_keeps_monthly_rhythm_even_across_february(self) -> None:
        for key in range(200):
            dates = schedule.monthly_dates(date(2026, 11, 20), date(2027, 5, 19), 22, Dice("rhythm", key))

            self.assertEqual(len(dates), 6)
            self.assertTrue(all(28 <= step <= 31 for step in steps(dates)), dates)

    def test_skips_month_whose_nominal_day_is_outside_the_window(self) -> None:
        dates = schedule.monthly_dates(date(2026, 6, 10), date(2026, 11, 3), 5, Dice("partial"))

        self.assertEqual([day.month for day in dates], [7, 8, 9, 10])

    def test_never_leaves_the_window(self) -> None:
        for key in range(100):
            dates = schedule.monthly_dates(date(2026, 6, 5), date(2026, 11, 5), 5, Dice("edge", key))

            self.assertGreaterEqual(dates[0], date(2026, 6, 5))
            self.assertLessEqual(dates[-1], date(2026, 11, 5))

    def test_accepts_days_that_cannot_be_shifted_out_of_their_month(self) -> None:
        early = schedule.monthly_dates(date(2026, 6, 1), date(2027, 5, 31), 2, Dice("early"))
        late = schedule.monthly_dates(date(2026, 6, 1), date(2027, 5, 31), 27, Dice("late"))

        self.assertEqual([day.month for day in early], [6, 7, 8, 9, 10, 11, 12, 1, 2, 3, 4, 5])
        self.assertEqual([day.month for day in late], [6, 7, 8, 9, 10, 11, 12, 1, 2, 3, 4, 5])

    def test_rejects_days_that_a_shift_could_move_to_another_month(self) -> None:
        for day_of_month in (1, 28):
            with self.assertRaises(ValueError):
                schedule.monthly_dates(date(2026, 6, 1), date(2026, 11, 30), day_of_month, Dice("border"))


class ScatteredDatesTest(unittest.TestCase):

    def test_returns_distinct_sorted_days_inside_the_window(self) -> None:
        for key in range(50):
            dates = schedule.scattered_dates(date(2026, 6, 1), date(2026, 6, 10), 4, Dice("scatter", key))

            self.assertEqual(len(set(dates)), 4)
            self.assertEqual(dates, sorted(dates))
            self.assertTrue(all(date(2026, 6, 1) <= day <= date(2026, 6, 10) for day in dates))

    def test_reaches_both_ends_of_the_window(self) -> None:
        seen = set()
        for key in range(200):
            seen.update(schedule.scattered_dates(date(2026, 6, 1), date(2026, 6, 3), 1, Dice("ends", key)))

        self.assertEqual(seen, {date(2026, 6, 1), date(2026, 6, 2), date(2026, 6, 3)})

    def test_rejects_more_days_than_the_window_holds(self) -> None:
        with self.assertRaises(ValueError):
            schedule.scattered_dates(date(2026, 6, 1), date(2026, 6, 3), 4, Dice("many"))


if __name__ == "__main__":
    unittest.main()
