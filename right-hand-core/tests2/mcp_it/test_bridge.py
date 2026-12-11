"""Behavior checks for bridging MCP tools into the synchronous tool registry."""

import unittest

from mcp.bridge import to_registry_tools
from mcp.client import McpTool, McpToolResult
from tools.registry import ToolCall, ToolRegistry


class FakeClient:
    def __init__(self, tools=(), results=None) -> None:
        self.tools = tuple(tools)
        self.calls: list[tuple[str, dict]] = []
        self._results = results or {}

    async def call_tool(self, name, arguments=None):
        self.calls.append((name, dict(arguments or {})))
        return self._results[name]


def tool(name="echo", description="Echo the input."):
    return McpTool(name=name, description=description, input_schema={"type": "object"})


def result(content=(), structured=None, is_error=False):
    return McpToolResult(
        result_type="complete",
        content=list(content),
        structured_content=structured,
        is_error=is_error,
    )


class BridgeNameTest(unittest.TestCase):
    def test_names_are_prefixed_sanitized_and_descriptions_truncated(self):
        client = FakeClient(tools=(tool("Read.File v2", "x" * 400),))
        bridged = to_registry_tools("My Server!", client)

        self.assertEqual(len(bridged), 1)
        self.assertEqual(bridged[0].name, "mcp_my_server_read_file_v2")
        self.assertEqual(bridged[0].description, "x" * 300)
        registry = ToolRegistry()
        registry.register(bridged[0])
        self.assertEqual(registry.names(), ("mcp_my_server_read_file_v2",))

    def test_unnamed_parts_are_replaced_and_blank_descriptions_fall_back(self):
        client = FakeClient(tools=(tool("!!!", "   "),))
        bridged = to_registry_tools("srv", client)

        self.assertEqual(bridged[0].name, "mcp_srv_unnamed")
        self.assertEqual(bridged[0].description, "MCP tool !!!")


class BridgeFlattenTest(unittest.TestCase):
    def _handler(self, target: McpToolResult, tool_name="echo"):
        client = FakeClient(tools=(tool(tool_name),), results={tool_name: target})
        return to_registry_tools("srv", client)[0], client

    def test_text_blocks_are_joined_with_newlines_and_arguments_forwarded(self):
        bridged, client = self._handler(
            result(content=[{"type": "text", "text": "first"}, {"type": "text", "text": "second"}])
        )

        output = bridged.handler({"query": "harbour"})

        self.assertEqual(output, "first\nsecond")
        self.assertEqual(client.calls, [("echo", {"query": "harbour"})])

    def test_structured_content_is_json_encoded_and_preferred(self):
        bridged, _ = self._handler(
            result(content=[{"type": "text", "text": "ignored"}], structured={"score": 1})
        )

        self.assertEqual(bridged.handler({}), '{"score": 1}')

    def test_non_text_blocks_render_as_placeholders(self):
        bridged, _ = self._handler(
            result(
                content=[
                    {"type": "image", "data": "A" * 16384, "mimeType": "image/png"},
                    {"type": "audio", "data": "AB", "mimeType": "audio/mpeg"},
                    {"type": "resource_link", "uri": "https://example/note", "name": "note"},
                    {"type": "resource", "resource": {"uri": "resource://note/1"}},
                ]
            )
        )

        self.assertEqual(
            bridged.handler({}),
            "[image image/png 12KB]\n"
            "[audio audio/mpeg 1B]\n"
            "[resource_link https://example/note]\n"
            "[resource resource://note/1]",
        )

    def test_error_results_raise_with_the_rendered_text(self):
        bridged, _ = self._handler(result(content=[{"type": "text", "text": "boom"}], is_error=True))

        with self.assertRaises(RuntimeError) as raised:
            bridged.handler({})

        self.assertEqual(str(raised.exception), "boom")

    def test_error_results_without_content_name_the_tool(self):
        bridged, _ = self._handler(result(is_error=True))

        with self.assertRaises(RuntimeError) as raised:
            bridged.handler({})

        self.assertEqual(str(raised.exception), "mcp_tool_error: echo")


class BridgeLoopGuardTest(unittest.IsolatedAsyncioTestCase):
    async def test_handlers_refuse_to_run_inside_an_event_loop(self):
        client = FakeClient(tools=(tool(),))
        bridged = to_registry_tools("srv", client)[0]

        with self.assertRaises(RuntimeError) as raised:
            bridged.handler({})

        self.assertEqual(str(raised.exception), "mcp tool must be called outside an event loop")
        self.assertEqual(client.calls, [])


class BridgeDispatchTest(unittest.TestCase):
    def test_bridged_tools_dispatch_through_the_registry(self):
        client = FakeClient(tools=(tool(),), results={"echo": result([{"type": "text", "text": "ok"}])})
        registry = ToolRegistry()
        registry.register(to_registry_tools("srv", client)[0])

        self.assertEqual(registry.call(ToolCall(name="mcp_srv_echo", args={"text": "hi"})), "ok")
        self.assertEqual(client.calls, [("echo", {"text": "hi"})])
