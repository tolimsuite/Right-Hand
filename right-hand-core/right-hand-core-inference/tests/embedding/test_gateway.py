"""Contract checks for the OpenAI-compatible embedding gateway."""

import asyncio
import json
import unittest
from unittest.mock import patch

import httpx

from config.settings import Settings
from embedding.gateway import embed


def embedding_settings(**overrides) -> Settings:
    values = {
        "embedding_base_url": "http://embedding.test/v1/",
        "embedding_api_key": "embedding-key",
    }
    values.update(overrides)
    return Settings(**values)


def mock_client(handler, captured: dict | None = None):
    real_client = httpx.AsyncClient

    def factory(**kwargs):
        if captured is not None:
            captured["timeout"] = kwargs.get("timeout")
        return real_client(transport=httpx.MockTransport(handler), timeout=kwargs.get("timeout"))

    return patch("embedding.gateway.httpx.AsyncClient", factory)


def embedding_response(*vectors: list[float]) -> httpx.Response:
    return httpx.Response(
        200,
        json={"data": [{"index": index, "embedding": vector} for index, vector in enumerate(vectors)]},
    )


class RequestContractTest(unittest.TestCase):
    def test_posts_the_configured_model_and_input_with_bearer_auth(self):
        captured: dict = {}
        seen: dict = {}

        def handler(request: httpx.Request) -> httpx.Response:
            seen["url"] = str(request.url)
            seen["authorization"] = request.headers["authorization"]
            seen["body"] = json.loads(request.content)
            return embedding_response([0.5, 1.0])

        with mock_client(handler, captured):
            vectors = asyncio.run(
                embed(["alpha"], "custom-embedding", embedding_settings(request_timeout_seconds=3.5))
            )

        self.assertEqual(seen["url"], "http://embedding.test/v1/embeddings")
        self.assertEqual(seen["authorization"], "Bearer embedding-key")
        self.assertEqual(
            seen["body"], {"model": "custom-embedding", "input": ["alpha"], "encoding_format": "float"}
        )
        self.assertEqual(captured["timeout"], 3.5)
        self.assertEqual(vectors, [[0.5, 1.0]])

    def test_empty_input_returns_no_vectors_without_calling_the_api(self):
        def factory(**kwargs):
            raise AssertionError("the embedding API must not be called for empty input")

        with patch("embedding.gateway.httpx.AsyncClient", factory):
            vectors = asyncio.run(embed([], "model", Settings()))

        self.assertEqual(vectors, [])


class HttpFailureTest(unittest.TestCase):
    def test_client_error_status_raises_http_status_error(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(400, json={"error": {"message": "invalid model"}})

        with mock_client(handler):
            with self.assertRaises(httpx.HTTPStatusError) as raised:
                asyncio.run(embed(["alpha"], "model", embedding_settings()))

        self.assertEqual(raised.exception.response.status_code, 400)

    def test_server_error_status_raises_http_status_error(self):
        attempts: list[int] = []

        def handler(request: httpx.Request) -> httpx.Response:
            attempts.append(1)
            return httpx.Response(500, text="boom")

        with mock_client(handler):
            with self.assertRaises(httpx.HTTPStatusError) as raised:
                asyncio.run(embed(["alpha"], "model", embedding_settings()))

        self.assertEqual(raised.exception.response.status_code, 500)
        self.assertEqual(len(attempts), 1)

    def test_timeout_propagates_without_retry(self):
        attempts: list[int] = []

        def handler(request: httpx.Request) -> httpx.Response:
            attempts.append(1)
            raise httpx.ReadTimeout("read timed out", request=request)

        with mock_client(handler):
            with self.assertRaises(httpx.TimeoutException):
                asyncio.run(embed(["alpha"], "model", embedding_settings()))

        self.assertEqual(len(attempts), 1)

    def test_missing_configuration_raises_runtime_error(self):
        with self.assertRaises(RuntimeError) as raised:
            asyncio.run(embed(["alpha"], "model", Settings()))

        self.assertEqual(str(raised.exception), "inference_not_configured")

    def test_non_json_body_raises_invalid_embedding_response(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, text="<html>proxy error</html>")

        with mock_client(handler):
            with self.assertRaises(RuntimeError) as raised:
                asyncio.run(embed(["alpha"], "model", embedding_settings()))

        self.assertEqual(str(raised.exception), "invalid_embedding_response")


class ResponseParsingTest(unittest.TestCase):
    def test_reorders_vectors_by_reported_index(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(
                200,
                json={
                    "data": [
                        {"index": 1, "embedding": [2.0]},
                        {"index": 0, "embedding": [1.0]},
                    ]
                },
            )

        with mock_client(handler):
            vectors = asyncio.run(embed(["first", "second"], "model", embedding_settings()))

        self.assertEqual(vectors, [[1.0], [2.0]])

    def test_rejects_a_vector_count_mismatch(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return embedding_response([0.1])

        with mock_client(handler):
            with self.assertRaises(RuntimeError) as raised:
                asyncio.run(embed(["first", "second"], "model", embedding_settings()))

        self.assertEqual(str(raised.exception), "invalid_embedding_response")

    def test_rejects_duplicate_indices(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(
                200,
                json={"data": [{"index": 0, "embedding": [1.0]}, {"index": 0, "embedding": [2.0]}]},
            )

        with mock_client(handler):
            with self.assertRaises(RuntimeError) as raised:
                asyncio.run(embed(["first", "second"], "model", embedding_settings()))

        self.assertEqual(str(raised.exception), "invalid_embedding_response")

    def test_rejects_an_out_of_range_index(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, json={"data": [{"index": 3, "embedding": [1.0]}]})

        with mock_client(handler):
            with self.assertRaises(RuntimeError) as raised:
                asyncio.run(embed(["first"], "model", embedding_settings()))

        self.assertEqual(str(raised.exception), "invalid_embedding_response")

    def test_rejects_boolean_vector_components(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return embedding_response([True])

        with mock_client(handler):
            with self.assertRaises(RuntimeError) as raised:
                asyncio.run(embed(["first"], "model", embedding_settings()))

        self.assertEqual(str(raised.exception), "invalid_embedding_response")

    def test_rejects_non_numeric_vector_components(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return embedding_response(["0.1"])

        with mock_client(handler):
            with self.assertRaises(RuntimeError) as raised:
                asyncio.run(embed(["first"], "model", embedding_settings()))

        self.assertEqual(str(raised.exception), "invalid_embedding_response")

    def test_rejects_an_empty_vector(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return embedding_response([])

        with mock_client(handler):
            with self.assertRaises(RuntimeError) as raised:
                asyncio.run(embed(["first"], "model", embedding_settings()))

        self.assertEqual(str(raised.exception), "invalid_embedding_response")

    def test_rejects_a_missing_data_array(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, json={"vectors": []})

        with mock_client(handler):
            with self.assertRaises(RuntimeError) as raised:
                asyncio.run(embed(["first"], "model", embedding_settings()))

        self.assertEqual(str(raised.exception), "invalid_embedding_response")

    def test_integer_components_are_returned_as_floats(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return embedding_response([1, 2])

        with mock_client(handler):
            vectors = asyncio.run(embed(["first"], "model", embedding_settings()))

        self.assertEqual(vectors, [[1.0, 2.0]])


if __name__ == "__main__":
    unittest.main()
