"""Five-field cron expressions evaluated at minute granularity."""

from __future__ import annotations

from dataclasses import dataclass
from datetime import datetime

_FIELD_NAMES = ("minute", "hour", "day_of_month", "month", "day_of_week")
_FIELD_BOUNDS = ((0, 59), (0, 23), (1, 31), (1, 12), (0, 7))
_FULL_DAY_OF_MONTH = frozenset(range(1, 32))
_FULL_DAY_OF_WEEK = frozenset(range(7))


@dataclass(frozen=True, slots=True)
class CronExpression:
    minute: frozenset[int]
    hour: frozenset[int]
    day_of_month: frozenset[int]
    month: frozenset[int]
    day_of_week: frozenset[int]
    source: str

    @classmethod
    def parse(cls, text: str) -> CronExpression:
        if not isinstance(text, str):
            raise ValueError(f"cron_invalid_expression: {text!r}")
        parts = text.split()
        if len(parts) != 5:
            raise ValueError(f"cron_invalid_expression: {text}")
        values = [
            _parse_field(part, low, high, field_name, text)
            for part, (low, high), field_name in zip(parts, _FIELD_BOUNDS, _FIELD_NAMES)
        ]
        day_of_week = frozenset(0 if value == 7 else value for value in values[4])
        return cls(
            minute=values[0],
            hour=values[1],
            day_of_month=values[2],
            month=values[3],
            day_of_week=day_of_week,
            source=text,
        )

    def matches(self, at: datetime) -> bool:
        if at.minute not in self.minute or at.hour not in self.hour:
            return False
        if at.month not in self.month:
            return False
        return _day_matches(at, self.day_of_month, self.day_of_week)


def _day_matches(at: datetime, day_of_month: frozenset[int], day_of_week: frozenset[int]) -> bool:
    dom_match = at.day in day_of_month
    dow_match = (at.isoweekday() % 7) in day_of_week
    dom_restricted = day_of_month != _FULL_DAY_OF_MONTH
    dow_restricted = day_of_week != _FULL_DAY_OF_WEEK
    if dom_restricted and dow_restricted:
        return dom_match or dow_match
    return dom_match and dow_match


def _parse_field(part: str, low: int, high: int, field_name: str, text: str) -> frozenset[int]:
    values: set[int] = set()
    for element in part.split(","):
        if not element:
            raise ValueError(f"cron_invalid_expression: {text}: empty {field_name} element")
        base, separator, raw_step = element.partition("/")
        step = _parse_step(raw_step, text, field_name) if separator else 1
        start, stop = _element_range(base, low, high, field_name, text, stepped=bool(separator))
        values.update(range(start, stop + 1, step))
    return frozenset(values)


def _parse_step(raw_step: str, text: str, field_name: str) -> int:
    try:
        step = int(raw_step)
    except ValueError as exception:
        raise ValueError(f"cron_invalid_expression: {text}: invalid {field_name} step") from exception
    if step < 1:
        raise ValueError(f"cron_invalid_expression: {text}: invalid {field_name} step")
    return step


def _element_range(
    base: str,
    low: int,
    high: int,
    field_name: str,
    text: str,
    *,
    stepped: bool,
) -> tuple[int, int]:
    if base == "*":
        return low, high
    start_text, separator, stop_text = base.partition("-")
    start = _parse_value(start_text, low, high, field_name, text)
    if separator:
        stop = _parse_value(stop_text, low, high, field_name, text)
        if start > stop:
            raise ValueError(f"cron_invalid_expression: {text}: invalid {field_name} range")
        return start, stop
    return start, high if stepped else start


def _parse_value(value: str, low: int, high: int, field_name: str, text: str) -> int:
    try:
        number = int(value)
    except ValueError as exception:
        raise ValueError(f"cron_invalid_expression: {text}: invalid {field_name} value") from exception
    if number < low or number > high:
        raise ValueError(f"cron_invalid_expression: {text}: {field_name} out of range")
    return number
