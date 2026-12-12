"""Redaction checks for the Langfuse-compatible trace exporter payload."""

import asyncio
import base64
import dataclasses
import json
import re
import unittest
from datetime import datetime
from unittest.mock import patch

import httpx

from config.settings import Settings
from observability.tracing import GenerationTrace, TraceExporter

TRACE_ID = "3f2504e0-4f89-41d3-9a0c-0305e82c3301"
_UUID = re.compile(r"^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
_ALLOWED_LITERALS = {
    "agent.run",
    "agent.generate",
    "trace-create",
    "generation-create",
    "DEFAULT",
    "WARNING",
    "ERROR",
    "SUCCEEDED",
    "FAILED",
    "CANCELLED",
    "test-model",
    TRACE_ID,
}


def exporter(**overrides) -> TraceExporter:
    values = {
        "host": "https://langfuse.test/",
        "public_key": "public-key",
        "secret_key": "secret-key",
    }
    values.update(overrides)
    return TraceExporter(**values)


def trace(**overrides) -> GenerationTrace:
    values = {
        "trace_id": TRACE_ID,
        "model": "test-model",
        "prompt_tokens": 12,
        "completion_tokens": 5,
        "latency_ms": 40.0,
        "status": "SUCCEEDED",
    }
    values.update(overrides)
    return GenerationTrace(**values)


def mock_client(handler, captured: dict | None = None):
    real_client = httpx.AsyncClient

    def factory(**kwargs):
        if captured is not None:
            captured["timeout"] = kwargs.get("timeout")
        return real_client(transport=httpx.MockTransport(handler), timeout=kwargs.get("timeout"))

    return patch("observability.tracing.httpx.AsyncClient", factory)


def capture_payload() -> tuple[dict, dict]:
    seen: dict = {}

    def handler(request: httpx.Request) -> httpx.Response:
        seen["url"] = str(request.url)
        seen["authorization"] = request.headers.get("authorization")
        seen["content_type"] = request.headers.get("content-type")
        seen["body"] = json.loads(request.content)
        return httpx.Response(207, json={"successes": [], "errors": []})

    return seen, handler


def entries(node, path=()):
    if isinstance(node, dict):
        for key, value in node.items():
            yield from entries(value, path + (key,))
    elif isinstance(node, list):
        for index, value in enumerate(node):
            yield from entries(value, path + (index,))
    else:
        yield path, node


class ExportRequestTest(unittest.TestCase):
    def test_posts_the_ingestion_batch_with_basic_auth_and_configured_timeout(self):
        seen, handler = capture_payload()
        captured: dict = {}

        with mock_client(handler, captured):
            asyncio.run(exporter(timeout_seconds=2.5).record(trace()))

        self.assertEqual(seen["url"], "https://langfuse.test/api/public/ingestion")
        expected = base64.b64encode(b"public-key:secret-key").decode("ascii")
        self.assertEqual(seen["authorization"], f"Basic {expected}")
        self.assertEqual(seen["content_type"], "application/json")
        self.assertEqual(captured["timeout"], 2.5)
        self.assertEqual(len(seen["body"]["batch"]), 2)

    def test_unconfigured_exporter_sends_nothing(self):
        def factory(**kwargs):
            raise AssertionError("an unconfigured exporter must not open a client")

        with patch("observability.tracing.httpx.AsyncClient", factory):
            asyncio.run(TraceExporter(host=None, public_key=None, secret_key=None).record(trace()))

    def test_incomplete_configuration_is_rejected(self):
        with self.assertRaises(ValueError) as raised:
            TraceExporter(host="https://langfuse.test", public_key="public-key", secret_key=None)

        self.assertIn("langfuse_tracing_incomplete", str(raised.exception))


class PayloadShapeTest(unittest.TestCase):
    def setUp(self):
        self.seen, handler = capture_payload()
        with mock_client(handler):
            asyncio.run(exporter().record(trace()))
        self.batch = self.seen["body"]["batch"]

    def test_batch_contains_only_a_trace_and_a_generation_event(self):
        self.assertEqual([event["type"] for event in self.batch], ["trace-create", "generation-create"])
        for event in self.batch:
            self.assertEqual(set(event), {"id", "type", "timestamp", "body"})

    def test_trace_event_carries_id_name_and_status_metadata_only(self):
        body = self.batch[0]["body"]
        self.assertEqual(set(body), {"id", "name", "metadata"})
        self.assertEqual(body["id"], TRACE_ID)
        self.assertEqual(body["name"], "agent.run")
        self.assertEqual(body["metadata"], {"status": "SUCCEEDED"})

    def test_generation_event_carries_model_timings_and_token_usage(self):
        body = self.batch[1]["body"]
        self.assertEqual(
            set(body),
            {"id", "traceId", "name", "model", "startTime", "endTime", "level", "usageDetails"},
        )
        self.assertEqual(body["traceId"], TRACE_ID)
        self.assertEqual(body["name"], "agent.generate")
        self.assertEqual(body["model"], "test-model")
        self.assertEqual(body["level"], "DEFAULT")
        self.assertEqual(body["usageDetails"], {"input": 12, "output": 5, "total": 17})
        started = datetime.fromisoformat(body["startTime"])
        ended = datetime.fromisoformat(body["endTime"])
        self.assertEqual((ended - started).total_seconds(), 0.04)

    def test_payload_has_no_channel_for_prompt_or_response_text(self):
        field_names = {field.name for field in dataclasses.fields(GenerationTrace)}
        self.assertEqual(
            field_names,
            {"trace_id", "model", "prompt_tokens", "completion_tokens", "latency_ms", "status"},
        )

    def test_token_counts_live_only_inside_usage_details(self):
        token_paths = {
            path for path, _value in entries(self.batch) if path and path[-1] in {"input", "output", "total"}
        }
        self.assertEqual(
            token_paths,
            {
                (1, "body", "usageDetails", "input"),
                (1, "body", "usageDetails", "output"),
                (1, "body", "usageDetails", "total"),
            },
        )

    def test_every_string_leaf_is_an_identifier_timestamp_or_enum(self):
        for path, value in entries(self.batch):
            if not isinstance(value, str):
                continue
            if _UUID.match(value) or _is_timestamp(value) or value in _ALLOWED_LITERALS:
                continue
            self.fail(f"unexpected free text at {path}: {value!r}")


def _is_timestamp(value: str) -> bool:
    try:
        datetime.fromisoformat(value)
    except ValueError:
        return False
    return True


class StatusMappingTest(unittest.TestCase):
    def level_for(self, status: str) -> str:
        seen, handler = capture_payload()
        with mock_client(handler):
            asyncio.run(exporter().record(trace(status=status)))
        return seen["body"]["batch"][1]["body"]["level"]

    def test_status_selects_the_generation_level(self):
        self.assertEqual(self.level_for("SUCCEEDED"), "DEFAULT")
        self.assertEqual(self.level_for("CANCELLED"), "WARNING")
        self.assertEqual(self.level_for("FAILED"), "ERROR")


class FailureHandlingTest(unittest.TestCase):
    def test_http_failure_is_swallowed_and_logged_once_without_secrets(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(500, text="ingestion down")

        writer = exporter()
        with mock_client(handler), self.assertLogs("observability.tracing", level="WARNING") as logs:
            asyncio.run(writer.record(trace()))
            asyncio.run(writer.record(trace()))

        self.assertEqual(len(logs.records), 1)
        message = logs.records[0].getMessage()
        self.assertIn(TRACE_ID, message)
        self.assertIn("HTTPStatusError", message)
        self.assertNotIn("secret-key", message)
        self.assertNotIn("public-key", message)

    def test_transport_failure_is_swallowed_and_logged(self):
        def handler(request: httpx.Request) -> httpx.Response:
            raise httpx.ConnectError("connection refused", request=request)

        with mock_client(handler), self.assertLogs("observability.tracing", level="WARNING") as logs:
            asyncio.run(exporter().record(trace()))

        self.assertEqual(len(logs.records), 1)
        self.assertIn("ConnectError", logs.records[0].getMessage())


class TraceValidationTest(unittest.TestCase):
    def test_rejects_blank_identifiers(self):
        with self.assertRaises(ValueError):
            trace(trace_id="  ")
        with self.assertRaises(ValueError):
            trace(model="")

    def test_rejects_negative_usage_and_latency(self):
        with self.assertRaises(ValueError):
            trace(prompt_tokens=-1)
        with self.assertRaises(ValueError):
            trace(completion_tokens=-1)
        with self.assertRaises(ValueError):
            trace(latency_ms=-0.5)

    def test_rejects_an_unsupported_status(self):
        with self.assertRaises(ValueError):
            trace(status="RUNNING")


class FromSettingsTest(unittest.TestCase):
    def test_settings_wire_the_exporter_configuration(self):
        built = TraceExporter.from_settings(
            Settings(
                langfuse_host="https://langfuse.test",
                langfuse_public_key="public-key",
                langfuse_secret_key="secret-key",
            )
        )

        self.assertTrue(built.configured)

    def test_settings_without_langfuse_leave_the_exporter_disabled(self):
        self.assertFalse(TraceExporter.from_settings(Settings()).configured)


if __name__ == "__main__":
    unittest.main()
