"""Monotonic per-turn ceiling on recall searches."""

DEFAULT_MAX_SEARCHES = 3


class TurnSearchBudget:
    __slots__ = ("_max_searches", "_used")

    def __init__(self, max_searches: int = DEFAULT_MAX_SEARCHES) -> None:
        if max_searches < 1:
            raise ValueError(f"max_searches must be at least 1: {max_searches}")
        self._max_searches = max_searches
        self._used = 0

    @property
    def max_searches(self) -> int:
        return self._max_searches

    @property
    def used(self) -> int:
        return self._used

    @property
    def remaining(self) -> int:
        return self._max_searches - self._used

    def spend(self) -> bool:
        if self._used >= self._max_searches:
            return False
        self._used += 1
        return True

    def reset(self) -> None:
        self._used = 0
