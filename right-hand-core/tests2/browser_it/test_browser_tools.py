"""Behavior checks for registration of the CDP browser agent tools."""

import asyncio
import unittest

from pydantic import ValidationError

from browser.errors import BrowserInvalidInput
from browser.tools import BROWSER_TOOL_NAMES, browser_tools, register_browser_tools
from browser_it.fakes import FakeConnector, respond_with
from config.settings import Settings
from tools.registry import ToolCall, ToolRegistry

CDP_URL = "ws://127.0.0.1:9222/devtools/page/A1B2"


class BrowserToolRegistrationTest(unittest.TestCase):
    def test_unconfigured_settings_register_no_browser_tools(self):
        settings = Settings()
        registry = ToolRegistry()

        registered = register_browser_tools(registry, settings)

        self.assertEqual(registered, [])
        self.assertEqual(registry.names(), ())
        self.assertEqual(browser_tools(settings), [])

    def test_configured_settings_register_the_five_browser_tools(self):
        settings = Settings(browser_cdp_url=CDP_URL)
        registry = ToolRegistry()

        registered = register_browser_tools(registry, settings)

        self.assertEqual(tuple(tool.name for tool in registered), BROWSER_TOOL_NAMES)
        self.assertEqual(registry.names(), BROWSER_TOOL_NAMES)
        self.assertEqual(
            tuple(registry.get(name).name for name in BROWSER_TOOL_NAMES), BROWSER_TOOL_NAMES
        )

    def test_settings_reject_non_websocket_endpoints(self):
        invalid_urls = (
            "http://127.0.0.1:9222/devtools/page/A1B2",
            "chrome://version",
            "localhost:9222",
            " ",
        )
        for url in invalid_urls:
            with self.assertRaises(ValidationError):
                Settings(browser_cdp_url=url)

    def test_browser_defaults_match_the_documented_limits(self):
        settings = Settings()

        self.assertIsNone(settings.browser_cdp_url)
        self.assertEqual(settings.browser_timeout_seconds, 10.0)
        self.assertEqual(settings.browser_max_response_bytes, 2 * 1024 * 1024)


class BrowserToolHandlerTest(unittest.TestCase):
    def registry(self, connector: FakeConnector) -> ToolRegistry:
        registry = ToolRegistry()
        register_browser_tools(registry, Settings(browser_cdp_url=CDP_URL), connect=connector)
        return registry

    def test_registered_handlers_drive_the_configured_session(self):
        connector = FakeConnector(
            respond_with({"Runtime.evaluate": {"result": {"type": "string", "value": "harbour"}}})
        )
        registry = self.registry(connector)

        result = registry.call(
            ToolCall(name="browser_evaluate", args={"expression": "document.title"})
        )

        self.assertEqual(result, {"result": "harbour"})
        self.assertEqual(connector.endpoints, [CDP_URL])
        self.assertEqual(connector.frames[0]["method"], "Runtime.evaluate")

    def test_invalid_arguments_surface_the_stable_input_code(self):
        connector = FakeConnector(respond_with({}))
        registry = self.registry(connector)

        with self.assertRaises(BrowserInvalidInput) as raised:
            registry.call(ToolCall(name="browser_navigate", args={"url": "javascript:alert(1)"}))

        self.assertEqual(raised.exception.code, "BROWSER_INVALID_INPUT")
        self.assertEqual(connector.connections, [])


class BrowserToolEventLoopTest(unittest.IsolatedAsyncioTestCase):
    async def test_handlers_refuse_to_run_inside_an_event_loop(self):
        connector = FakeConnector(respond_with({}))
        registry = ToolRegistry()
        register_browser_tools(registry, Settings(browser_cdp_url=CDP_URL), connect=connector)
        tool = registry.get("browser_evaluate")

        with self.assertRaises(RuntimeError) as raised:
            tool.handler({"expression": "1"})

        self.assertEqual(str(raised.exception), "browser tool must be called outside an event loop")
        self.assertEqual(connector.connections, [])

    async def test_actions_bridge_to_the_session_from_a_sync_handler(self):
        connector = FakeConnector(
            respond_with({"Runtime.evaluate": {"result": {"type": "number", "value": 2}}})
        )
        registry = ToolRegistry()
        register_browser_tools(registry, Settings(browser_cdp_url=CDP_URL), connect=connector)
        tool = registry.get("browser_evaluate")

        result = await asyncio.to_thread(tool.handler, {"expression": "1 + 1"})

        self.assertEqual(result, {"result": 2})
