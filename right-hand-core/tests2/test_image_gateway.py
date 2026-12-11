"""Behavior checks for the OpenAI-compatible image generation gateway."""

import unittest
from unittest.mock import patch

from config.settings import Settings
from harness import FakeAsyncClient, json_response
from image.gateway import GeneratedImage, generate_image

IMAGE_SETTINGS = {
    "image_base_url": "https://api.example/v1/",
    "image_api_key": "image-key",
    "image_model": "image-model",
}


class ImageGatewayTest(unittest.IsolatedAsyncioTestCase):
    async def test_generate_image_posts_openai_payload_and_parses_both_item_shapes(self):
        fake = FakeAsyncClient(
            post_response=json_response(
                {
                    "data": [
                        {"b64_json": "AAA", "mime_type": "image/webp"},
                        {"url": "https://cdn.example/one.png"},
                    ]
                }
            )
        )
        with patch("httpx.AsyncClient", fake.factory):
            images = await generate_image(
                "a lighthouse at dusk",
                size="512x512",
                n=2,
                settings=Settings(**IMAGE_SETTINGS),
            )

        self.assertEqual(fake.posts[0]["url"], "https://api.example/v1/images/generations")
        self.assertEqual(fake.posts[0]["headers"], {"Authorization": "Bearer image-key"})
        self.assertEqual(
            fake.posts[0]["json"],
            {
                "model": "image-model",
                "prompt": "a lighthouse at dusk",
                "size": "512x512",
                "n": 2,
                "response_format": "b64_json",
            },
        )
        self.assertEqual(
            images,
            [
                GeneratedImage("AAA", "image/webp", is_base64=True),
                GeneratedImage("https://cdn.example/one.png", "image/png"),
            ],
        )

    async def test_generate_image_requires_configuration(self):
        fake = FakeAsyncClient()
        with patch("httpx.AsyncClient", fake.factory):
            with self.assertRaises(RuntimeError) as raised:
                await generate_image("a lighthouse", settings=Settings())

        self.assertEqual(str(raised.exception), "inference_not_configured")
        fake.factory.assert_not_called()

    async def test_generate_image_rejects_items_without_url_or_base64(self):
        fake = FakeAsyncClient(post_response=json_response({"data": [{"revised_prompt": "x"}]}))
        with patch("httpx.AsyncClient", fake.factory):
            with self.assertRaises(RuntimeError) as raised:
                await generate_image("a lighthouse", settings=Settings(**IMAGE_SETTINGS))

        self.assertEqual(str(raised.exception), "invalid_image_response")

    async def test_generate_image_rejects_an_empty_data_array(self):
        fake = FakeAsyncClient(post_response=json_response({"data": []}))
        with patch("httpx.AsyncClient", fake.factory):
            with self.assertRaises(RuntimeError) as raised:
                await generate_image("a lighthouse", settings=Settings(**IMAGE_SETTINGS))

        self.assertEqual(str(raised.exception), "invalid_image_response")
