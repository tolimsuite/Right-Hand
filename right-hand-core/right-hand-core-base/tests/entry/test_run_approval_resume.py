"""End-to-end checks for approving a blocked tool and resubmitting the run."""

import asyncio
import json
import tempfile
import threading
import unittest
import uuid
from pathlib import Path
from unittest.mock import AsyncMock, patch

from checkpoint.approvals import ToolApprovalStore
from checkpoint.store import RunCheckpointStore
from config.settings import Settings
from contracts.agent_api import RunRequest, RunResponse, TaskStatus
from entry.run_execution import RunDependencies, execute_run
from llm.chat import ChatCompletion, ToolCall
from observability.tracing import TraceExporter
from tools.builtin import default_tools
from tools.registry import Tool


class ResumeRunState:
    def __init__(self) -> None:
        self.response: RunResponse | None = None
        self.cancelled = False
        self.running = False
        self.lock = threading.Lock()

    def is_cancelled(self) -> bool:
        return self.cancelled


class SequenceGateway:
    def __init__(self, *responses: ChatCompletion) -> None:
        self._responses = list(responses)
        self.calls: list[list[dict]] = []

    async def __call__(self, messages, settings, *, tools=()):
        self.calls.append([dict(message) for message in messages])
        return self._responses.pop(0)


def probe_call(call_id: str) -> ChatCompletion:
    return ChatCompletion(
        content="", tool_calls=(ToolCall(call_id=call_id, name="probe", arguments='{"value": 1}'),)
    )


class ApprovedToolResumeTest(unittest.TestCase):
    def setUp(self) -> None:
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        root = Path(self._temporary.name)
        self.checkpoints = RunCheckpointStore(root / "checkpoints")
        self.approvals = ToolApprovalStore(root / "approvals")
        self.settings = Settings(
            moderation_blocked_terms="",
            moderation_base_url=None,
            tool_approval_required="probe",
        )
        self.seen: list[dict] = []
        self.registry = default_tools()
        self.registry.register(
            Tool(
                name="probe",
                description="Echo one argument object.",
                handler=self._probe,
            )
        )
        self.request = RunRequest(
            taskId=uuid.uuid4(), canvasId=uuid.uuid4(), canvasVersion=0, prompt="draft a poster"
        )

    def _probe(self, args):
        self.seen.append(dict(args))
        return {"echo": dict(args)}

    def _execute(self, request: RunRequest, gateway, state: ResumeRunState) -> RunResponse:
        with patch("graph.build.complete", AsyncMock(return_value=("Plan the beats.", 1, 1))), patch(
            "graph.build.complete_chat", gateway
        ):
            return asyncio.run(
                execute_run(
                    request,
                    self.settings,
                    state,
                    TraceExporter.from_settings(self.settings),
                    dependencies=RunDependencies(
                        tools=lambda: self.registry,
                        checkpoints=self.checkpoints,
                        approvals=self.approvals,
                    ),
                )
            )

    def test_an_approved_tool_runs_when_the_checkpoint_is_resubmitted(self):
        first_state = ResumeRunState()
        blocked = self._execute(self.request, SequenceGateway(probe_call("c1")), first_state)

        self.assertEqual(blocked.status, TaskStatus.FAILED)
        self.assertEqual(blocked.error.code, "AGENT_TOOL_APPROVAL_REQUIRED")
        self.assertIsNotNone(blocked.checkpoint)
        self.assertIsNone(first_state.response)
        self.assertEqual(self.seen, [])
        pending = self.approvals.pending(str(self.request.taskId))
        self.assertEqual(len(pending), 1)
        self.assertIn(pending[0].token, blocked.error.message)

        self.approvals.decide(str(self.request.taskId), pending[0].token, approved=True)
        resumed_request = self.request.model_copy(update={"checkpoint": blocked.checkpoint})
        finished = self._execute(
            resumed_request,
            SequenceGateway(probe_call("c2"), ChatCompletion(content="Final answer.")),
            ResumeRunState(),
        )

        self.assertEqual(finished.status, TaskStatus.SUCCEEDED)
        self.assertEqual(self.seen, [{"value": 1}])
        self.assertEqual([operation.type for operation in finished.operations], ["element.add"])
        stored = self.checkpoints.load(str(self.request.taskId))
        self.assertEqual([step.name for step in stored.steps], ["probe"])

    def test_a_rejected_tool_resumes_with_the_rejection_reported_to_the_model(self):
        blocked = self._execute(
            self.request, SequenceGateway(probe_call("c1")), ResumeRunState()
        )
        pending = self.approvals.pending(str(self.request.taskId))
        self.approvals.decide(str(self.request.taskId), pending[0].token, approved=False)

        gateway = SequenceGateway(probe_call("c2"), ChatCompletion(content="Final answer."))
        finished = self._execute(
            self.request.model_copy(update={"checkpoint": blocked.checkpoint}),
            gateway,
            ResumeRunState(),
        )

        self.assertEqual(finished.status, TaskStatus.SUCCEEDED)
        self.assertEqual(self.seen, [])
        self.assertEqual(
            json.loads(gateway.calls[1][-1]["content"]),
            {"error": "tool_approval_rejected: probe"},
        )
        stored = self.checkpoints.load(str(self.request.taskId))
        self.assertEqual([(step.name, step.failed) for step in stored.steps], [("probe", True)])
