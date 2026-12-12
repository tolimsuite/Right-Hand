"""Behavior checks for the run_subagent tool."""

import unittest

from subagents.runner import InlineSubagentRunner, ParentContext
from subagents.tool import run_subagent_tool
from tools.registry import ToolRegistry


class RunSubagentToolTest(unittest.TestCase):
    def test_the_tool_delegates_one_generation_to_the_runner(self):
        prompts: list[str] = []

        def generate(prompt: str) -> str:
            prompts.append(prompt)
            return "  subagent draft  "

        tool = run_subagent_tool(InlineSubagentRunner(generate))

        payload = tool.handler({"prompt": "Write one beat about gradients."})

        self.assertEqual(payload, {"subagent": "subagent draft", "depth": 1})
        self.assertEqual(len(prompts), 1)
        self.assertIn("Write one beat about gradients.", prompts[0])

    def test_an_empty_prompt_is_rejected(self):
        tool = run_subagent_tool(InlineSubagentRunner(lambda prompt: "unused"))

        with self.assertRaises(ValueError) as caught:
            tool.handler({"prompt": "   "})

        self.assertEqual(str(caught.exception), "tool_invalid_args: run_subagent.prompt")

    def test_the_depth_limit_stops_nested_delegation(self):
        calls: list[str] = []

        def generate(prompt: str) -> str:
            calls.append(prompt)
            return "answer"

        tool = run_subagent_tool(
            InlineSubagentRunner(generate), parent=ParentContext(session_id="s", depth=3)
        )

        with self.assertRaises(ValueError) as caught:
            tool.handler({"prompt": "another level"})

        self.assertIn("subagent_depth_exceeded", str(caught.exception))
        self.assertEqual(calls, [])

    def test_the_tool_registers_with_required_parameters(self):
        registry = ToolRegistry()
        registry.register(run_subagent_tool(InlineSubagentRunner(lambda prompt: "answer")))

        self.assertEqual(registry.get("run_subagent").parameters["required"], ["prompt"])
        self.assertEqual(registry.get("run_subagent").handler({"prompt": "go"})["subagent"], "answer")
