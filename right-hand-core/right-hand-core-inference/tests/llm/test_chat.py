"""Contract checks for the OpenAI-compatible chat completion gateway."""

import asyncio
import json
import unittest
from unittest.mock import patch

import httpx

from config.settings import Settings
from llm.chat import (
    InferenceNotConfigured,
    InferenceProtocolError,
    complete_chat,
    stream_chat,
)


def inference_settings(**overrides) -> Settings:
    values = {
        "inference_base_url": "http://inference.test/v1/",
        "inference_api_key": "secret-key",
    }
    values.update(overrides)
    return Settings(**values)


def mock_client(handler, captured: dict | None = None):
    real_client = httpx.AsyncClient

    def factory(**kwargs):
        if captured is not None:
            captured["timeout"] = kwargs.get("timeout")
        return real_client(transport=httpx.MockTransport(handler), timeout=kwargs.get("timeout"))

    return patch("llm.chat.httpx.AsyncClient", factory)


def text_response(content: str, *, usage: dict | None = None) -> httpx.Response:
    body: dict = {"choices": [{"message": {"content": content}}]}
    if usage is not None:
        body["usage"] = usage
    return httpx.Response(200, json=body)


def sse_body(*chunks) -> bytes:
    return b"".join(f"data: {json.dumps(chunk)}\n\n".encode() for chunk in chunks)


class RequestContractTest(unittest.TestCase):
    def test_posts_to_the_configured_endpoint_with_bearer_auth_and_configured_timeout(self):
        captured: dict = {}
        seen: dict = {}

        def handler(request: httpx.Request) -> httpx.Response:
            seen["url"] = str(request.url)
            seen["authorization"] = request.headers["authorization"]
            seen["method"] = request.method
            return text_response("ok")

        with mock_client(handler, captured):
            asyncio.run(
                complete_chat(
                    [{"role": "user", "content": "hi"}],
                    inference_settings(request_timeout_seconds=7.5),
                )
            )

        self.assertEqual(seen["method"], "POST")
        self.assertEqual(seen["url"], "http://inference.test/v1/chat/completions")
        self.assertEqual(seen["authorization"], "Bearer secret-key")
        self.assertEqual(captured["timeout"], 7.5)

    def test_serializes_model_messages_and_omits_absent_tools(self):
        seen: dict = {}

        def handler(request: httpx.Request) -> httpx.Response:
            seen["body"] = json.loads(request.content)
            return text_response("ok")

        messages = [{"role": "system", "content": "be brief"}, {"role": "user", "content": "hi"}]
        with mock_client(handler):
            asyncio.run(complete_chat(messages, inference_settings(inference_model="custom-model")))

        self.assertEqual(seen["body"]["model"], "custom-model")
        self.assertEqual(seen["body"]["messages"], messages)
        self.assertNotIn("tools", seen["body"])
        self.assertNotIn("stream", seen["body"])

    def test_serializes_declared_tools(self):
        seen: dict = {}

        def handler(request: httpx.Request) -> httpx.Response:
            seen["body"] = json.loads(request.content)
            return text_response("ok")

        tool = {"type": "function", "function": {"name": "probe", "parameters": {"type": "object"}}}
        with mock_client(handler):
            asyncio.run(
                complete_chat([{"role": "user", "content": "hi"}], inference_settings(), tools=[tool])
            )

        self.assertEqual(seen["body"]["tools"], [tool])


class HttpFailureTest(unittest.TestCase):
    def test_client_error_status_raises_http_status_error_without_retry(self):
        attempts: list[int] = []

        def handler(request: httpx.Request) -> httpx.Response:
            attempts.append(1)
            return httpx.Response(400, json={"error": {"message": "bad request"}})

        with mock_client(handler):
            with self.assertRaises(httpx.HTTPStatusError) as raised:
                asyncio.run(complete_chat([{"role": "user", "content": "hi"}], inference_settings()))

        self.assertEqual(raised.exception.response.status_code, 400)
        self.assertEqual(len(attempts), 1)

    def test_server_error_status_raises_http_status_error_without_retry(self):
        attempts: list[int] = []

        def handler(request: httpx.Request) -> httpx.Response:
            attempts.append(1)
            return httpx.Response(503, text="upstream unavailable")

        with mock_client(handler):
            with self.assertRaises(httpx.HTTPStatusError) as raised:
                asyncio.run(complete_chat([{"role": "user", "content": "hi"}], inference_settings()))

        self.assertEqual(raised.exception.response.status_code, 503)
        self.assertEqual(len(attempts), 1)

    def test_timeout_propagates_without_retry(self):
        attempts: list[int] = []

        def handler(request: httpx.Request) -> httpx.Response:
            attempts.append(1)
            raise httpx.ReadTimeout("read timed out", request=request)

        with mock_client(handler):
            with self.assertRaises(httpx.TimeoutException):
                asyncio.run(complete_chat([{"role": "user", "content": "hi"}], inference_settings()))

        self.assertEqual(len(attempts), 1)


class ResponseParsingTest(unittest.TestCase):
    def test_rejects_non_json_body(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, text="<html>gateway error</html>")

        with mock_client(handler):
            with self.assertRaises(InferenceProtocolError) as raised:
                asyncio.run(complete_chat([{"role": "user", "content": "hi"}], inference_settings()))

        self.assertEqual(str(raised.exception), "inference_invalid_json")

    def test_rejects_json_body_that_is_not_an_object(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, json=["not", "an", "object"])

        with mock_client(handler):
            with self.assertRaises(InferenceProtocolError) as raised:
                asyncio.run(complete_chat([{"role": "user", "content": "hi"}], inference_settings()))

        self.assertEqual(str(raised.exception), "inference_invalid_json: not an object")

    def test_rejects_response_without_choices(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, json={"choices": []})

        with mock_client(handler):
            with self.assertRaises(InferenceProtocolError) as raised:
                asyncio.run(complete_chat([{"role": "user", "content": "hi"}], inference_settings()))

        self.assertEqual(str(raised.exception), "inference_invalid_response: choices")

    def test_rejects_non_string_message_content(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, json={"choices": [{"message": {"content": 7}}]})

        with mock_client(handler):
            with self.assertRaises(InferenceProtocolError) as raised:
                asyncio.run(complete_chat([{"role": "user", "content": "hi"}], inference_settings()))

        self.assertEqual(str(raised.exception), "inference_invalid_response: content")

    def test_returns_text_and_usage(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return text_response("answer", usage={"prompt_tokens": 11, "completion_tokens": 4})

        with mock_client(handler):
            completion = asyncio.run(
                complete_chat([{"role": "user", "content": "hi"}], inference_settings())
            )

        self.assertEqual(completion.content, "answer")
        self.assertEqual(completion.tool_calls, ())
        self.assertEqual((completion.prompt_tokens, completion.completion_tokens), (11, 4))

    def test_defaults_missing_usage_to_zero(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return text_response("answer")

        with mock_client(handler):
            completion = asyncio.run(
                complete_chat([{"role": "user", "content": "hi"}], inference_settings())
            )

        self.assertEqual((completion.prompt_tokens, completion.completion_tokens), (0, 0))


class ToolCallParsingTest(unittest.TestCase):
    def test_normalizes_mapping_arguments_into_sorted_json(self):
        def handler(request: httpx.Request) -> httpx.Response:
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
                                        "function": {
                                            "name": " probe ",
                                            "arguments": {"value": 7, "name": "x"},
                                        },
                                    }
                                ],
                            }
                        }
                    ]
                },
            )

        with mock_client(handler):
            completion = asyncio.run(
                complete_chat([{"role": "user", "content": "hi"}], inference_settings())
            )

        self.assertEqual(len(completion.tool_calls), 1)
        call = completion.tool_calls[0]
        self.assertEqual((call.call_id, call.name), ("call-1", "probe"))
        self.assertEqual(call.arguments, '{"name": "x", "value": 7}')

    def test_assigns_generated_ids_when_the_provider_omits_them(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(
                200,
                json={
                    "choices": [
                        {
                            "message": {
                                "content": "",
                                "tool_calls": [
                                    {"function": {"name": "probe", "arguments": "{}"}},
                                    {"id": " ", "function": {"name": "probe", "arguments": None}},
                                ],
                            }
                        }
                    ]
                },
            )

        with mock_client(handler):
            completion = asyncio.run(
                complete_chat([{"role": "user", "content": "hi"}], inference_settings())
            )

        self.assertEqual([call.call_id for call in completion.tool_calls], ["call_0", "call_1"])
        self.assertEqual(completion.tool_calls[1].arguments, "{}")

    def test_rejects_tool_call_without_a_name(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(
                200,
                json={
                    "choices": [
                        {"message": {"content": "", "tool_calls": [{"id": "c", "function": {"arguments": "{}"}}]}}
                    ]
                },
            )

        with mock_client(handler):
            with self.assertRaises(InferenceProtocolError) as raised:
                asyncio.run(complete_chat([{"role": "user", "content": "hi"}], inference_settings()))

        self.assertEqual(str(raised.exception), "inference_invalid_response: tool_call name")


class ConfigurationTest(unittest.TestCase):
    def test_requires_both_base_url_and_api_key(self):
        with self.assertRaises(InferenceNotConfigured):
            asyncio.run(complete_chat([{"role": "user", "content": "hi"}], Settings()))

    def test_requires_api_key_even_when_the_base_url_is_set(self):
        settings = Settings(inference_base_url="http://inference.test/v1")

        with self.assertRaises(InferenceNotConfigured):
            asyncio.run(complete_chat([{"role": "user", "content": "hi"}], settings))


class StreamChatTest(unittest.TestCase):
    def test_requests_usage_in_stream_options_and_accumulates_text(self):
        seen: dict = {}
        content = sse_body(
            {"choices": [{"delta": {"content": "Hel"}}]},
            {"choices": [{"delta": {"content": "lo"}}]},
            {"usage": {"prompt_tokens": 5, "completion_tokens": 6}, "choices": []},
        )

        def handler(request: httpx.Request) -> httpx.Response:
            seen["body"] = json.loads(request.content)
            return httpx.Response(200, content=content)

        received: list[str] = []

        async def on_text(delta: str) -> None:
            received.append(delta)

        with mock_client(handler):
            completion = asyncio.run(
                stream_chat([{"role": "user", "content": "go"}], inference_settings(), on_text=on_text)
            )

        self.assertTrue(seen["body"]["stream"])
        self.assertEqual(seen["body"]["stream_options"], {"include_usage": True})
        self.assertEqual(received, ["Hel", "lo"])
        self.assertEqual(completion.content, "Hello")
        self.assertEqual((completion.prompt_tokens, completion.completion_tokens), (5, 6))

    def test_stops_at_done_and_ignores_non_data_lines(self):
        content = b"event: message\n\n" + sse_body({"choices": [{"delta": {"content": "kept"}}]})
        content += b"data: [DONE]\n\n" + sse_body({"choices": [{"delta": {"content": "ignored"}}]})

        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, content=content)

        with mock_client(handler):
            completion = asyncio.run(
                stream_chat([{"role": "user", "content": "go"}], inference_settings())
            )

        self.assertEqual(completion.content, "kept")

    def test_defaults_usage_to_zero_without_a_usage_chunk(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, content=sse_body({"choices": [{"delta": {"content": "hi"}}]}))

        with mock_client(handler):
            completion = asyncio.run(
                stream_chat([{"role": "user", "content": "go"}], inference_settings())
            )

        self.assertEqual((completion.prompt_tokens, completion.completion_tokens), (0, 0))

    def test_merges_fragmented_tool_call_deltas(self):
        content = sse_body(
            {
                "choices": [
                    {
                        "delta": {
                            "tool_calls": [
                                {"index": 0, "id": "call-9", "function": {"name": "probe", "arguments": '{"value":'}}
                            ]
                        }
                    }
                ]
            },
            {"choices": [{"delta": {"tool_calls": [{"index": 0, "function": {"arguments": " 7}"}}]}}]},
        )

        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, content=content)

        with mock_client(handler):
            completion = asyncio.run(
                stream_chat([{"role": "user", "content": "go"}], inference_settings())
            )

        self.assertEqual(
            [(call.call_id, call.name, call.arguments) for call in completion.tool_calls],
            [("call-9", "probe", '{"value": 7}')],
        )

    def test_rejects_malformed_delta_content(self):
        content = sse_body({"choices": [{"delta": {"content": 5}}]})

        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, content=content)

        with mock_client(handler):
            with self.assertRaises(InferenceProtocolError) as raised:
                asyncio.run(stream_chat([{"role": "user", "content": "go"}], inference_settings()))

        self.assertEqual(str(raised.exception), "inference_invalid_response: delta")

    def test_rejects_tool_call_fragment_without_a_name(self):
        content = sse_body(
            {"choices": [{"delta": {"tool_calls": [{"index": 0, "function": {"arguments": "{}"}}]}}]}
        )

        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, content=content)

        with mock_client(handler):
            with self.assertRaises(InferenceProtocolError) as raised:
                asyncio.run(stream_chat([{"role": "user", "content": "go"}], inference_settings()))

        self.assertEqual(str(raised.exception), "inference_invalid_response: tool_call name")

    def test_error_status_raises_before_streaming(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(404, json={"error": {"message": "model not found"}})

        with mock_client(handler):
            with self.assertRaises(httpx.HTTPStatusError) as raised:
                asyncio.run(stream_chat([{"role": "user", "content": "go"}], inference_settings()))

        self.assertEqual(raised.exception.response.status_code, 404)


if __name__ == "__main__":
    unittest.main()
