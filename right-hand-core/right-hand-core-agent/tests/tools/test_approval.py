"""Behavior checks for the tool approval policy gate."""

import tempfile
import unittest
import uuid
from pathlib import Path

from checkpoint.approvals import ApprovalStatus, ToolApprovalRequired, ToolApprovalStore
from tools.approval import approval_gate, arguments_digest, tool_approval_required


class ApprovalPolicyTest(unittest.TestCase):
    def test_prefixes_select_tools(self):
        prefixes = ("browser_", "mcp_github_")

        self.assertTrue(tool_approval_required("browser_click", prefixes))
        self.assertTrue(tool_approval_required("mcp_github_search", prefixes))
        self.assertFalse(tool_approval_required("finish", prefixes))
        self.assertFalse(tool_approval_required("browser_click", ()))

    def test_digests_ignore_argument_key_order(self):
        first = arguments_digest({"a": 1, "b": [2, 3]})
        second = arguments_digest({"b": [2, 3], "a": 1})

        self.assertEqual(first, second)
        self.assertEqual(len(first), 64)


class ApprovalGateTest(unittest.TestCase):
    def setUp(self) -> None:
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store = ToolApprovalStore(Path(self._temporary.name))
        self.task_id = str(uuid.uuid4())

    def test_unconfigured_tools_pass_without_a_record(self):
        decision = approval_gate(self.store, self.task_id, "finish", {"summary": "done"}, ())

        self.assertIsNone(decision)
        self.assertEqual(self.store.pending(self.task_id), ())

    def test_a_configured_call_waits_for_a_human_decision(self):
        with self.assertRaises(ToolApprovalRequired) as caught:
            approval_gate(self.store, self.task_id, "browser_click", {"selector": "#go"}, ("browser_",))

        pending = self.store.pending(self.task_id)
        self.assertEqual(len(pending), 1)
        self.assertEqual(pending[0].token, caught.exception.token)
        self.assertEqual(caught.exception.tool, "browser_click")
        self.assertIn("browser_click", str(caught.exception))

    def test_an_approved_call_passes(self):
        with self.assertRaises(ToolApprovalRequired) as caught:
            approval_gate(self.store, self.task_id, "browser_click", {"selector": "#go"}, ("browser_",))
        self.store.decide(self.task_id, caught.exception.token, approved=True)

        decision = approval_gate(
            self.store, self.task_id, "browser_click", {"selector": "#go"}, ("browser_",)
        )

        self.assertIs(decision, ApprovalStatus.APPROVED)

    def test_a_rejected_call_reports_the_decision(self):
        with self.assertRaises(ToolApprovalRequired) as caught:
            approval_gate(self.store, self.task_id, "browser_click", {"selector": "#go"}, ("browser_",))
        self.store.decide(self.task_id, caught.exception.token, approved=False)

        decision = approval_gate(
            self.store, self.task_id, "browser_click", {"selector": "#go"}, ("browser_",)
        )

        self.assertIs(decision, ApprovalStatus.REJECTED)
