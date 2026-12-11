# Repository Instructions

## Scope

These instructions apply to the entire repository.

## Project

- Right-Hand is an AI canvas platform. A Java control plane (Spring Boot) owns tasks, canvas
  state, billing, audit, and progress delivery; a Python AI plane (`right-hand-core`) owns model
  inference, LangGraph agent orchestration, and memory.
- Java and Python communicate over HTTP/JSON against one committed contract in
  `contracts/openapi`. `contracts/proto` is reserved for a future high-throughput channel; do not
  add protocol definitions there until that decision is recorded here.
- Fixed build decisions: Java 25 toolchain, Spring Boot 4.2 (Gradle plugin, dependency BOM
  imported once in the root build; versions centralized in `gradle/libs.versions.toml`),
  Gradle 9.9.3 wrapper, group `cn.tolim`, base package
  `cn.tolim.righthand`. The Python side is a uv workspace requiring Python 3.11+.
- When a structural decision changes, update this file and the matching rule in the same change.

## Java Module Layout

Register every module in `settings.gradle`; each is a `java-library` subproject with the
root-managed toolchain and Spring Boot BOM. Only `right-hand-app` applies the Spring Boot plugin
and boots.

| Module | Role |
| ------ | ---- |
| `right-hand-communal` | Error codes, money type, pagination, shared utilities |
| `right-hand-domain` | Domain model and port interfaces; no framework dependencies |
| `right-hand-infra` | PostgreSQL, Redis Stream, HTTP client, event publishing adapters |
| `right-hand-canvas` | Canvas state and operation synchronization |
| `right-hand-task` | Task worker: queueing, retry, billing, persistence |
| `right-hand-plugin` | Model channel host: cuckoo4j multimodal provider facade for image/video/audio/embedding + Java SPI; LLM chat channels via Spring AI / LangChain4j |
| `right-hand-agent` | Agent gateway: forwards requests to Python, validates returned operations |
| `right-hand-sse` | SSE progress push |
| `right-hand-ops` | Operations: audit and billing |
| `right-hand-request` | Controllers and module assembly; no business logic |
| `right-hand-app` | The only bootable Spring Boot module |

Dependency direction: `right-hand-app` → `request` + `infra`; `right-hand-request` → the six
core modules; core modules → `domain` + `communal`; `infra` → `domain` + `communal`.
`right-hand-domain` and `right-hand-communal` must not depend on a framework.

- `right-hand-plugin` hosts multimodal channels with `cn.tolim:cuckoo4j-*` 0.1.x (capability
  matching, generation planning, explicit compression, cost estimation, provider adapters).
  `communal` and `right-hand-domain` must never depend on it; the plugin translates between the
  domain channel types (`Channel`, `ChannelRequest`, `ChannelResponse`, `ChannelCost`) and
  cuckoo4j contract types.

## Python Workspace

`right-hand-core` is a uv workspace. Members and their dependency direction:

| Package | Role |
| ------- | ---- |
| `right-hand-core-base` | Entry assembly, configuration, shared contracts, observability; depends on the other three members |
| `right-hand-core-inference` | Unified model API gateway; calls external APIs only |
| `right-hand-core-agent` | LangGraph orchestration; depends on inference |
| `right-hand-core-memory` | Memory write, retrieval, context assembly |

- Package source lives directly in `src/<domain>/` (for example
  `right-hand-core-inference/src/llm/`). Do not reintroduce a single wrapper package such as
  `src/right_hand_core_*/` under a member.
- `right-hand-core-base/src/contracts/agent_api.py` is a hand-maintained mirror of the committed
  OpenAPI document. A contract change updates the OpenAPI file and the Pydantic models in the
  same change.
- uv is not installed in the current environment; do not claim a Python verification that could
  not run.

## Out of Scope (v1)

- Frontend applications and realtime collaboration (WebSocket presence). Everything else listed
  below is in scope and implemented:

## Implementation Decisions (v1)

- Channel capabilities are assembled lazily from DB channel settings on first use
  (`ChannelGatewayHolder`): LLM models via LangChain4j, media/embedding via cuckoo4j providers
  built from `channel_models` rows, api keys decrypted through the communal AES-GCM facade using
  `RIGHT_HAND_CHANNEL_SECRET_KEY`. Media capability profiles use per-modality defaults; price
  profiles come from `price_profile` JSON.
- `TaskWorker` starts automatically with the application (`right-hand.worker.enabled`, default
  true, disabled in tests) and runs maintenance loops for retry promotion and stale-message
  reclaim.
- Approvals are wired into execution: a run flagged `requireApproval` parks as a PENDING
  approval with its operations; approval applies operations/settles, rejection fails/releases.
- Observability: Actuator, Prometheus registry and optional OTLP metrics export via Micrometer;
  distributed tracing is not configured.
- Integration tests use Testcontainers for PostgreSQL and Redis and are disabled when Docker is
  unavailable.
- Object storage: `LocalFileObjectStorage` is the default; an S3-compatible adapter (AWS SDK v2,
  endpoint override covers OSS) is selected with `right-hand.storage.type=s3`.
- Canvas additions: `CanvasDocument` (title/viewport) with `canvas.update` operations, DB-backed
  edit leases (`canvas_edit_leases`), mutation receipts carry digest/result/baseRevision for
  replayed responses, and lifecycle endpoints (create/list/delete, ETag, sync-status).
- Canvas collaboration wave: read-only node type catalog (13 built-in types,
  `GET /v1/canvas-node-types`), ZIP import that round-trips the export archive (in-memory parse,
  entry/size caps, asset re-registration), and share field whitelists persisted in
  `canvas_shares.fields` (`title`, `viewport`, `nodes`, `edges`).
- Media pipeline: `MediaTaskService` handles `kind=media` tasks through `ChannelGateway` (artifact
  registration, checkpoints, actual-cost settlement, admission limiter); async providers reconcile
  through `ProviderPollingService` and `AsyncChannelGateway`. Pricing rules live in
  `right-hand-ops/pricing/default-pricing.json`; cancellation supports forfeit.
- Media libraries: `ImageDerivativeService` (JDK ImageIO, crop/resize/rotate/format/watermark,
  byte and pixel caps) stores derived assets with the source task/canvas linkage; `voice_profiles`
  and `subject_profiles` endpoints manage metadata plus reference assets only (no provider-side
  cloning).
- Video composition: FFmpeg-backed CONCAT/TRIM/FRAME over stored `video/mp4` assets
  (`POST /v1/assets/video-compositions`) with fixed argv, timeout/size caps, a private temp
  workspace and cleanup; the binary comes from `right-hand.media.ffmpeg-path` (default `ffmpeg`).
- Task submission: `TaskSubmissionService` owns single and batch submission
  (`POST /v1/tasks/batch`, capped at 50, duplicate-canvas and active-task conflicts reject the
  batch before any enqueue; creation is sequential and not a cross-task transaction).
- Agent product surface (library level): sessions/branching, steering queue, subagents,
  teams + A2A bus, cron automations, skill store, tool registry, prompt registry.
- Protocol registry and plugin package store verify sha256 manifests with enable/rollback; native
  vendor protocol payload adapters still require vendor SDK decisions.
- MCP client (Python `mcp` package, spec 2026-07-28 stateless `_meta` model): `server/discover`
  negotiation with legacy `initialize` fallback, stdio + Streamable HTTP transports (SSE/JSON,
  request metadata headers, session id echo), `tools/list` pagination, `tools/call` result
  normalization, and a bridge that registers MCP tools into the agent tool registry.
  Server endpoints come from `RIGHT_HAND_MCP_SERVERS`; no network at import time.
- Token streaming: `llm.chat.stream_complete` consumes OpenAI-compatible SSE; the agent graph
  emits `text` deltas; `HttpAgentGateway.runStreaming` consumes `/v1/runs/stream` and `TaskWorker`
  forwards deltas through `TaskProgressPublisher.delta` into the SSE journal (retained window 512).
  A read-only MCP server at `POST /v1/mcp` exposes knowledge/memory/skill tools, plus canvas/task/
  sync-status reads when `RIGHT_HAND_REQUEST_BASE_URL` is configured; it never exposes writes.
- Observability add-on: optional Langfuse ingestion export (`RIGHT_HAND_LANGFUSE_*`) records only
  trace id, model, token counts, latency and status — never prompt text; unconfigured is a no-op.
- Ops add-on: usage summary/daily endpoints aggregate the existing task and ledger tables; wallet
  billing limits (DAILY/WEEKLY/MONTHLY) are enforced at reservation with `QUOTA_EXCEEDED`, and the
  task list supports provider/model filters plus a per-status summary.
- Browser automation: agent-member `browser` tools speak CDP over `websockets` against
  `RIGHT_HAND_BROWSER_CDP_URL` (ws/wss only); `browser_navigate/evaluate/click/type/screenshot`
  are registered only when configured, bounded by timeout and response caps, and never log page
  content. A real-Chrome smoke test covers navigation, click, typing and PNG capture.
- Content gate: `moderation.gate.check_request` runs before the graph; `RIGHT_HAND_MODERATION_BLOCKED_TERMS`
  blocks locally and an optional OpenAI-compatible moderation endpoint fails closed
  (`AGENT_CONTENT_BLOCKED` / `AGENT_MODERATION_UNAVAILABLE`); prompt text never reaches logs.
- Python memory persists to SQLite (WAL) + JSONL shards (`right-hand.memory_dir`), supports
  four-dimension isolation, doc CAS, recall strategy/timeout, maintenance scheduling, hook cache
  and a `/v1/memory` management API; embeddings come from the inference gateway when configured.
- Knowledge base: the memory member owns `knowledge_pages`/`knowledge_links` in the same SQLite
  store, Markdown ingest with wikilinks, BM25 page search and link-graph reads exposed under
  `/v1/knowledge`; page scope follows the memory team/agent/user headers.

## Contract (v1)

- `contracts/openapi/agent-api.yaml` is the single source of truth for the Java ↔ Python
  interface. Frozen in v1:
  - the `Operation` envelope: `operationId`, `taskId`, `type` (`<domain>.<action>`),
    `target{canvasId, elementId?}`, `params`, `idempotencyKey`, `canvasVersion`;
  - the `TaskStatus` state machine: `PENDING → RUNNING → (RETRYING → RUNNING)* →
    SUCCEEDED | FAILED`; any non-terminal state may move to `CANCELLED`; `SUCCEEDED`,
    `FAILED`, and `CANCELLED` are terminal and immutable;
  - SSE event names and payloads: `task.snapshot`, `task.status`, `task.progress`, `task.result`,
    `task.error`;
  - all identifiers are canonical lowercase UUID strings, matching `format: uuid` in the schema.
- v1.1 (additive): `Operation.preconditions` (field-level expected values plus a snapshot-hash
  fence), `RunResponse.replayed` receipt semantics for idempotent replay, SSE sequence/replay
  (`id` seq + `Last-Event-ID`, `task.snapshot` first frame), and `TaskCheckpoint` carried on
  `RunRequest` / `RunResponse` for resume.
- v1.2 (additive): `TaskStatus` gains `CANCELLED`; `POST /v1/runs/{taskId}/cancel` cancels
  idempotently (204), returns 409 for already-terminal non-cancelled runs, and 404 for unknown
  task ids.
- v1.3 (additive): `POST /v1/runs/stream` streams `run.delta` events (per-channel text deltas)
  followed by exactly one `run.completed` carrying the terminal `RunResponse`; the Java → client
  SSE surface gains `task.delta` (`SseTaskDeltaData`) with the same channel/delta payload. Task
  status semantics are unchanged.
- Operation batches apply atomically and in array order; a canvas version or type mismatch
  rejects the whole batch. A version bump of the contract is a contract change: do not silently
  alter schemas or paths under v1.

## Build and Verification

- Full Java verification: `./gradlew build`.
- Module dependency direction is enforced by the `verifyModuleDependencies` task, which every
  module's `check` task depends on; the layout above is the allowlist.
- `right-hand-communal` and `right-hand-domain` enforce JaCoCo instruction coverage (90% and 95%)
  through `check`; extend the gate module by module as tests land.
- Contract validation: `npx --yes @redocly/cli lint contracts/openapi/agent-api.yaml`. It is not
  wired into Gradle yet; keep it green until it is.
- Python: stdlib `unittest` suites live under each member's `tests` package; the memory member is
  the first wired one. Run
  `PYTHONPATH=right-hand-core/right-hand-core-memory/src python3 -m unittest discover -s right-hand-core/right-hand-core-memory -p "test_*.py"`.
  The workspace integration suite (entry, MCP, memory) runs from `right-hand-core`:
  `PYTHONPATH=right-hand-core-base/src:right-hand-core-agent/src:right-hand-core-memory/src:right-hand-core-inference/src python3 -m unittest discover -s tests2 -t tests2 -p "test_*.py"`.
  No lockfile exists; do not claim a Python check that did not run.
- Report a task as done only when every applicable verification above passes; if one cannot run,
  say so explicitly.

## Rule Loading

Read the rules that apply before changing files:

- `.agents/rules/code-style.md` before writing or changing source code.
- `.agents/rules/dependencies.md` before adding, replacing, or removing a dependency.
- `.agents/rules/defensive-programming.md` before writing or changing production or test code.
- `.agents/rules/security.md` before touching secrets, authorization decisions, or untrusted input.
- `.agents/rules/authentication-session.md` before introducing authentication, sessions, or
  service-to-service credentials.
- `.agents/rules/encryption.md` before introducing cryptography, hashing, or key handling.
- `.agents/rules/web.md` before changing HTTP endpoints or request and response types.
- `.agents/rules/api-routing.md` before changing routes or generated URLs.
- `.agents/rules/database.md` before changing schemas, migrations, storage names, or cache keys.
- `.agents/rules/error-handling.md` before changing exception handling or error responses.
- `.agents/rules/frontend-ui.md` before adding frontend code (no frontend exists yet).
- `.agents/rules/testing.md` before adding or changing tests.
- `.agents/rules/comment.md` before adding, changing, or reviewing comments.
- `.agents/rules/logging.md` before adding or changing log statements.
- `.agents/rules/commit.md` before staging or committing.
- `.agents/rules/pull-request.md` before drafting or creating a pull request.

Rules are mandatory. When a nested `AGENTS.md` gives more specific instructions, follow it within
that directory.

## Workflow

- Inspect existing code and contracts before adding abstractions or dependencies.
- Keep changes scoped; do not reformat or refactor untouched code.
- After completing a change, run the documented verification and report the task as done only
  when it passes. Skip it only when the user explicitly waives testing for that task. If the
  verification cannot run, say so and do not report the task as complete.
- Use the `review` skill for code reviews and pre-commit quality gates.
- Use the `commit` skill only when the user explicitly asks to commit.
- Commit on a dedicated branch, never directly on the main branch, even while the branch is
  unborn.
