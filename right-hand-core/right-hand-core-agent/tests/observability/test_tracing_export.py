"""Behavior checks for the run trace hook and the Langfuse export path."""

import asyncio
import base64
import json
import unittest
import uuid
from unittest.mock import AsyncMock, patch

import httpx

from config.settings import Settings
from entry.trace_hooks import emit_run_trace
from observability.tracing import GenerationTrace, TraceExporter

TASK_ID = uuid.UUID("3f2504e0-4f89-41d3-9a0c-0305e82c3301")


def configured_exporter() -> TraceExporter:
    return TraceExporter(host="https://langfuse.test", public_key="public-key", secret_key="secret-key")


def mock_client(handler):
    real_client = httpx.AsyncClient

    def factory(**kwargs):
        return real_client(transport=httpx.MockTransport(handler), timeout=kwargs.get("timeout"))

    return patch("observability.tracing.httpx.AsyncClient", factory)


def captured_export(settings: Settings, status: str = "SUCCEEDED"):
    payloads: list[dict] = []

    async def scenario() -> None:
        posted = asyncio.Event()

        def handler(request: httpx.Request) -> httpx.Response:
            payloads.append(
                {
                    "url": str(request.url),
                    "authorization": request.headers.get("authorization"),
                    "body": json.loads(request.content),
                }
            )
            posted.set()
            return httpx.Response(200, json={"successes": [], "errors": []})

        with mock_client(handler):
            emit_run_trace(configured_exporter(), settings, TASK_ID, status, 21, 8, 55.0)
            await asyncio.wait_for(posted.wait(), timeout=1)
            await asyncio.sleep(0)

    asyncio.run(scenario())
    return payloads


class EmitRunTraceTest(unittest.TestCase):
    def test_emits_metadata_for_a_successful_run(self):
        payloads = captured_export(Settings(inference_model="run-model"))

        self.assertEqual(len(payloads), 1)
        body = payloads[0]["body"]
        generation = body["batch"][1]["body"]
        self.assertEqual(body["batch"][0]["body"]["metadata"], {"status": "SUCCEEDED"})
        self.assertEqual(generation["traceId"], str(TASK_ID))
        self.assertEqual(generation["model"], "run-model")
        self.assertEqual(generation["usageDetails"], {"input": 21, "output": 8, "total": 29})
        self.assertEqual(generation["level"], "DEFAULT")

    def test_emits_error_level_for_a_failed_run(self):
        payloads = captured_export(Settings(), status="FAILED")

        generation = payloads[0]["body"]["batch"][1]["body"]
        self.assertEqual(generation["level"], "ERROR")

    def test_export_carries_basic_auth_and_ingestion_endpoint(self):
        payloads = captured_export(Settings())

        expected = base64.b64encode(b"public-key:secret-key").decode("ascii")
        self.assertEqual(payloads[0]["url"], "https://langfuse.test/api/public/ingestion")
        self.assertEqual(payloads[0]["authorization"], f"Basic {expected}")

    def test_generation_event_keeps_tokens_inside_usage_details(self):
        payloads = captured_export(Settings())

        generation = payloads[0]["body"]["batch"][1]["body"]
        self.assertEqual(
            set(generation),
            {"id", "traceId", "name", "model", "startTime", "endTime", "level", "usageDetails"},
        )
        self.assertEqual(generation["usageDetails"], {"input": 21, "output": 8, "total": 29})

    def test_disabled_exporter_schedules_nothing(self):
        async def scenario() -> None:
            exporter = TraceExporter(host=None, public_key=None, secret_key=None)
            with patch.object(exporter, "record", new=AsyncMock()) as record:
                emit_run_trace(exporter, Settings(), TASK_ID, "SUCCEEDED", 1, 1, 1.0)
                await asyncio.sleep(0)
                record.assert_not_awaited()

        asyncio.run(scenario())


class ExportFailureTest(unittest.TestCase):
    def test_ingestion_failure_is_logged_once_and_does_not_raise(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(500, text="ingestion down")

        async def scenario() -> None:
            exporter = configured_exporter()
            with mock_client(handler):
                await exporter.record(GenerationTrace(str(TASK_ID), "run-model", 1, 1, 2.0, "SUCCEEDED"))
                await exporter.record(GenerationTrace(str(TASK_ID), "run-model", 1, 1, 2.0, "SUCCEEDED"))

        with self.assertLogs("observability.tracing", level="WARNING") as logs:
            asyncio.run(scenario())

        self.assertEqual(len(logs.records), 1)
        message = logs.records[0].getMessage()
        self.assertIn(str(TASK_ID), message)
        self.assertIn("HTTPStatusError", message)

    def test_invalid_endpoint_failure_is_swallowed(self):
        exporter = TraceExporter(host="ftp://langfuse.test", public_key="public-key", secret_key="secret-key")

        with self.assertLogs("observability.tracing", level="WARNING") as logs:
            asyncio.run(exporter.record(GenerationTrace(str(TASK_ID), "run-model", 1, 1, 2.0, "SUCCEEDED")))

        self.assertEqual(len(logs.records), 1)
        self.assertIn(str(TASK_ID), logs.records[0].getMessage())

    def test_disabled_exporter_never_opens_a_client(self):
        def factory(**kwargs):
            raise AssertionError("a disabled exporter must not open a client")

        with patch("observability.tracing.httpx.AsyncClient", factory):
            asyncio.run(
                TraceExporter(host=None, public_key=None, secret_key=None).record(
                    GenerationTrace(str(TASK_ID), "run-model", 1, 1, 2.0, "SUCCEEDED")
                )
            )


if __name__ == "__main__":
    unittest.main()
