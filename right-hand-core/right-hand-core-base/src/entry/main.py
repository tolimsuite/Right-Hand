"""FastAPI entry point for the Right-Hand AI plane."""

import asyncio
import threading
import uuid
from collections.abc import AsyncIterator
from contextlib import asynccontextmanager
from dataclasses import dataclass
from time import perf_counter
from typing import Generic, Literal, TypeVar

from fastapi import APIRouter, Depends, FastAPI, Query, Request, Response
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field

from automations.cron import CronExpression
from browser.tools import shutdown_browser_tools
from automations.runner import AutomationRunner
from automations.scheduler import AutomationScheduler
from automations.store import Automation, AutomationStore
from checkpoint.approvals import ToolApproval, ToolApprovalDecided, ToolApprovalNotFound, ToolApprovalStore
from checkpoint.store import RunCheckpointStore
from config.api import API_PREFIX
from config.settings import Settings
from contracts.agent_api import (
    AutomationCreateRequest,
    AutomationListResponse,
    AutomationRunResponse,
    AutomationView,
    ErrorResponse,
    HealthResponse,
    KernelChatRequest,
    RunRequest,
    RunResponse,
    SessionView,
    SteeringNoteView,
    SteeringRequest,
    TaskStatus,
    ToolApprovalStatus,
    ToolApprovalView,
)
from entry.auth import install_internal_auth
from entry.kernel_routes import create_kernel_router, memory_kernel_error_handler
from entry.knowledge_routes import create_knowledge_router
from entry.mcp_routes import create_mcp_router
from entry.memory_tools import memory_recall_tools
from entry.platform_tools import PlatformHttpClientHolder
from entry.run_execution import (
    RunAdmission,
    RunDependencies,
    begin_run,
    execute_run,
    release_run,
    replayed_response,
)
from entry.run_receipts import RunReceiptStore
from entry.run_stream_routes import create_run_stream_router
from entry.scoped_memory_maintenance import ScopedMemoryMaintenance
from entry.trace_context import install_trace_context
from kernel.service import MemoryKernelError, exchange
from llm.chat import complete as complete_chat
from mcp.manager import McpManager, load_configs
from observability.logging import configure_logging
from observability.tracing import TraceExporter
from retrieval.budget import DEFAULT_MAX_SEARCHES, TurnSearchBudget
from retrieval.embedder import Embedder, MemoryRecallError, build_embedder
from retrieval.hybrid import RecallStrategy, SearchHit, search
from retrieval.joint import RecallCitation, recall_with_knowledge
from retrieval.metrics import RecallMetrics
from sessions.store import AgentSession, SessionStore
from skills.loader import Skill
from skills.store import SkillStore
from steering.queue import SessionRunQueue
from tools.registry import ToolRegistry
from tools.runtime import build_run_tools
from write import atoms as memory_atoms
from write import memory_doc as memory_document
from write import persona as memory_persona
from write import scenes as memory_scenes
from write.extraction import AtomExtractor, build_llm_extractor
from write.memory_doc import merge_save, read as read_memory_doc
from write.persistence import MemoryStore, StoreConflictError, open_store

configure_logging()
_settings = Settings()
_trace_exporter = TraceExporter.from_settings(_settings)
_mcp_manager = McpManager(load_configs())
_sessions = SessionStore(_settings.session_dir)
_steering = SessionRunQueue()
_checkpoints = RunCheckpointStore(_settings.checkpoint_dir)
_tool_approvals = ToolApprovalStore(_settings.tool_approval_dir)
_automation_store = AutomationStore(_settings.automation_dir)
_automation_runner = AutomationRunner(_automation_store)
_automation_router = APIRouter(prefix=API_PREFIX + "/automations", tags=["automations"])
_skill_store = SkillStore()


class _RunState:
    def __init__(self) -> None:
        self.cancelled = False
        self.running = False
        self.lock = threading.RLock()
        self._response: RunResponse | None = None

    @property
    def response(self) -> RunResponse | None:
        with self.lock:
            return self._response

    @response.setter
    def response(self, response: RunResponse | None) -> None:
        with self.lock:
            self._response = response
        if response is not None:
            _receipt_store().record(response)

    def is_cancelled(self) -> bool:
        with self.lock:
            return self.cancelled

    def hydrate(self, response: RunResponse) -> None:
        with self.lock:
            self._response = response


_runs: dict[str, _RunState] = {}
_run_receipts: RunReceiptStore | None = None


def _receipt_store() -> RunReceiptStore:
    global _run_receipts
    if _run_receipts is None:
        _run_receipts = RunReceiptStore(
            _settings.run_receipt_dir,
            max_entries=_settings.run_receipt_max_entries,
            ttl_seconds=_settings.run_receipt_ttl_seconds,
        )
    return _run_receipts


def _known_run_state(task_id: uuid.UUID) -> _RunState | None:
    state = _runs.get(str(task_id))
    if state is not None:
        return state
    receipt = _receipt_store().get(str(task_id))
    if receipt is None:
        return None
    state = _RunState()
    state.hydrate(receipt)
    _runs[str(task_id)] = state
    return state


def _run_state(task_id: uuid.UUID) -> _RunState:
    state = _known_run_state(task_id)
    if state is not None:
        return state
    _prune_run_states()
    state = _RunState()
    _runs[str(task_id)] = state
    return state


def _prune_run_states() -> None:
    limit = _settings.run_receipt_max_entries
    while len(_runs) >= limit:
        completed = next((key for key, state in _runs.items() if state.response is not None), None)
        if completed is None:
            return
        del _runs[completed]


def _run_in_progress() -> JSONResponse:
    return JSONResponse(
        status_code=409,
        content={"code": "RUN_IN_PROGRESS", "message": "run already in progress"},
    )


class _SessionMemoryDocument:
    def __init__(self, session_id: str) -> None:
        self._session_id = session_id

    def read(self) -> str:
        content, _revision = memory_document.read(self._session_id, store=memory_store())
        return content

    def merge_save(self, content: str) -> str:
        _current, revision = memory_document.read(self._session_id, store=memory_store())
        memory_document.merge_save(self._session_id, content, revision, store=memory_store())
        return content


def _run_tools() -> ToolRegistry:
    return build_run_tools(
        _settings,
        doc_tool=_SessionMemoryDocument,
        mcp_manager=_mcp_manager,
        extra_tools=memory_recall_tools(store=memory_store()),
    )


def _run_dependencies() -> RunDependencies:
    return RunDependencies(
        tools=_run_tools, sessions=_sessions, steering=_steering, checkpoints=_checkpoints,
        approvals=_tool_approvals, memory=memory_store(),
    )


class SkillDescriptor(BaseModel):
    name: str
    version: int
    description: str


class SkillsResponse(BaseModel):
    skills: list[SkillDescriptor]


@asynccontextmanager
async def lifespan(application: FastAPI) -> AsyncIterator[None]:
    application.state.platform_http = PlatformHttpClientHolder(_settings.request_timeout_seconds)
    await _mcp_manager.start()
    _receipt_store().prune()
    maintenance = (
        ScopedMemoryMaintenance(store=memory_store(), extractor=_configured_extractor())
        if _settings.memory_maintenance_enabled
        else None
    )
    if maintenance is not None:
        maintenance.start(_settings.memory_maintenance_tick_seconds)
    application.state.memory_maintenance = maintenance
    scheduler = (
        AutomationScheduler(
            _automation_runner,
            _run_automation_sync,
            tick_seconds=_settings.automation_scheduler_tick_seconds,
        )
        if _settings.automation_scheduler_enabled
        else None
    )
    if scheduler is not None:
        scheduler.start()
    application.state.automation_scheduler = scheduler
    try:
        yield
    finally:
        if scheduler is not None:
            scheduler.stop()
        if maintenance is not None:
            maintenance.stop()
        await _mcp_manager.close()
        shutdown_browser_tools()
        await application.state.platform_http.aclose()


app = FastAPI(title=_settings.app_name, lifespan=lifespan)
install_internal_auth(app, _settings)
install_trace_context(app)
app.add_exception_handler(MemoryKernelError, memory_kernel_error_handler)


@app.exception_handler(RequestValidationError)
async def request_validation_error_handler(request: Request, error: RequestValidationError) -> JSONResponse:
    fields = ", ".join(
        ".".join(str(part) for part in detail["loc"]) for detail in error.errors()
    )
    return JSONResponse(
        status_code=400,
        content={"code": "INVALID_REQUEST", "message": fields or "invalid request"},
    )


@app.get("/health")
def health() -> HealthResponse:
    return HealthResponse(status="ok")


@app.get(API_PREFIX + "/skills")
def list_skill_versions() -> SkillsResponse:
    return SkillsResponse(skills=[_descriptor(skill) for skill in _skill_store.list()])


@app.post(
    API_PREFIX + "/sessions/{sessionId}/enable",
    response_model=SessionView,
    responses={404: {"model": ErrorResponse, "description": "unknown session id"}},
)
def enable_session(sessionId: str) -> SessionView | JSONResponse:
    try:
        session = _sessions.enable(sessionId)
    except LookupError:
        return _session_not_found()
    return _session_view(session)


@app.post(
    API_PREFIX + "/sessions/{sessionId}/disable",
    response_model=SessionView,
    responses={404: {"model": ErrorResponse, "description": "unknown session id"}},
)
def disable_session(sessionId: str) -> SessionView | JSONResponse:
    try:
        session = _sessions.disable(sessionId)
    except LookupError:
        return _session_not_found()
    return _session_view(session)


@app.post(
    API_PREFIX + "/sessions/{sessionId}/steering",
    status_code=202,
    response_model=SteeringNoteView,
    responses={404: {"model": ErrorResponse, "description": "unknown session id"}},
)
def enqueue_steering(sessionId: str, body: SteeringRequest) -> SteeringNoteView | JSONResponse:
    try:
        _sessions.get(sessionId)
    except LookupError:
        return _session_not_found()
    note = _steering.enqueue(sessionId, body.text)
    return SteeringNoteView(sessionId=sessionId, text=note.text, enqueuedAt=note.at)


def _session_not_found() -> JSONResponse:
    return JSONResponse(status_code=404, content={"code": "SESSION_NOT_FOUND", "message": "session not found"})


def _session_view(session: AgentSession) -> SessionView:
    return SessionView(
        sessionId=session.id,
        title=session.title,
        enabled=not _sessions.is_stopped(session.id),
        updatedAt=session.updated_at,
    )


@app.post(
    API_PREFIX + "/runs",
    responses={409: {"model": ErrorResponse, "description": "run already in progress"}},
)
async def create_run(request: RunRequest) -> RunResponse:
    state = _run_state(request.taskId)
    admission = begin_run(state)
    if admission == RunAdmission.REPLAYED:
        return replayed_response(state)
    if admission == RunAdmission.RUNNING:
        return _run_in_progress()
    try:
        return await execute_run(request, _settings, state, _trace_exporter,
                                 dependencies=_run_dependencies())
    finally:
        release_run(state)


@app.post(
    API_PREFIX + "/runs/{taskId}/cancel",
    status_code=204,
    responses={
        404: {"model": ErrorResponse, "description": "unknown task id"},
        409: {"model": ErrorResponse, "description": "run already finished"},
    },
)
def cancel_run(taskId: uuid.UUID) -> Response:
    state = _known_run_state(taskId)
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


def _descriptor(skill: Skill) -> SkillDescriptor:
    return SkillDescriptor(name=skill.name, version=skill.version, description=skill.description)


async def _run_automation(automation: Automation) -> None:
    await exchange(
        KernelChatRequest(
            sessionId=f"automation:{automation.name}",
            prompt=automation.prompt,
        ),
        _settings,
        store=memory_store(),
    )


def _run_automation_sync(automation: Automation) -> None:
    # The scheduler owns its worker thread, so asyncio.run has no serving loop to collide with.
    asyncio.run(_run_automation(automation))


@_automation_router.get("")
def list_automations() -> AutomationListResponse:
    return AutomationListResponse(
        automations=[_automation_view(automation) for automation in _automation_store.list()]
    )


@_automation_router.post(
    "",
    status_code=201,
    response_model=AutomationView,
    responses={
        400: {"model": ErrorResponse, "description": "invalid cron expression or automation definition"},
        409: {"model": ErrorResponse, "description": "automation name already exists"},
    },
)
def create_automation(body: AutomationCreateRequest, response: Response) -> AutomationView | JSONResponse:
    try:
        _automation_store.get(body.name)
    except LookupError:
        pass
    else:
        return JSONResponse(
            status_code=409,
            content={"code": "AUTOMATION_EXISTS", "message": "automation already exists"},
        )
    try:
        automation = Automation(
            name=body.name,
            cron=CronExpression.parse(body.cron),
            prompt=body.prompt,
            enabled=body.enabled,
        )
    except ValueError as error:
        return JSONResponse(
            status_code=400, content={"code": "AUTOMATION_INVALID", "message": str(error)}
        )
    try:
        _automation_store.add(automation)
    except ValueError:
        # A concurrent create won the name between the lookup and the insert.
        return JSONResponse(
            status_code=409,
            content={"code": "AUTOMATION_EXISTS", "message": "automation already exists"},
        )
    response.headers["Location"] = f"{API_PREFIX}/automations/{automation.name}"
    return _automation_view(automation)


@_automation_router.delete(
    "/{name}",
    status_code=204,
    responses={404: {"model": ErrorResponse, "description": "unknown automation name"}},
)
def delete_automation(name: str) -> Response:
    try:
        _automation_store.remove(name)
    except LookupError:
        return JSONResponse(
            status_code=404,
            content={"code": "AUTOMATION_NOT_FOUND", "message": "automation not found"},
        )
    return Response(status_code=204)


@_automation_router.post(
    "/{name}/run",
    response_model=AutomationRunResponse,
    responses={
        404: {"model": ErrorResponse, "description": "unknown automation name"},
        400: {"model": ErrorResponse, "description": "prompt rejected by the memory kernel gate"},
        503: {"model": ErrorResponse, "description": "memory kernel unavailable"},
    },
)
async def run_automation(name: str) -> AutomationRunResponse | JSONResponse:
    try:
        automation = _automation_store.get(name)
    except LookupError:
        return JSONResponse(
            status_code=404,
            content={"code": "AUTOMATION_NOT_FOUND", "message": "automation not found"},
        )
    await _run_automation(automation)
    ran_at = _automation_runner.mark_run(name)
    return AutomationRunResponse(name=name, ranAt=ran_at)


@app.post(
    API_PREFIX + "/runs/{taskId}/tool-approvals/{token}/approve",
    responses={
        200: {"model": ToolApprovalView, "description": "approval recorded"},
        404: {"model": ErrorResponse, "description": "unknown task id or approval token"},
        409: {"model": ErrorResponse, "description": "approval already rejected"},
    },
)
def approve_tool_call(taskId: uuid.UUID, token: str) -> Response:
    return _decide_tool_approval(taskId, token, approved=True)


@app.post(
    API_PREFIX + "/runs/{taskId}/tool-approvals/{token}/reject",
    responses={
        200: {"model": ToolApprovalView, "description": "rejection recorded"},
        404: {"model": ErrorResponse, "description": "unknown task id or approval token"},
        409: {"model": ErrorResponse, "description": "approval already approved"},
    },
)
def reject_tool_call(taskId: uuid.UUID, token: str) -> Response:
    return _decide_tool_approval(taskId, token, approved=False)


def _decide_tool_approval(taskId: uuid.UUID, token: str, *, approved: bool) -> Response:
    try:
        approval = _tool_approvals.decide(str(taskId), token, approved=approved)
    except ToolApprovalNotFound:
        return JSONResponse(
            status_code=404,
            content={"code": "TOOL_APPROVAL_NOT_FOUND", "message": "tool approval not found"},
        )
    except ToolApprovalDecided:
        return JSONResponse(
            status_code=409,
            content={"code": "TOOL_APPROVAL_DECIDED", "message": "tool approval already decided"},
        )
    return JSONResponse(status_code=200, content=_tool_approval_view(approval).model_dump(mode="json"))


def _automation_view(automation: Automation) -> AutomationView:
    return AutomationView(
        name=automation.name,
        cron=automation.cron.source,
        prompt=automation.prompt,
        enabled=automation.enabled,
    )


def _tool_approval_view(approval: ToolApproval) -> ToolApprovalView:
    return ToolApprovalView(
        taskId=uuid.UUID(approval.task_id),
        token=approval.token,
        tool=approval.tool,
        argumentsDigest=approval.arguments_digest,
        status=ToolApprovalStatus(approval.status.value),
        createdAt=approval.created_at,
        decidedAt=approval.decided_at,
    )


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


class MemoryCitationView(BaseModel):
    source: str
    identifier: str
    reference: str
    text: str
    score: float
    kind: str
    revision: int
    sessionId: str
    title: str


class MemoryCitationsData(BaseModel):
    citations: list[MemoryCitationView]
    topScore: float
    tookMs: float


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
_memory_router = APIRouter(prefix=API_PREFIX + "/memory", tags=["memory"])


def memory_store() -> MemoryStore:
    global _memory_store
    if _memory_store is None:
        _memory_store = open_store(_settings.memory_dir)
    return _memory_store


@_memory_router.get("/sessions/{sessionId}/atoms")
def list_session_atoms(
    sessionId: str,
    scope: MemoryScope = Depends(memory_scope),
) -> MemoryEnvelope[MemoryAtomsData]:
    records = memory_atoms.listed(sessionId, store=memory_store(), **_scope_kwargs(scope))
    return MemoryEnvelope(data=MemoryAtomsData(atoms=[_atom_view(atom) for atom in records]))


@_memory_router.get("/sessions/{sessionId}/scenes")
def list_session_scenes(
    sessionId: str,
    scope: MemoryScope = Depends(memory_scope),
) -> MemoryEnvelope[MemoryScenesData]:
    records = memory_scenes.scenes(sessionId, store=memory_store(), **_scope_kwargs(scope))
    return MemoryEnvelope(data=MemoryScenesData(scenes=[_scene_view(record) for record in records]))


@_memory_router.get("/sessions/{sessionId}/persona")
def get_session_persona(
    sessionId: str,
    scope: MemoryScope = Depends(memory_scope),
) -> MemoryEnvelope[MemoryPersonaData]:
    record = memory_persona.persona(sessionId, store=memory_store(), **_scope_kwargs(scope))
    return MemoryEnvelope(data=MemoryPersonaData(persona=None if record is None else _persona_view(record)))


@_memory_router.get("/sessions/{sessionId}/doc")
def get_session_doc(
    sessionId: str,
    scope: MemoryScope = Depends(memory_scope),
) -> MemoryEnvelope[MemoryDocData]:
    content, revision = read_memory_doc(sessionId, store=memory_store(), **_scope_kwargs(scope))
    return MemoryEnvelope(data=MemoryDocData(content=content, revision=revision))


@_memory_router.put("/sessions/{sessionId}/doc", response_model=None)
def put_session_doc(
    sessionId: str,
    body: MemoryDocWrite,
    scope: MemoryScope = Depends(memory_scope),
) -> MemoryEnvelope[MemoryDocData] | JSONResponse:
    try:
        revision = merge_save(
            sessionId,
            body.content,
            body.expectedRevision,
            store=memory_store(),
            **_scope_kwargs(scope),
        )
    except StoreConflictError as error:
        return JSONResponse(status_code=409, content={"code": error.code, "message": str(error)})
    return MemoryEnvelope(data=MemoryDocData(content=body.content, revision=revision))


@_memory_router.delete("/sessions/{sessionId}")
def purge_session(
    sessionId: str,
    keepAssets: bool = Query(default=False),
    scope: MemoryScope = Depends(memory_scope),
) -> MemoryEnvelope[MemoryPurgeData]:
    report = memory_store().purge_session(
        sessionId,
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
    timeoutMs: int = Query(default=0, ge=0, le=60000),
    budget: int = Query(default=DEFAULT_MAX_SEARCHES, ge=1, le=10),
    charBudget: int = Query(default=0, ge=0),
    scope: MemoryScope = Depends(memory_scope),
) -> MemoryEnvelope[MemoryRecallData] | JSONResponse:
    store = memory_store()
    scope_values = _scope_kwargs(scope)
    started = perf_counter()
    embedder = _configured_embedder()
    timeout_seconds = None if timeoutMs == 0 else timeoutMs / 1000.0
    search_budget = TurnSearchBudget(budget)
    hits: list[tuple[str, SearchHit]] = []
    try:
        for target in _recall_sessions(store, scope, session_id):
            for document, score in search(
                target,
                q,
                top_k=topK,
                strategy=RecallStrategy(strategy),
                embedder=embedder,
                timeout_seconds=timeout_seconds,
                char_budget=None if charBudget == 0 else charBudget,
                budget=search_budget,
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


@_memory_router.get("/citations", response_model=None)
def recall_citations(
    q: str = Query(min_length=1),
    topK: int = Query(default=5, ge=1, le=50),
    session_id: str | None = Query(default=None),
    includeKnowledge: bool = Query(default=True),
    timeoutMs: int = Query(default=0, ge=0, le=60000),
    scope: MemoryScope = Depends(memory_scope),
) -> MemoryEnvelope[MemoryCitationsData] | JSONResponse:
    store = memory_store()
    started = perf_counter()
    try:
        citations = recall_with_knowledge(
            _recall_sessions(store, scope, session_id),
            q,
            topK,
            include_knowledge=includeKnowledge,
            embedder=_configured_embedder(),
            timeout_seconds=None if timeoutMs == 0 else timeoutMs / 1000.0,
            store=store,
            **_scope_kwargs(scope),
        )
    except MemoryRecallError as error:
        return JSONResponse(status_code=503, content={"code": error.code, "message": str(error)})
    took_ms = (perf_counter() - started) * 1000.0
    return MemoryEnvelope(
        data=MemoryCitationsData(
            citations=[_citation_view(citation) for citation in citations],
            topScore=citations[0].score if citations else 0.0,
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


def _configured_extractor() -> AtomExtractor | None:
    if _settings.inference_base_url is None or _settings.inference_api_key is None:
        return None

    def run(prompt: str) -> str:
        # The maintenance loop owns its worker thread, so asyncio.run has no serving loop to collide with.
        text, _prompt_tokens, _completion_tokens = asyncio.run(complete_chat(prompt, _settings))
        return text

    return build_llm_extractor(run)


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


def _citation_view(citation: RecallCitation) -> MemoryCitationView:
    return MemoryCitationView(
        source=citation.source,
        identifier=citation.identifier,
        reference=citation.reference,
        text=citation.text,
        score=citation.score,
        kind=citation.kind,
        revision=citation.revision,
        sessionId=citation.session_id,
        title=citation.title,
    )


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
app.include_router(_automation_router)
app.include_router(create_kernel_router(lambda: _settings, memory_store, memory_scope))
app.include_router(create_knowledge_router(memory_scope, memory_store))
app.include_router(create_mcp_router(
    memory_scope, memory_store, _configured_embedder, lambda: _settings,
    lambda: app.state.platform_http,
))
app.include_router(create_run_stream_router(_settings, _run_state, _trace_exporter,
                                            _run_dependencies()))
