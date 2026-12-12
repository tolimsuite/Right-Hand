"""Behavior checks for the file-backed tool approval store."""

import tempfile
import unittest
import uuid
from datetime import UTC, datetime
from pathlib import Path

from checkpoint.approvals import (
    ApprovalStatus,
    ToolApprovalDecided,
    ToolApprovalNotFound,
    ToolApprovalStore,
)


class ToolApprovalStoreTest(unittest.TestCase):
    def setUp(self) -> None:
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store = ToolApprovalStore(Path(self._temporary.name))
        self.task_id = str(uuid.uuid4())
        self.digest = "a" * 64

    def test_a_request_registers_a_pending_approval(self):
        approval = self.store.request(self.task_id, "browser_click", self.digest)

        self.assertEqual(approval.status, ApprovalStatus.PENDING)
        self.assertEqual(approval.tool, "browser_click")
        self.assertEqual(approval.arguments_digest, self.digest)
        self.assertTrue(approval.token)
        self.assertIsNone(approval.decided_at)
        self.assertEqual(self.store.pending(self.task_id), (approval,))

    def test_the_same_call_reuses_the_registered_approval(self):
        first = self.store.request(self.task_id, "browser_click", self.digest)
        second = self.store.request(self.task_id, "browser_click", self.digest)

        self.assertEqual(first, second)

    def test_different_arguments_get_a_separate_approval(self):
        first = self.store.request(self.task_id, "browser_click", self.digest)
        second = self.store.request(self.task_id, "browser_click", "b" * 64)

        self.assertNotEqual(first.token, second.token)
        self.assertEqual(len(self.store.pending(self.task_id)), 2)

    def test_decisions_persist_across_store_instances(self):
        approval = self.store.request(self.task_id, "browser_click", self.digest)
        decided = self.store.decide(self.task_id, approval.token, approved=True)

        reopened = ToolApprovalStore(Path(self._temporary.name)).get(self.task_id, approval.token)

        self.assertEqual(decided.status, ApprovalStatus.APPROVED)
        self.assertIsNotNone(decided.decided_at)
        self.assertEqual(reopened, decided)
        self.assertEqual(reopened.status, ApprovalStatus.APPROVED)

    def test_repeating_the_same_decision_is_idempotent(self):
        approval = self.store.request(self.task_id, "browser_click", self.digest)
        first = self.store.decide(self.task_id, approval.token, approved=True)
        second = self.store.decide(self.task_id, approval.token, approved=True)

        self.assertEqual(first, second)

    def test_a_reversed_decision_is_rejected(self):
        approval = self.store.request(self.task_id, "browser_click", self.digest)
        self.store.decide(self.task_id, approval.token, approved=False)

        with self.assertRaises(ToolApprovalDecided) as caught:
            self.store.decide(self.task_id, approval.token, approved=True)

        self.assertIn(approval.token, str(caught.exception))

    def test_unknown_tokens_raise_not_found(self):
        with self.assertRaises(ToolApprovalNotFound):
            self.store.get(self.task_id, "missing-token")
        with self.assertRaises(ToolApprovalNotFound):
            self.store.decide(self.task_id, "missing-token", approved=True)

    def test_invalid_task_ids_fail_loudly(self):
        with self.assertRaises(ValueError):
            self.store.request("not-a-uuid", "browser_click", self.digest)

    def test_invalid_arguments_fail_loudly(self):
        with self.assertRaises(ValueError):
            self.store.request(self.task_id, "", self.digest)
        with self.assertRaises(ValueError):
            self.store.request(self.task_id, "browser_click", "")

    def test_stored_timestamps_are_timezone_aware(self):
        def clock() -> datetime:
            return datetime(2026, 1, 1, 9, 0, tzinfo=UTC)

        store = ToolApprovalStore(Path(self._temporary.name), clock=clock)

        approval = store.request(self.task_id, "browser_click", self.digest)

        self.assertEqual(approval.created_at, datetime(2026, 1, 1, 9, 0, tzinfo=UTC))

    def test_a_corrupt_document_fails_loudly(self):
        path = Path(self._temporary.name) / f"{self.task_id}.json"
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text("{corrupt", encoding="utf-8")

        with self.assertRaises(RuntimeError) as caught:
            self.store.pending(self.task_id)

        self.assertEqual(str(caught.exception), f"tool_approval_corrupt: {self.task_id}")
