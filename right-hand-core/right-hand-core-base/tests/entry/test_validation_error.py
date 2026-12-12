"""Wiring checks for the shared request-validation error envelope."""

import os
import tempfile
import unittest

os.environ.setdefault("RIGHT_HAND_MEMORY_DIR", tempfile.mkdtemp(prefix="right-hand-validation-"))
os.environ.setdefault("RIGHT_HAND_MEMORY_MAINTENANCE_ENABLED", "false")

from fastapi.testclient import TestClient

from config.api import API_PREFIX
from entry.main import app


class RequestValidationTest(unittest.TestCase):
    def setUp(self):
        self.client = TestClient(app)
        self.addCleanup(self.client.close)

    def test_invalid_run_body_returns_the_error_envelope(self):
        response = self.client.post(API_PREFIX + "/runs", json={"taskId": "not-a-uuid"})
        self.assertEqual(response.status_code, 400)
        body = response.json()
        self.assertEqual(body["code"], "INVALID_REQUEST")
        self.assertIn("taskId", body["message"])
