"""Behavior checks for the bounded subagent tool loop."""

import json
import time
import unittest

from subagents.runner import (
    MAX_SUBAGENT_STEPS,
    DeclaredTool,
    InlineSubagentRunner,
    ParentContext,
    SubagentCancelled,
)
from tools.registry import Tool, ToolRegistry


def tool_call(name: str, arguments: dict) -> str:
    return "```tool\n" + json.dumps({"name": name, "arguments": arguments}) + "\n```"


def probe_registry() -> tuple[ToolRegistry, list[dict]]:
    calls: list[dict] = []

    def probe(args):
        calls.append(dict(args))
        return {"echo": dict(args)}

    registry = ToolRegistry()
    registry.register(Tool(name="probe", description="Echo one argument object.", handler=probe))
    return registry, calls


def scripted(prompts: list[str], *answers: str):
    remaining = iter(answers)

    def generate(prompt: str) -> str:
        prompts.append(prompt)
        return next(remaining)

    return generate


class SubagentToolLoopTest(unittest.TestCase):
    def test_members_loop_through_tool_calls_until_the_final_answer(self):
        registry, calls = probe_registry()
        prompts: list[str] = []

        runner = InlineSubagentRunner(
            scripted(prompts, tool_call("probe", {"value": 7}), "subagent final answer"),
            tools=registry,
            allowlist="probe",
        )
        result = runner.run_subagent(
            ParentContext(session_id="s"), "Write one beat.", (DeclaredTool(name="probe"),)
        )

        self.assertEqual(result.text, "subagent final answer")
        self.assertEqual(calls, [{"value": 7}])
        self.assertEqual(len(prompts), 2)
        self.assertIn("# Tools", prompts[0])
        self.assertIn("# Observation", prompts[1])
        self.assertIn('"value": 7', prompts[1])

    def test_the_step_limit_bounds_a_repeating_tool_loop(self):
        registry, calls = probe_registry()
        prompts: list[str] = []

        runner = InlineSubagentRunner(
            lambda prompt: prompts.append(prompt) or tool_call("probe", {"value": 1}),
            tools=registry,
            allowlist="probe",
        )

        with self.assertRaises(RuntimeError) as caught:
            runner.run_subagent(
                ParentContext(session_id="s"), "Loop forever.", (DeclaredTool(name="probe"),)
            )

        self.assertEqual(str(caught.exception), "subagent_tool_step_limit")
        self.assertEqual(len(prompts), MAX_SUBAGENT_STEPS)
        self.assertEqual(len(calls), MAX_SUBAGENT_STEPS)

    def test_cancellation_stops_the_loop_before_the_tool_runs(self):
        registry, calls = probe_registry()
        checks = iter([False, True])

        runner = InlineSubagentRunner(
            lambda prompt: tool_call("probe", {"value": 1}),
            tools=registry,
            allowlist="probe",
            cancelled=lambda: next(checks),
        )

        with self.assertRaises(SubagentCancelled):
            runner.run_subagent(ParentContext(session_id="s"), "Do work.", (DeclaredTool(name="probe"),))

        self.assertEqual(calls, [])

    def test_tools_outside_the_allowlist_stay_unavailable_to_the_model(self):
        registry, calls = probe_registry()
        prompts: list[str] = []

        runner = InlineSubagentRunner(
            scripted(prompts, "final"),
            tools=registry,
            allowlist="other_",
        )
        result = runner.run_subagent(
            ParentContext(session_id="s"), "Do work.", (DeclaredTool(name="probe"),)
        )

        self.assertEqual(result.text, "final")
        self.assertEqual(calls, [])
        self.assertNotIn("# Tools", prompts[0])


class SubagentToolPolicyTest(unittest.TestCase):
    def _runner(self, handler, prompts: list[str], *, timeout: float = 20.0, attempts: int = 2):
        registry = ToolRegistry()
        registry.register(Tool(name="probe", description="Probe tool.", handler=handler))
        return InlineSubagentRunner(
            scripted(prompts, tool_call("probe", {}), "final"),
            tools=registry,
            allowlist="probe",
            tool_timeout_seconds=timeout,
            tool_max_attempts=attempts,
        )

    def _tool(self) -> DeclaredTool:
        return DeclaredTool(name="probe")

    def test_a_slow_tool_times_out_and_is_not_retried(self):
        calls: list[dict] = []

        def slow(args):
            calls.append(dict(args))
            time.sleep(0.2)
            return {"ok": True}

        prompts: list[str] = []
        runner = self._runner(slow, prompts, timeout=0.05)

        result = runner.run_subagent(ParentContext(session_id="s"), "Do work.", (self._tool(),))

        self.assertEqual(result.text, "final")
        self.assertEqual(len(calls), 1)
        self.assertIn('"error": "tool_timeout"', prompts[1])

    def test_transient_tool_failures_are_retried_up_to_the_configured_limit(self):
        calls: list[dict] = []

        def flaky(args):
            calls.append(dict(args))
            if len(calls) < 3:
                raise RuntimeError("temporary outage")
            return {"ok": True}

        prompts: list[str] = []
        runner = self._runner(flaky, prompts, attempts=3)

        runner.run_subagent(ParentContext(session_id="s"), "Do work.", (self._tool(),))

        self.assertEqual(len(calls), 3)
        self.assertIn('"ok": true', prompts[1])

    def test_argument_rejections_are_reported_without_a_retry(self):
        calls: list[dict] = []

        def rejecting(args):
            calls.append(dict(args))
            raise ValueError("tool_invalid_args: probe")

        prompts: list[str] = []
        runner = self._runner(rejecting, prompts, attempts=3)

        runner.run_subagent(ParentContext(session_id="s"), "Do work.", (self._tool(),))

        self.assertEqual(len(calls), 1)
        self.assertIn("tool_invalid_args: probe", prompts[1])
