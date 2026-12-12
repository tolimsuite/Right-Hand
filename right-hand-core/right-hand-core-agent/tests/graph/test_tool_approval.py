"""Behavior checks for human-in-the-loop tool approval inside a run."""

import asyncio
import json
import tempfile
import unittest
import uuid
from datetime import UTC, datetime
from pathlib import Path
from unittest.mock import AsyncMock, patch

from checkpoint.approvals import ApprovalStatus, ToolApprovalRequired, ToolApprovalStore
from checkpoint.store import RunCheckpointStore
from config.settings import Settings
from contracts.agent_api import RunRequest, TaskCheckpoint
from graph.build import run_task
from llm.chat import ChatCompletion, ToolCall
from tools.builtin import default_tools
from tools.registry import Tool


def settings(**overrides) -> Settings:
    options = {
        "moderation_blocked_terms": "",
        "moderation_base_url": None,
        "tool_approval_required": "probe",
    }
    options.update(overrides)
    return Settings(**options)


def request_for(task_id: uuid.UUID, checkpoint: TaskCheckpoint | None = None) -> RunRequest:
    return RunRequest(
        taskId=task_id,
        canvasId=uuid.uuid4(),
        canvasVersion=0,
        prompt="Design a poster about warm gradients",
        checkpoint=checkpoint,
    )


def checkpoint_with(token: str) -> TaskCheckpoint:
    return TaskCheckpoint(
        providerTaskIds=[],
        artifacts=[],
        resumeToken=token,
        updatedAt=datetime.now(UTC),
    )


class SequenceGateway:
    def __init__(self, *responses: ChatCompletion) -> None:
        self._responses = list(responses)
        self.calls: list[list[dict]] = []

    async def __call__(self, messages, settings, *, tools=()):
        self.calls.append([dict(message) for message in messages])
        if not self._responses:
            raise AssertionError("unexpected chat round")
        return self._responses.pop(0)


def probe_registry(seen: list[dict]) -> object:
    def probe(args):
        seen.append(dict(args))
        return {"echo": dict(args)}

    registry = default_tools()
    registry.register(Tool(name="probe", description="Echo one argument object.", handler=probe))
    return registry


def probe_call(arguments: str = '{"value": 1}', call_id: str = "c1") -> ChatCompletion:
    return ChatCompletion(
        content="", tool_calls=(ToolCall(call_id=call_id, name="probe", arguments=arguments),)
    )


class ApprovalFixture(unittest.TestCase):
    def setUp(self) -> None:
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        root = Path(self._temporary.name)
        self.checkpoints = RunCheckpointStore(root / "checkpoints")
        self.approvals = ToolApprovalStore(root / "approvals")
        self.task_id = uuid.uuid4()

    def run_graph(self, request: RunRequest, gateway, **kwargs):
        with patch("graph.build.complete", AsyncMock(return_value=("Plan the beats.", 1, 1))), patch(
            "graph.build.complete_chat", gateway
        ):
            return asyncio.run(
                run_task(
                    request,
                    kwargs.pop("settings", settings()),
                    tools=kwargs.pop("tools", None),
                    checkpoints=self.checkpoints,
                    approvals=self.approvals,
                    **kwargs,
                )
            )

    def resume_token(self) -> str:
        return self.checkpoints.load(str(self.task_id)).resume_token


class ApprovalGateRunTest(ApprovalFixture):
    def test_a_gated_tool_call_waits_instead_of_executing(self):
        seen: list[dict] = []
        plan_lines: list[str] = []

        async def on_plan(delta: str) -> None:
            plan_lines.append(delta)

        with self.assertRaises(ToolApprovalRequired) as caught:
            self.run_graph(
                request_for(self.task_id),
                SequenceGateway(probe_call()),
                tools=probe_registry(seen),
                on_plan=on_plan,
            )

        self.assertEqual(seen, [])
        pending = self.approvals.pending(str(self.task_id))
        self.assertEqual(len(pending), 1)
        self.assertEqual(pending[0].token, caught.exception.token)
        self.assertEqual(pending[0].tool, "probe")
        self.assertIn(f"tool probe requires approval token={caught.exception.token}\n", plan_lines)
        self.assertEqual(self.checkpoints.load(str(self.task_id)).steps, ())

    def test_an_approved_retry_executes_the_tool_and_finishes(self):
        with self.assertRaises(ToolApprovalRequired) as caught:
            self.run_graph(
                request_for(self.task_id),
                SequenceGateway(probe_call()),
                tools=probe_registry([]),
            )
        self.approvals.decide(str(self.task_id), caught.exception.token, approved=True)

        seen: list[dict] = []
        gateway = SequenceGateway(probe_call(call_id="c2"), ChatCompletion(content="Final answer."))

        operations = self.run_graph(
            request_for(self.task_id, checkpoint_with(self.resume_token())),
            gateway,
            tools=probe_registry(seen),
        )

        self.assertEqual(seen, [{"value": 1}])
        self.assertEqual(json.loads(gateway.calls[1][-1]["content"]), {"echo": {"value": 1}})
        self.assertEqual([operation.type for operation in operations], ["element.add"])
        stored = self.checkpoints.load(str(self.task_id))
        self.assertEqual([(step.name, step.failed) for step in stored.steps], [("probe", False)])

    def test_a_rejected_call_is_reported_back_to_the_model(self):
        with self.assertRaises(ToolApprovalRequired) as caught:
            self.run_graph(
                request_for(self.task_id),
                SequenceGateway(probe_call()),
                tools=probe_registry([]),
            )
        self.approvals.decide(str(self.task_id), caught.exception.token, approved=False)

        seen: list[dict] = []
        gateway = SequenceGateway(probe_call(call_id="c2"), ChatCompletion(content="Final answer."))

        operations = self.run_graph(
            request_for(self.task_id, checkpoint_with(self.resume_token())),
            gateway,
            tools=probe_registry(seen),
        )

        self.assertEqual(seen, [])
        self.assertEqual(
            json.loads(gateway.calls[1][-1]["content"]),
            {"error": "tool_approval_rejected: probe"},
        )
        self.assertEqual([operation.type for operation in operations], ["element.add"])
        stored = self.checkpoints.load(str(self.task_id))
        self.assertEqual([(step.name, step.failed) for step in stored.steps], [("probe", True)])

    def test_still_pending_approvals_keep_blocking_the_retry(self):
        with self.assertRaises(ToolApprovalRequired) as first:
            self.run_graph(
                request_for(self.task_id),
                SequenceGateway(probe_call()),
                tools=probe_registry([]),
            )

        with self.assertRaises(ToolApprovalRequired) as second:
            self.run_graph(
                request_for(self.task_id, checkpoint_with(self.resume_token())),
                SequenceGateway(probe_call(call_id="c2")),
                tools=probe_registry([]),
            )

        self.assertEqual(second.exception.token, first.exception.token)
        pending = self.approvals.pending(str(self.task_id))
        self.assertEqual([approval.status for approval in pending], [ApprovalStatus.PENDING])

    def test_unconfigured_tools_run_without_a_decision(self):
        seen: list[dict] = []

        operations = self.run_graph(
            request_for(self.task_id),
            SequenceGateway(probe_call(), ChatCompletion(content="Final answer.")),
            settings=settings(tool_approval_required=""),
            tools=probe_registry(seen),
        )

        self.assertEqual(seen, [{"value": 1}])
        self.assertEqual(self.approvals.pending(str(self.task_id)), ())
        self.assertEqual(len(operations), 1)

    def test_approval_configuration_without_a_store_fails_loudly(self):
        with self.assertRaises(RuntimeError) as caught:
            asyncio.run(
                run_task(
                    request_for(self.task_id),
                    settings(),
                    tools=probe_registry([]),
                )
            )

        self.assertEqual(str(caught.exception), "tool_approval_store_required")
