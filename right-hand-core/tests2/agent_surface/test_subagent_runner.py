"""Behavior checks for the subagent protocol and the inline runner."""

import unittest

from subagents.runner import (
    MAX_SUBAGENT_DEPTH,
    InlineSubagentRunner,
    ParentContext,
    SubagentDepthExceeded,
    SubagentResult,
)
from tools.registry import Tool


def tool(name: str, description: str) -> Tool:
    return Tool(name=name, description=description, handler=lambda args: None)


class InlineSubagentRunnerTest(unittest.TestCase):
    def test_a_subagent_runs_at_depth_one_and_records_its_result(self):
        prompts: list[str] = []

        def generate(prompt: str) -> str:
            prompts.append(prompt)
            return "  Beat one: open on the harbour.  "

        parent = ParentContext(session_id="session-1")

        result = InlineSubagentRunner(generate).run_subagent(
            parent,
            "Draft the opening beat.",
            [tool("finish", "Declare the turn complete.")],
        )

        self.assertIsInstance(result, SubagentResult)
        self.assertEqual((result.task_prompt, result.text, result.depth), ("Draft the opening beat.", "Beat one: open on the harbour.", 1))
        self.assertEqual(result.context.depth, 1)
        self.assertIn("Draft the opening beat.", prompts[0])
        self.assertIn("- finish: Declare the turn complete.", prompts[0])
        self.assertEqual(
            [(entry.role, entry.content) for entry in parent.transcript],
            [("subagent", "Beat one: open on the harbour.")],
        )

    def test_nested_subagents_stop_at_the_depth_limit(self):
        runner = InlineSubagentRunner(lambda prompt: f"reply to {prompt}")
        context = ParentContext(session_id="session-1")
        depths = []
        for _ in range(MAX_SUBAGENT_DEPTH):
            result = runner.run_subagent(context, "Draft one beat.")
            depths.append(result.depth)
            context = result.context

        self.assertEqual(depths, [1, 2, 3])
        with self.assertRaises(SubagentDepthExceeded) as raised:
            runner.run_subagent(context, "Draft one beat.")

        self.assertEqual(str(raised.exception), f"subagent_depth_exceeded: {MAX_SUBAGENT_DEPTH}")

    def test_a_blank_generation_is_rejected_without_touching_the_transcript(self):
        parent = ParentContext(session_id="session-1")

        with self.assertRaises(RuntimeError) as raised:
            InlineSubagentRunner(lambda prompt: "   ").run_subagent(parent, "Draft one beat.")

        self.assertEqual(str(raised.exception), "subagent_empty_result")
        self.assertEqual(parent.transcript, [])

    def test_a_blank_task_prompt_is_rejected(self):
        with self.assertRaises(ValueError) as raised:
            InlineSubagentRunner(lambda prompt: "text").run_subagent(
                ParentContext(session_id="session-1"), "  "
            )

        self.assertEqual(str(raised.exception), "subagent_empty_prompt")

    def test_malformed_tools_are_rejected_before_generation(self):
        calls: list[str] = []

        def generate(prompt: str) -> str:
            calls.append(prompt)
            return "text"

        with self.assertRaises(ValueError) as raised:
            InlineSubagentRunner(generate).run_subagent(
                ParentContext(session_id="session-1"),
                "Draft one beat.",
                [object()],
            )

        self.assertIn("subagent_invalid_tool", str(raised.exception))
        self.assertEqual(calls, [])


class ParentContextTest(unittest.TestCase):
    def test_invalid_contexts_are_rejected(self):
        with self.assertRaises(ValueError) as session_error:
            ParentContext(session_id="  ")
        with self.assertRaises(ValueError) as depth_error:
            ParentContext(session_id="session-1", depth=-1)

        self.assertIn("subagent_invalid_context", str(session_error.exception))
        self.assertIn("subagent_invalid_context", str(depth_error.exception))

    def test_transcript_entries_require_role_and_content(self):
        context = ParentContext(session_id="session-1")

        with self.assertRaises(ValueError) as raised:
            context.record("subagent", "   ")

        self.assertIn("subagent_invalid_transcript_entry", str(raised.exception))
        self.assertEqual(context.transcript, [])
