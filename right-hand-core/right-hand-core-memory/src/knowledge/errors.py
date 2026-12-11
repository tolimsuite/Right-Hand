"""Domain errors raised by the knowledge base, each carrying its stable API code."""

from __future__ import annotations


class KnowledgeError(RuntimeError):
    code = "KNOWLEDGE_ERROR"


class KnowledgePathError(KnowledgeError):
    code = "KNOWLEDGE_INVALID_PATH"


class KnowledgePageNotFoundError(KnowledgeError):
    code = "KNOWLEDGE_PAGE_NOT_FOUND"

    def __init__(self, path: str) -> None:
        super().__init__(f"knowledge page not found: {path}")
        self.path = path
