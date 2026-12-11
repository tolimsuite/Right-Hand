"""Read-only MCP tool catalog over the knowledge base, memory recall, and the skill loader."""

from __future__ import annotations

from typing import Any, Protocol

from knowledge import service as knowledge_service
from knowledge.errors import KnowledgeError
from knowledge.pages import KnowledgePage
from knowledge.search import KnowledgeHit
from mcp.server import ServerTool, ToolExecutionError
from retrieval.embedder import Embedder, MemoryRecallError
from retrieval.hybrid import search
from skills.loader import list_skills
from write import scenes as scene_service
from write.atoms import MemoryAtom
from write.persistence import MemoryStore
from write.scenes import SceneRecord
from write.store import MemoryEntry


class RequestScope(Protocol):
    team_id: str
    agent_id: str
    user_id: str


def build_tools(
    store: MemoryStore, scope: RequestScope, embedder: Embedder | None
) -> tuple[ServerTool, ...]:
    def knowledge_search(arguments: dict[str, Any]) -> dict[str, Any]:
        hits = knowledge_service.search(
            store, arguments["query"], arguments["topK"], **_scope_kwargs(scope)
        )
        return {"hits": [_knowledge_hit(hit) for hit in hits]}

    def knowledge_page(arguments: dict[str, Any]) -> dict[str, Any]:
        try:
            record = knowledge_service.page(store, arguments["path"], **_scope_kwargs(scope))
        except KnowledgeError as error:
            raise ToolExecutionError(str(error)) from error
        return _page(record)

    def knowledge_links(arguments: dict[str, Any]) -> dict[str, Any]:
        try:
            graph = knowledge_service.links(store, arguments["path"], **_scope_kwargs(scope))
        except KnowledgeError as error:
            raise ToolExecutionError(str(error)) from error
        return {"path": graph.path, "outbound": list(graph.outbound), "inbound": list(graph.inbound)}

    def memory_recall(arguments: dict[str, Any]) -> dict[str, Any]:
        session_id = arguments.get("sessionId")
        sessions = (session_id,) if session_id is not None else _scoped_sessions(store, scope)
        hits: list[tuple[str, MemoryEntry | MemoryAtom, float]] = []
        try:
            for target in sessions:
                for document, score in search(
                    target,
                    arguments["query"],
                    top_k=arguments["topK"],
                    embedder=embedder,
                    store=store,
                    **_scope_kwargs(scope),
                ):
                    hits.append((target, document, score))
        except MemoryRecallError as error:
            raise ToolExecutionError(str(error)) from error
        hits.sort(key=lambda hit: (-hit[2], _document_id(hit[1])))
        selected = hits[: arguments["topK"]]
        return {
            "hits": [_recall_hit(session, document, score) for session, document, score in selected],
            "topScore": selected[0][2] if selected else 0.0,
        }

    def memory_scenes(arguments: dict[str, Any]) -> dict[str, Any]:
        records = scene_service.scenes(arguments["sessionId"], store=store, **_scope_kwargs(scope))
        return {"scenes": [_scene(record) for record in records]}

    def skills_list(_arguments: dict[str, Any]) -> dict[str, Any]:
        return {
            "skills": [
                {"name": skill.name, "version": skill.version, "description": skill.description}
                for skill in list_skills()
            ]
        }

    return (
        ServerTool(
            name="knowledge_search",
            description="Search the caller scope's knowledge pages with BM25 ranking.",
            input_schema=_schema(
                {
                    "query": {"type": "string", "minLength": 1, "description": "Search terms."},
                    "topK": {"type": "integer", "minimum": 1, "maximum": 50, "default": 5},
                },
                required=("query",),
            ),
            handler=knowledge_search,
        ),
        ServerTool(
            name="knowledge_page",
            description="Read one knowledge page by its canonical path.",
            input_schema=_schema(
                {"path": {"type": "string", "minLength": 1, "description": "Canonical page path."}},
                required=("path",),
            ),
            handler=knowledge_page,
        ),
        ServerTool(
            name="knowledge_links",
            description="List the outbound and inbound wikilinks of a knowledge page.",
            input_schema=_schema(
                {"path": {"type": "string", "minLength": 1, "description": "Canonical page path."}},
                required=("path",),
            ),
            handler=knowledge_links,
        ),
        ServerTool(
            name="memory_recall",
            description="Recall memory atoms or messages ranked against a query within the caller scope.",
            input_schema=_schema(
                {
                    "query": {"type": "string", "minLength": 1, "description": "Recall terms."},
                    "topK": {"type": "integer", "minimum": 1, "maximum": 20, "default": 5},
                    "sessionId": {"type": "string", "minLength": 1, "description": "Restrict recall to one session."},
                },
                required=("query",),
            ),
            handler=memory_recall,
        ),
        ServerTool(
            name="memory_scenes",
            description="List the derived scene summaries of one memory session.",
            input_schema=_schema(
                {"sessionId": {"type": "string", "minLength": 1, "description": "Memory session id."}},
                required=("sessionId",),
            ),
            handler=memory_scenes,
        ),
        ServerTool(
            name="skills_list",
            description="List the installed skill versions with their descriptions.",
            input_schema={"type": "object", "properties": {}, "additionalProperties": False},
            handler=skills_list,
        ),
    )


def _schema(properties: dict[str, Any], *, required: tuple[str, ...] = ()) -> dict[str, Any]:
    return {
        "type": "object",
        "properties": properties,
        "required": list(required),
        "additionalProperties": False,
    }


def _scope_kwargs(scope: RequestScope) -> dict[str, str]:
    return {"team_id": scope.team_id, "agent_id": scope.agent_id, "user_id": scope.user_id}


def _scoped_sessions(store: MemoryStore, scope: RequestScope) -> tuple[str, ...]:
    kwargs = _scope_kwargs(scope)
    return tuple(sorted(set(store.sessions(**kwargs)) | set(store.atom_sessions(**kwargs))))


def _document_id(document: MemoryEntry | MemoryAtom) -> str:
    atom_id = getattr(document, "atom_id", None)
    return atom_id if isinstance(atom_id, str) else getattr(document, "message_id", "")


def _knowledge_hit(hit: KnowledgeHit) -> dict[str, Any]:
    page = hit.page
    return {
        "path": page.path,
        "title": page.title,
        "revision": page.revision,
        "updatedAt": page.updated_at.isoformat(),
        "score": hit.score,
    }


def _page(record: KnowledgePage) -> dict[str, Any]:
    return {
        "path": record.path,
        "title": record.title,
        "content": record.content,
        "revision": record.revision,
        "updatedAt": record.updated_at.isoformat(),
    }


def _recall_hit(session_id: str, document: MemoryEntry | MemoryAtom, score: float) -> dict[str, Any]:
    atom_id = getattr(document, "atom_id", None)
    if isinstance(atom_id, str):
        return {
            "sessionId": session_id,
            "kind": "atom",
            "id": atom_id,
            "text": getattr(document, "content"),
            "score": score,
        }
    return {
        "sessionId": session_id,
        "kind": "message",
        "id": getattr(document, "message_id"),
        "text": getattr(document, "message"),
        "score": score,
    }


def _scene(record: SceneRecord) -> dict[str, Any]:
    return {
        "path": record.path,
        "sceneName": record.scene_name,
        "summary": record.summary,
        "priority": record.priority,
        "atomVersions": [
            {"atomId": atom_id, "version": version} for atom_id, version in record.atom_versions
        ],
        "updatedAt": record.updated_at.isoformat(),
    }
