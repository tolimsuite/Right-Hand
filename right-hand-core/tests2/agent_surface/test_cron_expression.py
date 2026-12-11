"""Behavior checks for five-field cron parsing and minute matching."""

import unittest
from datetime import UTC, datetime

from automations.cron import CronExpression

MONDAY = datetime(2026, 1, 5, 9, 0, tzinfo=UTC)
FRIDAY = datetime(2026, 1, 9, 9, 0, tzinfo=UTC)
TUESDAY_THE_13TH = datetime(2026, 1, 13, 9, 0, tzinfo=UTC)


class CronMatchTest(unittest.TestCase):
    def test_a_five_minute_step_matches_only_stepped_minutes(self):
        cron = CronExpression.parse("*/5 * * * *")

        self.assertTrue(cron.matches(MONDAY.replace(minute=0)))
        self.assertTrue(cron.matches(MONDAY.replace(minute=5)))
        self.assertTrue(cron.matches(MONDAY.replace(minute=55)))
        self.assertFalse(cron.matches(MONDAY.replace(minute=6)))

    def test_every_minute_matches_any_calendar_minute(self):
        cron = CronExpression.parse("* * * * *")

        self.assertTrue(cron.matches(MONDAY))
        self.assertTrue(cron.matches(FRIDAY.replace(hour=23, minute=59)))

    def test_seconds_are_ignored_at_minute_granularity(self):
        cron = CronExpression.parse("*/5 * * * *")

        self.assertTrue(cron.matches(MONDAY.replace(minute=5, second=30, microsecond=500)))
        self.assertFalse(cron.matches(MONDAY.replace(minute=6, second=59)))

    def test_a_fixed_weekday_window_matches_only_working_hours(self):
        cron = CronExpression.parse("15 9 * * 1-5")

        self.assertTrue(cron.matches(MONDAY.replace(minute=15)))
        self.assertFalse(cron.matches(MONDAY.replace(minute=16)))
        self.assertFalse(cron.matches(FRIDAY.replace(hour=10, minute=15)))
        saturday = datetime(2026, 1, 10, 9, 15, tzinfo=UTC)
        self.assertFalse(cron.matches(saturday))

    def test_lists_ranges_and_single_value_steps_are_supported(self):
        cron = CronExpression.parse("0,30 6-8 * * *")

        self.assertTrue(cron.matches(MONDAY.replace(hour=6, minute=0)))
        self.assertTrue(cron.matches(MONDAY.replace(hour=8, minute=30)))
        self.assertFalse(cron.matches(MONDAY.replace(hour=9, minute=0)))
        stepped = CronExpression.parse("5/20 * * * *")
        self.assertEqual(sorted(stepped.minute), [5, 25, 45])

    def test_sunday_is_accepted_as_both_zero_and_seven(self):
        sunday = datetime(2026, 1, 11, 0, 0, tzinfo=UTC)

        self.assertTrue(CronExpression.parse("0 0 * * 0").matches(sunday))
        self.assertTrue(CronExpression.parse("0 0 * * 7").matches(sunday))

    def test_day_of_month_and_day_of_week_are_ored_when_both_are_restricted(self):
        cron = CronExpression.parse("0 0 13 * 5")

        self.assertTrue(cron.matches(TUESDAY_THE_13TH.replace(hour=0, minute=0)))
        self.assertTrue(cron.matches(FRIDAY.replace(hour=0, minute=0)))
        wednesday = datetime(2026, 1, 14, 0, 0, tzinfo=UTC)
        self.assertFalse(cron.matches(wednesday))


class CronParseErrorTest(unittest.TestCase):
    def test_the_field_count_must_be_five(self):
        for expression in ("* * * *", "* * * * * *"):
            with self.subTest(expression=expression):
                with self.assertRaises(ValueError) as raised:
                    CronExpression.parse(expression)
                self.assertIn("cron_invalid_expression", str(raised.exception))

    def test_out_of_range_and_malformed_values_are_rejected(self):
        for expression in ("60 * * * *", "* * * * 8", "10-5 * * * *", "*/0 * * * *", "abc * * * *"):
            with self.subTest(expression=expression):
                with self.assertRaises(ValueError) as raised:
                    CronExpression.parse(expression)
                self.assertIn("cron_invalid_expression", str(raised.exception))
