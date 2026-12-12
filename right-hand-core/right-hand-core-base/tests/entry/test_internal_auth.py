"""Behavior checks for the internal token middleware on the AI plane."""

import unittest

from fastapi import FastAPI
from fastapi.responses import StreamingResponse
from fastapi.testclient import TestClient

from config.api import API_PREFIX
from config.settings import Settings
from entry.auth import INTERNAL_TOKEN_HEADER, install_internal_auth


class InternalAuthMiddlewareTest(unittest.TestCase):
    def client(self, token: str | None) -> TestClient:
        app = FastAPI()

        @app.get("/health")
        def health() -> dict[str, str]:
            return {"status": "ok"}

        @app.get(API_PREFIX + "/skills")
        def skills() -> dict[str, list[str]]:
            return {"skills": []}

        install_internal_auth(app, Settings(internal_token=token))
        client = TestClient(app)
        self.addCleanup(client.close)
        return client

    def test_business_routes_reject_calls_without_the_configured_token(self):
        response = self.client("internal-secret").get(API_PREFIX + "/skills")

        self.assertEqual(response.status_code, 401)
        self.assertEqual(response.json()["code"], "UNAUTHENTICATED")

    def test_business_routes_reject_a_mismatched_token(self):
        response = self.client("internal-secret").get(
            API_PREFIX + "/skills", headers={INTERNAL_TOKEN_HEADER: "other-secret"}
        )

        self.assertEqual(response.status_code, 401)

    def test_business_routes_accept_the_configured_token(self):
        response = self.client("internal-secret").get(
            API_PREFIX + "/skills", headers={INTERNAL_TOKEN_HEADER: "internal-secret"}
        )

        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.json(), {"skills": []})

    def test_health_and_documentation_paths_are_exempt(self):
        client = self.client("internal-secret")

        self.assertEqual(client.get("/health").status_code, 200)
        self.assertEqual(client.get("/docs").status_code, 200)
        self.assertEqual(client.get("/openapi.json").status_code, 200)

    def test_unconfigured_token_keeps_development_mode(self):
        response = self.client(None).get(API_PREFIX + "/skills")

        self.assertEqual(response.status_code, 200)

    def test_non_ascii_header_values_are_rejected(self):
        response = self.client("internal-secret").get(
            API_PREFIX + "/skills",
            headers={INTERNAL_TOKEN_HEADER.encode("ascii"): b"internal-secret\xf0"},
        )

        self.assertEqual(response.status_code, 401)

    def test_streaming_responses_keep_their_body(self):
        app = FastAPI()

        @app.get(API_PREFIX + "/stream")
        def stream():
            return StreamingResponse(iter([b"event: run.delta\n\n", b"event: run.completed\n\n"]))

        install_internal_auth(app, Settings(internal_token="internal-secret"))
        client = TestClient(app)
        self.addCleanup(client.close)

        response = client.get(API_PREFIX + "/stream", headers={INTERNAL_TOKEN_HEADER: "internal-secret"})

        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.text, "event: run.delta\n\nevent: run.completed\n\n")


if __name__ == "__main__":
    unittest.main()
