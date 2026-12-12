"""Behavior checks for team member tools and skills."""

import json
import tempfile
import unittest
from pathlib import Path

from subagents.runner import InlineSubagentRunner
from teams.definition import load_team
from teams.tool import team_dispatch
from tools.registry import Tool, ToolRegistry

SKILL_LINE = "Keep beats independent so each one becomes a separate element."


def write_team(directory: Path) -> None:
    document = {
        "name": "review",
        "description": "Two-member review crew.",
        "members": [
            {
                "name": "author",
                "role": "Drafts the answer.",
                "delegates": ["critic"],
                "tools": ["probe"],
                "skills": ["storyboard@1"],
            },
            {"name": "critic", "role": "Reviews the draft.", "delegates": []},
        ],
    }
    (directory / "review.json").write_text(json.dumps(document), encoding="utf-8")


def tool_call(name: str, arguments: dict) -> str:
    return "```tool\n" + json.dumps({"name": name, "arguments": arguments}) + "\n```"


class TeamMemberToolConsumptionTest(unittest.TestCase):
    def setUp(self) -> None:
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.directory = Path(self._temporary.name)
        write_team(self.directory)
        self.team = load_team("review", directory=self.directory)

    def test_member_tools_run_inside_the_member_tool_loop(self):
        executed: list[dict] = []

        def probe(args):
            executed.append(dict(args))
            return {"echo": dict(args)}

        registry = ToolRegistry()
        registry.register(Tool(name="probe", description="Echo one argument object.", handler=probe))
        prompts: list[str] = []

        def generate(prompt: str) -> str:
            prompts.append(prompt)
            if "author member" in prompt and "# Observation" not in prompt:
                return tool_call("probe", {"value": 3})
            return "final answer"

        payload = team_dispatch(
            self.team, "Review the storyboard.", InlineSubagentRunner(
                generate, tools=registry, allowlist="probe"
            )
        )

        self.assertEqual(executed, [{"value": 3}])
        self.assertEqual(
            [result["text"] for result in payload["results"]], ["final answer", "final answer"]
        )
        self.assertIn("# Tools", prompts[0])
        self.assertIn("# Observation", prompts[1])

    def test_member_skills_load_into_the_member_prompt(self):
        prompts: list[str] = []

        payload = team_dispatch(
            self.team,
            "Review the storyboard.",
            InlineSubagentRunner(lambda prompt: prompts.append(prompt) or "answer"),
        )

        self.assertTrue(all(result["text"] == "answer" for result in payload["results"]))
        self.assertIn("# Skills", prompts[0])
        self.assertIn(SKILL_LINE, prompts[0])
        self.assertNotIn("# Skills", prompts[1])

    def test_member_tools_stay_gated_by_the_runner_allowlist(self):
        executed: list[dict] = []

        def probe(args):
            executed.append(dict(args))
            return {"echo": dict(args)}

        registry = ToolRegistry()
        registry.register(Tool(name="probe", description="Echo one argument object.", handler=probe))

        def generate(prompt: str) -> str:
            if "author member" in prompt:
                return tool_call("probe", {"value": 3})
            return "final answer"

        payload = team_dispatch(
            self.team,
            "Review the storyboard.",
            InlineSubagentRunner(generate, tools=registry, allowlist=""),
        )

        self.assertEqual(executed, [])
        self.assertEqual(payload["results"][0]["text"], tool_call("probe", {"value": 3}))
        self.assertEqual(payload["results"][1]["text"], "final answer")
