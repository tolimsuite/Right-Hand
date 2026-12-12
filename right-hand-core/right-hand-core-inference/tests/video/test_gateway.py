"""Contract checks for the asynchronous video generation gateway."""

import asyncio
import json
import unittest
from unittest.mock import patch

import httpx

from config.settings import Settings
from video.gateway import VideoResult, poll_video, submit_video


def video_settings(**overrides) -> Settings:
    values = {
        "inference_base_url": "http://video.test",
        "inference_api_key": "video-key",
    }
    values.update(overrides)
    return Settings(**values)


def mock_client(handler):
    real_client = httpx.AsyncClient

    def factory(**kwargs):
        return real_client(transport=httpx.MockTransport(handler), timeout=kwargs.get("timeout"))

    return patch("video.gateway.httpx.AsyncClient", factory)


class SubmitVideoTest(unittest.TestCase):
    def test_posts_the_job_and_returns_the_task_id(self):
        seen: dict = {}

        def handler(request: httpx.Request) -> httpx.Response:
            seen["url"] = str(request.url)
            seen["authorization"] = request.headers["authorization"]
            seen["body"] = json.loads(request.content)
            return httpx.Response(200, json={"id": "task-1"})

        with mock_client(handler):
            task_id = asyncio.run(submit_video("a sunrise", 8, video_settings(video_model="video-x")))

        self.assertEqual(task_id, "task-1")
        self.assertEqual(seen["url"], "http://video.test/tasks/video")
        self.assertEqual(seen["authorization"], "Bearer video-key")
        self.assertEqual(seen["body"], {"model": "video-x", "prompt": "a sunrise", "seconds": 8})

    def test_reads_the_task_id_through_a_nested_pointer(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, json={"data": {"jobs": [{"id": "nested-1"}]}})

        with mock_client(handler):
            task_id = asyncio.run(
                submit_video("prompt", 4, video_settings(video_task_id_ptr="/data/jobs/0/id"))
            )

        self.assertEqual(task_id, "nested-1")

    def test_missing_task_id_raises(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, json={"status": "accepted"})

        with mock_client(handler):
            with self.assertRaises(RuntimeError) as raised:
                asyncio.run(submit_video("prompt", 4, video_settings()))

        self.assertEqual(str(raised.exception), "video_task_missing_id")

    def test_invalid_submit_path_raises_before_any_request(self):
        def factory(**kwargs):
            raise AssertionError("the video API must not be called with an invalid path")

        with patch("video.gateway.httpx.AsyncClient", factory):
            with self.assertRaises(RuntimeError) as raised:
                asyncio.run(submit_video("prompt", 4, video_settings(video_submit_path="tasks/video")))

        self.assertEqual(str(raised.exception), "video_config_invalid")

    def test_invalid_task_id_pointer_raises_before_any_request(self):
        def factory(**kwargs):
            raise AssertionError("the video API must not be called with an invalid pointer")

        with patch("video.gateway.httpx.AsyncClient", factory):
            with self.assertRaises(RuntimeError) as raised:
                asyncio.run(submit_video("prompt", 4, video_settings(video_task_id_ptr="id")))

        self.assertEqual(str(raised.exception), "video_config_invalid")

    def test_missing_configuration_raises(self):
        with self.assertRaises(RuntimeError) as raised:
            asyncio.run(submit_video("prompt", 4, Settings()))

        self.assertEqual(str(raised.exception), "inference_not_configured")

    def test_client_error_status_raises_http_status_error(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(429, json={"error": {"message": "rate limited"}})

        with mock_client(handler):
            with self.assertRaises(httpx.HTTPStatusError) as raised:
                asyncio.run(submit_video("prompt", 4, video_settings()))

        self.assertEqual(raised.exception.response.status_code, 429)

    def test_timeout_propagates_without_retry(self):
        attempts: list[int] = []

        def handler(request: httpx.Request) -> httpx.Response:
            attempts.append(1)
            raise httpx.ReadTimeout("read timed out", request=request)

        with mock_client(handler):
            with self.assertRaises(httpx.TimeoutException):
                asyncio.run(submit_video("prompt", 4, video_settings()))

        self.assertEqual(len(attempts), 1)

    def test_non_json_body_raises_invalid_video_response(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, text="<html>proxy error</html>")

        with mock_client(handler):
            with self.assertRaises(RuntimeError) as raised:
                asyncio.run(submit_video("prompt", 4, video_settings()))

        self.assertEqual(str(raised.exception), "invalid_video_response")


class PollVideoTest(unittest.TestCase):
    def test_polls_until_the_job_succeeds_and_returns_the_result_url(self):
        bodies = iter(
            [
                {"status": "running"},
                {"status": "succeeded", "output": {"url": "https://assets.test/video.mp4"}},
            ]
        )
        seen: dict = {}

        def handler(request: httpx.Request) -> httpx.Response:
            seen["url"] = str(request.url)
            seen["authorization"] = request.headers["authorization"]
            return httpx.Response(200, json=next(bodies))

        with mock_client(handler):
            result = asyncio.run(
                poll_video("task/with slash", video_settings(), interval=0, timeout=5)
            )

        self.assertEqual(result, VideoResult("succeeded", "https://assets.test/video.mp4"))
        self.assertTrue(seen["url"].startswith("http://video.test/tasks/video/task%2Fwith%20slash"))
        self.assertEqual(seen["authorization"], "Bearer video-key")

    def test_failure_status_raises(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, json={"status": "FAILED"})

        with mock_client(handler):
            with self.assertRaises(RuntimeError) as raised:
                asyncio.run(poll_video("task-1", video_settings(), interval=0, timeout=5))

        self.assertEqual(str(raised.exception), "video_task_failed")

    def test_success_without_a_result_url_raises(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, json={"status": "succeeded"})

        with mock_client(handler):
            with self.assertRaises(RuntimeError) as raised:
                asyncio.run(poll_video("task-1", video_settings(), interval=0, timeout=5))

        self.assertEqual(str(raised.exception), "video_task_missing_result")

    def test_pending_past_the_deadline_raises_timeout(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, json={"status": "queued"})

        with mock_client(handler):
            with self.assertRaises(TimeoutError) as raised:
                asyncio.run(poll_video("task-1", video_settings(), interval=0, timeout=0))

        self.assertEqual(str(raised.exception), "video_task_timeout")

    def test_custom_success_statuses_are_lowercased(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, json={"status": " READY ", "output": {"url": "https://assets.test/1.mp4"}})

        with mock_client(handler):
            result = asyncio.run(
                poll_video(
                    "task-1", video_settings(video_success_statuses="ready"), interval=0, timeout=5
                )
            )

        self.assertEqual(result, VideoResult("ready", "https://assets.test/1.mp4"))

    def test_negative_interval_raises_value_error(self):
        with self.assertRaises(ValueError) as raised:
            asyncio.run(poll_video("task-1", video_settings(), interval=-1, timeout=5))

        self.assertIn("invalid_poll_interval", str(raised.exception))

    def test_negative_timeout_raises_value_error(self):
        with self.assertRaises(ValueError) as raised:
            asyncio.run(poll_video("task-1", video_settings(), interval=0, timeout=-1))

        self.assertIn("invalid_poll_timeout", str(raised.exception))

    def test_poll_path_without_the_task_placeholder_raises_before_any_request(self):
        def factory(**kwargs):
            raise AssertionError("the video API must not be called with an invalid poll path")

        with patch("video.gateway.httpx.AsyncClient", factory):
            with self.assertRaises(RuntimeError) as raised:
                asyncio.run(
                    poll_video("task-1", video_settings(video_poll_path="/tasks"), interval=0, timeout=5)
                )

        self.assertEqual(str(raised.exception), "video_config_invalid")

    def test_non_json_body_raises_invalid_video_response(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(200, text="<html>proxy error</html>")

        with mock_client(handler):
            with self.assertRaises(RuntimeError) as raised:
                asyncio.run(poll_video("task-1", video_settings(), interval=0, timeout=5))

        self.assertEqual(str(raised.exception), "invalid_video_response")

    def test_error_status_raises_http_status_error(self):
        def handler(request: httpx.Request) -> httpx.Response:
            return httpx.Response(404, json={"error": {"message": "unknown task"}})

        with mock_client(handler):
            with self.assertRaises(httpx.HTTPStatusError) as raised:
                asyncio.run(poll_video("task-1", video_settings(), interval=0, timeout=5))

        self.assertEqual(raised.exception.response.status_code, 404)


if __name__ == "__main__":
    unittest.main()
