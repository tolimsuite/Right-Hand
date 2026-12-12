"""Behavior checks for the sync embedder adapter over the async inference gateway."""

import unittest

from retrieval.embedder import MemoryRecallError, build_embedder


class StubSettings:
    embedding_model = "text-embedding-3-small"


class EmbedderAdapterTest(unittest.TestCase):
    def test_embedder_runs_the_async_gateway_and_returns_vectors(self):
        calls = []

        async def fake_embed(texts, model, settings):
            calls.append({"texts": list(texts), "model": model})
            return [[float(len(text)), 1.0] for text in texts]

        embedder = build_embedder(StubSettings(), embed=fake_embed)

        vectors = embedder(["ab", "cde"])

        self.assertEqual(vectors, [[2.0, 1.0], [3.0, 1.0]])
        self.assertEqual(calls[0]["model"], "text-embedding-3-small")

    def test_empty_batches_short_circuit_without_calling_the_gateway(self):
        calls = []

        async def fake_embed(texts, model, settings):
            calls.append(texts)
            return []

        embedder = build_embedder(StubSettings(), embed=fake_embed)

        self.assertEqual(embedder([]), [])
        self.assertEqual(calls, [])

    def test_unconfigured_gateway_raises_the_recall_error_code(self):
        async def unconfigured(texts, model, settings):
            raise RuntimeError("inference_not_configured")

        embedder = build_embedder(StubSettings(), embed=unconfigured)

        with self.assertRaises(MemoryRecallError) as raised:
            embedder(["gradient"])

        self.assertEqual(raised.exception.code, "20001")

    def test_transport_failures_map_to_the_recall_error_code(self):
        async def offline(texts, model, settings):
            raise ConnectionError("connection refused")

        embedder = build_embedder(StubSettings(), embed=offline)

        with self.assertRaises(MemoryRecallError) as raised:
            embedder(["gradient"])

        self.assertEqual(raised.exception.code, "20001")

    def test_mismatched_vector_count_raises_the_recall_error_code(self):
        async def short(texts, model, settings):
            return [[1.0]]

        embedder = build_embedder(StubSettings(), embed=short)

        with self.assertRaises(MemoryRecallError) as raised:
            embedder(["gradient", "brushes"])

        self.assertEqual(raised.exception.code, "20001")

    def test_model_override_and_injected_runner_are_honored(self):
        seen = {}

        async def fake_embed(texts, model, settings):
            seen["model"] = model
            return [[1.0] for _text in texts]

        def runner(coroutine):
            seen["ran"] = True
            return _drive(coroutine)

        embedder = build_embedder(StubSettings(), embed=fake_embed, runner=runner, model="custom-embed")

        self.assertEqual(embedder(["one"]), [[1.0]])
        self.assertTrue(seen["ran"])
        self.assertEqual(seen["model"], "custom-embed")


def _drive(coroutine):
    try:
        coroutine.send(None)
    except StopIteration as finished:
        return finished.value
    raise AssertionError("embedder coroutine did not finish in one step")


if __name__ == "__main__":
    unittest.main()
