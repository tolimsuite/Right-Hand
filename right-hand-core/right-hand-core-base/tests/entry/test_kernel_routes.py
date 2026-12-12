"""Wiring checks for the memory kernel HTTP faces."""

import tempfile
import unittest
from dataclasses import dataclass
from pathlib import Path
from unittest.mock import AsyncMock, patch

from fastapi import FastAPI
from fastapi.testclient import TestClient

from config.api import API_PREFIX
from config.settings import Settings
from entry.kernel_routes import create_kernel_router, memory_kernel_error_handler
from kernel.service import MemoryKernelError
from write.persistence import MemoryStore, open_store


@dataclass(frozen=True)
class Scope:
    team_id: str = "*"
    agent_id: str = "*"
    user_id: str = "*"


def scope_dependency() -> Scope:
    return Scope()


class KernelRouteTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store: MemoryStore = open_store(Path(self._temporary.name))
        self.addCleanup(self.store.close)
        self.settings = Settings(moderation_blocked_terms="", moderation_base_url=None)
        app = FastAPI()
        app.add_exception_handler(MemoryKernelError, memory_kernel_error_handler)
        app.include_router(create_kernel_router(lambda: self.settings, lambda: self.store, scope_dependency))
        self.client = TestClient(app)
        self.addCleanup(self.client.close)

    def test_chat_route_returns_kernel_response(self):
        with patch("kernel.service.complete", AsyncMock(return_value=("Hello there", 4, 2))):
            response = self.client.post(API_PREFIX + "/kernel/chat", json={"sessionId": "route-1", "prompt": "hi"})
        self.assertEqual(response.status_code, 200)
        self.assertEqual(
            response.json(),
            {"sessionId": "route-1", "text": "Hello there", "promptTokens": 4, "completionTokens": 2},
        )
        self.assertEqual(self.store.count("route-1"), 2)

    def test_recall_route_returns_context_without_writing(self):
        self.store.append("route-2", "I prefer warm gradients")
        response = self.client.post(API_PREFIX + "/kernel/recall", json={"sessionId": "route-2", "prompt": "warm gradients"})
        self.assertEqual(response.status_code, 200)
        self.assertIn("warm gradients", response.json()["recalled"])
        self.assertIn("# Request\nwarm gradients", response.json()["prompt"])
        self.assertEqual(self.store.count("route-2"), 1)

    def test_remember_route_records_both_roles(self):
        response = self.client.post(
            API_PREFIX + "/kernel/remember",
            json={"sessionId": "route-3", "userText": "make a poster", "assistantText": "asset-1"},
        )
        self.assertEqual(response.status_code, 204)
        self.assertEqual(self.store.count("route-3"), 2)

    def test_blocked_content_returns_error_envelope(self):
        self.settings = Settings(moderation_blocked_terms="forbidden", moderation_base_url=None)
        response = self.client.post(API_PREFIX + "/kernel/chat", json={"sessionId": "route-4", "prompt": "forbidden"})
        self.assertEqual(response.status_code, 400)
        self.assertEqual(response.json()["code"], "AGENT_CONTENT_BLOCKED")
        self.assertEqual(self.store.count("route-4"), 0)
