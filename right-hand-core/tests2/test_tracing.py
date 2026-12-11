"""Behavior checks for the opt-in Langfuse-compatible generation exporter."""

import base64
import json
import unittest
from datetime import datetime
from unittest.mock import patch

import httpx

from config.settings import Settings
from harness import FakeAsyncClient, json_response
from observability import tracing
from observability.tracing import GenerationTrace, TraceExporter

TRACE = GenerationTrace(
    trace_id="6f1c2d3e-0000-4000-8000-00000000000a",
    model="gpt-4o-mini",
    prompt_tokens=120,
    completion_tokens=48,
    latency_ms=250.0,
    status="SUCCEEDED",
)
LANGFUSE_SETTINGS = {
    "langfuse_host": "http://langfuse:3000/",
    "langfuse_public_key": "pk-lf-public",
    "langfuse_secret_key": "sk-lf-secret",
}


def configured_exporter() -> TraceExporter:
    return TraceExporter.from_settings(Settings(**LANGFUSE_SETTINGS))


class GenerationTraceTest(unittest.TestCase):
    def test_invalid_values_are_rejected_at_construction(self):
        for overrides in (
            {"trace_id": " "},
            {"model": ""},
            {"prompt_tokens": -1},
            {"completion_tokens": -1},
            {"latency_ms": -1.0},
            {"status": "RUNNING"},
        ):
            values = {
                "trace_id": TRACE.trace_id,
                "model": TRACE.model,
                "prompt_tokens": TRACE.prompt_tokens,
                "completion_tokens": TRACE.completion_tokens,
                "latency_ms": TRACE.latency_ms,
                "status": TRACE.status,
                **overrides,
            }
            with self.assertRaises(ValueError):
                GenerationTrace(**values)

    def test_partial_langfuse_configuration_is_rejected(self):
        with self.assertRaises(ValueError):
            TraceExporter(host="http://langfuse:3000", public_key="pk-lf-public", secret_key=None)


class UnconfiguredExporterTest(unittest.IsolatedAsyncioTestCase):
    async def test_unconfigured_exporter_records_nothing_and_opens_no_connection(self):
        fake = FakeAsyncClient(post_response=json_response({"success": True}))
        exporter = TraceExporter.from_settings(Settings())

        with patch("httpx.AsyncClient", fake.factory):
            await exporter.record(TRACE)

        self.assertFalse(exporter.configured)
        fake.factory.assert_not_called()
        self.assertEqual(fake.posts, [])


class ConfiguredExporterTest(unittest.IsolatedAsyncioTestCase):
    async def record(self, trace=TRACE):
        fake = FakeAsyncClient(post_response=json_response({"success": True}))
        with patch("httpx.AsyncClient", fake.factory):
            await configured_exporter().record(trace)
        self.assertEqual(len(fake.posts), 1)
        return fake, fake.posts[0]

    async def test_records_a_minimal_trace_and_generation_batch(self):
        fake, post = await self.record()

        expected_auth = base64.b64encode(b"pk-lf-public:sk-lf-secret").decode("ascii")
        self.assertEqual(post["url"], "http://langfuse:3000/api/public/ingestion")
        self.assertEqual(post["headers"]["Authorization"], f"Basic {expected_auth}")
        self.assertEqual(post["headers"]["Content-Type"], "application/json")
        self.assertEqual(fake.timeout, tracing.REQUEST_TIMEOUT_SECONDS)

        batch = post["json"]["batch"]
        self.assertEqual([event["type"] for event in batch], ["trace-create", "generation-create"])
        trace_body = batch[0]["body"]
        generation = batch[1]["body"]
        self.assertEqual(trace_body["id"], TRACE.trace_id)
        self.assertEqual(trace_body["metadata"], {"status": "SUCCEEDED"})
        self.assertEqual(generation["traceId"], TRACE.trace_id)
        self.assertEqual(generation["model"], "gpt-4o-mini")
        self.assertEqual(generation["level"], "DEFAULT")
        self.assertEqual(generation["usageDetails"], {"input": 120, "output": 48, "total": 168})
        started = datetime.fromisoformat(generation["startTime"])
        ended = datetime.fromisoformat(generation["endTime"])
        self.assertEqual((ended - started).total_seconds(), 0.25)

    async def test_the_payload_carries_no_prompt_text_or_credentials(self):
        _, post = await self.record()

        encoded = json.dumps(post["json"])
        self.assertNotIn("Draw a storyboard", encoded)
        self.assertNotIn("sk-lf-secret", encoded)
        self.assertNotIn("messages", encoded)
        generation = post["json"]["batch"][1]["body"]
        self.assertEqual(
            set(generation),
            {"id", "traceId", "name", "model", "startTime", "endTime", "level", "usageDetails"},
        )

    async def test_failed_runs_are_reported_at_the_error_level(self):
        failed = GenerationTrace(
            trace_id=TRACE.trace_id,
            model=TRACE.model,
            prompt_tokens=1,
            completion_tokens=0,
            latency_ms=5.0,
            status="FAILED",
        )

        _, post = await self.record(failed)

        self.assertEqual(post["json"]["batch"][1]["body"]["level"], "ERROR")

    async def test_export_failures_are_logged_once_and_swallowed(self):
        fake = FakeAsyncClient()
        fake.client.post.side_effect = httpx.ConnectError("langfuse unreachable")
        exporter = configured_exporter()

        with patch("httpx.AsyncClient", fake.factory):
            with self.assertLogs("observability.tracing", level="WARNING") as captured:
                await exporter.record(TRACE)
                await exporter.record(TRACE)

        warnings = [line for line in captured.output if "langfuse export failed" in line]
        self.assertEqual(len(warnings), 1)
        self.assertEqual(fake.posts, [])


if __name__ == "__main__":
    unittest.main()
