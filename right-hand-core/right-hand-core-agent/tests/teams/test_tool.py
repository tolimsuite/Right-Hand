"""Behavior checks for the team_dispatch tool."""

import json
import tempfile
import unittest
from pathlib import Path

from subagents.runner import InlineSubagentRunner
from teams.definition import load_team
from teams.tool import team_dispatch, team_dispatch_tool


def write_team(directory: Path) -> None:
    document = {
        "name": "review",
        "description": "Two-member review crew.",
        "members": [
            {"name": "author", "role": "Drafts the answer.", "delegates": ["critic"]},
            {"name": "critic", "role": "Reviews the draft.", "delegates": []},
        ],
    }
    (directory / "review.json").write_text(json.dumps(document), encoding="utf-8")


class TeamDispatchTest(unittest.TestCase):
    def setUp(self) -> None:
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.directory = Path(self._temporary.name)
        write_team(self.directory)

    def test_serial_members_receive_delegated_results(self):
        prompts: list[str] = []

        def generate(prompt: str) -> str:
            prompts.append(prompt)
            return "draft" if "author member" in prompt else "review"

        team = load_team("review", directory=self.directory)

        payload = team_dispatch(
            team, "Review the storyboard.", InlineSubagentRunner(generate)
        )

        self.assertEqual(payload["team"], "review")
        self.assertFalse(payload["parallel"])
        self.assertEqual(
            [result["member"] for result in payload["results"]], ["author", "critic"]
        )
        self.assertIn("# Task\nReview the storyboard.", prompts[0])
        self.assertIn("# Messages from teammates\n- author: draft", prompts[1])
        self.assertIn("## critic\nreview", payload["summary"])

    def test_parallel_members_run_without_delegation_messages(self):
        prompts: list[str] = []

        def generate(prompt: str) -> str:
            prompts.append(prompt)
            return "answer"

        team = load_team("review", directory=self.directory)

        payload = team_dispatch(
            team, "Review the storyboard.", InlineSubagentRunner(generate), parallel=True
        )

        self.assertTrue(payload["parallel"])
        self.assertEqual(len(prompts), 2)
        for prompt in prompts:
            self.assertNotIn("# Messages from teammates", prompt)

    def test_the_tool_loads_the_team_library(self):
        prompts: list[str] = []

        def generate(prompt: str) -> str:
            prompts.append(prompt)
            return "library answer"

        tool = team_dispatch_tool(InlineSubagentRunner(generate))

        payload = tool.handler({"team": "creative", "task": "Draft three beats."})

        self.assertEqual(payload["team"], "creative")
        self.assertEqual([result["member"] for result in payload["results"]],
                         ["director", "writer", "designer"])

    def test_unknown_teams_and_missing_arguments_fail_loudly(self):
        tool = team_dispatch_tool(InlineSubagentRunner(lambda prompt: "answer"))

        with self.assertRaises(LookupError):
            tool.handler({"team": "missing", "task": "go"})
        with self.assertRaises(ValueError) as caught:
            tool.handler({"team": "creative"})
        self.assertEqual(str(caught.exception), "tool_invalid_args: team_dispatch.task")
        with self.assertRaises(ValueError):
            tool.handler({"team": "creative", "task": "go", "parallel": "yes"})
