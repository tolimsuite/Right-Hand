"""Behavior checks for the CDP browser session over a scripted transport."""

import asyncio
import json
import unittest

from browser.errors import BrowserActionFailed, BrowserInvalidInput, BrowserUnavailable
from browser.session import BrowserSession

ENDPOINT = "ws://cdp.test/devtools/page/1"


class FakeConnection:
    def __init__(self, responder):
        self.sent: list[dict] = []
        self.close_count = 0
        self.fail_send = False
        self._closed = False
        self._responder = responder
        self._frames: asyncio.Queue | None = None

    @property
    def closed(self) -> bool:
        return self._closed

    def mark_closed(self) -> None:
        self._closed = True

    async def send(self, message: str) -> None:
        if self.fail_send:
            raise OSError("socket is gone")
        document = json.loads(message)
        self.sent.append(document)
        for frame in self._responder(document):
            self.frames().put_nowait(frame if isinstance(frame, str) else json.dumps(frame))

    async def recv(self) -> str | bytes:
        return await self.frames().get()

    async def close(self) -> None:
        self.close_count += 1
        self._closed = True

    def frames(self) -> asyncio.Queue:
        if self._frames is None:
            self._frames = asyncio.Queue()
        return self._frames

    def methods(self) -> list[str]:
        return [message["method"] for message in self.sent]


class SilentConnection(FakeConnection):
    def __init__(self):
        super().__init__(lambda message: [])

    async def recv(self) -> str | bytes:
        await asyncio.Event().wait()
        raise AssertionError("unreachable")


class RecordingConnector:
    def __init__(self, *connections):
        self._connections = list(connections)
        self.endpoints: list[str] = []

    async def __call__(self, endpoint: str):
        self.endpoints.append(endpoint)
        if not self._connections:
            raise AssertionError("no scripted connection left")
        return self._connections.pop(0)


def reply_for(document: dict, value=None, *, events=()):
    return [*events, {"id": document["id"], "result": value if value is not None else {}}]


def evaluate_value(document: dict, value):
    return reply_for(document, {"result": {"value": value}})


def identity_responder(url: str, title: str):
    def responder(document: dict):
        method = document["method"]
        if method == "Page.enable":
            return reply_for(document)
        if method == "Page.navigate":
            return reply_for(document, events=({"method": "Page.loadEventFired", "params": {}},))
        if method == "Runtime.evaluate":
            return evaluate_value(document, {"url": url, "title": title})
        raise AssertionError(f"unexpected CDP method {method}")

    return responder


class ConstructionTest(unittest.TestCase):
    def test_requires_a_non_blank_endpoint(self):
        for endpoint in ("", "   ", None, 7):
            with self.subTest(endpoint=endpoint):
                with self.assertRaises(ValueError) as raised:
                    BrowserSession(endpoint)
                self.assertEqual(str(raised.exception), "browser_endpoint_required")

    def test_requires_a_positive_timeout(self):
        for timeout in (0, -1, True):
            with self.subTest(timeout=timeout):
                with self.assertRaises(ValueError) as raised:
                    BrowserSession(ENDPOINT, timeout_seconds=timeout)
                self.assertEqual(str(raised.exception), "browser_timeout_seconds_must_be_positive")

    def test_requires_a_positive_response_cap(self):
        for cap in (0, -5, True):
            with self.subTest(cap=cap):
                with self.assertRaises(ValueError) as raised:
                    BrowserSession(ENDPOINT, max_response_bytes=cap)
                self.assertEqual(str(raised.exception), "browser_max_response_bytes_must_be_positive")

    def test_trims_the_endpoint_before_connecting(self):
        connection = FakeConnection(lambda document: evaluate_value(document, 1))
        connector = RecordingConnector(connection)
        session = BrowserSession(f"  {ENDPOINT}  ", connect=connector)

        asyncio.run(session.evaluate("1"))
        self.assertEqual(connector.endpoints, [ENDPOINT])


class NavigateTest(unittest.TestCase):
    def test_returns_the_committed_url_and_title(self):
        connection = FakeConnection(identity_responder("https://example.test/page", "Example"))
        session = BrowserSession(ENDPOINT, connect=RecordingConnector(connection))

        result = asyncio.run(session.navigate("  https://example.test/page  "))

        self.assertEqual(result, {"url": "https://example.test/page", "title": "Example"})
        self.assertEqual(connection.methods(), ["Page.enable", "Page.navigate", "Runtime.evaluate"])
        self.assertEqual(connection.sent[1]["params"], {"url": "https://example.test/page"})

    def test_reports_a_navigation_failure_from_the_browser(self):
        def responder(document: dict):
            if document["method"] == "Page.enable":
                return reply_for(document)
            return reply_for(document, {"errorText": "net::ERR_NAME_NOT_RESOLVED"})

        connection = FakeConnection(responder)
        session = BrowserSession(ENDPOINT, connect=RecordingConnector(connection))

        with self.assertRaises(BrowserActionFailed) as raised:
            asyncio.run(session.navigate("https://missing.test"))
        self.assertEqual(
            str(raised.exception), "browser_navigate_failed: net::ERR_NAME_NOT_RESOLVED"
        )
        self.assertEqual(connection.methods(), ["Page.enable", "Page.navigate"])

    def test_falls_back_to_the_target_when_identity_is_not_an_object(self):
        def responder(document: dict):
            if document["method"] == "Runtime.evaluate":
                return evaluate_value(document, "not an identity object")
            return reply_for(document, events=({"method": "Page.loadEventFired"},))

        connection = FakeConnection(responder)
        session = BrowserSession(ENDPOINT, connect=RecordingConnector(connection))

        result = asyncio.run(session.navigate("https://example.test/"))

        self.assertEqual(result, {"url": "https://example.test/", "title": None})

    def test_waits_for_a_load_event_that_arrives_after_the_navigate_reply(self):
        def responder(document: dict):
            method = document["method"]
            if method == "Page.enable":
                return reply_for(document)
            if method == "Page.navigate":
                return [{"id": document["id"], "result": {}}, {"method": "Page.loadEventFired", "params": {}}]
            return evaluate_value(document, {"url": "https://late.test/", "title": "Late"})

        connection = FakeConnection(responder)
        session = BrowserSession(ENDPOINT, connect=RecordingConnector(connection))

        result = asyncio.run(session.navigate("https://late.test/"))

        self.assertEqual(result, {"url": "https://late.test/", "title": "Late"})
        self.assertEqual(connection.methods(), ["Page.enable", "Page.navigate", "Runtime.evaluate"])

    def test_load_event_timeout_does_not_fail_the_navigation(self):
        def responder(document: dict):
            if document["method"] == "Runtime.evaluate":
                return evaluate_value(document, {"url": "https://slow.test/", "title": "Slow"})
            return reply_for(document)

        connection = FakeConnection(responder)
        session = BrowserSession(ENDPOINT, timeout_seconds=0.01, connect=RecordingConnector(connection))

        result = asyncio.run(session.navigate("https://slow.test/"))

        self.assertEqual(result, {"url": "https://slow.test/", "title": "Slow"})

    def test_rejects_invalid_targets_before_connecting(self):
        cases = {
            "": "browser_navigate_invalid_url",
            "ftp://example.test/file": "browser_navigate_invalid_scheme: ftp",
            "https://": "browser_navigate_invalid_url",
            "https://example.test/\nnext": "browser_navigate_invalid_url",
            "https://example.test/" + "a" * 4100: "browser_navigate_invalid_url",
            None: "browser_navigate_invalid_url",
        }
        for target, message in cases.items():
            with self.subTest(target=target):
                connector = RecordingConnector()
                session = BrowserSession(ENDPOINT, connect=connector)
                with self.assertRaises(BrowserInvalidInput) as raised:
                    asyncio.run(session.navigate(target))
                self.assertEqual(str(raised.exception), message)
                self.assertEqual(connector.endpoints, [])


class EvaluateTest(unittest.TestCase):
    def test_returns_the_remote_value(self):
        connection = FakeConnection(lambda document: evaluate_value(document, {"answer": 42}))
        session = BrowserSession(ENDPOINT, connect=RecordingConnector(connection))

        result = asyncio.run(session.evaluate("({answer: 42})"))

        self.assertEqual(result, {"result": {"answer": 42}})
        self.assertEqual(connection.sent[0]["method"], "Runtime.evaluate")
        self.assertEqual(
            connection.sent[0]["params"],
            {"expression": "({answer: 42})", "returnByValue": True, "awaitPromise": True},
        )

    def test_reports_a_script_exception(self):
        def responder(document: dict):
            return reply_for(document, {"exceptionDetails": {"text": "boom"}, "result": {"value": None}})

        session = BrowserSession(ENDPOINT, connect=RecordingConnector(FakeConnection(responder)))

        with self.assertRaises(BrowserActionFailed) as raised:
            asyncio.run(session.evaluate("throw new Error('boom')"))
        self.assertEqual(str(raised.exception), "browser_evaluate_failed")

    def test_rejects_an_oversized_result(self):
        connection = FakeConnection(lambda document: evaluate_value(document, "x" * 200))
        session = BrowserSession(ENDPOINT, max_response_bytes=64, connect=RecordingConnector(connection))

        with self.assertRaises(BrowserActionFailed) as raised:
            asyncio.run(session.evaluate("'x'.repeat(200)"))
        self.assertEqual(str(raised.exception), "browser_response_too_large: browser_evaluate")

    def test_rejects_missing_result_objects(self):
        connection = FakeConnection(lambda document: reply_for(document, {"ok": True}))
        session = BrowserSession(ENDPOINT, connect=RecordingConnector(connection))

        with self.assertRaises(BrowserActionFailed) as raised:
            asyncio.run(session.evaluate("1"))
        self.assertEqual(str(raised.exception), "browser_invalid_evaluate_result")

    def test_rejects_blank_and_oversized_expressions(self):
        session = BrowserSession(ENDPOINT, connect=RecordingConnector())
        for expression, message in (
            ("", "browser_evaluate_requires_expression"),
            ("   ", "browser_evaluate_requires_expression"),
            ("x" * (32 * 1024 + 1), "browser_evaluate_expression_too_long"),
        ):
            with self.subTest(message=message):
                with self.assertRaises(BrowserInvalidInput) as raised:
                    asyncio.run(session.evaluate(expression))
                self.assertEqual(str(raised.exception), message)

    def test_rejects_a_command_error_frame(self):
        connection = FakeConnection(
            lambda document: [{"id": document["id"], "error": {"message": "not found"}}]
        )
        session = BrowserSession(ENDPOINT, connect=RecordingConnector(connection))

        with self.assertRaises(BrowserActionFailed) as raised:
            asyncio.run(session.evaluate("1"))
        self.assertEqual(str(raised.exception), "browser_command_failed: Runtime.evaluate")

    def test_rejects_a_frame_that_is_not_json(self):
        connection = FakeConnection(lambda document: ["not-json"])
        session = BrowserSession(ENDPOINT, connect=RecordingConnector(connection))

        with self.assertRaises(BrowserActionFailed) as raised:
            asyncio.run(session.evaluate("1"))
        self.assertEqual(str(raised.exception), "browser_invalid_frame")

    def test_times_out_when_the_browser_never_answers(self):
        session = BrowserSession(ENDPOINT, timeout_seconds=0.01, connect=RecordingConnector(SilentConnection()))

        with self.assertRaises(BrowserActionFailed) as raised:
            asyncio.run(session.evaluate("1"))
        self.assertEqual(str(raised.exception), "browser_timeout: Runtime.evaluate")


class PageActionTest(unittest.TestCase):
    def test_click_serializes_the_selector_and_returns_the_outcome(self):
        seen: dict = {}

        def responder(document: dict):
            seen["expression"] = document["params"]["expression"]
            return evaluate_value(document, True)

        session = BrowserSession(ENDPOINT, connect=RecordingConnector(FakeConnection(responder)))

        result = asyncio.run(session.click('button[data-name="go"]'))

        self.assertEqual(result, {"clicked": True})
        self.assertIn(json.dumps('button[data-name="go"]'), seen["expression"])
        self.assertIn("element.click();", seen["expression"])

    def test_click_reports_false_when_the_element_is_missing(self):
        session = BrowserSession(
            ENDPOINT, connect=RecordingConnector(FakeConnection(lambda document: evaluate_value(document, False)))
        )

        self.assertEqual(asyncio.run(session.click("#missing")), {"clicked": False})

    def test_click_rejects_a_non_boolean_outcome(self):
        session = BrowserSession(
            ENDPOINT, connect=RecordingConnector(FakeConnection(lambda document: evaluate_value(document, 1)))
        )

        with self.assertRaises(BrowserActionFailed) as raised:
            asyncio.run(session.click("#go"))
        self.assertEqual(str(raised.exception), "browser_invalid_result: browser_click")

    def test_type_text_serializes_selector_and_value(self):
        seen: dict = {}

        def responder(document: dict):
            seen["expression"] = document["params"]["expression"]
            return evaluate_value(document, True)

        session = BrowserSession(ENDPOINT, connect=RecordingConnector(FakeConnection(responder)))

        result = asyncio.run(session.type_text("#name", 'say "hi"'))

        self.assertEqual(result, {"typed": True})
        self.assertIn(json.dumps("#name"), seen["expression"])
        self.assertIn(json.dumps('say "hi"'), seen["expression"])
        self.assertIn("dispatchEvent(new Event('input'", seen["expression"])

    def test_type_text_rejects_invalid_arguments(self):
        session = BrowserSession(ENDPOINT, connect=RecordingConnector())
        cases = (
            ("", "#name", "browser_type_requires_selector"),
            ("#name", 7, "browser_type_requires_text"),
            ("#name", "x" * 4097, "browser_type_text_too_long"),
            ("x" * 513, "text", "browser_type_selector_too_long"),
        )
        for selector, text, message in cases:
            with self.subTest(message=message):
                with self.assertRaises(BrowserInvalidInput) as raised:
                    asyncio.run(session.type_text(selector, text))
                self.assertEqual(str(raised.exception), message)

    def test_click_rejects_blank_and_oversized_selectors(self):
        session = BrowserSession(ENDPOINT, connect=RecordingConnector())
        for selector, message in (
            ("", "browser_click_requires_selector"),
            ("x" * 513, "browser_click_selector_too_long"),
        ):
            with self.subTest(message=message):
                with self.assertRaises(BrowserInvalidInput) as raised:
                    asyncio.run(session.click(selector))
                self.assertEqual(str(raised.exception), message)

    def test_screenshot_returns_the_png_payload(self):
        connection = FakeConnection(lambda document: reply_for(document, {"data": "iVBORw0KGgo="}))
        session = BrowserSession(ENDPOINT, connect=RecordingConnector(connection))

        result = asyncio.run(session.screenshot())

        self.assertEqual(result, {"format": "png", "data": "iVBORw0KGgo="})
        self.assertEqual(connection.sent[0]["params"], {"format": "png"})

    def test_screenshot_rejects_a_missing_payload(self):
        session = BrowserSession(
            ENDPOINT, connect=RecordingConnector(FakeConnection(lambda document: reply_for(document)))
        )

        with self.assertRaises(BrowserActionFailed) as raised:
            asyncio.run(session.screenshot())
        self.assertEqual(str(raised.exception), "browser_invalid_screenshot")

    def test_screenshot_rejects_a_payload_above_the_cap(self):
        connection = FakeConnection(lambda document: reply_for(document, {"data": "x" * 100}))
        session = BrowserSession(ENDPOINT, max_response_bytes=64, connect=RecordingConnector(connection))

        with self.assertRaises(BrowserActionFailed) as raised:
            asyncio.run(session.screenshot())
        self.assertEqual(str(raised.exception), "browser_response_too_large: browser_screenshot")


class ConnectionLifecycleTest(unittest.TestCase):
    def test_unreachable_browser_raises_unavailable(self):
        class FailingConnector:
            async def __call__(self, endpoint: str):
                raise OSError("connection refused")

        session = BrowserSession(ENDPOINT, connect=FailingConnector())

        with self.assertRaises(BrowserUnavailable) as raised:
            asyncio.run(session.evaluate("1"))
        self.assertEqual(str(raised.exception), "browser_unreachable")

    def test_connect_timeout_raises_unavailable(self):
        class SlowConnector:
            async def __call__(self, endpoint: str):
                raise TimeoutError("open timeout")

        session = BrowserSession(ENDPOINT, connect=SlowConnector())

        with self.assertRaises(BrowserUnavailable) as raised:
            asyncio.run(session.evaluate("1"))
        self.assertEqual(str(raised.exception), "browser_unreachable")

    def test_commands_reuse_the_cached_connection(self):
        connection = FakeConnection(lambda document: evaluate_value(document, True))
        connector = RecordingConnector(connection)
        session = BrowserSession(ENDPOINT, connect=connector)

        asyncio.run(session.evaluate("true"))
        asyncio.run(session.evaluate("true"))

        self.assertEqual(len(connector.endpoints), 1)
        self.assertEqual([message["id"] for message in connection.sent], [1, 2])

    def test_a_stale_closed_socket_is_replaced_before_the_next_command(self):
        first = FakeConnection(lambda document: evaluate_value(document, "first"))
        second = FakeConnection(lambda document: evaluate_value(document, "second"))
        connector = RecordingConnector(first, second)
        session = BrowserSession(ENDPOINT, connect=connector)

        asyncio.run(session.evaluate("1"))
        first.mark_closed()
        result = asyncio.run(session.evaluate("2"))

        self.assertEqual(result, {"result": "second"})
        self.assertEqual(first.close_count, 1)
        self.assertEqual(len(connector.endpoints), 2)

    def test_a_lost_cached_connection_is_replaced_once(self):
        first = FakeConnection(lambda document: evaluate_value(document, "first"))
        second = FakeConnection(lambda document: evaluate_value(document, "second"))
        connector = RecordingConnector(first, second)
        session = BrowserSession(ENDPOINT, connect=connector)

        asyncio.run(session.evaluate("1"))
        first.fail_send = True
        result = asyncio.run(session.evaluate("2"))

        self.assertEqual(result, {"result": "second"})
        self.assertEqual(first.close_count, 1)
        self.assertEqual(len(connector.endpoints), 2)

    def test_a_fresh_connection_failure_is_not_retried(self):
        connection = FakeConnection(lambda document: evaluate_value(document, "never"))
        connection.fail_send = True
        connector = RecordingConnector(connection)
        session = BrowserSession(ENDPOINT, connect=connector)

        with self.assertRaises(BrowserUnavailable) as raised:
            asyncio.run(session.evaluate("1"))
        self.assertEqual(str(raised.exception), "browser_connection_lost")
        self.assertEqual(len(connector.endpoints), 1)

    def test_a_second_failure_after_reconnect_raises(self):
        first = FakeConnection(lambda document: evaluate_value(document, "first"))
        second = FakeConnection(lambda document: evaluate_value(document, "never"))
        connector = RecordingConnector(first, second)
        session = BrowserSession(ENDPOINT, connect=connector)

        asyncio.run(session.evaluate("1"))
        first.fail_send = True
        second.fail_send = True

        with self.assertRaises(BrowserUnavailable):
            asyncio.run(session.evaluate("2"))
        self.assertEqual(second.close_count, 1)
        self.assertEqual(len(connector.endpoints), 2)

    def test_action_failures_do_not_reconnect(self):
        connection = FakeConnection(
            lambda document: [{"id": document["id"], "error": {"message": "bad"}}]
        )
        connector = RecordingConnector(connection)
        session = BrowserSession(ENDPOINT, connect=connector)

        for _attempt in range(2):
            with self.assertRaises(BrowserActionFailed):
                asyncio.run(session.evaluate("1"))
        self.assertEqual(len(connector.endpoints), 1)

    def test_close_releases_the_socket_and_actions_reopen_it(self):
        first = FakeConnection(lambda document: evaluate_value(document, "first"))
        second = FakeConnection(lambda document: evaluate_value(document, "second"))
        connector = RecordingConnector(first, second)
        session = BrowserSession(ENDPOINT, connect=connector)

        asyncio.run(session.evaluate("1"))
        asyncio.run(session.aclose())
        asyncio.run(session.aclose())
        result = asyncio.run(session.evaluate("2"))

        self.assertEqual(first.close_count, 1)
        self.assertEqual(result, {"result": "second"})
        self.assertEqual(len(connector.endpoints), 2)

    def test_close_swallows_transport_failures(self):
        class BrokenCloseConnection(FakeConnection):
            async def close(self) -> None:
                raise OSError("already dead")

        connection = BrokenCloseConnection(lambda document: evaluate_value(document, "first"))
        session = BrowserSession(ENDPOINT, connect=RecordingConnector(connection))

        asyncio.run(session.evaluate("1"))
        with self.assertLogs("browser.session", level="WARNING") as logs:
            asyncio.run(session.aclose())

        self.assertEqual(len(logs.records), 1)
        self.assertIn("OSError", logs.records[0].getMessage())


if __name__ == "__main__":
    unittest.main()
