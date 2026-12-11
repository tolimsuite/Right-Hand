"""Behavior checks for the OpenAI-compatible streaming chat gateway."""

import json
import unittest
from unittest.mock import patch

from config.settings import Settings
from llm import chat


class FakeResponse:

    def __init__(self, lines: list[str]) -> None:
        self._lines = lines

    def raise_for_status(self) -> None:
        return None

    async def aiter_lines(self):
        for line in self._lines:
            yield line


class FakeStream:

    def __init__(self, lines: list[str]) -> None:
        self._lines = lines

    async def __aenter__(self) -> FakeResponse:
        return FakeResponse(self._lines)

    async def __aexit__(self, *args: object) -> bool:
        return False


class FakeClient:

    def __init__(self, lines: list[str]) -> None:
        self._lines = lines

    async def __aenter__(self) -> "FakeClient":
        return self

    async def __aexit__(self, *args: object) -> bool:
        return False

    def stream(self, method: str, url: str, headers: dict[str, str], **kwargs: object) -> FakeStream:
        return FakeStream(self._lines)


class StreamCompleteTest(unittest.IsolatedAsyncioTestCase):

    async def test_accumulates_deltas_and_reports_usage(self) -> None:
        lines = [
            ": keepalive",
            "data: " + json.dumps({"choices": [{"delta": {"content": "Hel"}}]}),
            "data: " + json.dumps({"choices": [{"delta": {"content": "lo"}}],
                                   "usage": {"prompt_tokens": 3, "completion_tokens": 2}}),
            "data: [DONE]",
        ]
        received: list[str] = []

        async def on_delta(delta: str) -> None:
            received.append(delta)

        settings = Settings(inference_base_url="http://llm.test", inference_api_key="key")
        with patch.object(chat.httpx, "AsyncClient", return_value=FakeClient(lines)):
            text, prompt_tokens, completion_tokens = await chat.stream_complete(
                "hello", settings, on_delta)

        self.assertEqual("Hello", text)
        self.assertEqual(["Hel", "lo"], received)
        self.assertEqual(3, prompt_tokens)
        self.assertEqual(2, completion_tokens)
