"""Behavior checks for the in-process recall counters."""

import unittest

from retrieval.metrics import RecallMetrics, RecallMetricsSnapshot


class RecallMetricsTest(unittest.TestCase):
    def test_empty_snapshot_reports_zeros(self):
        self.assertEqual(RecallMetrics().snapshot(), RecallMetricsSnapshot(0, 0, 0.0, 0.0))

    def test_records_aggregate_hits_top_score_and_average_latency(self):
        metrics = RecallMetrics()

        metrics.record(hits=2, top_score=0.8, latency_ms=10.0)
        metrics.record(hits=1, top_score=0.95, latency_ms=30.0)

        snapshot = metrics.snapshot()

        self.assertEqual(snapshot.recalls, 2)
        self.assertEqual(snapshot.hit_count, 3)
        self.assertEqual(snapshot.top_score, 0.95)
        self.assertAlmostEqual(snapshot.latency_ms, 20.0)

    def test_negative_measurements_are_rejected(self):
        metrics = RecallMetrics()

        with self.assertRaises(ValueError):
            metrics.record(hits=-1, top_score=0.0, latency_ms=0.0)
        with self.assertRaises(ValueError):
            metrics.record(hits=0, top_score=0.0, latency_ms=-1.0)


if __name__ == "__main__":
    unittest.main()
