"""Behavior checks for the JSON-RPC envelope helpers."""

import unittest

from mcp import jsonrpc
from mcp.jsonrpc import (
    META_CLIENT_CAPABILITIES,
    META_CLIENT_INFO,
    META_PROTOCOL_VERSION,
    McpError,
    notification,
    request,
    result_of,
    unsupported_protocol_versions,
)


class RequestEnvelopeTest(unittest.TestCase):
    def test_modern_requests_carry_protocol_meta(self):
        envelope = request(
            7,
            "tools/call",
            {"name": "echo", "arguments": {"text": "hi"}},
            modern=True,
            protocol_version="2026-07-28",
            client_info={"name": "agent", "version": "0.1.0"},
        )

        self.assertEqual(envelope["jsonrpc"], "2.0")
        self.assertEqual(envelope["id"], 7)
        self.assertEqual(envelope["method"], "tools/call")
        self.assertEqual(envelope["params"]["name"], "echo")
        self.assertEqual(
            envelope["params"]["_meta"],
            {
                META_PROTOCOL_VERSION: "2026-07-28",
                META_CLIENT_CAPABILITIES: {},
                META_CLIENT_INFO: {"name": "agent", "version": "0.1.0"},
            },
        )

    def test_legacy_requests_have_no_meta_and_leave_the_input_untouched(self):
        params = {"protocolVersion": "2025-06-18"}
        envelope = request(1, "initialize", params, modern=False)

        self.assertEqual(envelope["params"], {"protocolVersion": "2025-06-18"})
        self.assertNotIn("_meta", envelope["params"])
        self.assertEqual(params, {"protocolVersion": "2025-06-18"})

    def test_modern_requests_without_params_still_carry_capabilities(self):
        envelope = request(2, "server/discover", None, modern=True)

        self.assertEqual(set(envelope["params"]), {"_meta"})
        self.assertEqual(envelope["params"]["_meta"][META_CLIENT_CAPABILITIES], {})
        self.assertNotIn(META_CLIENT_INFO, envelope["params"]["_meta"])

    def test_notifications_have_no_id(self):
        self.assertEqual(
            notification("notifications/initialized"),
            {"jsonrpc": "2.0", "method": "notifications/initialized"},
        )
        self.assertEqual(
            notification("notifications/cancelled", {"requestId": 3}),
            {"jsonrpc": "2.0", "method": "notifications/cancelled", "params": {"requestId": 3}},
        )

    def test_new_id_increments(self):
        first = jsonrpc.new_id()
        second = jsonrpc.new_id()

        self.assertEqual(second, first + 1)


class ResultExtractionTest(unittest.TestCase):
    def test_result_is_returned_and_a_missing_result_is_empty(self):
        self.assertEqual(
            result_of({"jsonrpc": "2.0", "id": 1, "result": {"tools": []}}), {"tools": []}
        )
        self.assertEqual(result_of({"jsonrpc": "2.0", "id": 1}), {})
        with self.assertRaises(RuntimeError) as raised:
            result_of({"jsonrpc": "2.0", "id": 1, "result": [1]})
        self.assertEqual(str(raised.exception), "mcp_invalid_response")

    def test_error_responses_raise_mcp_error(self):
        with self.assertRaises(McpError) as raised:
            result_of(
                {
                    "jsonrpc": "2.0",
                    "id": 1,
                    "error": {"code": -32601, "message": "nope", "data": {"x": 1}},
                }
            )

        self.assertEqual(raised.exception.code, -32601)
        self.assertEqual(raised.exception.message, "nope")
        self.assertEqual(raised.exception.data, {"x": 1})
        self.assertEqual(str(raised.exception), "nope")

    def test_malformed_error_bodies_become_internal_errors(self):
        with self.assertRaises(McpError) as raised:
            result_of({"jsonrpc": "2.0", "id": 1, "error": "boom"})

        self.assertEqual(raised.exception.code, jsonrpc.INTERNAL_ERROR)
        self.assertEqual(raised.exception.message, "mcp_invalid_error_response")


class UnsupportedVersionDetectionTest(unittest.TestCase):
    def test_advertised_versions_are_extracted(self):
        error = McpError(-32022, "unsupported", {"supportedVersions": ["2026-07-28", 5]})

        self.assertEqual(unsupported_protocol_versions(error), ("2026-07-28",))
        self.assertEqual(unsupported_protocol_versions(McpError(-32022, "unsupported")), ())

    def test_other_error_codes_are_not_version_errors(self):
        self.assertIsNone(unsupported_protocol_versions(McpError(-32601, "nope")))
