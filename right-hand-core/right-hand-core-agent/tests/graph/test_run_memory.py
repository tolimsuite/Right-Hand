"""Behavior checks for prompt and assistant memory recording in runs."""

import asyncio
import tempfile
import unittest
import uuid
from pathlib import Path
from unittest.mock import AsyncMock, patch

from config.settings import Settings
from contracts.agent_api import RunRequest
from graph.build import run_task
from llm.chat import ChatCompletion
from write import store as message_log
from write.persistence import MemoryStore, open_store


def run_settings() -> Settings:
    return Settings(moderation_blocked_terms="", moderation_base_url=None)


class RunMemoryRecordingTest(unittest.TestCase):
    def test_run_records_prompt_before_graph_and_assistant_after(self):
        task_id = uuid.uuid4()
        request = RunRequest(
            taskId=task_id,
            canvasId=uuid.uuid4(),
            canvasVersion=0,
            prompt="Design a poster about warm gradients",
        )
        completion = ChatCompletion(content="First beat.\n\nSecond beat.")
        with patch("graph.build.complete", AsyncMock(return_value=("Plan the beats.", 3, 4))), patch(
            "graph.build.complete_chat", AsyncMock(return_value=completion)
        ):
            operations = asyncio.run(run_task(request, run_settings()))
        self.assertTrue(operations)
        entries = message_log.recent(str(task_id), 10)
        self.assertEqual([entry.role for entry in entries], ["user", "assistant"])
        self.assertEqual(entries[0].message, request.prompt)
        self.assertEqual(entries[1].message, "First beat.\n\nSecond beat.")


class RunMemoryStoreInjectionTest(unittest.TestCase):
    def setUp(self) -> None:
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store: MemoryStore = open_store(Path(self._temporary.name))
        self.addCleanup(self.store.close)

    def test_injected_store_receives_the_prompt_and_the_assistant_text(self):
        task_id = uuid.uuid4()
        request = RunRequest(
            taskId=task_id,
            canvasId=uuid.uuid4(),
            canvasVersion=0,
            prompt="Design a poster about warm gradients",
        )
        completion = ChatCompletion(content="First beat.\n\nSecond beat.")
        with patch("graph.build.complete", AsyncMock(return_value=("Plan the beats.", 3, 4))), patch(
            "graph.build.complete_chat", AsyncMock(return_value=completion)
        ):
            asyncio.run(run_task(request, run_settings(), memory=self.store))

        entries = self.store.recent(str(task_id), 10)
        self.assertEqual([entry.role for entry in entries], ["user", "assistant"])
        self.assertEqual(entries[0].message, request.prompt)
        self.assertEqual(entries[1].message, "First beat.\n\nSecond beat.")
        self.assertEqual(message_log.recent(str(task_id), 10), [])

    def test_recall_reads_the_injected_store_instead_of_the_process_fallback(self):
        task_id = uuid.uuid4()
        self.store.append(str(task_id), "I prefer warm gradients and poster typography")
        request = RunRequest(
            taskId=task_id,
            canvasId=uuid.uuid4(),
            canvasVersion=0,
            prompt="Design a poster about warm gradients",
        )
        plan = AsyncMock(return_value=("Plan the beats.", 1, 1))
        with patch("graph.build.complete", plan), patch(
            "graph.build.complete_chat", AsyncMock(return_value=ChatCompletion(content="Answer."))
        ):
            asyncio.run(run_task(request, run_settings(), memory=self.store))

        plan_prompt = plan.call_args.args[0]
        self.assertIn("# Recalled memory", plan_prompt)
        self.assertIn("poster typography", plan_prompt)
