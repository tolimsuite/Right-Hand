"""Behavior checks for the control-plane MCP read tools: registration, forwarding, and error mapping."""

import json
import unittest
import uuid
from unittest.mock import patch

import httpx

from config.settings import Settings
from entry.platform_tools import MAX_RESPONSE_BYTES, build_platform_tools
from mcp.server import ServerTool, ToolExecutionError
from mcp_it.platform_fakes import FakePlatformHttp

CANVAS_ID = uuid.UUID("1e2b3c4d-0000-4000-8000-000000000001")
TASK_ID = uuid.UUID("1e2b3c4d-0000-4000-8000-000000000002")
BASE_URL = "http://control-plane:8080"
CANVAS_DOCUMENT = {"id": str(CANVAS_ID), "title": "Storyboard", "canvasVersion": 3}


class Scope:
    def __init__(self, team_id: str = "*", agent_id: str = "*", user_id: str = "*") -> None:
        self.team_id = team_id
        self.agent_id = agent_id
        self.user_id = user_id


def configured_settings(base_url: str = BASE_URL) -> Settings:
    return Settings(request_base_url=base_url)


def tools_by_name(scope: Scope | None = None) -> dict[str, ServerTool]:
    tools = build_platform_tools(configured_settings(), scope or Scope())
    return {tool.name: tool for tool in tools}


class ToolRegistrationTest(unittest.TestCase):
    def test_tools_are_absent_without_a_control_plane_url(self):
        self.assertEqual(build_platform_tools(Settings(), Scope()), ())

    def test_configured_tools_are_the_read_only_identifier_set(self):
        tools = build_platform_tools(configured_settings(), Scope())

        self.assertEqual([tool.name for tool in tools], ["canvas_get", "task_get", "canvas_sync_status"])
        for tool in tools:
            self.assertFalse(tool.input_schema["additionalProperties"])
            self.assertEqual(len(tool.input_schema["required"]), 1)


class PlatformReadTest(unittest.IsolatedAsyncioTestCase):
    async def invoke(self, fake, name, arguments, *, scope=None):
        tool = tools_by_name(scope)[name]
        with patch("httpx.AsyncClient", fake):
            return await tool.handler(arguments)

    async def test_canvas_get_reads_the_control_plane_document(self):
        fake = FakePlatformHttp(body=json.dumps(CANVAS_DOCUMENT).encode())

        document = await self.invoke(
            fake, "canvas_get", {"canvasId": str(CANVAS_ID)}, scope=Scope("team-a", "agent-b", "user-c")
        )

        self.assertEqual(document, CANVAS_DOCUMENT)
        self.assertEqual(fake.requests, [
            {
                "method": "GET",
                "url": f"{BASE_URL}/v1/canvases/{CANVAS_ID}",
                "headers": {"X-Team-Id": "team-a", "X-Agent-Id": "agent-b", "X-User-Id": "user-c"},
            }
        ])
        self.assertEqual(fake.timeouts, [Settings().request_timeout_seconds])

    async def test_task_get_targets_the_task_route(self):
        fake = FakePlatformHttp(body=json.dumps({"taskId": str(TASK_ID), "status": "RUNNING"}).encode())

        document = await self.invoke(fake, "task_get", {"taskId": str(TASK_ID)})

        self.assertEqual(document["status"], "RUNNING")
        self.assertEqual(fake.requests[0]["url"], f"{BASE_URL}/v1/tasks/{TASK_ID}")

    async def test_canvas_sync_status_targets_the_sync_status_route(self):
        fake = FakePlatformHttp(body=json.dumps({"leases": [], "activeTasks": 1}).encode())

        document = await self.invoke(fake, "canvas_sync_status", {"canvasId": str(CANVAS_ID)})

        self.assertEqual(document, {"leases": [], "activeTasks": 1})
        self.assertEqual(fake.requests[0]["url"], f"{BASE_URL}/v1/canvases/{CANVAS_ID}/sync-status")

    async def test_unscoped_requests_forward_no_scope_headers(self):
        fake = FakePlatformHttp()

        await self.invoke(fake, "task_get", {"taskId": str(TASK_ID)})

        self.assertEqual(fake.requests[0]["headers"], {})

    async def test_invalid_identifiers_are_rejected_before_any_request(self):
        calls = (
            ("canvas_get", "canvasId", "../../admin"),
            ("task_get", "taskId", "not-a-uuid"),
            ("canvas_sync_status", "canvasId", "1"),
        )

        for name, argument, value in calls:
            fake = FakePlatformHttp()
            with self.assertRaises(ToolExecutionError) as raised:
                await self.invoke(fake, name, {argument: value})
            self.assertIn(argument, str(raised.exception))
            self.assertEqual(fake.requests, [])

    async def test_missing_resources_map_to_stable_tool_errors(self):
        cases = (
            ("canvas_get", {"canvasId": str(CANVAS_ID)}, "canvas not found"),
            ("task_get", {"taskId": str(TASK_ID)}, "task not found"),
            ("canvas_sync_status", {"canvasId": str(CANVAS_ID)}, "canvas not found"),
        )

        for name, arguments, message in cases:
            fake = FakePlatformHttp(status_code=404, body=b'{"detail":"without permission"}')
            with self.assertRaises(ToolExecutionError) as raised:
                await self.invoke(fake, name, arguments)
            self.assertEqual(str(raised.exception), message)

    async def test_failing_statuses_do_not_leak_the_response_body(self):
        fake = FakePlatformHttp(status_code=503, body=b'{"error":"database password rotation"}')

        with self.assertRaises(ToolExecutionError) as raised:
            await self.invoke(fake, "canvas_get", {"canvasId": str(CANVAS_ID)})

        self.assertEqual(str(raised.exception), "platform request failed: HTTP 503")
        self.assertNotIn("password", str(raised.exception))

    async def test_transport_failures_map_to_a_stable_tool_error(self):
        errors = (
            httpx.ConnectError("connection refused to internal host"),
            httpx.InvalidURL("invalid control plane url"),
        )

        for error in errors:
            fake = FakePlatformHttp(error=error)
            with self.assertRaises(ToolExecutionError) as raised:
                await self.invoke(fake, "canvas_get", {"canvasId": str(CANVAS_ID)})
            self.assertEqual(str(raised.exception), "platform request failed")

    async def test_oversized_responses_are_rejected(self):
        fake = FakePlatformHttp(chunks=(b"{" + b"x" * MAX_RESPONSE_BYTES,))

        with self.assertRaises(ToolExecutionError) as raised:
            await self.invoke(fake, "canvas_get", {"canvasId": str(CANVAS_ID)})

        self.assertEqual(str(raised.exception), "platform response too large")

    async def test_unusable_payloads_are_rejected(self):
        cases = ((b"<html>proxy error</html>", "platform response is not JSON"),
                 (b"[]", "platform response is not a JSON object"))

        for body, message in cases:
            fake = FakePlatformHttp(body=body)
            with self.assertRaises(ToolExecutionError) as raised:
                await self.invoke(fake, "canvas_get", {"canvasId": str(CANVAS_ID)})
            self.assertEqual(str(raised.exception), message)


if __name__ == "__main__":
    unittest.main()
