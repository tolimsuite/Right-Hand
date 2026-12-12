"""Contract checks for the OpenAI-compatible image generation gateway."""

import asyncio
import json
import unittest
from unittest.mock import patch

import httpx

from config.settings import Settings
from image.gateway import GeneratedImage, generate_image


def image_settings(**overrides) -> Settings:
    values = {
        "image_base_url": "http://image.test/v1/",
        "image_api_key": "image-key",
    }
    values.update(overrides)
    return Settings(**values)


def mock_client(handler):
    real_client = httpx.AsyncClient

    def factory(**kwargs):
        return real_client(transport=httpx.MockTransport(handler), timeout=kwargs.get("timeout"))

    return patch("image.gateway.httpx.AsyncClient", factory)


class RequestContractTest(unittest.TestCase):
    def test_posts_the_prompt_and_requests_base64_output(self):
        seen: dict = {}

        def handler(request: httpx.Request) -> httpx.Response:
            seen["url"] = str(request.url)
            seen["authorization"] = request.headers["authorization"]
            seen["body"] = json.loads(request.content)
            return httpx.Response(200, json={"data": [{"b64_json": "aGVsbG8="}]})

        with mock_client(handler):
            images = asyncio.run(
                generate_image(
                    "a warm gradient", size="512x512", n=2, settings=image_settings(image_model="image-x")
                )
            )

        self.assertEqual(seen["url"], "http://image.test/v1/images/generations")
        self.assertEqual(seen["authorization"], "Bearer image-key")
        self.assertEqual(
            seen["body"],
            {
                "model": "image-x",
                "prompt": "a warm gradient",
                "size": "512x512",
                "n": 2,
                "response_format": "b64_json",
            },
        )
        self.assertEqual(images, [GeneratedImage("aGVsbG8=", "image/png", is_base64=True)])

    def test_rejects_a_non_positive_image_count_without_calling_the_api(self):
        def factory(**kwargs):
            raise AssertionError("the image API must not be called for an invalid count")

        with patch("image.gateway.httpx.AsyncClient", factory):
            with self.assertRaises(ValueError) as raised:
                asyncio.run(generate_image("prompt", n=0, settings=image_settings()))

        self.assertEqual(str(raised.exception), "invalid_image_request")


class HttpFailureTest(unittest.TestCase):
    def test_client_error_status_raises_http_status_error(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(400, json={"error": {"message": "content policy"}})

        with mock_client(handler):
            with self.assertRaises(httpx.HTTPStatusError) as raised:
                asyncio.run(generate_image("prompt", settings=image_settings()))

        self.assertEqual(raised.exception.response.status_code, 400)

    def test_server_error_status_raises_http_status_error(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(500, text="boom")

        with mock_client(handler):
            with self.assertRaises(httpx.HTTPStatusError) as raised:
                asyncio.run(generate_image("prompt", settings=image_settings()))

        self.assertEqual(raised.exception.response.status_code, 500)

    def test_timeout_propagates_without_retry(self):
        attempts: list[int] = []

        def handler(request: httpx.Request) -> httpx.Response:
            attempts.append(1)
            raise httpx.ReadTimeout("read timed out", request=request)

        with mock_client(handler):
            with self.assertRaises(httpx.TimeoutException):
                asyncio.run(generate_image("prompt", settings=image_settings()))

        self.assertEqual(len(attempts), 1)

    def test_missing_configuration_raises_runtime_error(self):
        with self.assertRaises(RuntimeError) as raised:
            asyncio.run(generate_image("prompt", settings=Settings()))

        self.assertEqual(str(raised.exception), "inference_not_configured")

    def test_non_json_body_raises_invalid_image_response(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, text="<html>proxy error</html>")

        with mock_client(handler):
            with self.assertRaises(RuntimeError) as raised:
                asyncio.run(generate_image("prompt", settings=image_settings()))

        self.assertEqual(str(raised.exception), "invalid_image_response")


class ResponseParsingTest(unittest.TestCase):
    def test_parses_remote_urls_with_an_explicit_mime_type(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(
                200,
                json={"data": [{"url": "https://assets.test/1.webp", "mime_type": "image/webp"}]},
            )

        with mock_client(handler):
            images = asyncio.run(generate_image("prompt", settings=image_settings()))

        self.assertEqual(images, [GeneratedImage("https://assets.test/1.webp", "image/webp", is_base64=False)])

    def test_keeps_the_provider_order_of_mixed_results(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(
                200,
                json={"data": [{"b64_json": "Zmlyc3Q="}, {"url": "https://assets.test/second.png"}]},
            )

        with mock_client(handler):
            images = asyncio.run(generate_image("prompt", n=2, settings=image_settings()))

        self.assertEqual(
            images,
            [
                GeneratedImage("Zmlyc3Q=", "image/png", is_base64=True),
                GeneratedImage("https://assets.test/second.png", "image/png", is_base64=False),
            ],
        )

    def test_rejects_an_empty_data_array(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, json={"data": []})

        with mock_client(handler):
            with self.assertRaises(RuntimeError) as raised:
                asyncio.run(generate_image("prompt", settings=image_settings()))

        self.assertEqual(str(raised.exception), "invalid_image_response")

    def test_rejects_an_item_without_an_image_payload(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, json={"data": [{"revised_prompt": "ignored"}]})

        with mock_client(handler):
            with self.assertRaises(RuntimeError) as raised:
                asyncio.run(generate_image("prompt", settings=image_settings()))

        self.assertEqual(str(raised.exception), "invalid_image_response")

    def test_rejects_a_body_without_a_data_array(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, json={"images": []})

        with mock_client(handler):
            with self.assertRaises(RuntimeError) as raised:
                asyncio.run(generate_image("prompt", settings=image_settings()))

        self.assertEqual(str(raised.exception), "invalid_image_response")


if __name__ == "__main__":
    unittest.main()
