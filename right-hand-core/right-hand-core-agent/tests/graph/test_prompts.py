"""Behavior checks for registry-backed prompts and tool-output offload in runs."""

import asyncio
import json
import unittest
import uuid
from unittest.mock import AsyncMock, patch

from config.settings import Settings
from contracts.agent_api import RunRequest
from graph.build import run_task
from llm.chat import ChatCompletion, ToolCall
from prompts.registry import Prompt
from tools.registry import Tool
from tools.builtin import default_tools

PLANNER_LIBRARY_LINE = "state the visible action plus the content that should appear"
GENERATOR_LIBRARY_LINE = "using only content established by the plan and the request"


def run_settings() -> Settings:
    return Settings(moderation_blocked_terms="", moderation_base_url=None)


def run_request() -> RunRequest:
    return RunRequest(
        taskId=uuid.uuid4(),
        canvasId=uuid.uuid4(),
        canvasVersion=0,
        prompt="Design a poster about warm gradients",
    )


class RecordingGateway:
    def __init__(self, *responses: ChatCompletion) -> None:
        self._responses = list(responses)
        self.calls: list[list[dict]] = []

    async def __call__(self, messages, settings, *, tools=()):
        self.calls.append([dict(message) for message in messages])
        if not self._responses:
            raise AssertionError("unexpected chat round")
        return self._responses.pop(0)


class PromptRegistryWiringTest(unittest.TestCase):
    def test_plan_and_generation_instructions_come_from_the_prompt_library(self):
        gateway = RecordingGateway(ChatCompletion(content="First beat."))
        plan = AsyncMock(return_value=("Plan the beats.", 1, 1))
        with patch("graph.build.complete", plan), patch("graph.build.complete_chat", gateway):
            asyncio.run(run_task(run_request(), run_settings()))

        self.assertIn(PLANNER_LIBRARY_LINE, plan.call_args.args[0])
        self.assertIn(GENERATOR_LIBRARY_LINE, gateway.calls[0][0]["content"])

    def test_missing_templates_fall_back_to_builtin_instructions(self):
        gateway = RecordingGateway(ChatCompletion(content="First beat."))
        plan = AsyncMock(return_value=("Plan the beats.", 1, 1))
        with patch("graph.build.complete", plan), patch("graph.build.complete_chat", gateway), patch(
            "graph.build.select_prompt", side_effect=LookupError("prompt_not_found")
        ):
            with self.assertLogs("graph.build", level="WARNING") as logs:
                asyncio.run(run_task(run_request(), run_settings()))

        self.assertIn("Keep each beat short enough to become one canvas text element.", plan.call_args.args[0])
        self.assertIn(
            "Write the final answer as one to three plain paragraphs, one paragraph per beat.",
            gateway.calls[0][0]["content"],
        )
        self.assertTrue(any("prompt template missing name=planner" in line for line in logs.output))

    def test_the_registered_template_body_is_used_verbatim(self):
        gateway = RecordingGateway(ChatCompletion(content="First beat."))
        plan = AsyncMock(return_value=("Plan the beats.", 1, 1))
        prompt = Prompt(name="planner", version=7, description="test", body="Plan through the registry stub.")
        with patch("graph.build.complete", plan), patch("graph.build.complete_chat", gateway), patch(
            "graph.build.select_prompt", return_value=prompt
        ):
            asyncio.run(run_task(run_request(), run_settings()))

        self.assertIn("Plan through the registry stub.", plan.call_args.args[0])


class ToolOutputOffloadTest(unittest.TestCase):
    def test_long_tool_output_is_compacted_before_it_joins_the_model_context(self):
        huge = "\n".join(f"line {index} of the captured transcript" for index in range(600))

        def dump(args):
            return {"result": huge}

        registry = default_tools()
        registry.register(Tool(name="dump", description="Return a long transcript.", handler=dump))
        gateway = RecordingGateway(
            ChatCompletion(
                content="",
                tool_calls=(ToolCall(call_id="c1", name="dump", arguments="{}"),),
            ),
            ChatCompletion(content="Compacted answer."),
        )
        with patch("graph.build.complete", AsyncMock(return_value=("Plan the beats.", 1, 1))), patch(
            "graph.build.complete_chat", gateway
        ):
            asyncio.run(run_task(run_request(), run_settings(), tools=registry))

        tool_message = gateway.calls[1][-1]
        self.assertEqual(tool_message["role"], "tool")
        raw_length = len(json.dumps({"result": huge}, ensure_ascii=False, default=str))
        self.assertLess(len(tool_message["content"]), raw_length)
        self.assertLessEqual(len(tool_message["content"]), 4000)
        self.assertIn("…", tool_message["content"])
