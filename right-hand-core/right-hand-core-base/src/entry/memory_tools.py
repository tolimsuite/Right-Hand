"""Agent-facing recall tools bridging the memory retrieval module into the run registry."""

from __future__ import annotations

from collections.abc import Mapping
from typing import TYPE_CHECKING, Any

from retrieval import tools as recall
from tools.registry import Tool

if TYPE_CHECKING:
    from write.persistence import MemoryStore

_SESSION_PROPERTY: dict[str, Any] = {
    "type": "string",
    "minLength": 1,
    "description": "Memory session id.",
}
_QUERY_PARAMETERS: dict[str, Any] = {
    "type": "object",
    "properties": {
        "session_id": _SESSION_PROPERTY,
        "query": {"type": "string", "minLength": 1, "description": "Recall query."},
    },
    "required": ["session_id", "query"],
    "additionalProperties": False,
}
_SCENE_PARAMETERS: dict[str, Any] = {
    "type": "object",
    "properties": {
        "session_id": _SESSION_PROPERTY,
        "scene_name": {"type": "string", "minLength": 1, "description": "Scene name or path."},
    },
    "required": ["session_id", "scene_name"],
    "additionalProperties": False,
}


def memory_recall_tools(*, store: MemoryStore | None = None, top_k: int = 5) -> tuple[Tool, ...]:
    """Tools share one persistent store so agent recall sees L0/L1 writes from the same session."""

    def search_atoms(args: Mapping[str, Any]) -> dict[str, Any]:
        session_id = _required_text(args, "session_id", "memory_recall_search")
        query = _required_text(args, "query", "memory_recall_search")
        hits = recall.search_atoms(session_id, query, top_k=top_k, store=store)
        return {"hits": [_hit_view(document, score) for document, score in hits]}

    def search_scenes(args: Mapping[str, Any]) -> dict[str, Any]:
        session_id = _required_text(args, "session_id", "memory_scene_search")
        query = _required_text(args, "query", "memory_scene_search")
        hits = recall.search_scenes(session_id, query, store=store)
        return {"scenes": [_scene_view(record, score) for record, score in hits]}

    def read_scene(args: Mapping[str, Any]) -> dict[str, Any]:
        session_id = _required_text(args, "session_id", "memory_scene_read")
        scene_name = _required_text(args, "scene_name", "memory_scene_read")
        record = recall.read_scene(session_id, scene_name, store=store)
        if record is None:
            return {"found": False}
        return {"found": True, "scene": _scene_view(record, 0.0)}

    return (
        Tool(
            name="memory_recall_search",
            description="Search recalled memory atoms for a session.",
            handler=search_atoms,
            parameters=_QUERY_PARAMETERS,
        ),
        Tool(
            name="memory_scene_search",
            description="Search memory scenes for a session by keyword relevance.",
            handler=search_scenes,
            parameters=_QUERY_PARAMETERS,
        ),
        Tool(
            name="memory_scene_read",
            description="Read one memory scene by name or path for a session.",
            handler=read_scene,
            parameters=_SCENE_PARAMETERS,
        ),
    )


def _hit_view(document: object, score: float) -> dict[str, Any]:
    atom_id = getattr(document, "atom_id", None)
    if atom_id is not None:
        return {
            "kind": "atom",
            "atomId": atom_id,
            "content": getattr(document, "content", ""),
            "sceneName": getattr(document, "scene_name", ""),
            "score": round(score, 4),
        }
    return {
        "kind": "entry",
        "messageId": getattr(document, "message_id", ""),
        "message": getattr(document, "message", ""),
        "role": getattr(document, "role", "user"),
        "score": round(score, 4),
    }


def _scene_view(record: object, score: float) -> dict[str, Any]:
    return {
        "path": getattr(record, "path", ""),
        "sceneName": getattr(record, "scene_name", ""),
        "summary": getattr(record, "summary", ""),
        "priority": getattr(record, "priority", 0),
        "score": round(score, 4),
    }


def _required_text(args: Mapping[str, Any], key: str, tool_name: str) -> str:
    value = args.get(key)
    if not isinstance(value, str) or not value.strip():
        raise ValueError(f"tool_invalid_args: {tool_name}.{key}")
    return value.strip()
