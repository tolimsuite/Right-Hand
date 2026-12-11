"""Behavior checks for the asynchronous OpenAI-compatible video gateway."""

import unittest
from unittest.mock import patch

from config.settings import Settings
from harness import FakeAsyncClient, json_response
from video.gateway import VideoResult, poll_video, submit_video

VIDEO_SETTINGS = {
    "inference_base_url": "https://api.example/v1/",
    "inference_api_key": "video-key",
    "video_model": "video-model",
}


class VideoSubmitTest(unittest.IsolatedAsyncioTestCase):
    async def test_submit_video_posts_to_the_configured_submit_path_and_reads_the_task_id(self):
        fake = FakeAsyncClient(post_response=json_response({"id": "task-1", "status": "queued"}))
        with patch("httpx.AsyncClient", fake.factory):
            task_id = await submit_video("a slow orbit", 8, Settings(**VIDEO_SETTINGS))

        self.assertEqual(task_id, "task-1")
        self.assertEqual(fake.posts[0]["url"], "https://api.example/v1/tasks/video")
        self.assertEqual(fake.posts[0]["headers"], {"Authorization": "Bearer video-key"})
        self.assertEqual(
            fake.posts[0]["json"],
            {"model": "video-model", "prompt": "a slow orbit", "seconds": 8},
        )

    async def test_submit_video_requires_a_task_id_in_the_response(self):
        fake = FakeAsyncClient(post_response=json_response({"status": "queued"}))
        with patch("httpx.AsyncClient", fake.factory):
            with self.assertRaises(RuntimeError) as raised:
                await submit_video("a slow orbit", 8, Settings(**VIDEO_SETTINGS))

        self.assertEqual(str(raised.exception), "video_task_missing_id")

    async def test_submit_video_requires_configuration(self):
        fake = FakeAsyncClient()
        with patch("httpx.AsyncClient", fake.factory):
            with self.assertRaises(RuntimeError) as raised:
                await submit_video("a slow orbit", 8, Settings())

        self.assertEqual(str(raised.exception), "inference_not_configured")
        fake.factory.assert_not_called()


class VideoPollTest(unittest.IsolatedAsyncioTestCase):
    async def test_poll_video_reads_the_default_status_and_result_pointers(self):
        fake = FakeAsyncClient(
            get_responses=(
                json_response({"status": "completed", "output": {"url": "https://cdn.example/v.mp4"}}),
            )
        )
        with patch("httpx.AsyncClient", fake.factory):
            result = await poll_video("task-1", Settings(**VIDEO_SETTINGS), interval=0, timeout=5)

        self.assertEqual(result, VideoResult(status="completed", url="https://cdn.example/v.mp4"))
        self.assertEqual(fake.gets[0]["url"], "https://api.example/v1/tasks/video/task-1")
        self.assertEqual(fake.gets[0]["headers"], {"Authorization": "Bearer video-key"})

    async def test_poll_video_keeps_polling_and_honours_configured_pointers(self):
        fake = FakeAsyncClient(
            get_responses=(
                json_response({"data": {"state": "running"}}),
                json_response({"data": {"state": "Done", "result": "https://cdn.example/done.mp4"}}),
            )
        )
        settings = Settings(
            **VIDEO_SETTINGS,
            video_status_ptr="/data/state",
            video_result_ptr="/data/result",
        )
        with patch("httpx.AsyncClient", fake.factory):
            result = await poll_video("task-1", settings, interval=0, timeout=5)

        self.assertEqual(result, VideoResult(status="done", url="https://cdn.example/done.mp4"))
        self.assertEqual(len(fake.gets), 2)

    async def test_poll_video_escapes_the_task_id_in_the_poll_path(self):
        fake = FakeAsyncClient(
            get_responses=(
                json_response({"status": "succeeded", "output": {"url": "https://cdn.example/v.mp4"}}),
            )
        )
        with patch("httpx.AsyncClient", fake.factory):
            await poll_video("task/1", Settings(**VIDEO_SETTINGS), interval=0, timeout=5)

        self.assertEqual(fake.gets[0]["url"], "https://api.example/v1/tasks/video/task%2F1")

    async def test_poll_video_raises_on_a_failure_status(self):
        fake = FakeAsyncClient(get_responses=(json_response({"status": "failed"}),))
        with patch("httpx.AsyncClient", fake.factory):
            with self.assertRaises(RuntimeError) as raised:
                await poll_video("task-1", Settings(**VIDEO_SETTINGS), interval=0, timeout=5)

        self.assertEqual(str(raised.exception), "video_task_failed")

    async def test_poll_video_raises_a_timeout_when_the_deadline_passes(self):
        fake = FakeAsyncClient(get_responses=(json_response({"status": "queued"}),))
        with patch("httpx.AsyncClient", fake.factory):
            with self.assertRaises(TimeoutError) as raised:
                await poll_video("task-1", Settings(**VIDEO_SETTINGS), interval=0, timeout=0)

        self.assertEqual(str(raised.exception), "video_task_timeout")

    async def test_poll_video_raises_when_a_success_status_has_no_result(self):
        fake = FakeAsyncClient(get_responses=(json_response({"status": "succeeded"}),))
        with patch("httpx.AsyncClient", fake.factory):
            with self.assertRaises(RuntimeError) as raised:
                await poll_video("task-1", Settings(**VIDEO_SETTINGS), interval=0, timeout=5)

        self.assertEqual(str(raised.exception), "video_task_missing_result")
