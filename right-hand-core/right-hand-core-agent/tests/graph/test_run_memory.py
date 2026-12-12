"""Behavior checks for prompt and assistant memory recording in runs."""

import asyncio
import unittest
import uuid
from unittest.mock import AsyncMock, patch

from config.settings import Settings
from contracts.agent_api import RunRequest
from graph.build import run_task
from llm.chat import ChatCompletion
from write import store as message_log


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
            operations = asyncio.run(
                run_task(request, Settings(moderation_blocked_terms="", moderation_base_url=None))
            )
        self.assertTrue(operations)
        entries = message_log.recent(str(task_id), 10)
        self.assertEqual([entry.role for entry in entries], ["user", "assistant"])
        self.assertEqual(entries[0].message, request.prompt)
        self.assertEqual(entries[1].message, "First beat.\n\nSecond beat.")
