"""Behavior checks for the moderation gate, its graph wiring, and entry mapping."""

import json
import unittest
import uuid
from typing import Any
from unittest.mock import AsyncMock, MagicMock, patch

import httpx
from fastapi.testclient import TestClient

from config.settings import Settings
from contracts.agent_api import RunRequest
from entry import main
from graph import build
from moderation import gate

PROMPT = "Draw a forbidden harbour scene"
TERM_SETTINGS = {"moderation_blocked_terms": "Forbidden, banned"}


def moderation_settings(**overrides: object) -> Settings:
    values: dict[str, object] = {
        "moderation_base_url": "https://moderation.test/v1",
        "moderation_api_key": "secret-key",
        "moderation_model": "omni-moderation-latest",
    }
    values.update(overrides)
    return Settings(**values)


class FakeModerationResponse:

    def __init__(self, chunks: list[bytes], status_error: httpx.HTTPError | None = None) -> None:
        self._chunks = chunks
        self._status_error = status_error

    def raise_for_status(self) -> None:
        if self._status_error is not None:
            raise self._status_error

    async def aiter_bytes(self):
        for chunk in self._chunks:
            yield chunk


class FakeModerationStream:

    def __init__(self, response: FakeModerationResponse) -> None:
        self._response = response

    async def __aenter__(self) -> FakeModerationResponse:
        return self._response

    async def __aexit__(self, *args: object) -> bool:
        return False


class FakeModerationClient:

    def __init__(
        self,
        response: FakeModerationResponse | None = None,
        transport_error: httpx.HTTPError | None = None,
    ) -> None:
        self._response = response
        self._transport_error = transport_error
        self.streams: list[dict[str, Any]] = []

    async def __aenter__(self) -> "FakeModerationClient":
        return self

    async def __aexit__(self, *args: object) -> bool:
        return False

    def stream(self, method: str, url: str, **kwargs: object) -> FakeModerationStream:
        self.streams.append({"method": method, "url": url, **kwargs})
        if self._transport_error is not None:
            raise self._transport_error
        return FakeModerationStream(self._response)


def moderation_body(flagged: bool, categories: dict[str, bool]) -> bytes:
    return json.dumps({"results": [{"flagged": flagged, "categories": categories}]}).encode()


def sse_events(body: str) -> list[tuple[str, dict[str, Any]]]:
    events: list[tuple[str, dict[str, Any]]] = []
    for block in body.strip().split("\n\n"):
        event = None
        data = None
        for line in block.splitlines():
            if line.startswith("event: "):
                event = line[len("event: "):]
            elif line.startswith("data: "):
                data = json.loads(line[len("data: "):])
        if event is not None and data is not None:
            events.append((event, data))
    return events


class KeywordGateTest(unittest.IsolatedAsyncioTestCase):

    async def test_blocked_term_match_is_case_insensitive_and_offline(self):
        factory = MagicMock()
        with patch.object(gate.httpx, "AsyncClient", factory):
            with self.assertRaises(gate.AgentRejected) as raised:
                await gate.check_request("Draw a FORBIDDEN harbour",
                                         moderation_settings(**TERM_SETTINGS))

        self.assertEqual("AGENT_CONTENT_BLOCKED", raised.exception.code)
        self.assertEqual("agent content blocked", raised.exception.message)
        factory.assert_not_called()

    async def test_clean_prompt_passes_without_network(self):
        factory = MagicMock()
        with patch.object(gate.httpx, "AsyncClient", factory):
            await gate.check_request("draw a quiet harbour", Settings())
            await gate.check_request("draw a quiet harbour", Settings(**TERM_SETTINGS))

        factory.assert_not_called()


class ProviderGateTest(unittest.IsolatedAsyncioTestCase):

    async def test_flagged_prompt_is_blocked_with_request_shape_and_bounded_timeout(self):
        fake = FakeModerationClient(
            FakeModerationResponse([moderation_body(True, {"violence": True, "hate": False})])
        )
        factory = MagicMock(return_value=fake)
        with patch.object(gate.httpx, "AsyncClient", factory):
            with self.assertLogs("moderation.gate", level="INFO") as logs:
                with self.assertRaises(gate.AgentRejected) as raised:
                    await gate.check_request("secret harbour prompt", moderation_settings())

        self.assertEqual("AGENT_CONTENT_BLOCKED", raised.exception.code)
        request = fake.streams[0]
        self.assertEqual("POST", request["method"])
        self.assertEqual("https://moderation.test/v1/moderations", request["url"])
        self.assertEqual({"Authorization": "Bearer secret-key"}, request["headers"])
        self.assertEqual({"model": "omni-moderation-latest", "input": "secret harbour prompt"},
                         request["json"])
        self.assertEqual(5.0, factory.call_args.kwargs["timeout"])
        self.assertIn("categories=violence", logs.output[0])
        self.assertTrue(all("harbour" not in line for line in logs.output))

    async def test_clean_prompt_passes_the_provider_check(self):
        fake = FakeModerationClient(
            FakeModerationResponse([moderation_body(False, {"violence": False})])
        )
        with patch.object(gate.httpx, "AsyncClient", MagicMock(return_value=fake)):
            await gate.check_request("draw a quiet harbour", moderation_settings())

        self.assertEqual(1, len(fake.streams))

    async def test_transport_error_fails_closed_without_leaking_prompt(self):
        fake = FakeModerationClient(transport_error=httpx.ConnectError("connection refused"))
        with patch.object(gate.httpx, "AsyncClient", MagicMock(return_value=fake)):
            with self.assertLogs("moderation.gate", level="WARNING") as logs:
                with self.assertRaises(gate.AgentRejected) as raised:
                    await gate.check_request("secret harbour prompt", moderation_settings())

        self.assertEqual("AGENT_MODERATION_UNAVAILABLE", raised.exception.code)
        self.assertEqual(1, len(logs.records))
        self.assertTrue(all("harbour" not in line for line in logs.output))
        self.assertTrue(all("connection refused" not in line for line in logs.output))

    async def test_http_error_fails_closed_without_leaking_provider_message(self):
        status_error = httpx.HTTPStatusError(
            "provider exploded on harbour",
            request=httpx.Request("POST", "https://moderation.test/v1/moderations"),
            response=httpx.Response(503),
        )
        fake = FakeModerationClient(FakeModerationResponse([b"{}"], status_error=status_error))
        with patch.object(gate.httpx, "AsyncClient", MagicMock(return_value=fake)):
            with self.assertLogs("moderation.gate", level="WARNING") as logs:
                with self.assertRaises(gate.AgentRejected) as raised:
                    await gate.check_request("secret harbour prompt", moderation_settings())

        self.assertEqual("AGENT_MODERATION_UNAVAILABLE", raised.exception.code)
        self.assertEqual(1, len(logs.records))
        self.assertTrue(all("harbour" not in line for line in logs.output))

    async def test_malformed_body_fails_closed(self):
        fake = FakeModerationClient(FakeModerationResponse([b'{"results": [{"flagged": tr']))
        with patch.object(gate.httpx, "AsyncClient", MagicMock(return_value=fake)):
            with self.assertLogs("moderation.gate", level="WARNING") as logs:
                with self.assertRaises(gate.AgentRejected) as raised:
                    await gate.check_request("secret harbour prompt", moderation_settings())

        self.assertEqual("AGENT_MODERATION_UNAVAILABLE", raised.exception.code)
        self.assertEqual(1, len(logs.records))
        self.assertTrue(all("results" not in line for line in logs.output))

    async def test_invalid_response_shape_fails_closed(self):
        malformed = json.dumps({"results": [{"flagged": "yes", "categories": {}}]}).encode()
        fake = FakeModerationClient(FakeModerationResponse([malformed]))
        with patch.object(gate.httpx, "AsyncClient", MagicMock(return_value=fake)):
            with self.assertLogs("moderation.gate", level="WARNING"):
                with self.assertRaises(gate.AgentRejected) as raised:
                    await gate.check_request("secret harbour prompt", moderation_settings())

        self.assertEqual("AGENT_MODERATION_UNAVAILABLE", raised.exception.code)

    async def test_oversized_response_fails_closed(self):
        fake = FakeModerationClient(
            FakeModerationResponse([b"x" * (gate.MAX_RESPONSE_BYTES + 1)])
        )
        with patch.object(gate.httpx, "AsyncClient", MagicMock(return_value=fake)):
            with self.assertLogs("moderation.gate", level="WARNING"):
                with self.assertRaises(gate.AgentRejected) as raised:
                    await gate.check_request("secret harbour prompt", moderation_settings())

        self.assertEqual("AGENT_MODERATION_UNAVAILABLE", raised.exception.code)


class GraphGateTest(unittest.IsolatedAsyncioTestCase):

    async def test_blocked_prompt_stops_before_memory_and_inference(self):
        run = RunRequest(taskId=uuid.uuid4(), canvasId=uuid.uuid4(), canvasVersion=1, prompt=PROMPT)
        complete = AsyncMock()
        search = MagicMock()
        assemble = MagicMock()
        with patch.object(build, "complete", complete), \
                patch.object(build, "search", search), \
                patch.object(build, "assemble", assemble):
            with self.assertRaises(gate.AgentRejected) as raised:
                await build.run_task(run, Settings(**TERM_SETTINGS))

        self.assertEqual("AGENT_CONTENT_BLOCKED", raised.exception.code)
        complete.assert_not_called()
        search.assert_not_called()
        assemble.assert_not_called()


class RunEndpointGateTest(unittest.TestCase):

    def setUp(self) -> None:
        self.client = TestClient(main.app)
        self.payload = {
            "taskId": str(uuid.uuid4()),
            "canvasId": str(uuid.uuid4()),
            "canvasVersion": 1,
            "prompt": PROMPT,
        }

    def test_runs_returns_failed_content_blocked_without_operations(self):
        async def blocked_run(request, settings, is_cancelled=None, usage_sink=None):
            await build.run_task(request, Settings(**TERM_SETTINGS),
                                 is_cancelled=is_cancelled, usage_sink=usage_sink)

        complete = AsyncMock()
        with patch.object(main, "run_task", blocked_run), \
                patch.object(build, "complete", complete), \
                self.assertLogs("entry.main", level="INFO") as logs:
            response = self.client.post("/v1/runs", json=self.payload)

        self.assertEqual(200, response.status_code)
        body = response.json()
        self.assertEqual("FAILED", body["status"])
        self.assertEqual([], body["operations"])
        self.assertEqual("AGENT_CONTENT_BLOCKED", body["error"]["code"])
        self.assertNotIn("harbour", response.text)
        self.assertNotIn("forbidden", response.text.lower())
        self.assertTrue(all("harbour" not in line for line in logs.output))
        complete.assert_not_called()

    def test_run_stream_returns_failed_content_blocked_without_operations(self):
        async def blocked_run(request, settings, is_cancelled=None, on_delta=None, usage_sink=None):
            await build.run_task(request, Settings(**TERM_SETTINGS), is_cancelled=is_cancelled,
                                 on_delta=on_delta, usage_sink=usage_sink)

        complete = AsyncMock()
        with patch("entry.run_stream_routes.run_task", new=blocked_run), \
                patch.object(build, "complete", complete), \
                self.assertLogs("entry.run_stream_routes", level="INFO") as logs:
            response = self.client.post("/v1/runs/stream", json=self.payload)

        self.assertEqual(200, response.status_code)
        events = sse_events(response.text)
        self.assertEqual(["run.completed"], [name for name, _ in events])
        completed = events[0][1]
        self.assertEqual("FAILED", completed["status"])
        self.assertEqual([], completed["operations"])
        self.assertEqual("AGENT_CONTENT_BLOCKED", completed["error"]["code"])
        self.assertNotIn("harbour", response.text)
        self.assertNotIn("forbidden", response.text.lower())
        self.assertTrue(all("harbour" not in line for line in logs.output))
        complete.assert_not_called()


if __name__ == "__main__":
    unittest.main()
