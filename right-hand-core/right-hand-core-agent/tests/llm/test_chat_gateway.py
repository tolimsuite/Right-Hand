"""Behavior checks for OpenAI-compatible tool calling in the chat gateway."""

import asyncio
import json
import unittest
from unittest.mock import patch

import httpx

from config.settings import Settings
from llm.chat import (
    ChatCompletion,
    InferenceNotConfigured,
    InferenceProtocolError,
    complete,
    complete_chat,
    stream_chat,
)


def inference_settings() -> Settings:
    return Settings(inference_base_url="http://inference.test/v1", inference_api_key="secret-key")


def mock_client(handler):
    real_client = httpx.AsyncClient

    def factory(**kwargs):
        return real_client(transport=httpx.MockTransport(handler), timeout=kwargs.get("timeout"))

    return patch("llm.chat.httpx.AsyncClient", factory)


def sse_response(*chunks: dict) -> httpx.Response:
    lines = "".join(f"data: {json.dumps(chunk)}\n\n" for chunk in chunks)
    return httpx.Response(200, content=(lines + "data: [DONE]\n\n").encode())


TOOL_SCHEMA = {
    "type": "function",
    "function": {
        "name": "probe",
        "description": "Echo a value.",
        "parameters": {"type": "object", "properties": {"value": {"type": "integer"}}},
    },
}


class CompleteChatTest(unittest.TestCase):
    def test_sends_tools_and_returns_tool_calls(self):
        captured = {}

        def handler(request: httpx.Request) -> httpx.Response:
            captured["body"] = json.loads(request.content)
            captured["authorization"] = request.headers["authorization"]
            return httpx.Response(
                200,
                json={
                    "choices": [
                        {
                            "message": {
                                "content": None,
                                "tool_calls": [
                                    {
                                        "id": "call-1",
                                        "type": "function",
                                        "function": {"name": "probe", "arguments": '{"value": 7}'},
                                    }
                                ],
                            }
                        }
                    ],
                    "usage": {"prompt_tokens": 11, "completion_tokens": 4},
                },
            )

        with mock_client(handler):
            completion = asyncio.run(
                complete_chat(
                    [{"role": "user", "content": "probe it"}],
                    inference_settings(),
                    tools=[TOOL_SCHEMA],
                )
            )
        self.assertEqual(captured["authorization"], "Bearer secret-key")
        self.assertEqual(captured["body"]["tools"], [TOOL_SCHEMA])
        self.assertEqual(captured["body"]["model"], "gpt-4o-mini")
        self.assertEqual(completion.content, "")
        self.assertEqual(
            [(call.call_id, call.name, call.arguments) for call in completion.tool_calls],
            [("call-1", "probe", '{"value": 7}')],
        )
        self.assertEqual((completion.prompt_tokens, completion.completion_tokens), (11, 4))

    def test_omits_tools_field_when_none_are_declared(self):
        captured = {}

        def handler(request: httpx.Request) -> httpx.Response:
            captured["body"] = json.loads(request.content)
            return httpx.Response(
                200, json={"choices": [{"message": {"content": "plain answer"}}]}
            )

        with mock_client(handler):
            completion = asyncio.run(complete_chat([{"role": "user", "content": "hi"}], inference_settings()))
        self.assertNotIn("tools", captured["body"])
        self.assertEqual(completion.content, "plain answer")
        self.assertEqual(completion.tool_calls, ())

    def test_rejects_response_without_choices(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, json={"choices": []})

        with mock_client(handler):
            with self.assertRaises(InferenceProtocolError):
                asyncio.run(complete_chat([{"role": "user", "content": "hi"}], inference_settings()))

    def test_requires_configured_endpoint(self):
        with self.assertRaises(InferenceNotConfigured):
            asyncio.run(complete_chat([{"role": "user", "content": "hi"}], Settings()))


class StreamChatTest(unittest.TestCase):
    def test_accumulates_text_and_tool_call_fragments(self):
        captured = {}

        def handler(request: httpx.Request) -> httpx.Response:
            captured["body"] = json.loads(request.content)
            return sse_response(
                {"choices": [{"delta": {"content": "Hel"}}]},
                {"choices": [{"delta": {"content": "lo"}}]},
                {
                    "choices": [
                        {
                            "delta": {
                                "tool_calls": [
                                    {
                                        "index": 0,
                                        "id": "call-9",
                                        "function": {"name": "probe", "arguments": '{"value":'},
                                    }
                                ]
                            }
                        }
                    ]
                },
                {"choices": [{"delta": {"tool_calls": [{"index": 0, "function": {"arguments": " 7}"}}]}}]},
                {"usage": {"prompt_tokens": 5, "completion_tokens": 6}},
            )

        seen: list[str] = []

        async def on_text(delta: str) -> None:
            seen.append(delta)

        with mock_client(handler):
            completion = asyncio.run(
                stream_chat(
                    [{"role": "user", "content": "go"}],
                    inference_settings(),
                    tools=[TOOL_SCHEMA],
                    on_text=on_text,
                )
            )
        self.assertTrue(captured["body"]["stream"])
        self.assertEqual(captured["body"]["stream_options"], {"include_usage": True})
        self.assertEqual(captured["body"]["tools"], [TOOL_SCHEMA])
        self.assertEqual(seen, ["Hel", "lo"])
        self.assertEqual(completion.content, "Hello")
        self.assertEqual(
            [(call.call_id, call.name, call.arguments) for call in completion.tool_calls],
            [("call-9", "probe", '{"value": 7}')],
        )
        self.assertEqual((completion.prompt_tokens, completion.completion_tokens), (5, 6))

    def test_assigns_ids_to_calls_without_provider_id(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return sse_response(
                {"choices": [{"delta": {"tool_calls": [{"index": 0, "function": {"name": "probe"}}]}}]},
            )

        with mock_client(handler):
            completion = asyncio.run(
                stream_chat([{"role": "user", "content": "go"}], inference_settings())
            )
        self.assertEqual(completion.tool_calls[0].call_id, "call_0")
        self.assertEqual(completion.tool_calls[0].arguments, "{}")


class CompleteCompatibilityTest(unittest.TestCase):
    def test_complete_returns_text_and_usage(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(
                200,
                json={
                    "choices": [{"message": {"content": "answer text"}}],
                    "usage": {"prompt_tokens": 3, "completion_tokens": 2},
                },
            )

        with mock_client(handler):
            text, prompt_tokens, completion_tokens = asyncio.run(
                complete("question", inference_settings())
            )
        self.assertEqual((text, prompt_tokens, completion_tokens), ("answer text", 3, 2))
