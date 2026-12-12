"""TTL cache for precomputed memory hook blocks keyed by session, channel, and version."""

import threading
import time
from collections.abc import Callable

DEFAULT_TTL_SECONDS = 60.0
DEFAULT_MAX_ENTRIES = 512
SYSTEM_CHANNEL = "system"

HookLoader = Callable[[str, str], str]

CacheKey = tuple[str, str, int]


class HookCache:
    __slots__ = ("_clock", "_entries", "_load", "_lock", "_max_entries", "_ttl_seconds")

    def __init__(
        self,
        load: HookLoader,
        *,
        ttl_seconds: float = DEFAULT_TTL_SECONDS,
        max_entries: int = DEFAULT_MAX_ENTRIES,
        clock: Callable[[], float] = time.monotonic,
    ) -> None:
        if ttl_seconds <= 0:
            raise ValueError(f"ttl_seconds must be positive: {ttl_seconds}")
        if max_entries < 1:
            raise ValueError(f"max_entries must be at least 1: {max_entries}")
        self._load = load
        self._ttl_seconds = ttl_seconds
        self._max_entries = max_entries
        self._clock = clock
        self._lock = threading.Lock()
        self._entries: dict[CacheKey, tuple[str, float]] = {}

    def get(self, session_id: str, channel: str, version: int) -> str | None:
        key = (session_id, channel, version)
        with self._lock:
            entry = self._entries.get(key)
            if entry is None:
                return None
            value, expires_at = entry
            if self._clock() >= expires_at:
                del self._entries[key]
                return None
            return value

    def put(self, session_id: str, channel: str, version: int, value: str) -> None:
        with self._lock:
            self._expire()
            if len(self._entries) >= self._max_entries and (session_id, channel, version) not in self._entries:
                oldest = min(self._entries, key=lambda key: self._entries[key][1])
                del self._entries[oldest]
            self._entries[(session_id, channel, version)] = (value, self._clock() + self._ttl_seconds)

    def get_or_load(self, session_id: str, channel: str, version: int) -> str:
        cached = self.get(session_id, channel, version)
        if cached is not None:
            return cached
        value = self._load(session_id, channel)
        self.put(session_id, channel, version, value)
        return value

    def prewarm(self, session_id: str, *, version: int, channel: str = SYSTEM_CHANNEL) -> str:
        return self.get_or_load(session_id, channel, version)

    def invalidate(self, session_id: str) -> int:
        with self._lock:
            keys = [key for key in self._entries if key[0] == session_id]
            for key in keys:
                del self._entries[key]
            return len(keys)

    def _expire(self) -> None:
        now = self._clock()
        expired = [key for key, (_value, expires_at) in self._entries.items() if now >= expires_at]
        for key in expired:
            del self._entries[key]
