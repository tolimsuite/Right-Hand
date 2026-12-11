"""FastAPI entry point for the Right-Hand AI plane."""

import logging
import threading
import uuid
from dataclasses import dataclass
from time import perf_counter
from typing import Generic, Literal, TypeVar

from fastapi import APIRouter, Depends, FastAPI, Query, Request, Response
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field, ValidationError

from graph.build import RunCancelled, run_task
from config.settings import Settings
from contracts.agent_api import ErrorResponse, HealthResponse, RunRequest, RunResponse, TaskStatus
from entry.knowledge_routes import create_knowledge_router
from entry.mcp_routes import create_mcp_router
from entry.run_stream_routes import create_run_stream_router
from entry.trace_hooks import emit_run_trace
from moderation.gate import AgentRejected
from observability.logging import configure_logging
from observability.tracing import TraceExporter
from retrieval.embedder import Embedder, MemoryRecallError, build_embedder
from retrieval.hybrid import RecallStrategy, SearchHit, search
from retrieval.metrics import RecallMetrics
from skills.loader import Skill, list_skills
from write import atoms as memory_atoms
from write import persona as memory_persona
from write import scenes as memory_scenes
from write.memory_doc import merge_save, read as read_memory_doc
from write.persistence import MemoryStore, StoreConflictError, open_store

configure_logging()
_logger = logging.getLogger(__name__)
_settings = Settings()
_trace_exporter = TraceExporter.from_settings(_settings)


class _RunState:
    def __init__(self) -> None:
        self.cancelled = False
        self.response: RunResponse | None = None
        self.lock = threading.Lock()

    def is_cancelled(self) -> bool:
        with self.lock:
            return self.cancelled


_runs: dict[str, _RunState] = {}


def _run_state(task_id: uuid.UUID) -> _RunState:
    return _runs.setdefault(str(task_id), _RunState())


class SkillDescriptor(BaseModel):
    name: str
    version: int
    description: str


class SkillsResponse(BaseModel):
    skills: list[SkillDescriptor]


app = FastAPI(title=_settings.app_name)


@app.get("/health")
def health() -> HealthResponse:
    return HealthResponse(status="ok")


@app.get("/v1/skills")
def list_skill_versions() -> SkillsResponse:
    return SkillsResponse(skills=[_descriptor(skill) for skill in list_skills()])


@app.post("/v1/runs")
async def create_run(request: RunRequest) -> RunResponse:
    state = _runs.setdefault(str(request.taskId), _RunState())
    with state.lock:
        if state.response is not None:
            return state.response.model_copy(update={"replayed": True})
    started = perf_counter()
    usage = {"prompt": 0, "completion": 0}

    def usage_sink(prompt_tokens: int, completion_tokens: int) -> None:
        usage["prompt"] = prompt_tokens
        usage["completion"] = completion_tokens

    try:
        operations = await run_task(request, _settings, is_cancelled=state.is_cancelled,
                                    usage_sink=usage_sink)
    except RunCancelled:
        response = _cancelled(request.taskId)
    except AgentRejected as rejected:
        _logger.info("run rejected taskId=%s code=%s", request.taskId, rejected.code)
        response = RunResponse(
            taskId=request.taskId,
            status=TaskStatus.FAILED,
            operations=[],
            error=ErrorResponse(code=rejected.code, message=rejected.message),
            checkpoint=request.checkpoint,
        )
    except ValidationError:
        # A ValidationError renders its input values; log the failure code without the traceback.
        _logger.warning("run rejected taskId=%s code=AGENT_INVALID_INPUT", request.taskId)
        response = RunResponse(
            taskId=request.taskId,
            status=TaskStatus.FAILED,
            operations=[],
            error=ErrorResponse(code="AGENT_INVALID_INPUT", message="agent input invalid"),
            checkpoint=request.checkpoint,
        )
    except Exception:
        _logger.exception("run failed taskId=%s", request.taskId)
        response = RunResponse(
            taskId=request.taskId,
            status=TaskStatus.FAILED,
            operations=[],
            error=ErrorResponse(code="AGENT_FAILED", message="agent run failed"),
            checkpoint=request.checkpoint,
        )
    else:
        response = RunResponse(
            taskId=request.taskId,
            status=TaskStatus.SUCCEEDED,
            operations=operations,
            checkpoint=request.checkpoint,
        )
    with state.lock:
        if state.cancelled:
            response = _cancelled(request.taskId)
        state.response = response
    emit_run_trace(_trace_exporter, _settings, request.taskId, response.status.value,
                   usage["prompt"], usage["completion"], (perf_counter() - started) * 1000)
    return response


@app.post(
    "/v1/runs/{task_id}/cancel",
    status_code=204,
    responses={
        404: {"model": ErrorResponse, "description": "unknown task id"},
        409: {"model": ErrorResponse, "description": "run already finished"},
    },
)
def cancel_run(task_id: uuid.UUID) -> Response:
    state = _runs.get(str(task_id))
    if state is None:
        return JSONResponse(status_code=404, content={"code": "AGENT_RUN_NOT_FOUND", "message": "run not found"})
    with state.lock:
        if state.response is not None:
            if state.response.status == TaskStatus.CANCELLED:
                return Response(status_code=204)
            return JSONResponse(
                status_code=409,
                content={"code": "RUN_NOT_CANCELLABLE", "message": "run already finished"},
            )
        state.cancelled = True
    return Response(status_code=204)


def _cancelled(task_id: uuid.UUID) -> RunResponse:
    return RunResponse(taskId=task_id, status=TaskStatus.CANCELLED, operations=[], replayed=False)


def _descriptor(skill: Skill) -> SkillDescriptor:
    return SkillDescriptor(name=skill.name, version=skill.version, description=skill.description)


DataT = TypeVar("DataT")


class MemoryEnvelope(BaseModel, Generic[DataT]):
    code: str = "OK"
    data: DataT


class MemoryAtomView(BaseModel):
    atomId: str
    kind: str
    content: str
    priority: int
    sceneName: str
    version: int
    sourceMessageIds: list[str]
    timestamps: list[str]
    createdAt: str
    updatedAt: str


class MemoryAtomsData(BaseModel):
    atoms: list[MemoryAtomView]


class MemoryAtomVersionView(BaseModel):
    atomId: str
    version: int


class MemorySceneView(BaseModel):
    path: str
    sceneName: str
    summary: str
    priority: int
    atomVersions: list[MemoryAtomVersionView]
    updatedAt: str


class MemoryScenesData(BaseModel):
    scenes: list[MemorySceneView]


class MemoryPersonaView(BaseModel):
    sessionId: str
    content: str
    version: int
    updatedAt: str


class MemoryPersonaData(BaseModel):
    persona: MemoryPersonaView | None


class MemoryDocData(BaseModel):
    content: str
    revision: int


class MemoryDocWrite(BaseModel):
    content: str
    expectedRevision: int = Field(ge=0)


class MemoryRecallHitView(BaseModel):
    sessionId: str
    kind: str
    id: str
    text: str
    score: float


class MemoryRecallData(BaseModel):
    hits: list[MemoryRecallHitView]
    topScore: float
    tookMs: float


class MemoryPurgeData(BaseModel):
    messages: int
    atoms: int
    scenes: int
    personas: int
    documents: int
    shardsRemoved: int


class MemoryMetricsData(BaseModel):
    recall_hit_count: int
    top_score: float
    latency_ms: float


@dataclass(frozen=True, slots=True)
class MemoryScope:
    team_id: str
    agent_id: str
    user_id: str


def memory_scope(
    request: Request,
    team_id: str | None = Query(default=None),
    agent_id: str | None = Query(default=None),
    user_id: str | None = Query(default=None),
) -> MemoryScope:
    return MemoryScope(
        team_id=team_id or request.headers.get("X-Team-Id") or "*",
        agent_id=agent_id or request.headers.get("X-Agent-Id") or "*",
        user_id=user_id or request.headers.get("X-User-Id") or "*",
    )


_memory_store: MemoryStore | None = None
_recall_metrics = RecallMetrics()
_memory_router = APIRouter(prefix="/v1/memory", tags=["memory"])


def memory_store() -> MemoryStore:
    global _memory_store
    if _memory_store is None:
        _memory_store = open_store(_settings.memory_dir)
    return _memory_store


@_memory_router.get("/sessions/{session_id}/atoms")
def list_session_atoms(
    session_id: str,
    scope: MemoryScope = Depends(memory_scope),
) -> MemoryEnvelope[MemoryAtomsData]:
    records = memory_atoms.listed(session_id, store=memory_store(), **_scope_kwargs(scope))
    return MemoryEnvelope(data=MemoryAtomsData(atoms=[_atom_view(atom) for atom in records]))


@_memory_router.get("/sessions/{session_id}/scenes")
def list_session_scenes(
    session_id: str,
    scope: MemoryScope = Depends(memory_scope),
) -> MemoryEnvelope[MemoryScenesData]:
    records = memory_scenes.scenes(session_id, store=memory_store(), **_scope_kwargs(scope))
    return MemoryEnvelope(data=MemoryScenesData(scenes=[_scene_view(record) for record in records]))


@_memory_router.get("/sessions/{session_id}/persona")
def get_session_persona(
    session_id: str,
    scope: MemoryScope = Depends(memory_scope),
) -> MemoryEnvelope[MemoryPersonaData]:
    record = memory_persona.persona(session_id, store=memory_store(), **_scope_kwargs(scope))
    return MemoryEnvelope(data=MemoryPersonaData(persona=None if record is None else _persona_view(record)))


@_memory_router.get("/sessions/{session_id}/doc")
def get_session_doc(
    session_id: str,
    scope: MemoryScope = Depends(memory_scope),
) -> MemoryEnvelope[MemoryDocData]:
    content, revision = read_memory_doc(session_id, store=memory_store(), **_scope_kwargs(scope))
    return MemoryEnvelope(data=MemoryDocData(content=content, revision=revision))


@_memory_router.put("/sessions/{session_id}/doc", response_model=None)
def put_session_doc(
    session_id: str,
    body: MemoryDocWrite,
    scope: MemoryScope = Depends(memory_scope),
) -> MemoryEnvelope[MemoryDocData] | JSONResponse:
    try:
        revision = merge_save(
            session_id,
            body.content,
            body.expectedRevision,
            store=memory_store(),
            **_scope_kwargs(scope),
        )
    except StoreConflictError as error:
        return JSONResponse(status_code=409, content={"code": error.code, "message": str(error)})
    return MemoryEnvelope(data=MemoryDocData(content=body.content, revision=revision))


@_memory_router.delete("/sessions/{session_id}")
def purge_session(
    session_id: str,
    keepAssets: bool = Query(default=False),
    scope: MemoryScope = Depends(memory_scope),
) -> MemoryEnvelope[MemoryPurgeData]:
    report = memory_store().purge_session(
        session_id,
        keep_assets=keepAssets,
        **_scope_kwargs(scope),
    )
    return MemoryEnvelope(
        data=MemoryPurgeData(
            messages=report.messages,
            atoms=report.atoms,
            scenes=report.scenes,
            personas=report.personas,
            documents=report.documents,
            shardsRemoved=report.shards_removed,
        )
    )


@_memory_router.get("/recall", response_model=None)
def recall(
    q: str = Query(min_length=1),
    topK: int = Query(default=5, ge=1, le=50),
    session_id: str | None = Query(default=None),
    strategy: Literal["hybrid", "bm25", "vector"] = Query(default="hybrid"),
    scope: MemoryScope = Depends(memory_scope),
) -> MemoryEnvelope[MemoryRecallData] | JSONResponse:
    store = memory_store()
    scope_values = _scope_kwargs(scope)
    started = perf_counter()
    embedder = _configured_embedder()
    hits: list[tuple[str, SearchHit]] = []
    try:
        for target in _recall_sessions(store, scope, session_id):
            for document, score in search(
                target,
                q,
                top_k=topK,
                strategy=RecallStrategy(strategy),
                embedder=embedder,
                store=store,
                **scope_values,
            ):
                hits.append((target, (document, score)))
    except MemoryRecallError as error:
        return JSONResponse(status_code=503, content={"code": error.code, "message": str(error)})
    hits.sort(key=lambda item: (-item[1][1], _recall_hit_id(item[1][0])))
    selected = hits[:topK]
    took_ms = (perf_counter() - started) * 1000.0
    top_score = selected[0][1][1] if selected else 0.0
    _recall_metrics.record(hits=len(selected), top_score=top_score, latency_ms=took_ms)
    return MemoryEnvelope(
        data=MemoryRecallData(
            hits=[_recall_hit(session, document, score) for session, (document, score) in selected],
            topScore=top_score,
            tookMs=took_ms,
        )
    )


@_memory_router.get("/metrics")
def recall_metrics() -> MemoryEnvelope[MemoryMetricsData]:
    snapshot = _recall_metrics.snapshot()
    return MemoryEnvelope(
        data=MemoryMetricsData(
            recall_hit_count=snapshot.hit_count,
            top_score=snapshot.top_score,
            latency_ms=snapshot.latency_ms,
        )
    )


def _scope_kwargs(scope: MemoryScope) -> dict[str, str]:
    return {"team_id": scope.team_id, "agent_id": scope.agent_id, "user_id": scope.user_id}


def _configured_embedder() -> Embedder | None:
    if _settings.embedding_base_url is None or _settings.embedding_api_key is None:
        return None
    return build_embedder(_settings)


def _recall_sessions(store: MemoryStore, scope: MemoryScope, session_id: str | None) -> tuple[str, ...]:
    if session_id is not None:
        return (session_id,)
    kwargs = _scope_kwargs(scope)
    return tuple(sorted(set(store.sessions(**kwargs)) | set(store.atom_sessions(**kwargs))))


def _recall_hit_id(document: object) -> str:
    atom_id = getattr(document, "atom_id", None)
    return atom_id if isinstance(atom_id, str) else getattr(document, "message_id", "")


def _recall_hit(session_id: str, document: object, score: float) -> MemoryRecallHitView:
    atom_id = getattr(document, "atom_id", None)
    if isinstance(atom_id, str):
        kind = "atom"
        hit_id = atom_id
        text = getattr(document, "content")
    else:
        kind = "message"
        hit_id = getattr(document, "message_id")
        text = getattr(document, "message")
    return MemoryRecallHitView(sessionId=session_id, kind=kind, id=hit_id, text=text, score=score)


def _atom_view(atom: memory_atoms.MemoryAtom) -> MemoryAtomView:
    return MemoryAtomView(
        atomId=atom.atom_id,
        kind=atom.kind,
        content=atom.content,
        priority=atom.priority,
        sceneName=atom.scene_name,
        version=atom.version,
        sourceMessageIds=list(atom.source_message_ids),
        timestamps=list(atom.timestamps),
        createdAt=atom.created_at.isoformat(),
        updatedAt=atom.updated_at.isoformat(),
    )


def _scene_view(record: memory_scenes.SceneRecord) -> MemorySceneView:
    return MemorySceneView(
        path=record.path,
        sceneName=record.scene_name,
        summary=record.summary,
        priority=record.priority,
        atomVersions=[
            MemoryAtomVersionView(atomId=atom_id, version=version)
            for atom_id, version in record.atom_versions
        ],
        updatedAt=record.updated_at.isoformat(),
    )


def _persona_view(record: memory_persona.PersonaRecord) -> MemoryPersonaView:
    return MemoryPersonaView(
        sessionId=record.session_id,
        content=record.content,
        version=record.version,
        updatedAt=record.updated_at.isoformat(),
    )


app.include_router(_memory_router)
app.include_router(create_knowledge_router(memory_scope, memory_store))
app.include_router(create_mcp_router(memory_scope, memory_store, _configured_embedder, lambda: _settings))
app.include_router(create_run_stream_router(_settings, _run_state, _trace_exporter))
