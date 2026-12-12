"""Behavior checks for resuming a run from a persisted checkpoint."""

import asyncio
import json
import tempfile
import unittest
import uuid
from datetime import UTC, datetime
from pathlib import Path
from unittest.mock import AsyncMock, patch

from checkpoint.store import RunCheckpointStore, RunProgress, checkpoint_of
from config.settings import Settings
from contracts.agent_api import RunRequest, TaskCheckpoint
from graph.build import run_task
from llm.chat import ChatCompletion, ToolCall
from tools.builtin import default_tools
from tools.registry import Tool
from write import store as message_log

TOKEN = "resume-token-1"


def settings(**overrides) -> Settings:
    options = {"moderation_blocked_terms": "", "moderation_base_url": None}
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
    def __init__(self, *responses: ChatCompletion | Exception) -> None:
        self._responses = list(responses)
        self.calls: list[list[dict]] = []

    async def __call__(self, messages, settings, *, tools=()):
        self.calls.append([dict(message) for message in messages])
        if not self._responses:
            raise AssertionError("unexpected chat round")
        response = self._responses.pop(0)
        if isinstance(response, Exception):
            raise response
        return response


def probing_registry(seen: list[dict], *, fail_on_call: bool = False) -> object:
    def probe(args):
        if fail_on_call:
            raise AssertionError("probe must not run again for a completed step")
        seen.append(dict(args))
        return {"echo": dict(args)}

    registry = default_tools()
    registry.register(Tool(name="probe", description="Echo one argument object.", handler=probe))
    return registry


def probe_call(arguments: str = '{"value": 1}', call_id: str = "c1") -> ChatCompletion:
    return ChatCompletion(
        content="", tool_calls=(ToolCall(call_id=call_id, name="probe", arguments=arguments),)
    )


class CheckpointFixture(unittest.TestCase):
    def setUp(self) -> None:
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store = RunCheckpointStore(Path(self._temporary.name))
        self.task_id = uuid.uuid4()

    def run_graph(self, request: RunRequest, gateway, **kwargs):
        with patch("graph.build.complete", AsyncMock(return_value=("Plan the beats.", 1, 1))), patch(
            "graph.build.complete_chat", gateway
        ):
            return asyncio.run(
                run_task(request, settings(), tools=kwargs.pop("tools", None), checkpoints=self.store,
                         **kwargs)
            )

    def prime_failed_run(self, registry, arguments: str = '{"value": 1}') -> str:
        with self.assertRaises(RuntimeError):
            self.run_graph(
                request_for(self.task_id),
                SequenceGateway(probe_call(arguments), RuntimeError("boom")),
                tools=registry,
            )
        return self.store.load(str(self.task_id)).resume_token


class ResumeTest(CheckpointFixture):
    def test_a_failed_run_persists_completed_steps_for_resume(self):
        seen: list[dict] = []
        gateway = SequenceGateway(probe_call(), RuntimeError("provider failed"))

        with self.assertRaises(RuntimeError):
            self.run_graph(request_for(self.task_id), gateway, tools=probing_registry(seen))

        stored = self.store.load(str(self.task_id))
        self.assertEqual(stored.plan, "Plan the beats.")
        self.assertEqual([(step.name, step.arguments) for step in stored.steps],
                         [("probe", '{"value":1}')])

    def test_resume_reuses_the_plan_and_skips_the_completed_step(self):
        token = self.prime_failed_run(probing_registry([]))

        fresh: list[dict] = []
        resumed_gateway = SequenceGateway(probe_call(call_id="c2"), ChatCompletion(content="Answer."))
        plan_lines: list[str] = []

        async def on_plan(delta: str) -> None:
            plan_lines.append(delta)

        async def complete_should_not_run(*_args, **_kwargs):
            raise AssertionError("resume must not regenerate the plan")

        with patch("graph.build.complete", complete_should_not_run), patch(
            "graph.build.complete_chat", resumed_gateway
        ):
            operations = asyncio.run(
                run_task(
                    request_for(self.task_id, checkpoint_with(token)),
                    settings(),
                    tools=probing_registry(fresh, fail_on_call=True),
                    checkpoints=self.store,
                    on_plan=on_plan,
                )
            )

        self.assertEqual(fresh, [])
        self.assertIn("tool probe done\n", plan_lines)
        self.assertEqual(plan_lines[0], "Plan the beats.\n")
        self.assertEqual([operation.type for operation in operations], ["element.add"])
        tool_message = resumed_gateway.calls[1][-1]
        self.assertEqual(tool_message["role"], "tool")
        self.assertEqual(json.loads(tool_message["content"]), {"echo": {"value": 1}})

    def test_resume_records_no_duplicate_steps_after_replay(self):
        token = self.prime_failed_run(probing_registry([]))

        self.run_graph(
            request_for(self.task_id, checkpoint_with(token)),
            SequenceGateway(probe_call(call_id="c2"), ChatCompletion(content="Answer.")),
            tools=probing_registry([], fail_on_call=True),
        )

        stored = self.store.load(str(self.task_id))
        self.assertEqual([step.name for step in stored.steps], ["probe"])
        self.assertEqual(stored.resume_token, token)
        self.assertEqual(len(stored.operations), 1)

    def test_resume_falls_back_to_fresh_steps_when_the_model_diverges(self):
        token = self.prime_failed_run(probing_registry([]))

        fresh: list[dict] = []
        self.run_graph(
            request_for(self.task_id, checkpoint_with(token)),
            SequenceGateway(
                probe_call(arguments='{"value": 2}', call_id="c2"),
                ChatCompletion(content="Answer."),
            ),
            tools=probing_registry(fresh),
        )

        self.assertEqual(fresh, [{"value": 2}])
        stored = self.store.load(str(self.task_id))
        self.assertEqual([step.arguments for step in stored.steps], ['{"value":2}'])

    def test_unknown_resume_tokens_start_a_fresh_run(self):
        seen: list[dict] = []

        with self.assertLogs("graph.build", level="WARNING") as logs:
            operations = self.run_graph(
                request_for(self.task_id, checkpoint_with("missing-token")),
                SequenceGateway(probe_call(), ChatCompletion(content="Answer.")),
                tools=probing_registry(seen),
            )

        self.assertEqual(seen, [{"value": 1}])
        self.assertEqual(len(operations), 1)
        self.assertIn(f"checkpoint resume missed taskId={self.task_id}", logs.output[0])

    def test_stored_operations_are_reused_when_the_run_crashed_after_planning_them(self):
        token = "resume-ops-token"
        operation = {
            "operationId": str(uuid.uuid4()),
            "taskId": str(self.task_id),
            "type": "element.add",
            "target": {"canvasId": str(uuid.uuid4())},
            "params": {"node": {"id": str(uuid.uuid4()), "type": "text"}},
            "idempotencyKey": f"{self.task_id}-op-1",
            "canvasVersion": 0,
        }
        self.store.save(
            RunProgress(
                task_id=str(self.task_id),
                resume_token=token,
                updated_at=datetime.now(UTC),
                plan="Stored plan.",
                operations=(operation,),
            )
        )

        operations = self.run_graph(
            request_for(self.task_id, checkpoint_with(token)),
            SequenceGateway(ChatCompletion(content="A regenerated answer.")),
            tools=default_tools(),
        )

        self.assertEqual(len(operations), 1)
        self.assertEqual(operations[0].idempotencyKey, f"{self.task_id}-op-1")

    def test_failed_tool_steps_are_replayed_without_rerunning_the_tool(self):
        def rejecting(args):
            raise ValueError("tool_invalid_args: probe")

        registry = default_tools()
        registry.register(Tool(name="probe", description="Reject every call.", handler=rejecting))
        token = self.prime_failed_run(registry)
        stored = self.store.load(str(self.task_id))
        self.assertTrue(stored.steps[0].failed)

        resumed = SequenceGateway(probe_call(call_id="c2"), ChatCompletion(content="Answer."))
        self.run_graph(
            request_for(self.task_id, checkpoint_with(token)),
            resumed,
            tools=probing_registry([], fail_on_call=True),
        )

        self.assertEqual(
            json.loads(resumed.calls[1][-1]["content"]), {"error": "tool_invalid_args: probe"}
        )

    def test_checkpoint_records_the_final_operations_and_plan(self):
        self.run_graph(
            request_for(self.task_id),
            SequenceGateway(ChatCompletion(content="First beat.\n\nSecond beat.")),
            tools=default_tools(),
        )

        stored = self.store.load(str(self.task_id))
        self.assertEqual([operation["type"] for operation in stored.operations],
                         ["element.add", "element.add"])
        checkpoint = checkpoint_of(stored)
        self.assertEqual(checkpoint.resumeToken, stored.resume_token)

    def test_memory_never_receives_tokens(self):
        self.run_graph(
            request_for(self.task_id),
            SequenceGateway(ChatCompletion(content="Answer.", prompt_tokens=11, completion_tokens=7)),
            tools=default_tools(),
            usage_sink=None,
        )

        entries = message_log.recent(str(self.task_id), 10)
        self.assertEqual([entry.role for entry in entries], ["user", "assistant"])
        for entry in entries:
            self.assertNotIn("promptTokens", entry.message)
            self.assertNotIn("completionTokens", entry.message)


class StoreFailureTest(CheckpointFixture):
    def test_a_corrupt_progress_file_fails_the_run_instead_of_resuming_wrongly(self):
        path = Path(self._temporary.name) / f"{self.task_id}.json"
        path.write_text("{corrupt", encoding="utf-8")

        with self.assertRaises(RuntimeError) as caught:
            self.run_graph(
                request_for(self.task_id, checkpoint_with(TOKEN)),
                SequenceGateway(ChatCompletion(content="Answer.")),
                tools=default_tools(),
            )

        self.assertEqual(str(caught.exception), f"checkpoint_corrupt: {self.task_id}")
