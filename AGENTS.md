# Repository Instructions

## Scope

These instructions apply to the entire repository.

## Project

- Right-Hand is an AI canvas platform. A Java control plane (Spring Boot) owns tasks, canvas
  state, billing, audit, and progress delivery; a Python AI plane (`right-hand-core`) owns model
  inference, LangGraph orchestration, memory, and knowledge.
- The planes communicate over HTTP/JSON against one committed contract in `contracts/openapi`;
  the internal run-delta channel is gRPC server-streaming governed by
  `contracts/proto/right_hand/agent/v1/run_stream.proto` (decision recorded in
  `contracts/proto/apis_api_agent_v1.md`), while OpenAPI stays the source of truth for
  request/response APIs.
- Build: Java 25, Spring Boot 4.2 (BOM imported once in the root build; versions in
  `gradle/libs.versions.toml`), Gradle 9.9.3 wrapper, group `cn.tolim`, base package
  `cn.tolim.righthand`. Python is a uv workspace requiring 3.11+.
- When a structural decision changes, update this file and the matching rule in the same change.

## Java Modules

Each module is registered in `settings.gradle` as a `java-library` subproject; only
`right-hand-portal` and `right-hand-mgt` apply the Spring Boot plugin and boot.

| Module | Role |
| ------ | ---- |
| `right-hand-communal` | Error codes, money type, pagination, shared utilities |
| `right-hand-domain` | Domain model and port interfaces; no framework dependencies |
| `right-hand-infra` | PostgreSQL, Redis Stream, HTTP client, event publishing adapters |
| `right-hand-canvas` | Canvas state, operation synchronization, and canvas/asset transfer (import, export, share, upload) |
| `right-hand-task` | Task worker: queueing, retry, billing, persistence |
| `right-hand-plugin` | Channel host: cuckoo4j multimodal providers + LangChain4j LLM channels |
| `right-hand-agent` | Agent gateway: forwards runs and memory-kernel phases to Python, validates returned operations |
| `right-hand-sse` | SSE progress push |
| `right-hand-ops` | Operations: audit and billing (owns its JDBC repositories) |
| `right-hand-request` | Shared transport types, filters, and module assembly; no business logic |
| `right-hand-portal` | Bootable user-facing API service; owns the portal controllers (`cn.tolim.righthand.portal`) |
| `right-hand-mgt` | Bootable management API service; owns the management controllers (`cn.tolim.righthand.mgt`) |
| `api-docs` | OpenAPI document generation and validation; no business code |

Dependency direction: `portal`/`mgt` → `request` + `infra` + the core modules their controllers
use; `request` → the six core modules; core modules → `domain` + `communal`; `infra` → `domain` +
`communal`. `domain` and `communal` must not depend
on a framework. `plugin` owns `cn.tolim:cuckoo4j-*` 0.1.x and translates between domain channel
types and cuckoo4j contracts; no other module depends on it. `api-docs` is a documentation-only
module with no project dependencies. Module sources live under `cn.tolim.righthand.<module>`;
the boot entries are `cn.tolim.righthand.portal.PortalApplication` and
`cn.tolim.righthand.mgt.MgtApplication`, both with `scanBasePackages = "cn.tolim.righthand"`. All business API routes start with
`/apis/right-hand.tolim.cn/v1`, derived from `cn.tolim.righthand.communal.web.ApiPaths.PREFIX` on
the Java side and `config.api.API_PREFIX` on the Python side.

## Python Workspace

`right-hand-core` is a uv workspace:

| Package | Role |
| ------- | ---- |
| `right-hand-core-base` | Entry assembly, configuration, contract mirror, observability |
| `right-hand-core-inference` | Unified model API gateway; calls external APIs only |
| `right-hand-core-agent` | LangGraph orchestration and the memory kernel; depends on inference |
| `right-hand-core-memory` | Memory write, retrieval, context assembly, knowledge base |

- Source lives directly in `src/<domain>/`; do not add a wrapper package under a member.
- `right-hand-core-base/src/contracts/agent_api.py` mirrors the OpenAPI document; a contract
  change updates both in the same change.
- uv is not installed in this environment; do not claim a Python check that did not run.

## Web Workspace

`right-hand-web` is an npm workspaces monorepo scaffolded from the BrainID web workspace
(`apps/*`, `packages/*`, `e2e`). Run npm commands from `right-hand-web/`.

| Workspace | Role |
| --------- | ---- |
| `apps/portal` | Umi Max SPA (port 4200) proxying `right-hand-portal` (8080); placeholder route only |
| `apps/mgt` | Umi Max SPA (port 4300) proxying `right-hand-mgt` (8081); placeholder route only |
| `packages/api-client` | OpenAPI client generated from `api-docs/openapi/v3_0/apis_api_v1.json` |
| `packages/site-*` | Shared placeholders: `site-utils`, `site-i18n`, `site-ui`, `site-authentication` |
| `e2e` | Playwright suite; no specs yet |

- The apps and shared `site-*` packages are structural placeholders; no business modules or
  shared implementations exist yet.
- `@right-hand/api-client` is generated with `npm run openapi:generate` (openapi-generator-cli,
  version pinned in `openapitools.json`); `entry/index.ts` is hand-written.
- Web verification: `npm run typecheck` and `npm test`; neither is part of `./gradlew build`.

## Out of Scope (v1)

Realtime collaboration (WebSocket presence). Frontend apps exist only as the unimplemented
`right-hand-web` skeleton.

## Capabilities

- Canvas: operation envelope with preconditions, version fences, edit leases (HTTP acquire/renew/
  release with the session actor) and mutation receipts; version history and restore with
  title/viewport snapshot documents; node type catalog; ZIP import/export; expiring share links
  with field whitelists; anonymous asset reads bound to a share token; comments, presence
  heartbeats, node media versions and templates; storyboards (scenes/shots), timeline
  (tracks/clips with overlap validation) and world scenes stored as validated scene JSON.
  Multi-write operation batches commit atomically (canvas, document and receipt); leases acquire
  via CAS, background writes carry an explicit system actor, and automatic snapshots run every
  minute with 200 retained entries.
- Tasks and progress: Redis Stream worker with retries, checkpoints, approvals and cancel/forfeit;
  approvals require `approval.admin`, take the decision actor from the session, expose a pending
  list and close pending approvals on cancel; batch submission (≤50) with all-or-nothing
  pre-validation; usage summaries and wallet limits (`QUOTA_EXCEEDED`); SSE snapshot/status/
  progress/result/error with sequence replay; token streaming (`task.delta`; both journals retain
  512 events, transport coalesces at 64 chars). Submissions are idempotent per request hash
  (V36 partial unique index) and enqueue after commit; settlement, operation application and
  terminal transitions share one transaction; cancellation is a conditional transition that never
  overwrites terminal states; agent runs emit coarse progress stages; SSE relays across instances
  over Redis pub/sub (`RIGHT_HAND_SSE_BROADCAST_REDIS`).
- Channels and media: lazily assembled DB channel settings (LangChain4j LLM, cuckoo4j media),
  AES-GCM channel secrets, channel administration (CRUD, model settings), protocol/plugin
  registries with sha256 and rollback, async provider polling with cancellation reconciliation;
  ImageIO derivatives and watermark; FFmpeg CONCAT/TRIM/FRAME with a stream-copy fast path,
  optional SRT subtitle burn-in (cues validated against ASS injection), validated media task
  submission (canvas conflict, estimate, async only for video), full channel listing in mgt,
  AUDIO/TTS via the OpenAI-compatible `/audio/speech` provider, channel health and usage
  aggregation from a per-invocation ledger (V34); voice profiles store a provider voice id
  (V35) that media submission resolves into the TTS `voice` option, while subject profiles
  reference assets only. ffmpeg resolves lazily and the runtime images ship it; channel gateway
  holders rebuild on settings changes; scheduled maintenance reaps soft-deleted assets and
  expired chunked uploads.
- Agent and tools: LangGraph graph with a tool-calling loop (builtin, MCP and CDP browser tools,
  ≤6 steps, cancellation at LLM and tool boundaries), sessions/steering, subagents, teams + A2A,
  cron, skill/tool/prompt registries; MCP client with lifecycle-managed connections plus a
  read-only `/apis/right-hand.tolim.cn/v1/mcp` server; `run_subagent` and `team_dispatch` tools,
  an automation scheduler with `/automations` endpoints, tool allowlist, per-tool timeout and
  bounded retry, human-in-the-loop tool approvals (pending → approve/reject → checkpoint resume),
  file-backed checkpoint resume, plan-channel tool progress; moderation gate; optional Langfuse
  export that never includes prompt text. Java closes the tool-approval loop:
  `AGENT_TOOL_APPROVAL_REQUIRED` maps to a resumable failure and
  `/apis/right-hand.tolim.cn/v1/approvals/tool-calls/{taskId}/{token}/approve|reject`
  (approval.admin) forwards the decision and resubmits the run with the checkpoint.
- Memory and knowledge: SQLite WAL + JSONL shards, four-dimension isolation, document CAS, L0-L3
  memory with RRF recall and budgets; per-scope corpora caches refreshed by DB revision counters;
  Markdown/wikilink knowledge pages with BM25 search and a link graph; RAG ingestion with
  paragraph/sentence chunking, optional embeddings and BM25+vector RRF chunk search;
  joint memory+knowledge recall with `memory://` / `knowledge://` citations; optional LLM
  extraction with a deterministic fallback.
- Authentication: `right-hand-portal` and `right-hand-mgt` log in through BrainID OIDC
  (authorization code, Spring Session) using `RIGHT_HAND_AUTH_BASE_URL` and per-service
  `RIGHT_HAND_PORTAL_CLIENT_*` / `RIGHT_HAND_MGT_CLIENT_*`; secrets stay in the environment.
  Authorization is a single-enterprise RBAC model (`users`, `roles`, `permissions` with ADMIN/USER
  seeds): first login provisions a local user (bootstrap admins via
  `RIGHT_HAND_BOOTSTRAP_ADMIN_SUBJECTS`), mgt requires `mgt.access` plus domain permissions,
  disabling a user revokes sessions, anonymous share/asset reads are share-token bound, API errors
  return 401/403 JSON, CSRF tokens are issued to SPAs, and sessions persist in Redis. A
  fail-closed account-status filter checks disabled users on every request. Java→Python calls
  carry `X-Right-Hand-Token`; Python rejects unauthenticated `/apis/**` calls when configured.
- Memory kernel: `POST /apis/right-hand.tolim.cn/v1/kernel/chat` runs moderation → recall → generation → user/assistant
  L0 dual write; `POST /apis/right-hand.tolim.cn/v1/kernel/recall` and `/apis/right-hand.tolim.cn/v1/kernel/remember` are the recall and write-back
  phases for caller-hosted generation. `MemoryMaintenance` starts with the app
  (`RIGHT_HAND_MEMORY_MAINTENANCE_ENABLED`, 60s tick) and retries consolidation; `/apis/right-hand.tolim.cn/v1/runs`
  records the prompt before the graph and the assistant text after through the same kernel
  helpers; Java `MediaTaskService` calls recall before provider generation and remember after
  success, failing the task into retry when either phase fails. Runs read and write memory
  through the configured store (process-local defaults remain only as a fallback), recall tools
  (`memory_recall_search`, `memory_scene_search`, `memory_scene_read`) join the run registry,
  `POST /apis/right-hand.tolim.cn/v1/sessions/{sessionId}/steering` feeds the run queue,
  sessions, automations and run receipts persist across restarts, and maintenance sweeps every
  stored scope.
- Notifications: per-user inbox plus mgt broadcasts (V30), emitted on approval creation/decision
  and quota allocation.
- Ops and storage: ledger-based billing with admin-allocated quotas (no self-service top-up;
  `billing.admin`), seeded enterprise wallet, audited actors, usage aggregation; Actuator health
  probes, token-protected Prometheus scraping, traceId propagation; Redis or in-memory rate
  limiting on write endpoints; V31 foreign keys; local or S3-compatible object storage;
  Testcontainers for PostgreSQL and Redis; GitHub Actions CI plus Docker/Compose, where CI builds
  both images, smoke-tests `docker compose config`, rejects committed OpenAPI drift and runs every
  python member suite (including inference) through uv.

## Contract (v1)

- `contracts/openapi/apis_api_agent_v1.json` is the single source of truth for the Java↔Python
  contract; the Java public surface is generated from springdoc fragments into
  `api-docs/openapi/v3_0/apis_api_v1.json` and drift-checked in CI. Frozen: the `Operation`
  envelope, the `TaskStatus` state machine (terminal SUCCEEDED/FAILED/CANCELLED), SSE event names
  and payloads, and canonical lowercase UUID identifiers.
- v1.1 adds preconditions, replayed receipts, SSE sequence replay and checkpoints; v1.2 adds
  idempotent cancel; v1.3 adds `POST /apis/right-hand.tolim.cn/v1/runs/stream` (`run.delta` →
  `run.completed`) and the client-side `task.delta` event; v1.4 adds the memory-kernel faces
  (`/kernel/chat`, `/kernel/recall`, `/kernel/remember`); v1.5 migrates every business path to
  the `/apis/right-hand.tolim.cn/v1` prefix (breaking; `/health` stays outside); v1.6 covers the
  full Python surface (skills, memory incl. citations, knowledge, MCP), adds `RUN_IN_PROGRESS`
  409 semantics and aligns preconditions (`fields` minItems 1); v1.7 documents knowledge RAG
  ingestion, sources and chunk-level hybrid search with citations; v1.8 adds subagent/team tools,
  automation endpoints and tool-approval (HITL) endpoints; v1.9 adds session steering and
  enable/disable endpoints, recall budget parameters and the documented tool-approval error codes.
  The per-version changelog lives in `contracts/openapi/CHANGELOG.md`.
- Operation batches apply atomically in array order; a version or type mismatch rejects the batch.
  A contract version bump is a contract change; never silently alter v1 schemas or paths.
- The proto channel mirrors the frozen v1 SSE semantics (`run.delta` → `StreamRunResponse.delta`,
  `run.completed` → `StreamRunResponse.completed`), keeps canonical lowercase UUID identifiers and
  the operation envelope, and carries the internal token as call metadata. Runtime adoption is
  staged with HTTP/SSE as the fallback; the public SSE surface is unchanged.

## Build and Verification

- Java: `./gradlew build`. Module dependency direction is enforced by `verifyModuleDependencies`;
  `communal` and `domain` enforce JaCoCo gates (90% / 95%).
- API docs: `./gradlew :api-docs:generateOpenApiDocs` regenerates the committed
  `api-docs/openapi/v3_0/apis_api_v1.json` from the `:right-hand-portal` and `:right-hand-mgt`
  springdoc fragments;
  `validateOpenApiDocs` runs with `check` and `assemble` and fails when a path leaves the
  `/apis/right-hand.tolim.cn/v1` prefix.
- Contract: `npx --yes @redocly/cli lint contracts/openapi/apis_api_agent_v1.json`.
- Proto: `buf lint contracts/proto` and `buf breaking contracts/proto --against '.git#branch=main'`
  once the buf CLI is installed; no protobuf toolchain exists in this environment.
- Python: `PYTHONPATH=right-hand-core/right-hand-core-memory/src python3 -m unittest discover -s right-hand-core/right-hand-core-memory -p "test_*.py"`.
  Per-member unittest suites are the pattern; report only checks that actually ran. Agent suite:
  `PYTHONPATH=right-hand-core/right-hand-core-base/src:right-hand-core/right-hand-core-agent/src:right-hand-core/right-hand-core-memory/src:right-hand-core/right-hand-core-inference/src python3 -m unittest discover -s right-hand-core/right-hand-core-agent -p "test_*.py"`.
  Base suite: same `PYTHONPATH`, `-s right-hand-core/right-hand-core-base`.
  Inference suite: same `PYTHONPATH`, `-s right-hand-core/right-hand-core-inference`.
- Report a task as done only when every applicable check passes; if one cannot run, say so.

## Rule Loading

Read the matching rule under `.agents/rules/` before changing files:

- `code-style`, `defensive-programming`, `testing`, `comment`, `logging`: source and test changes.
- `dependencies`: adding, replacing, or removing a dependency.
- `security`, `encryption`, `authentication-session`: secrets, authorization, auth, cryptography.
- `database`, `web`, `api-routing`, `error-handling`: schemas, HTTP surfaces, routes, errors.
- `frontend-ui`: frontend code (none exists).
- `commit`, `pull-request`: staging/committing and drafting a pull request.

Rules are mandatory; a nested `AGENTS.md` overrides within its directory.

## Workflow

- Inspect existing code and contracts before adding abstractions or dependencies.
- Keep changes scoped; do not reformat or refactor untouched code.
- Run the documented verification after each change; skip it only when the user waives testing.
- Use the `review` skill for reviews and the `commit` skill only when the user asks to commit.
- Commit on `main` unless a separate feature branch is explicitly requested.
