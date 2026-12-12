"""Behavior checks for the memory kernel phases."""

import asyncio
import tempfile
import unittest
from pathlib import Path
from unittest.mock import AsyncMock, patch

from config.settings import Settings
from context.assemble import assemble
from contracts.agent_api import KernelChatRequest, KernelRecallRequest, KernelRememberRequest
from kernel.service import (
    MemoryKernelRejected,
    MemoryKernelUnavailable,
    consolidate,
    exchange,
    recall,
    remember,
    stable_hook_cache,
)
from llm.chat import InferenceNotConfigured
from moderation.gate import MODERATION_UNAVAILABLE_CODE, AgentRejected
from write.persistence import MemoryStore, open_store


def kernel_settings(**overrides) -> Settings:
    options = {"moderation_blocked_terms": "", "moderation_base_url": None}
    options.update(overrides)
    return Settings(**options)


class MemoryKernelChatTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store: MemoryStore = open_store(Path(self._temporary.name))
        self.addCleanup(self.store.close)

    def test_exchange_recalls_memory_and_records_both_roles(self):
        self.store.append("s1", "I prefer warm gradients and poster typography")
        completion = AsyncMock(return_value=("Final answer", 11, 7))
        with patch("kernel.service.complete", completion):
            response = asyncio.run(
                exchange(
                    KernelChatRequest(sessionId="s1", prompt="warm gradients please"),
                    kernel_settings(),
                    store=self.store,
                )
            )
        self.assertEqual(response.sessionId, "s1")
        self.assertEqual(response.text, "Final answer")
        self.assertEqual((response.promptTokens, response.completionTokens), (11, 7))
        prompt = completion.call_args.args[0]
        self.assertIn("# Recalled memory", prompt)
        self.assertIn("warm gradients", prompt)
        self.assertIn("# Request\nwarm gradients please", prompt)
        entries = self.store.recent("s1", 10)
        self.assertEqual([entry.role for entry in entries], ["user", "user", "assistant"])
        self.assertEqual(entries[-1].message, "Final answer")

    def test_exchange_rejects_blocked_prompt_without_memory_write(self):
        with self.assertRaises(MemoryKernelRejected) as caught:
            asyncio.run(
                exchange(
                    KernelChatRequest(sessionId="s2", prompt="forbidden poster"),
                    kernel_settings(moderation_blocked_terms="forbidden"),
                    store=self.store,
                )
            )
        self.assertEqual(caught.exception.code, "AGENT_CONTENT_BLOCKED")
        self.assertEqual(self.store.count("s2"), 0)

    def test_exchange_keeps_user_message_when_inference_unavailable(self):
        with patch("kernel.service.complete", AsyncMock(side_effect=InferenceNotConfigured())):
            with self.assertRaises(MemoryKernelUnavailable) as caught:
                asyncio.run(
                    exchange(
                        KernelChatRequest(sessionId="s3", prompt="draft a headline"),
                        kernel_settings(),
                        store=self.store,
                    )
                )
        self.assertEqual(caught.exception.code, "MEMORY_KERNEL_UNAVAILABLE")
        entries = self.store.recent("s3", 10)
        self.assertEqual([(entry.role, entry.message) for entry in entries], [("user", "draft a headline")])

    def test_exchange_marks_unavailable_moderation_as_unavailable(self):
        rejected = AgentRejected(MODERATION_UNAVAILABLE_CODE, "agent moderation unavailable")
        with patch("kernel.service.check_request", AsyncMock(side_effect=rejected)):
            with self.assertRaises(MemoryKernelUnavailable) as caught:
                asyncio.run(
                    exchange(
                        KernelChatRequest(sessionId="s5", prompt="hello"),
                        kernel_settings(),
                        store=self.store,
                    )
                )
        self.assertEqual(caught.exception.code, MODERATION_UNAVAILABLE_CODE)
        self.assertEqual(self.store.count("s5"), 0)

    def test_exchange_returns_answer_when_consolidation_is_deferred(self):
        with patch("kernel.service.complete", AsyncMock(return_value=("Answer", 1, 2))):
            with patch("kernel.service.memory_consolidation.consolidate", side_effect=RuntimeError("busy")):
                with self.assertLogs("kernel.service", level="WARNING"):
                    response = asyncio.run(
                        exchange(
                            KernelChatRequest(sessionId="s4", prompt="hello"),
                            kernel_settings(),
                            store=self.store,
                        )
                    )
        self.assertEqual(response.text, "Answer")
        self.assertEqual(self.store.count("s4"), 2)


class MemoryKernelPhaseTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store: MemoryStore = open_store(Path(self._temporary.name))
        self.addCleanup(self.store.close)

    def test_recall_returns_context_without_writing(self):
        self.store.append("phase-1", "I prefer warm gradients and poster typography")
        response = asyncio.run(
            recall(
                KernelRecallRequest(sessionId="phase-1", prompt="warm gradients please"),
                kernel_settings(),
                store=self.store,
            )
        )
        self.assertIn("warm gradients", response.recalled)
        self.assertNotEqual(response.persistent, "")
        self.assertIn("# Recalled memory", response.prompt)
        self.assertIn("# Request\nwarm gradients please", response.prompt)
        self.assertEqual(self.store.count("phase-1"), 1)

    def test_recall_gates_blocked_prompt_without_writing(self):
        with self.assertRaises(MemoryKernelRejected) as caught:
            asyncio.run(
                recall(
                    KernelRecallRequest(sessionId="phase-2", prompt="forbidden poster"),
                    kernel_settings(moderation_blocked_terms="forbidden"),
                    store=self.store,
                )
            )
        self.assertEqual(caught.exception.code, "AGENT_CONTENT_BLOCKED")
        self.assertEqual(self.store.count("phase-2"), 0)

    def test_remember_records_both_roles(self):
        remember(
            KernelRememberRequest(
                sessionId="phase-3",
                userText="make a poster",
                assistantText="Generated image: asset-1",
            ),
            store=self.store,
        )
        entries = self.store.recent("phase-3", 10)
        self.assertEqual([entry.role for entry in entries], ["user", "assistant"])
        self.assertEqual(entries[0].message, "make a poster")
        self.assertEqual(entries[1].message, "Generated image: asset-1")


class MemoryKernelConsolidationTest(unittest.TestCase):
    def test_consolidate_forwards_the_configured_extractor(self):
        extractor = object()
        with patch("kernel.service.memory_consolidation.consolidate") as consolidation:
            consolidate("phase-4", extractor=extractor)
        self.assertIs(consolidation.call_args.kwargs["extractor"], extractor)


class KernelEmbeddingRecallTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store: MemoryStore = open_store(Path(self._temporary.name))
        self.addCleanup(self.store.close)

    def test_recall_uses_embedding_hybrid_search_when_an_embedder_is_configured(self):
        self.store.append("embed-1", "striped animal crossing the field")
        embedded: list[list[str]] = []

        def embedder(texts: list[str]) -> list[list[float]]:
            embedded.append(list(texts))
            return [[1.0, 0.0] for _ in texts]

        response = asyncio.run(
            recall(
                KernelRecallRequest(sessionId="embed-1", prompt="quantum"),
                kernel_settings(),
                store=self.store,
                embedder=embedder,
            )
        )

        self.assertEqual(len(embedded), 1)
        self.assertEqual(embedded[0][0], "quantum")
        self.assertIn("striped animal", response.recalled)
        self.assertIn("# Recalled memory", response.prompt)

    def test_recall_without_an_embedder_keeps_keyword_retrieval(self):
        self.store.append("embed-2", "striped animal crossing the field")
        response = asyncio.run(
            recall(
                KernelRecallRequest(sessionId="embed-2", prompt="quantum"),
                kernel_settings(),
                store=self.store,
            )
        )

        self.assertEqual(response.recalled, "")

    def test_exchange_forwards_the_embedder_into_recall(self):
        self.store.append("embed-3", "striped animal crossing the field")
        embedded: list[list[str]] = []

        def embedder(texts: list[str]) -> list[list[float]]:
            embedded.append(list(texts))
            return [[1.0, 0.0] for _ in texts]

        with patch("kernel.service.complete", AsyncMock(return_value=("Answer", 1, 1))) as complete:
            asyncio.run(
                exchange(
                    KernelChatRequest(sessionId="embed-3", prompt="quantum"),
                    kernel_settings(),
                    store=self.store,
                    embedder=embedder,
                )
            )

        self.assertTrue(embedded)
        self.assertIn("striped animal", complete.call_args.args[0])


class KernelStableContextCacheTest(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.store: MemoryStore = open_store(Path(self._temporary.name))
        self.addCleanup(self.store.close)

    def test_the_stable_block_is_computed_once_per_recall_revision(self):
        self.store.append("cached-1", "I prefer warm gradients")
        with patch("kernel.service.assemble", wraps=assemble) as assembled:
            asyncio.run(
                recall(
                    KernelRecallRequest(sessionId="cached-1", prompt="warm gradients"),
                    kernel_settings(),
                    store=self.store,
                )
            )
            asyncio.run(
                recall(
                    KernelRecallRequest(sessionId="cached-1", prompt="warm gradients"),
                    kernel_settings(),
                    store=self.store,
                )
            )
            self.assertEqual(assembled.call_count, 1)

            self.store.append("cached-1", "I also prefer poster typography")
            asyncio.run(
                recall(
                    KernelRecallRequest(sessionId="cached-1", prompt="poster typography"),
                    kernel_settings(),
                    store=self.store,
                )
            )

        self.assertEqual(assembled.call_count, 2)

    def test_the_hook_cache_is_shared_per_store(self):
        self.assertIs(stable_hook_cache(self.store), stable_hook_cache(self.store))
