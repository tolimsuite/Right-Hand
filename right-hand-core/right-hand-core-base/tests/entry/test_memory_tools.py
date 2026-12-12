"""Behavior checks for the memory recall tools exposed to the run registry."""

import unittest

from entry.memory_tools import memory_recall_tools


class MemoryRecallToolsTest(unittest.TestCase):
    def test_tools_declare_required_parameters(self):
        tools = {tool.name: tool for tool in memory_recall_tools()}

        self.assertEqual(
            set(tools), {"memory_recall_search", "memory_scene_search", "memory_scene_read"}
        )
        self.assertEqual(tools["memory_recall_search"].parameters["required"], ["session_id", "query"])
        self.assertEqual(tools["memory_scene_search"].parameters["required"], ["session_id", "query"])
        self.assertEqual(tools["memory_scene_read"].parameters["required"], ["session_id", "scene_name"])

    def test_empty_sessions_return_no_hits(self):
        tools = {tool.name: tool for tool in memory_recall_tools()}

        self.assertEqual(
            tools["memory_recall_search"].handler({"session_id": "unit-empty", "query": "gradient"}),
            {"hits": []},
        )
        self.assertEqual(
            tools["memory_scene_search"].handler({"session_id": "unit-empty", "query": "gradient"}),
            {"scenes": []},
        )
        self.assertEqual(
            tools["memory_scene_read"].handler({"session_id": "unit-empty", "scene_name": "scene"}),
            {"found": False},
        )

    def test_missing_arguments_raise(self):
        tools = {tool.name: tool for tool in memory_recall_tools()}

        with self.assertRaises(ValueError):
            tools["memory_recall_search"].handler({"session_id": "unit-empty"})
        with self.assertRaises(ValueError):
            tools["memory_scene_read"].handler({"session_id": "unit-empty"})


if __name__ == "__main__":
    unittest.main()
