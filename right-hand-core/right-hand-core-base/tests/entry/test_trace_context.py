"""Behavior checks for the trace context middleware on the AI plane."""

import logging
import unittest
import uuid

from fastapi import FastAPI
from fastapi.testclient import TestClient

from entry.trace_context import TRACE_ID_HEADER, install_trace_context

_logger = logging.getLogger("entry.trace_context_test")
_UUID_HEX = "^[0-9a-f]{32}$"


class TraceContextMiddlewareTest(unittest.TestCase):
    def client(self) -> TestClient:
        app = FastAPI()

        @app.get("/health")
        def health() -> dict[str, str]:
            _logger.info("health checked")
            return {"status": "ok"}

        @app.post("/echo")
        def echo(payload: dict[str, str]) -> dict[str, str]:
            _logger.info("echo handled")
            return payload

        install_trace_context(app)
        client = TestClient(app)
        self.addCleanup(client.close)
        return client

    def test_propagatesTheIncomingTraceIdToTheLogContextAndTheResponse(self):
        with self.assertLogs("entry.trace_context_test", level="INFO") as captured:
            response = self.client().get("/health", headers={TRACE_ID_HEADER: "trace-123"})

        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.headers[TRACE_ID_HEADER], "trace-123")
        self.assertEqual([record.traceId for record in captured.records], ["trace-123"])

    def test_mintsATraceIdWhenTheHeaderIsMissing(self):
        with self.assertLogs("entry.trace_context_test", level="INFO") as captured:
            response = self.client().get("/health")

        self.assertRegex(response.headers[TRACE_ID_HEADER], _UUID_HEX)
        self.assertEqual(captured.records[0].traceId, response.headers[TRACE_ID_HEADER])

    def test_replacesAnUnsafeTraceIdHeader(self):
        response = self.client().get("/health", headers={TRACE_ID_HEADER: "trace 123"})

        self.assertEqual(response.status_code, 200)
        self.assertRegex(response.headers[TRACE_ID_HEADER], _UUID_HEX)
        self.assertNotEqual("trace 123", response.headers[TRACE_ID_HEADER])

    def test_neverLogsTheRequestBody(self):
        with self.assertLogs("entry.trace_context_test", level="INFO") as captured:
            response = self.client().post("/echo", json={"body": "secret-payload"})

        self.assertEqual(response.status_code, 200)
        self.assertEqual(len(captured.records), 1)
        self.assertNotIn("secret-payload", captured.output[0])

    def test_generatedTraceIdsAreValidUuids(self):
        with self.assertLogs("entry.trace_context_test", level="INFO") as captured:
            response = self.client().get("/health")

        self.assertTrue(uuid.UUID(hex=response.headers[TRACE_ID_HEADER]))


if __name__ == "__main__":
    unittest.main()
