"""Wiring checks for the tool approval decision endpoints."""

import tempfile
import unittest
import uuid
from pathlib import Path

from fastapi.testclient import TestClient

from checkpoint.approvals import ToolApprovalStore
from config.api import API_PREFIX
from entry import main as entry_main


def approval_path(task_id: str, token: str, decision: str) -> str:
    return f"{API_PREFIX}/runs/{task_id}/tool-approvals/{token}/{decision}"


class ToolApprovalRouteTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        store = ToolApprovalStore(Path(self._temporary.name))
        self._previous = entry_main._tool_approvals
        entry_main._tool_approvals = store
        self.addCleanup(self._restore)
        self.client = TestClient(entry_main.app)
        self.addCleanup(self.client.close)
        self.task_id = str(uuid.uuid4())
        self.approval = store.request(self.task_id, "browser_click", "a" * 64)

    def _restore(self) -> None:
        entry_main._tool_approvals = self._previous

    def test_approve_records_the_decision(self):
        response = self.client.post(
            approval_path(self.task_id, self.approval.token, "approve")
        )

        self.assertEqual(response.status_code, 200)
        body = response.json()
        self.assertEqual(body["taskId"], self.task_id)
        self.assertEqual(body["token"], self.approval.token)
        self.assertEqual(body["tool"], "browser_click")
        self.assertEqual(body["argumentsDigest"], "a" * 64)
        self.assertEqual(body["status"], "APPROVED")
        self.assertIsNotNone(body["decidedAt"])

    def test_repeated_approvals_are_idempotent(self):
        first = self.client.post(approval_path(self.task_id, self.approval.token, "approve"))
        second = self.client.post(approval_path(self.task_id, self.approval.token, "approve"))

        self.assertEqual(first.status_code, 200)
        self.assertEqual(second.status_code, 200)
        self.assertEqual(second.json()["status"], "APPROVED")

    def test_rejecting_an_approved_call_is_a_conflict(self):
        self.client.post(approval_path(self.task_id, self.approval.token, "approve"))

        response = self.client.post(approval_path(self.task_id, self.approval.token, "reject"))

        self.assertEqual(response.status_code, 409)
        self.assertEqual(response.json()["code"], "TOOL_APPROVAL_DECIDED")

    def test_unknown_tokens_are_not_found(self):
        response = self.client.post(approval_path(self.task_id, "missing-token", "approve"))

        self.assertEqual(response.status_code, 404)
        self.assertEqual(response.json()["code"], "TOOL_APPROVAL_NOT_FOUND")

    def test_invalid_task_ids_are_rejected_at_the_boundary(self):
        response = self.client.post(approval_path("not-a-uuid", self.approval.token, "approve"))

        self.assertEqual(response.status_code, 400)
        self.assertEqual(response.json()["code"], "INVALID_REQUEST")
