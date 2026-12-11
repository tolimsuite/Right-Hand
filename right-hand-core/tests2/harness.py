"""Shared canned-httpx fakes for the AI plane test suites."""

from unittest.mock import AsyncMock, MagicMock

from config.settings import Settings


def json_response(payload: object) -> MagicMock:
    response = MagicMock()
    response.json.return_value = payload
    response.raise_for_status.return_value = None
    return response


class FakeAsyncClient:
    def __init__(self, *, post_response: object = None, get_responses: tuple[object, ...] = ()) -> None:
        self.posts: list[dict[str, object]] = []
        self.gets: list[dict[str, object]] = []
        self._post_response = post_response
        self._get_responses = list(get_responses)
        self.client = MagicMock()
        self.client.post = AsyncMock(side_effect=self._post)
        self.client.get = AsyncMock(side_effect=self._get)
        self.context = MagicMock()
        self.context.__aenter__ = AsyncMock(return_value=self.client)
        self.context.__aexit__ = AsyncMock(return_value=False)
        self.factory = MagicMock(side_effect=self._open)
        self.timeout: object = None

    async def _post(self, url: str, headers: dict[str, str], json: object) -> object:
        self.posts.append({"url": url, "headers": headers, "json": json})
        return self._post_response

    async def _get(self, url: str, headers: dict[str, str]) -> object:
        self.gets.append({"url": url, "headers": headers})
        if not self._get_responses:
            raise AssertionError("unexpected GET")
        return self._get_responses.pop(0)

    def _open(self, *args: object, **kwargs: object) -> object:
        self.timeout = kwargs.get("timeout")
        return self.context


def settings_with(**overrides: object) -> Settings:
    return Settings(**overrides)
