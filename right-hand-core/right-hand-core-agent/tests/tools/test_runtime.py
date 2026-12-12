"""Behavior checks for tool schemas and per-run tool assembly."""

import unittest

from browser.tools import BROWSER_TOOL_NAMES
from config.settings import Settings
from tools.registry import Tool, ToolRegistry, as_openai_tools
from tools.runtime import build_run_tools, parse_tool_allowlist, tool_allowed

CDP_URL = "ws://127.0.0.1:9222/devtools/browser/1"


class MemoryDocumentStub:
    def read(self) -> str:
        return "document"

    def merge_save(self, content: str) -> str:
        return content


def doc_tool(session_id: str) -> MemoryDocumentStub:
    return MemoryDocumentStub()


class ExtraToolsTest(unittest.TestCase):
    def test_extra_tools_join_the_run_registry(self):
        extra = Tool(name="memory_probe", description="Probe.", handler=lambda args: {"ok": True})

        registry = build_run_tools(Settings(), extra_tools=(extra,))

        self.assertEqual(registry.get("memory_probe").handler({}), {"ok": True})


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
            Settings(browser_cdp_url=CDP_URL, tool_allowlist="browser_"), doc_tool=doc_tool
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


class ToolAllowlistTest(unittest.TestCase):
    def test_blank_configuration_parses_to_an_empty_allowlist(self):
        self.assertEqual(parse_tool_allowlist(" "), ())
        self.assertEqual(parse_tool_allowlist(""), ())

    def test_entries_are_trimmed_and_prefix_matched(self):
        allowlist = parse_tool_allowlist(" mcp_github_ , browser_ ")

        self.assertEqual(allowlist, ("mcp_github_", "browser_"))
        self.assertTrue(tool_allowed("mcp_github_search", allowlist))
        self.assertTrue(tool_allowed("browser_click", allowlist))
        self.assertFalse(tool_allowed("mcp_slack_post", allowlist))
        self.assertFalse(tool_allowed("browser_click", ()))

    def test_empty_allowlist_keeps_only_builtin_tools(self):
        registry = build_run_tools(
            Settings(browser_cdp_url=CDP_URL), doc_tool=doc_tool
        )

        for name in BROWSER_TOOL_NAMES:
            self.assertNotIn(name, registry.names())
        self.assertEqual(
            registry.names(),
            (
                "canvas_apply_ops_plan",
                "finish",
                "memory_doc_merge_save",
                "memory_doc_read",
            ),
        )

    def test_browser_tools_need_a_cdp_endpoint_and_an_allowlist_entry(self):
        with_endpoint = build_run_tools(
            Settings(browser_cdp_url=CDP_URL, tool_allowlist="browser_")
        )
        without_entry = build_run_tools(
            Settings(browser_cdp_url=CDP_URL, tool_allowlist="mcp_")
        )

        for name in BROWSER_TOOL_NAMES:
            self.assertIn(name, with_endpoint.names())
            self.assertNotIn(name, without_entry.names())
        self.assertNotIn("browser_navigate", build_run_tools(Settings()).names())


class RunToolAssemblyTest(unittest.TestCase):
    def test_builtin_tools_only_without_memory_doc_or_browser(self):
        registry = build_run_tools(Settings())

        self.assertEqual(
            registry.names(), ("canvas_apply_ops_plan", "finish")
        )

    def test_subagent_and_team_tools_stay_hidden_until_enabled(self):
        registry = build_run_tools(Settings())

        self.assertNotIn("run_subagent", registry.names())
        self.assertNotIn("team_dispatch", registry.names())

    def test_enabled_agent_tools_join_the_registry(self):
        prompts: list[str] = []

        def generate(prompt: str) -> str:
            prompts.append(prompt)
            return "child answer"

        registry = build_run_tools(
            Settings(subagent_enabled=True, team_dispatch_enabled=True), generate=generate
        )

        self.assertIn("run_subagent", registry.names())
        self.assertIn("team_dispatch", registry.names())
        self.assertEqual(
            registry.get("run_subagent").handler({"prompt": "write a beat"}),
            {"subagent": "child answer", "depth": 1},
        )
        self.assertIn("write a beat", prompts[0])

    def test_agent_tools_ignore_the_mcp_allowlist(self):
        registry = build_run_tools(
            Settings(subagent_enabled=True, team_dispatch_enabled=True, tool_allowlist=""),
            generate=lambda prompt: "child answer",
        )

        self.assertIn("run_subagent", registry.names())
        self.assertIn("team_dispatch", registry.names())

    def test_memory_doc_tools_register_when_a_document_source_is_injected(self):
        registry = build_run_tools(Settings(), doc_tool=doc_tool)

        self.assertIn("memory_doc_read", registry.names())
        self.assertIn("memory_doc_merge_save", registry.names())
        self.assertEqual(registry.get("memory_doc_read").handler({"session_id": "s1"}), {"document": "document"})

    def test_connected_mcp_manager_tools_join_the_registry_when_allowlisted(self):
        class StubManager:
            def register_tools(self, registry: ToolRegistry, *, allow=None) -> list[Tool]:
                tool = Tool(
                    name="mcp_stub_echo", description="Stub MCP tool.", handler=lambda args: {"ok": True}
                )
                if allow is not None and not allow(tool.name):
                    return []
                return [registry.register(tool)]

        registry = build_run_tools(
            Settings(tool_allowlist="mcp_"), mcp_manager=StubManager()
        )

        self.assertIn("mcp_stub_echo", registry.names())
        self.assertEqual(registry.get("mcp_stub_echo").handler({}), {"ok": True})

    def test_mcp_tools_stay_hidden_without_an_allowlist_entry(self):
        class StubManager:
            def register_tools(self, registry: ToolRegistry, *, allow=None) -> list[Tool]:
                tool = Tool(
                    name="mcp_stub_echo", description="Stub MCP tool.", handler=lambda args: {"ok": True}
                )
                if allow is not None and not allow(tool.name):
                    return []
                return [registry.register(tool)]

        registry = build_run_tools(Settings(), mcp_manager=StubManager())

        self.assertNotIn("mcp_stub_echo", registry.names())

    def test_duplicate_tool_registration_fails_loudly(self):
        registry = ToolRegistry()
        tool = Tool(name="duplicate", description="First.", handler=lambda args: {})
        registry.register(tool)

        with self.assertRaises(ValueError):
            registry.register(tool)
