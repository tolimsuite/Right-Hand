"""Behavior checks for team JSON definitions and their delegation validation."""

import json
import tempfile
import unittest
from pathlib import Path

from teams.definition import Team, list_teams, load_team


def write_team(directory: Path, name: str, payload: object) -> None:
    (directory / f"{name}.json").write_text(json.dumps(payload), encoding="utf-8")


def team_payload(name: str, members: list[dict[str, object]]) -> dict[str, object]:
    return {"name": name, "description": f"{name} team", "members": members}


class BundledTeamTest(unittest.TestCase):
    def test_the_creative_team_loads_with_delegation_and_tools(self):
        team = load_team("creative")

        self.assertIsInstance(team, Team)
        self.assertEqual(team.name, "creative")
        self.assertTrue(team.description)
        self.assertEqual([member.name for member in team.members], ["director", "writer", "designer"])
        director = team.member("director")
        self.assertEqual(director.delegates, ("writer", "designer"))
        self.assertEqual(director.tools, ("canvas_apply_ops_plan", "finish"))
        self.assertEqual(director.skills, ("storyboard@1",))
        self.assertEqual(team.member("writer").delegates, ())

    def test_unknown_members_and_teams_raise_lookup_errors(self):
        team = load_team("creative")

        with self.assertRaises(LookupError) as member_error:
            team.member("narrator")
        with self.assertRaises(LookupError) as team_error:
            load_team("missing-team")

        self.assertEqual(str(member_error.exception), "team_unknown_member: narrator")
        self.assertEqual(str(team_error.exception), "team_not_found: missing-team")


class TeamDefinitionValidationTest(unittest.TestCase):
    def test_list_teams_sorts_loaded_documents(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            write_team(root, "bravo", team_payload("bravo", [{"name": "lead", "role": "Leads."}]))
            write_team(root, "alpha", team_payload("alpha", [{"name": "lead", "role": "Leads."}]))

            teams = list_teams(directory=root)

        self.assertEqual([team.name for team in teams], ["alpha", "bravo"])

    def test_a_delegation_cycle_is_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            write_team(
                root,
                "looping",
                team_payload(
                    "looping",
                    [
                        {"name": "lead", "role": "Leads.", "delegates": ["writer"]},
                        {"name": "writer", "role": "Writes.", "delegates": ["lead"]},
                    ],
                ),
            )

            with self.assertRaises(ValueError) as raised:
                load_team("looping", directory=root)

        self.assertIn("delegation cycle", str(raised.exception))
        self.assertIn("lead -> writer -> lead", str(raised.exception))

    def test_an_unknown_delegate_is_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            write_team(
                root,
                "dangling",
                team_payload(
                    "dangling",
                    [{"name": "lead", "role": "Leads.", "delegates": ["narrator"]}],
                ),
            )

            with self.assertRaises(ValueError) as raised:
                load_team("dangling", directory=root)

        self.assertIn("unknown delegate lead -> narrator", str(raised.exception))

    def test_duplicate_members_and_name_mismatches_are_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            write_team(
                root,
                "duplicated",
                team_payload(
                    "duplicated",
                    [
                        {"name": "lead", "role": "Leads."},
                        {"name": "lead", "role": "Leads again."},
                    ],
                ),
            )
            write_team(root, "renamed", team_payload("other", [{"name": "lead", "role": "Leads."}]))

            with self.assertRaises(ValueError) as duplicate_error:
                load_team("duplicated", directory=root)
            with self.assertRaises(ValueError) as mismatch_error:
                load_team("renamed", directory=root)

        self.assertIn("duplicate member lead", str(duplicate_error.exception))
        self.assertIn("name must match the file name", str(mismatch_error.exception))

    def test_invalid_json_and_empty_members_are_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "broken.json").write_text("{not json", encoding="utf-8")
            write_team(root, "empty", team_payload("empty", []))

            with self.assertRaises(ValueError) as json_error:
                load_team("broken", directory=root)
            with self.assertRaises(ValueError) as members_error:
                load_team("empty", directory=root)

        self.assertIn("team_invalid_definition: broken: invalid json", str(json_error.exception))
        self.assertIn("members must be a non-empty list", str(members_error.exception))
