"""Behavior checks for the OpenAI-compatible embedding gateway."""

import unittest
from unittest.mock import patch

from config.settings import Settings
from embedding.gateway import embed
from harness import FakeAsyncClient, json_response

EMBEDDING_SETTINGS = {
    "embedding_base_url": "https://api.example/v1",
    "embedding_api_key": "embedding-key",
}


class EmbeddingGatewayTest(unittest.IsolatedAsyncioTestCase):
    async def test_embed_posts_batch_and_orders_vectors_by_index(self):
        fake = FakeAsyncClient(
            post_response=json_response(
                {
                    "data": [
                        {"index": 1, "embedding": [0.3, 0.4]},
                        {"index": 0, "embedding": [0.1, 0.2]},
                    ]
                }
            )
        )
        with patch("httpx.AsyncClient", fake.factory):
            vectors = await embed(["first", "second"], "embedding-model", Settings(**EMBEDDING_SETTINGS))

        self.assertEqual(fake.posts[0]["url"], "https://api.example/v1/embeddings")
        self.assertEqual(fake.posts[0]["headers"], {"Authorization": "Bearer embedding-key"})
        self.assertEqual(
            fake.posts[0]["json"],
            {"model": "embedding-model", "input": ["first", "second"], "encoding_format": "float"},
        )
        self.assertEqual(vectors, [[0.1, 0.2], [0.3, 0.4]])

    async def test_embed_requires_configuration(self):
        fake = FakeAsyncClient()
        with patch("httpx.AsyncClient", fake.factory):
            with self.assertRaises(RuntimeError) as raised:
                await embed(["first"], "embedding-model", Settings())

        self.assertEqual(str(raised.exception), "inference_not_configured")
        fake.factory.assert_not_called()

    async def test_embed_returns_empty_for_empty_input_without_calling_the_provider(self):
        fake = FakeAsyncClient()
        with patch("httpx.AsyncClient", fake.factory):
            vectors = await embed([], "embedding-model", Settings(**EMBEDDING_SETTINGS))

        self.assertEqual(vectors, [])
        fake.factory.assert_not_called()

    async def test_embed_rejects_a_vector_count_mismatch(self):
        fake = FakeAsyncClient(post_response=json_response({"data": [{"index": 0, "embedding": [0.1]}]}))
        with patch("httpx.AsyncClient", fake.factory):
            with self.assertRaises(RuntimeError) as raised:
                await embed(["first", "second"], "embedding-model", Settings(**EMBEDDING_SETTINGS))

        self.assertEqual(str(raised.exception), "invalid_embedding_response")

    async def test_embed_rejects_a_repeated_index(self):
        fake = FakeAsyncClient(
            post_response=json_response(
                {
                    "data": [
                        {"index": 0, "embedding": [0.1]},
                        {"index": 0, "embedding": [0.2]},
                    ]
                }
            )
        )
        with patch("httpx.AsyncClient", fake.factory):
            with self.assertRaises(RuntimeError) as raised:
                await embed(["first", "second"], "embedding-model", Settings(**EMBEDDING_SETTINGS))

        self.assertEqual(str(raised.exception), "invalid_embedding_response")
