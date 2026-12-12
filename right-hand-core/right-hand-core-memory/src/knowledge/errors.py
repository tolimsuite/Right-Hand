"""Domain errors raised by the knowledge base, each carrying its stable API code."""

from __future__ import annotations


class KnowledgeError(RuntimeError):
    code = "KNOWLEDGE_ERROR"


class KnowledgePathError(KnowledgeError):
    code = "KNOWLEDGE_INVALID_PATH"


class KnowledgeMediaTypeError(KnowledgeError):
    code = "KNOWLEDGE_UNSUPPORTED_MEDIA_TYPE"


class KnowledgePageNotFoundError(KnowledgeError):
    code = "KNOWLEDGE_PAGE_NOT_FOUND"

    def __init__(self, path: str) -> None:
        super().__init__(f"knowledge page not found: {path}")
        self.path = path


class KnowledgeSourceNotFoundError(KnowledgeError):
    code = "KNOWLEDGE_SOURCE_NOT_FOUND"

    def __init__(self, path: str) -> None:
        super().__init__(f"knowledge source not found: {path}")
        self.path = path
