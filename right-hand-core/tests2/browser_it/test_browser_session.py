"""Behavior checks for the CDP browser session."""

import asyncio
import unittest

from browser.errors import BrowserActionFailed, BrowserInvalidInput, BrowserUnavailable
from browser.session import BrowserSession
from browser_it.fakes import (
    FakeConnector,
    fail_with,
    raise_connection_error,
    respond_with,
)

ENDPOINT = "ws://127.0.0.1:9222/devtools/page/A1B2"


def page_identity(url: str, title: str) -> dict:
    return {"result": {"type": "object", "value": {"url": url, "title": title}}}


def boolean_result(value: bool) -> dict:
    return {"result": {"type": "boolean", "value": value}}


class BrowserSessionTest(unittest.IsolatedAsyncioTestCase):
    def session(self, connector: FakeConnector, **kwargs) -> BrowserSession:
        return BrowserSession(ENDPOINT, connect=connector, **kwargs)

    async def test_navigate_enables_page_waits_for_load_and_reports_identity(self):
        connector = FakeConnector(
            respond_with(
                {
                    "Page.enable": {},
                    "Page.navigate": {"frameId": "F1", "loaderId": "L1"},
                    "Runtime.evaluate": page_identity("https://example.com/", "Example"),
                }
            )
        )
        session = self.session(connector, timeout_seconds=1)

        result = await asyncio.wait_for(
            session.navigate("https://example.com"), timeout=5
        )

        self.assertEqual(result, {"url": "https://example.com/", "title": "Example"})
        self.assertEqual(
            [frame["method"] for frame in connector.frames],
            ["Page.enable", "Page.navigate", "Runtime.evaluate"],
        )
        self.assertEqual([frame["id"] for frame in connector.frames], [1, 2, 3])
        self.assertEqual(connector.frames[1]["params"], {"url": "https://example.com"})
        self.assertEqual(connector.endpoints, [ENDPOINT])
        self.assertTrue(connector.connections[0].closed)

    async def test_navigate_uses_a_load_event_that_arrives_before_the_response(self):
        def responder(payload):
            if payload["method"] == "Page.navigate":
                return [
                    {"method": "Page.loadEventFired", "params": {"timestamp": 1}},
                    {"id": payload["id"], "result": {"frameId": "F1"}},
                ]
            if payload["method"] == "Runtime.evaluate":
                identity = page_identity("https://example.com/", "Example")
                return [{"id": payload["id"], "result": identity}]
            return [{"id": payload["id"], "result": {}}]

        connector = FakeConnector(responder)
        session = self.session(connector, timeout_seconds=5)

        result = await asyncio.wait_for(session.navigate("https://example.com"), timeout=5)

        self.assertEqual(result, {"url": "https://example.com/", "title": "Example"})

    async def test_navigate_proceeds_after_a_bounded_load_event_wait(self):
        connector = FakeConnector(
            respond_with(
                {
                    "Page.enable": {},
                    "Page.navigate": {"frameId": "F1"},
                    "Runtime.evaluate": page_identity("https://example.com/", "Example"),
                }
            )
        )
        session = self.session(connector, timeout_seconds=0.05)

        result = await asyncio.wait_for(session.navigate("https://example.com"), timeout=5)

        self.assertEqual(result, {"url": "https://example.com/", "title": "Example"})

    async def test_navigate_reports_cdp_navigation_errors(self):
        connector = FakeConnector(
            respond_with(
                {
                    "Page.enable": {},
                    "Page.navigate": {"errorText": "net::ERR_NAME_NOT_RESOLVED"},
                }
            )
        )
        session = self.session(connector, timeout_seconds=1)

        with self.assertRaises(BrowserActionFailed) as raised:
            await asyncio.wait_for(session.navigate("https://missing.example"), timeout=5)

        self.assertEqual(
            str(raised.exception), "browser_navigate_failed: net::ERR_NAME_NOT_RESOLVED"
        )

    async def test_navigate_rejects_non_http_urls_without_connecting(self):
        connector = FakeConnector(respond_with({}))
        session = self.session(connector)

        for url in ("javascript:alert(1)", "data:text/html,hi", "file:///etc/passwd",
                    "ftp://example.com/file", "example.com", "http://", " "):
            with self.assertRaises(BrowserInvalidInput) as raised:
                await session.navigate(url)
            self.assertEqual(raised.exception.code, "BROWSER_INVALID_INPUT")

        self.assertEqual(connector.connections, [])

    async def test_evaluate_returns_the_json_value_and_uses_incrementing_ids(self):
        connector = FakeConnector(
            respond_with(
                {"Runtime.evaluate": {"result": {"type": "object", "value": {"answer": 42}}}}
            )
        )
        session = self.session(connector)

        await session.evaluate("({answer: 6 * 7})")
        second = await session.evaluate("({answer: 42})")

        self.assertEqual(second, {"result": {"answer": 42}})
        self.assertEqual([frame["id"] for frame in connector.frames], [1, 2])
        self.assertEqual(
            connector.frames[0]["params"],
            {"expression": "({answer: 6 * 7})", "returnByValue": True, "awaitPromise": True},
        )

    async def test_evaluate_rejects_empty_and_oversized_expressions(self):
        connector = FakeConnector(respond_with({}))
        session = self.session(connector)

        with self.assertRaises(BrowserInvalidInput) as empty:
            await session.evaluate("   ")
        with self.assertRaises(BrowserInvalidInput) as oversized:
            await session.evaluate("x" * (32 * 1024 + 1))

        self.assertEqual(str(empty.exception), "browser_evaluate_requires_expression")
        self.assertEqual(str(oversized.exception), "browser_evaluate_expression_too_long")
        self.assertEqual(connector.connections, [])

    async def test_evaluate_reports_javascript_exceptions_as_action_failures(self):
        connector = FakeConnector(
            respond_with(
                {
                    "Runtime.evaluate": {
                        "result": {"type": "object"},
                        "exceptionDetails": {"text": "Uncaught"},
                    }
                }
            )
        )
        session = self.session(connector)

        with self.assertRaises(BrowserActionFailed) as raised:
            await session.evaluate("boom()")

        self.assertEqual(str(raised.exception), "browser_evaluate_failed")

    async def test_oversized_results_are_rejected(self):
        connector = FakeConnector(
            respond_with({"Runtime.evaluate": {"result": {"type": "string", "value": "x" * 200}}})
        )
        session = self.session(connector, max_response_bytes=64)

        with self.assertRaises(BrowserActionFailed) as raised:
            await session.evaluate("document.body.innerText")

        self.assertEqual(str(raised.exception), "browser_response_too_large: browser_evaluate")

    async def test_cdp_error_responses_become_action_failures(self):
        connector = FakeConnector(fail_with(-32601, "method not found"))
        session = self.session(connector)

        with self.assertRaises(BrowserActionFailed) as raised:
            await session.evaluate("1")

        self.assertEqual(str(raised.exception), "browser_command_failed: Runtime.evaluate")

    async def test_response_timeouts_become_action_failures(self):
        connector = FakeConnector(lambda payload: [])
        session = self.session(connector, timeout_seconds=0.05)

        with self.assertRaises(BrowserActionFailed) as raised:
            await asyncio.wait_for(session.evaluate("1"), timeout=5)

        self.assertEqual(str(raised.exception), "browser_timeout: Runtime.evaluate")

    async def test_connection_loss_becomes_unavailable(self):
        connector = FakeConnector(raise_connection_error)
        session = self.session(connector)

        with self.assertRaises(BrowserUnavailable) as raised:
            await session.evaluate("1")

        self.assertEqual(str(raised.exception), "browser_connection_lost")
        self.assertEqual(raised.exception.code, "BROWSER_UNAVAILABLE")

    async def test_unreachable_endpoints_become_unavailable(self):
        async def failing_connect(endpoint: str):
            raise OSError("connection refused")

        session = BrowserSession(ENDPOINT, connect=failing_connect)

        with self.assertRaises(BrowserUnavailable) as raised:
            await session.evaluate("1")

        self.assertEqual(str(raised.exception), "browser_unreachable")

    async def test_click_evaluates_a_selector_script_and_reports_the_boolean(self):
        connector = FakeConnector(respond_with({"Runtime.evaluate": boolean_result(True)}))
        session = self.session(connector)

        result = await session.click("  #go  ")

        self.assertEqual(result, {"clicked": True})
        expression = connector.frames[0]["params"]["expression"]
        self.assertIn("document.querySelector(\"#go\")", expression)
        self.assertIn("element.click()", expression)
        self.assertIn("element.scrollIntoView", expression)

    async def test_click_reports_false_when_the_selector_matches_nothing(self):
        connector = FakeConnector(respond_with({"Runtime.evaluate": boolean_result(False)}))
        session = self.session(connector)

        self.assertEqual(await session.click("#missing"), {"clicked": False})

    async def test_click_and_type_validate_selector_and_text_bounds(self):
        connector = FakeConnector(respond_with({"Runtime.evaluate": boolean_result(True)}))
        session = self.session(connector)

        with self.assertRaises(BrowserInvalidInput) as empty_selector:
            await session.click("   ")
        with self.assertRaises(BrowserInvalidInput) as long_selector:
            await session.click("x" * 513)
        with self.assertRaises(BrowserInvalidInput) as long_text:
            await session.type_text("#field", "x" * 4097)
        with self.assertRaises(BrowserInvalidInput) as wrong_text:
            await session.type_text("#field", None)

        self.assertEqual(
            [
                str(empty_selector.exception),
                str(long_selector.exception),
                str(long_text.exception),
                str(wrong_text.exception),
            ],
            [
                "browser_click_requires_selector",
                "browser_click_selector_too_long",
                "browser_type_text_too_long",
                "browser_type_requires_text",
            ],
        )
        self.assertEqual(connector.connections, [])

    async def test_type_sets_the_value_and_dispatches_input_and_change_events(self):
        connector = FakeConnector(respond_with({"Runtime.evaluate": boolean_result(True)}))
        session = self.session(connector)

        result = await session.type_text("#field", "harbour")

        self.assertEqual(result, {"typed": True})
        expression = connector.frames[0]["params"]["expression"]
        self.assertIn('document.querySelector("#field")', expression)
        self.assertIn('element.value = "harbour"', expression)
        self.assertIn("dispatchEvent(new Event('input'", expression)
        self.assertIn("dispatchEvent(new Event('change'", expression)

    async def test_screenshot_returns_png_base64_within_the_cap(self):
        connector = FakeConnector(respond_with({"Page.captureScreenshot": {"data": "aGVsbG8="}}))
        session = self.session(connector)

        result = await session.screenshot()

        self.assertEqual(result, {"format": "png", "data": "aGVsbG8="})
        self.assertEqual(
            connector.frames[0],
            {"id": 1, "method": "Page.captureScreenshot", "params": {"format": "png"}},
        )

    async def test_screenshot_rejects_caps_and_missing_payloads(self):
        connector = FakeConnector(
            respond_with({"Page.captureScreenshot": {"data": "x" * 128}})
        )
        session = self.session(connector, max_response_bytes=64)

        with self.assertRaises(BrowserActionFailed) as oversized:
            await session.screenshot()
        self.assertEqual(str(oversized.exception), "browser_response_too_large: browser_screenshot")

        empty = FakeConnector(respond_with({"Page.captureScreenshot": {}}))
        with self.assertRaises(BrowserActionFailed) as missing:
            await self.session(empty).screenshot()
        self.assertEqual(str(missing.exception), "browser_invalid_screenshot")

    async def test_actions_run_one_at_a_time_per_session(self):
        connector = FakeConnector(
            respond_with({"Runtime.evaluate": {"result": {"type": "number", "value": 1}}})
        )
        session = self.session(connector, timeout_seconds=1)

        first, second = await asyncio.wait_for(
            asyncio.gather(session.evaluate("1"), session.evaluate("2")), timeout=5
        )

        self.assertEqual(first, {"result": 1})
        self.assertEqual(second, {"result": 1})
        self.assertEqual(connector.events, ["open:0", "close:0", "open:1", "close:1"])
        self.assertEqual([frame["id"] for frame in connector.frames], [1, 2])


class BrowserSessionConstructionTest(unittest.TestCase):
    def test_invalid_endpoints_and_limits_are_rejected(self):
        with self.assertRaises(ValueError) as endpoint_error:
            BrowserSession("  ")
        with self.assertRaises(ValueError) as timeout_error:
            BrowserSession(ENDPOINT, timeout_seconds=0)
        with self.assertRaises(ValueError) as max_bytes_error:
            BrowserSession(ENDPOINT, max_response_bytes=0)

        self.assertEqual(str(endpoint_error.exception), "browser_endpoint_required")
        self.assertEqual(
            str(timeout_error.exception), "browser_timeout_seconds_must_be_positive"
        )
        self.assertEqual(
            str(max_bytes_error.exception), "browser_max_response_bytes_must_be_positive"
        )
