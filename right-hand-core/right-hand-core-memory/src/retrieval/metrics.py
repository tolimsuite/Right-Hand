"""In-process recall counters surfaced by the memory management API."""

import threading
from dataclasses import dataclass


@dataclass(frozen=True, slots=True)
class RecallMetricsSnapshot:
    recalls: int
    hit_count: int
    top_score: float
    latency_ms: float


class RecallMetrics:
    __slots__ = ("_hit_count", "_latency_total_ms", "_lock", "_recalls", "_top_score")

    def __init__(self) -> None:
        self._lock = threading.Lock()
        self._recalls = 0
        self._hit_count = 0
        self._top_score = 0.0
        self._latency_total_ms = 0.0

    def record(self, *, hits: int, top_score: float, latency_ms: float) -> None:
        if hits < 0:
            raise ValueError(f"hits must not be negative: {hits}")
        if latency_ms < 0:
            raise ValueError(f"latency_ms must not be negative: {latency_ms}")
        with self._lock:
            self._recalls += 1
            self._hit_count += hits
            self._top_score = max(self._top_score, top_score)
            self._latency_total_ms += latency_ms

    def snapshot(self) -> RecallMetricsSnapshot:
        with self._lock:
            average = self._latency_total_ms / self._recalls if self._recalls else 0.0
            return RecallMetricsSnapshot(
                recalls=self._recalls,
                hit_count=self._hit_count,
                top_score=self._top_score,
                latency_ms=average,
            )
