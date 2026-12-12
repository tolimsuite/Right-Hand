"""Behavior checks for tool schemas and per-run tool assembly."""

import unittest

from browser.tools import BROWSER_TOOL_NAMES
from config.settings import Settings
from tools.registry import Tool, ToolRegistry, as_openai_tools
from tools.runtime import build_run_tools


class MemoryDocumentStub:
    def read(self) -> str:
        return "document"

    def merge_save(self, content: str) -> str:
        return content


def doc_tool(session_id: str) -> MemoryDocumentStub:
    return MemoryDocumentStub()


class ToolSchemaTest(unittest.TestCase):
    def test_tool_without_parameters_declares_an_empty_object_schema(self):
        tool = Tool(name="noop", description="Do nothing.", handler=lambda args: {})

        schema = as_openai_tools([tool])

        self.assertEqual(
            schema,
            [
                {
                    "type": "function",
                    "function": {
                        "name": "noop",
                        "description": "Do nothing.",
                        "parameters": {"type": "object", "properties": {}},
                    },
                }
            ],
        )

    def test_builtin_and_browser_tools_declare_required_parameters(self):
        registry = build_run_tools(
            Settings(browser_cdp_url="ws://127.0.0.1:9222/devtools/browser/1"), doc_tool=doc_tool
        )

        by_name = {tool.name: tool.parameters for tool in registry.all()}

        self.assertEqual(by_name["memory_doc_read"]["required"], ["session_id"])
        self.assertEqual(
            by_name["canvas_apply_ops_plan"]["required"],
            ["task_id", "canvas_id", "canvas_version", "operations"],
        )
        self.assertEqual(by_name["finish"]["required"], ["summary"])
        self.assertEqual(by_name["browser_navigate"]["required"], ["url"])
        self.assertTrue(set(by_name) >= set(BROWSER_TOOL_NAMES))

    def test_rejects_non_mapping_parameters(self):
        with self.assertRaises(ValueError):
            Tool(name="bad", description="Bad tool.", handler=lambda args: {}, parameters="object")


class RunToolAssemblyTest(unittest.TestCase):
    def test_builtin_tools_only_without_memory_doc_or_browser(self):
        registry = build_run_tools(Settings())

        self.assertEqual(
            registry.names(), ("canvas_apply_ops_plan", "finish")
        )

    def test_memory_doc_tools_register_when_a_document_source_is_injected(self):
        registry = build_run_tools(Settings(), doc_tool=doc_tool)

        self.assertIn("memory_doc_read", registry.names())
        self.assertIn("memory_doc_merge_save", registry.names())
        self.assertEqual(registry.get("memory_doc_read").handler({"session_id": "s1"}), {"document": "document"})

    def test_browser_tools_register_only_with_a_cdp_endpoint(self):
        registry = build_run_tools(Settings(browser_cdp_url="ws://127.0.0.1:9222/devtools/browser/1"))

        for name in BROWSER_TOOL_NAMES:
            self.assertIn(name, registry.names())
        self.assertNotIn("browser_navigate", build_run_tools(Settings()).names())

    def test_connected_mcp_manager_tools_join_the_registry(self):
        class StubManager:
            def register_tools(self, registry: ToolRegistry) -> list[Tool]:
                return [
                    registry.register(
                        Tool(name="mcp_stub_echo", description="Stub MCP tool.", handler=lambda args: {"ok": True})
                    )
                ]

        registry = build_run_tools(Settings(), mcp_manager=StubManager())

        self.assertIn("mcp_stub_echo", registry.names())
        self.assertEqual(registry.get("mcp_stub_echo").handler({}), {"ok": True})

    def test_duplicate_tool_registration_fails_loudly(self):
        registry = ToolRegistry()
        tool = Tool(name="duplicate", description="First.", handler=lambda args: {})
        registry.register(tool)

        with self.assertRaises(ValueError):
            registry.register(tool)
