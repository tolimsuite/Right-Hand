"""Behavior checks for the tool-calling loop wired into a run."""

import asyncio
import itertools
import json
import time
import unittest
import uuid
from unittest.mock import AsyncMock, patch

from config.settings import Settings
from contracts.agent_api import RunRequest
from graph.build import RunCancelled, run_task
from llm.chat import ChatCompletion, ToolCall
from sessions.store import SessionStore
from steering.queue import SessionRunQueue
from tools.builtin import default_tools
from tools.registry import Tool
from write import store as message_log


def run_settings(**overrides) -> Settings:
    options = {"moderation_blocked_terms": "", "moderation_base_url": None}
    options.update(overrides)
    return Settings(**options)


def run_request(prompt: str = "Design a poster about warm gradients") -> RunRequest:
    return RunRequest(taskId=uuid.uuid4(), canvasId=uuid.uuid4(), canvasVersion=0, prompt=prompt)


class RecordingGateway:
    def __init__(self, *responses: ChatCompletion) -> None:
        self._responses = list(responses)
        self.calls: list[list[dict]] = []
        self.tool_lists: list[list[dict]] = []

    async def __call__(self, messages, settings, *, tools=()):
        self.calls.append([dict(message) for message in messages])
        self.tool_lists.append([dict(tool) for tool in tools])
        if not self._responses:
            raise AssertionError("unexpected chat round")
        return self._responses.pop(0)


class RepeatingGateway:
    def __init__(self, response: ChatCompletion) -> None:
        self._response = response
        self.calls: list[list[dict]] = []

    async def __call__(self, messages, settings, *, tools=()):
        self.calls.append([dict(message) for message in messages])
        return self._response


def plan_recorder():
    lines: list[str] = []

    async def on_plan(delta: str) -> None:
        lines.append(delta)

    return lines, on_plan


def probe_registry():
    seen: dict = {}

    def probe(args):
        seen.update(args)
        return {"echo": dict(args)}

    registry = default_tools()
    registry.register(Tool(name="probe", description="Echo one argument object.", handler=probe))
    return registry, seen


class ToolLoopTest(unittest.TestCase):
    def _run(self, request, settings, gateway, **kwargs):
        with patch("graph.build.complete", AsyncMock(return_value=("Plan the beats.", 1, 1))), patch(
            "graph.build.complete_chat", gateway
        ):
            return asyncio.run(run_task(request, settings, **kwargs))

    def test_tool_call_executes_and_final_answer_becomes_operations(self):
        registry, seen = probe_registry()
        gateway = RecordingGateway(
            ChatCompletion(
                content="",
                tool_calls=(ToolCall(call_id="c1", name="probe", arguments='{"value": 7}'),),
            ),
            ChatCompletion(content="First beat.\n\nSecond beat."),
        )
        plan_lines, on_plan = plan_recorder()
        request = run_request()

        operations = self._run(request, run_settings(), gateway, tools=registry, on_plan=on_plan)

        self.assertEqual(seen, {"value": 7})
        self.assertEqual([operation.type for operation in operations], ["element.add", "element.add"])
        self.assertIn("tool probe done\n", plan_lines)
        declared = {schema["function"]["name"] for schema in gateway.tool_lists[0]}
        self.assertEqual(declared, {"probe", "canvas_apply_ops_plan", "finish"})
        tool_message = gateway.calls[1][-1]
        self.assertEqual(tool_message["role"], "tool")
        self.assertEqual(tool_message["tool_call_id"], "c1")
        self.assertIn('"value": 7', tool_message["content"])

    def test_canvas_ops_plan_replaces_text_derived_operations(self):
        task_id = uuid.uuid4()
        canvas_id = uuid.uuid4()
        request = RunRequest(taskId=task_id, canvasId=canvas_id, canvasVersion=0, prompt="place a beat")
        arguments = json.dumps(
            {
                "task_id": str(task_id),
                "canvas_id": str(canvas_id),
                "canvas_version": 0,
                "operations": [
                    {
                        "type": "element.add",
                        "params": {"node": {"id": str(uuid.uuid4()), "type": "text"}},
                    }
                ],
            }
        )
        gateway = RecordingGateway(
            ChatCompletion(
                content="",
                tool_calls=(ToolCall(call_id="c1", name="canvas_apply_ops_plan", arguments=arguments),),
            ),
            ChatCompletion(
                content="",
                tool_calls=(ToolCall(call_id="c2", name="finish", arguments='{"summary": "beat placed"}'),),
            ),
        )
        plan_lines, on_plan = plan_recorder()

        operations = self._run(request, run_settings(), gateway, tools=default_tools(), on_plan=on_plan)

        self.assertEqual(len(operations), 1)
        self.assertEqual(operations[0].type, "element.add")
        self.assertEqual(operations[0].taskId, task_id)
        self.assertEqual(operations[0].target.canvasId, canvas_id)
        self.assertIn("tool canvas_apply_ops_plan done\n", plan_lines)
        self.assertEqual(gateway.calls[1][-1]["role"], "tool")

    def test_unknown_tool_is_reported_back_to_the_model(self):
        gateway = RecordingGateway(
            ChatCompletion(
                content="",
                tool_calls=(ToolCall(call_id="c1", name="missing_tool", arguments="{}"),),
            ),
            ChatCompletion(content="Recovered answer."),
        )
        plan_lines, on_plan = plan_recorder()
        request = run_request()

        operations = self._run(request, run_settings(), gateway, tools=default_tools(), on_plan=on_plan)

        self.assertEqual(len(operations), 1)
        self.assertIn("tool_not_found: missing_tool", gateway.calls[1][-1]["content"])
        self.assertIn("tool missing_tool failed\n", plan_lines)

    def test_step_limit_stops_a_repeating_tool_loop(self):
        registry, seen = probe_registry()
        gateway = RepeatingGateway(
            ChatCompletion(
                content="",
                tool_calls=(ToolCall(call_id="c1", name="probe", arguments='{"value": 1}'),),
            )
        )
        with patch("graph.build.MAX_TOOL_STEPS", 2):
            with self.assertRaises(RuntimeError) as caught:
                self._run(run_request(), run_settings(), gateway, tools=registry)
        self.assertEqual(str(caught.exception), "agent_tool_step_limit")
        self.assertEqual(seen, {"value": 1})

    def test_cancellation_between_llm_and_tool_skips_the_tool_and_memory_write(self):
        registry, seen = probe_registry()
        gateway = RecordingGateway(
            ChatCompletion(
                content="",
                tool_calls=(ToolCall(call_id="c1", name="probe", arguments='{"value": 1}'),),
            )
        )
        checks = itertools.count(1)

        def is_cancelled() -> bool:
            return next(checks) > 4

        request = run_request()
        with self.assertRaises(RunCancelled):
            self._run(request, run_settings(), gateway, tools=registry, is_cancelled=is_cancelled)

        self.assertEqual(seen, {})
        entries = message_log.recent(str(request.taskId), 10)
        self.assertEqual([entry.role for entry in entries], ["user"])


class ToolPolicyTest(unittest.TestCase):
    def _run(self, request, settings, gateway, **kwargs):
        with patch("graph.build.complete", AsyncMock(return_value=("Plan the beats.", 1, 1))), patch(
            "graph.build.complete_chat", gateway
        ):
            return asyncio.run(run_task(request, settings, **kwargs))

    def _single_probe_gateway(self) -> RecordingGateway:
        return RecordingGateway(
            ChatCompletion(
                content="",
                tool_calls=(ToolCall(call_id="c1", name="probe", arguments="{}"),),
            ),
            ChatCompletion(content="Recovered answer."),
        )

    def test_slow_tools_time_out_and_are_not_retried(self):
        calls: list[dict] = []

        def slow(args):
            calls.append(dict(args))
            time.sleep(0.2)
            return {"ok": True}

        registry = default_tools()
        registry.register(Tool(name="probe", description="Slow tool.", handler=slow))
        gateway = self._single_probe_gateway()
        plan_lines, on_plan = plan_recorder()

        operations = self._run(
            run_request(),
            run_settings(tool_timeout_seconds=0.05),
            gateway,
            tools=registry,
            on_plan=on_plan,
        )

        self.assertEqual(len(calls), 1)
        self.assertIn("tool probe failed\n", plan_lines)
        self.assertIn('"error": "tool_timeout"', gateway.calls[1][-1]["content"])
        self.assertEqual(len(operations), 1)

    def test_transient_tool_failures_are_retried_up_to_the_configured_limit(self):
        calls: list[dict] = []

        def flaky(args):
            calls.append(dict(args))
            if len(calls) < 3:
                raise RuntimeError("temporary outage")
            return {"ok": True}

        registry = default_tools()
        registry.register(Tool(name="probe", description="Flaky tool.", handler=flaky))
        gateway = self._single_probe_gateway()

        self._run(
            run_request(),
            run_settings(tool_max_attempts=3),
            gateway,
            tools=registry,
        )

        self.assertEqual(len(calls), 3)
        self.assertIn('"ok": true', gateway.calls[1][-1]["content"])

    def test_tool_failures_return_to_the_model_after_the_attempt_limit(self):
        calls: list[dict] = []

        def broken(args):
            calls.append(dict(args))
            raise RuntimeError("provider unavailable")

        registry = default_tools()
        registry.register(Tool(name="probe", description="Broken tool.", handler=broken))
        gateway = self._single_probe_gateway()

        self._run(
            run_request(),
            run_settings(tool_max_attempts=2),
            gateway,
            tools=registry,
        )

        self.assertEqual(len(calls), 2)
        self.assertIn('"error": "tool_failed"', gateway.calls[1][-1]["content"])

    def test_argument_rejections_are_not_retried(self):
        calls: list[dict] = []

        def rejecting(args):
            calls.append(dict(args))
            raise ValueError("tool_invalid_args: probe")

        registry = default_tools()
        registry.register(Tool(name="probe", description="Rejecting tool.", handler=rejecting))
        gateway = self._single_probe_gateway()

        self._run(
            run_request(),
            run_settings(tool_max_attempts=3),
            gateway,
            tools=registry,
        )

        self.assertEqual(len(calls), 1)
        self.assertIn("tool_invalid_args: probe", gateway.calls[1][-1]["content"])

    def test_cancellation_between_tool_attempts_stops_the_run(self):
        calls: list[dict] = []
        state = {"cancelled": False}

        def cancelling(args):
            calls.append(dict(args))
            state["cancelled"] = True
            raise RuntimeError("temporary outage")

        registry = default_tools()
        registry.register(Tool(name="probe", description="Cancelling tool.", handler=cancelling))

        with self.assertRaises(RunCancelled):
            self._run(
                run_request(),
                run_settings(tool_max_attempts=3),
                self._single_probe_gateway(),
                tools=registry,
                is_cancelled=lambda: state["cancelled"],
            )

        self.assertEqual(len(calls), 1)

    def test_usage_sink_receives_tokens_from_every_model_round(self):
        registry, _seen = probe_registry()
        gateway = RecordingGateway(
            ChatCompletion(
                content="",
                tool_calls=(ToolCall(call_id="c1", name="probe", arguments="{}"),),
                prompt_tokens=5,
                completion_tokens=2,
            ),
            ChatCompletion(content="Final answer.", prompt_tokens=7, completion_tokens=3),
        )
        recorded: list[tuple[int, int]] = []

        self._run(
            run_request(),
            run_settings(),
            gateway,
            tools=registry,
            usage_sink=lambda prompt, completion: recorded.append((prompt, completion)),
        )

        self.assertEqual(recorded, [(13, 6)])


class RunSessionAndSteeringTest(unittest.TestCase):
    def _run(self, request, settings, gateway, **kwargs):
        with patch("graph.build.complete", AsyncMock(return_value=("Plan the beats.", 1, 1))), patch(
            "graph.build.complete_chat", gateway
        ):
            return asyncio.run(run_task(request, settings, **kwargs))

    def test_run_records_session_transcript(self):
        gateway = RecordingGateway(ChatCompletion(content="Single beat answer."))
        sessions = SessionStore()
        request = run_request()

        self._run(request, run_settings(), gateway, sessions=sessions)

        session = sessions.get(str(request.taskId))
        self.assertEqual(session.title, f"run {str(request.taskId)[:8]}")
        self.assertEqual(
            [(message.role, message.content) for message in sessions.messages(session.id)],
            [("user", request.prompt), ("assistant", "Single beat answer.")],
        )

    def test_stopped_session_cancels_before_starting(self):
        gateway = RecordingGateway(ChatCompletion(content="unused"))
        sessions = SessionStore()
        request = run_request()
        sessions.ensure(str(request.taskId))
        sessions.stop(str(request.taskId))

        with self.assertRaises(RunCancelled):
            self._run(request, run_settings(), gateway, sessions=sessions)

        self.assertEqual(sessions.messages(str(request.taskId)), ())
        self.assertEqual(gateway.calls, [])

    def test_steering_notes_join_the_generation_prompt(self):
        gateway = RecordingGateway(ChatCompletion(content="Steered answer."))
        steering = SessionRunQueue()
        request = run_request()
        steering.enqueue(str(request.taskId), "use pastel colors")

        self._run(request, run_settings(), gateway, steering=steering)

        prompt = gateway.calls[0][0]["content"]
        self.assertIn("# Steering", prompt)
        self.assertIn("- use pastel colors", prompt)
        self.assertEqual(steering.pending(str(request.taskId)), ())


class RunExtractorTest(unittest.TestCase):
    def _run(self, settings, request):
        gateway = RecordingGateway(ChatCompletion(content="Answer."))
        with patch("graph.build.complete", AsyncMock(return_value=("Plan the beats.", 1, 1))), patch(
            "graph.build.complete_chat", gateway
        ), patch("graph.build.kernel_consolidate") as consolidate:
            asyncio.run(run_task(request, settings))
        return consolidate

    def test_configured_inference_enables_llm_extraction(self):
        consolidate = self._run(
            run_settings(inference_base_url="http://inference.test/v1", inference_api_key="key"),
            run_request(),
        )
        self.assertIsNotNone(consolidate.call_args.kwargs["extractor"])

    def test_missing_inference_keeps_deterministic_extraction(self):
        consolidate = self._run(run_settings(), run_request())
        self.assertIsNone(consolidate.call_args.kwargs["extractor"])


class RunStreamingTest(unittest.TestCase):
    def test_streaming_delta_sink_uses_streamed_generation(self):
        received: list[str] = []

        async def on_delta(delta: str) -> None:
            received.append(delta)

        async def stream_chat(messages, settings, *, tools=(), on_text=None):
            await on_text("streamed ")
            await on_text("answer")
            return ChatCompletion(content="streamed answer")

        request = run_request()
        with patch("graph.build.complete", AsyncMock(return_value=("Plan the beats.", 1, 1))), patch(
            "graph.build.complete_chat", AsyncMock(side_effect=AssertionError("non-streaming call"))
        ), patch("graph.build.stream_chat", stream_chat):
            operations = asyncio.run(run_task(request, run_settings(), on_delta=on_delta))

        self.assertEqual(received, ["streamed ", "answer"])
        self.assertEqual([operation.type for operation in operations], ["element.add"])
