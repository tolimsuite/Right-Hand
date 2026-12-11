"""Behavior checks for the memory hook cache TTL, version keys, prewarm, and invalidation."""

import unittest

from context.hook_cache import SYSTEM_CHANNEL, HookCache


class FakeClock:
    def __init__(self):
        self.now = 0.0

    def __call__(self) -> float:
        return self.now


class HookCacheTest(unittest.TestCase):
    def test_get_or_load_computes_once_within_the_ttl(self):
        calls = []
        cache = HookCache(lambda session, channel: calls.append((session, channel)) or f"{session}:{channel}")

        first = cache.get_or_load("s1", SYSTEM_CHANNEL, 1)
        second = cache.get_or_load("s1", SYSTEM_CHANNEL, 1)

        self.assertEqual(first, "s1:system")
        self.assertEqual(second, "s1:system")
        self.assertEqual(calls, [("s1", SYSTEM_CHANNEL)])

    def test_entries_expire_after_the_ttl(self):
        clock = FakeClock()
        cache = HookCache(lambda session, channel: f"value-{clock.now}", ttl_seconds=10, clock=clock)
        cache.get_or_load("s1", SYSTEM_CHANNEL, 1)

        clock.now = 9.0
        self.assertIsNotNone(cache.get("s1", SYSTEM_CHANNEL, 1))
        clock.now = 10.0
        self.assertIsNone(cache.get("s1", SYSTEM_CHANNEL, 1))

        refreshed = cache.get_or_load("s1", SYSTEM_CHANNEL, 1)
        self.assertEqual(refreshed, "value-10.0")

    def test_version_and_channel_dimensions_do_not_share_entries(self):
        cache = HookCache(lambda session, channel: f"{session}:{channel}")

        cache.put("s1", SYSTEM_CHANNEL, 1, "v1")
        cache.put("s1", SYSTEM_CHANNEL, 2, "v2")

        self.assertEqual(cache.get("s1", SYSTEM_CHANNEL, 1), "v1")
        self.assertEqual(cache.get("s1", SYSTEM_CHANNEL, 2), "v2")
        self.assertIsNone(cache.get("s1", "other", 1))

    def test_prewarm_loads_and_stores_the_system_channel(self):
        cache = HookCache(lambda session, channel: f"hook:{channel}:{session}")

        warmed = cache.prewarm("s1", version=3)

        self.assertEqual(warmed, "hook:system:s1")
        self.assertEqual(cache.get("s1", SYSTEM_CHANNEL, 3), warmed)

    def test_invalidate_drops_every_version_of_a_session(self):
        cache = HookCache(lambda session, channel: channel)
        cache.put("s1", SYSTEM_CHANNEL, 1, "a")
        cache.put("s1", SYSTEM_CHANNEL, 2, "b")
        cache.put("s2", SYSTEM_CHANNEL, 1, "c")

        removed = cache.invalidate("s1")

        self.assertEqual(removed, 2)
        self.assertIsNone(cache.get("s1", SYSTEM_CHANNEL, 1))
        self.assertEqual(cache.get("s2", SYSTEM_CHANNEL, 1), "c")

    def test_max_entries_evicts_the_soonest_expiring_entry(self):
        clock = FakeClock()
        cache = HookCache(lambda session, channel: channel, ttl_seconds=10, max_entries=2, clock=clock)
        cache.put("s1", SYSTEM_CHANNEL, 1, "a")
        clock.now = 1.0
        cache.put("s2", SYSTEM_CHANNEL, 1, "b")
        clock.now = 2.0
        cache.put("s3", SYSTEM_CHANNEL, 1, "c")

        self.assertIsNone(cache.get("s1", SYSTEM_CHANNEL, 1))
        self.assertEqual(cache.get("s2", SYSTEM_CHANNEL, 1), "b")

    def test_invalid_configuration_is_rejected(self):
        with self.assertRaises(ValueError):
            HookCache(lambda session, channel: "", ttl_seconds=0)
        with self.assertRaises(ValueError):
            HookCache(lambda session, channel: "", max_entries=0)


if __name__ == "__main__":
    unittest.main()
