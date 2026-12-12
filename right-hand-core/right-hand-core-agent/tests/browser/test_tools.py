"""Behavior checks for the shared browser event loop thread."""

import asyncio
import json
import threading
import unittest

from browser.tools import browser_tools, shutdown_browser_tools
from config.settings import Settings

CDP_URL = "ws://127.0.0.1:9222/devtools/browser/1"
LOOP_THREAD_NAME = "browser-cdp"


class FakeConnection:
    def __init__(self) -> None:
        self._frames: asyncio.Queue = asyncio.Queue()
        self.closed = False

    async def send(self, message: str) -> None:
        document = json.loads(message)
        response = {"id": document["id"], "result": {"result": {"type": "number", "value": 42}}}
        self._frames.put_nowait(json.dumps(response))

    async def recv(self) -> str:
        return await self._frames.get()

    async def close(self) -> None:
        self.closed = True


def browser_thread_names() -> list[str]:
    return [thread.name for thread in threading.enumerate() if thread.name == LOOP_THREAD_NAME]


class BrowserLoopReuseTest(unittest.TestCase):
    def setUp(self) -> None:
        self.addCleanup(shutdown_browser_tools)
        self.connection_threads: list[str] = []

    def _tools(self):
        async def connect(endpoint: str) -> FakeConnection:
            self.connection_threads.append(threading.current_thread().name)
            return FakeConnection()

        return {tool.name: tool for tool in browser_tools(
            Settings(browser_cdp_url=CDP_URL), connect=connect
        )}

    def test_runs_share_one_process_wide_browser_loop_thread(self):
        first = self._tools()
        second = self._tools()

        self.assertEqual(first["browser_evaluate"].handler({"expression": "6*7"}), {"result": 42})
        self.assertEqual(second["browser_evaluate"].handler({"expression": "6*7"}), {"result": 42})

        self.assertEqual(self.connection_threads, [LOOP_THREAD_NAME, LOOP_THREAD_NAME])
        self.assertEqual(len(browser_thread_names()), 1)

    def test_shutdown_releases_the_loop_thread_and_allows_a_fresh_one(self):
        tools = self._tools()
        self.assertEqual(tools["browser_evaluate"].handler({"expression": "6*7"}), {"result": 42})
        self.assertEqual(len(browser_thread_names()), 1)

        shutdown_browser_tools()

        self.assertEqual(browser_thread_names(), [])
        restarted = self._tools()
        self.assertEqual(restarted["browser_evaluate"].handler({"expression": "6*7"}), {"result": 42})
        self.assertEqual(len(browser_thread_names()), 1)
