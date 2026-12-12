"""Behavior checks for embedding-enabled memory kernel routes."""

import tempfile
import unittest
from dataclasses import dataclass
from pathlib import Path
from unittest.mock import patch

from fastapi import FastAPI
from fastapi.testclient import TestClient

from config.api import API_PREFIX
from config.settings import Settings
from entry.kernel_routes import create_kernel_router
from write.persistence import MemoryStore, open_store


@dataclass(frozen=True)
class Scope:
    team_id: str = "*"
    agent_id: str = "*"
    user_id: str = "*"


def scope_dependency() -> Scope:
    return Scope()


def embedding_settings() -> Settings:
    return Settings(
        moderation_blocked_terms="",
        moderation_base_url=None,
        embedding_base_url="http://embed.test/v1",
        embedding_api_key="test-key",
    )


class KernelRouteEmbeddingTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store: MemoryStore = open_store(Path(self._temporary.name))
        self.addCleanup(self.store.close)
        self.settings = embedding_settings()
        app = FastAPI()
        app.include_router(
            create_kernel_router(lambda: self.settings, lambda: self.store, scope_dependency)
        )
        self.client = TestClient(app)
        self.addCleanup(self.client.close)

    def test_recall_route_uses_a_configured_embedder_for_hybrid_search(self):
        self.store.append("route-embed-1", "striped animal crossing the field")
        embedded: list[list[str]] = []

        def embedder(texts: list[str]) -> list[list[float]]:
            embedded.append(list(texts))
            return [[1.0, 0.0] for _ in texts]

        with patch("entry.kernel_routes.build_embedder", return_value=embedder) as build:
            response = self.client.post(
                API_PREFIX + "/kernel/recall",
                json={"sessionId": "route-embed-1", "prompt": "quantum"},
            )

        self.assertEqual(response.status_code, 200)
        build.assert_called_once_with(self.settings)
        self.assertTrue(embedded)
        self.assertIn("striped animal", response.json()["recalled"])

    def test_recall_route_skips_embedding_when_it_is_not_configured(self):
        self.settings = Settings(moderation_blocked_terms="", moderation_base_url=None)
        self.store.append("route-embed-2", "striped animal crossing the field")

        with patch("entry.kernel_routes.build_embedder") as build:
            response = self.client.post(
                API_PREFIX + "/kernel/recall",
                json={"sessionId": "route-embed-2", "prompt": "quantum"},
            )

        self.assertEqual(response.status_code, 200)
        build.assert_not_called()
        self.assertEqual(response.json()["recalled"], "")
