# Repository Instructions

## Scope

These instructions apply to the entire repository. A nested `AGENTS.md` overrides within its
directory.

## Project

- Right-Hand is an AI canvas platform. The product scope covers canvas editing and operation
  sync, task orchestration and progress delivery, model channels and media generation, agent
  tools and memory, authentication, and operations.
- The previous implementation was removed intentionally in the `refactor` reset. The old code
  remains in git history and is not the current design.
- Do not rebuild the old architecture from history. When the implementation is re-established,
  record the chosen architecture here before or in the same change that introduces it.

## Backend Architecture

- The backend is a Gradle multi-project built from the repository root while the frontend remains
  in `right-hand-web/`. The scaffold contains `right-hand-server`, `right-hand-support`,
  `right-hand-communal`, `right-hand-core`, `right-hand-identity`, `right-hand-project`,
  `right-hand-canvas`, `right-hand-model`, `right-hand-asset`, `right-hand-billing`,
  `right-hand-generation`, `right-hand-assistant`, `right-hand-studio`, `right-hand-skill`,
  `right-hand-audit`, `right-hand-notification`, `right-hand-realtime`, `right-hand-sandbox`,
  `right-hand-runtime`, `right-hand-compute`, `right-hand-admin`,
  `right-hand-provider/right-hand-provider-core`,
  `right-hand-provider/right-hand-provider-openai`,
  `right-hand-provider/right-hand-provider-tokenhub`, `api-docs`, and `deploy`. It contains build
  configuration and module documentation plus the implemented backend slices.
- Backend stack: Java 25, Spring Boot 4.2.0, Gradle 9.9.3, Spring MVC, Spring Security OAuth2
  Resource Server and OAuth2 Client, Spring Data JPA (Hibernate 7.4.x), Liquibase XML, PostgreSQL runtime driver,
  H2 for tests, and springdoc 3.2.1. The deployable entry point is
  `com.righthand.server.RightHandApplication`; the root package is `com.righthand`.
- The implemented backend covers BrainID JWT resource-server authentication with local
  role/permission checks and browser authorization-code+PKCE login, projects and workspaces,
  idempotent canvas operations with revision and change feed, model/provider catalog plus
  channels/routing, pools, libraries, capabilities/bindings and provider operations/monitoring,
  OpenAI-compatible image/text/media adapters, image generation tasks with retry/recovery and
  resumable SSE progress streams, persisted resumable assistant delta streams and agent
  planning/tools/approvals/memory plus assistant governance (budgets, input requests, artifacts,
  source imports, quotes, commands), skill catalog/drafts/versions/dependencies/publication/
  runtime SSE and the versioned runtime-agent/generic runtime module, studio works/episodes/
  stage documents and TEXT/IMAGE/VIDEO/AUDIO/COMPOSITE generation jobs with writeback and
  job-event SSE, billing holds/settlement/refunds plus quotes/multipliers/adjustments/refunds,
  asset uploads/categories/audio/reference audio/style analysis/extraction and local/remote
  storage with soft delete/restore/purge/GC, in-app notifications plus campaigns/notices and
  signed leased webhook delivery, audit logs with filters/export/retention, ticket-authenticated
  WebSocket signals with cluster outbox broadcast/history/presence/heartbeat, the realtime user
  event center (event inbox + SSE + tickets), compute nodes/reservations/queues and
  scene-assistant settings, and platform administration (settings/dictionaries/content
  operations/content review/dashboard/diagnostics/task monitor).
- `right-hand-server` is the only deployable application module. It owns HTTP and WebSocket entry
  points, transport types and converters, security wiring, realtime connections, and scheduled-job
  registration. Domain modules own use cases, domain rules, and persistence. Cross-module calls
  use published services or domain events, never another module's persistence types, and domain
  modules never depend on `right-hand-server`.
- `right-hand-support` is the business-free shared technical foundation. `right-hand-core` owns
  shared Spring infrastructure and security wiring and must not depend on business modules.
- Provider adapters live under `right-hand-provider/` and depend only on
  `right-hand-provider-core`. They translate provider protocols; task state, scheduling, billing,
  and retry remain in business modules. `right-hand-generation` orchestrates generation through
  the provider contracts.
- Capability ownership: `right-hand-identity` owns BrainID integration, principal mapping, local
  user profiles, roles, permissions, local user/role administration and authorization policy
  checks. `right-hand-communal` holds thin cross-domain contracts; `right-hand-model` owns the
  model catalog, capabilities, protocol bindings, channels, routing, model pools/libraries,
  provider operations and request/monitoring read models; `right-hand-asset` owns files,
  references, uploads, categories, audio/reference assets, style analysis and extraction;
  `right-hand-billing` owns quotes, pricing multipliers, ledger, holds, settlement, refunds and
  administrative adjustments (no payment-channel integration); `right-hand-assistant` owns
  sessions, planning, approvals, budgets, input requests, artifacts, source imports, agent runs,
  tools and memory; `right-hand-skill` owns skills, draft/version lifecycle, dependencies,
  resources, publication settings, style analysis and run events; `right-hand-studio` owns
  works, episodes and stage documents; `right-hand-runtime` owns versioned runtime agents,
  bindings, catalog, grants and runtime runs; `right-hand-sandbox` owns Tencent Cloud Agent
  Runtime (AgentSandbox, E2B-compatible) sessions, executions, code/command/file access,
  lifecycle and expired-session cleanup and is consumed by the runtime agent loop;
  `right-hand-compute` owns compute nodes, probes,
  reservations, queues and scene-assistant settings; `right-hand-admin` owns platform
  administration and operations (settings, dictionaries, content operations, content review,
  dashboard, diagnostics and task monitor); `right-hand-audit` owns operation audit;
  `right-hand-notification` owns in-app notifications, campaigns, notices and delivery;
  `right-hand-realtime` owns WebSocket/SSE connections, the user event center, tickets and
  cluster broadcast.
- Supporting modules (`right-hand-audit`, `right-hand-realtime`) must not depend on business
  domains. `right-hand-identity` also must not depend on business domains; resource-owning domains
  may depend on its published identity and policy contracts. `right-hand-assistant` may
  orchestrate domain APIs, but those domains must not depend on it. `right-hand-admin` is a
  cross-domain administration/operations layer: it may depend on domain modules, but no domain
  may depend on it. Its dashboard and task-monitor read models use read-only `JdbcTemplate`
  aggregate queries; all writes go through domain services. Add modules only for concrete
  capabilities and do not create empty source packages before code needs them.
- Authentication is delegated to BrainID. BrainID is the sole identity provider: Right-Hand must
  not build or duplicate login, registration, password recovery, password storage, verification
  codes, or third-party login. `right-hand-identity` is the single module for the BrainID
  OIDC/OAuth2 integration, principal mapping, local roles, permissions, and authorization policy
  checks. Resource-scoped membership remains with its owning domain. It is not a local login
  system. See `.agents/rules/authentication-session.md`.
- Browser login uses BrainID authorization code with PKCE through Spring Security OAuth2 Client
  when enabled. It creates no application-side HTTP session: the callback returns a verified
  access token in a `no-store` response. Login state is one-time and persisted only to enforce
  expiry and replay protection.

## HTTP API and Errors

- All business HTTP routes live under the versioned prefix `/api/v1` and derive it from
  `com.righthand.server.api.ApiPaths`. Do not expose an unprefixed alias for a business route.
- Successful resource responses return the representation directly, or a page object with
  `items`, `page`, `size`, and `total`. Do not wrap successful responses in a `code`/`data`
  envelope.
- The single error envelope is `{code, message, traceId, fieldErrors}`, where `fieldErrors`
  contains `{field, message}` entries. HTTP status carries the failure class. `X-Trace-Id` also
  carries the request trace identifier. Do not add a second error shape.
- SSE endpoints stream committed generation events and workspace changes with database as the
  source of truth. They resume from `afterSeq` or `Last-Event-ID`. Assistant streaming completion
  persists per-delta sequence numbers and provides a resumable run-event stream; client disconnect
  cancels the active run and interrupts the provider stream. Realtime fan-out uses a database
  outbox plus polling for cross-instance delivery (at-least-once; duplicates are possible).
- WebSocket `/ws/realtime?ticket=...` uses a one-time, short-lived, channel-scoped ticket issued
  after the normal REST authorization checks. Optional `afterSeq` replays recent signals from
  the database outbox; connections maintain presence and heartbeat state. WebSocket messages carry
  channel signals only and never expose entity or storage-key data.

## Data and Migrations

- PostgreSQL is the production relational store and H2 in PostgreSQL compatibility mode is used
  by tests. Both are accessed through Spring Data JPA. Do not introduce another relational,
  document, or vector store without recording a decision here first.
- Liquibase XML is the only schema source. The master changelog is
  `right-hand-communal/src/main/resources/db/right-hand-changelog-master.xml`; it includes
  versioned `db/x.y.z-changelog.xml` files. Use `rh_changelog_table` and
  `rh_changelog_lock_table` for Liquibase metadata. Never edit an applied changeset and do not
  add ad-hoc SQL schema files.
- Authentication is stateless request authentication: `right-hand-identity` validates BrainID
  access tokens with the configured issuer, JWKS URI, and audience, then maps verified `iss` and
  `sub` to a local user. New users receive the seeded `USER` role; configured bootstrap admin
  subjects receive `ADMIN`. Local permissions become Spring Security authorities.
- Migration `1.3.0` adds assistant runs, audit logs, notifications, the skill catalog and the
  `audit:read`, `skill:read`, `skill:manage` permissions.
- Migration `1.4.0` adds asset soft deletion and the `model:read` permission.
- Migration `1.5.0` adds assistant agent fields/tool calls/memories, skill runs, notification
  webhook delivery tables and the `skill:execute` permission.
- Migration `1.6.0` adds assistant stream deltas, realtime signal outbox/presence tables, and
  asset provider/purge fields plus cleanup cursors.
- Migration `1.7.0` adds one-time browser login state and studio production works/episodes/stage
  documents plus the `studio:read` and `studio:write` permissions.
- Migration `1.8.0` adds studio generation jobs, skill resources/run steps/input values and
  notification delivery lease fields.
- Migration `1.9.0` adds studio generation job attempts, stage-application revisions and job
  event records.
- Migration `1.10.0` adds assistant governance and artifact tables (approvals, budgets, input
  requests, artifacts/reviews/sources/adoptions, source imports/parts, commands, session events)
  plus session soft deletion and the `assistant:admin` permission.
- Migration `1.11.0` adds skill drafts/dependencies/run events/input requests/publication
  settings/style analysis and the `right-hand-runtime` agent/version/binding/grant/run/event/
  retirement tables; grants `skill:run:read`, `skill:moderate`, `runtime:read`,
  `runtime:manage` and `runtime:execute`.
- Migration `1.12.0` adds model capability/protocol/alias/connection/template/migration, pool,
  library, channel/routing, provider-operation, balance-monitoring, request-log, health/queue,
  function-config and token-dance tables plus model lifecycle columns and model permissions.
- Migration `1.13.0` adds pricing multipliers, quotes, adjustments and refunds, extends the
  balance log with reason/operator columns, and adds billing management permissions.
- Migration `1.14.0` adds asset categories/tags/custom assets/style analysis/audio/reference
  audio/voice library/extraction/storage-config tables and extends `rh_asset` metadata.
- Migration `1.15.0` adds notification preferences, campaigns, campaign recipients and notices,
  extends audit logs with an action column/filter support, and adds notification/audit manage
  permissions.
- Migration `1.16.0` adds the realtime user-event inbox/stream tables and realtime read/write
  permissions.
- Migration `1.17.0` adds compute nodes, probes, health, reservations, queues and scene-assistant
  settings plus compute permissions.
- Migration `1.18.0` adds admin settings, dictionaries, banners, FAQs, prompts, onboarding tours,
  SEO pages, content reviews and diagnostics, and the `admin:manage` permission.
- Migration `1.19.0` adds Tencent Agent Sandbox sessions and executions (`rh_sandbox_session`,
  `rh_sandbox_execution`) plus the `sandbox:read`, `sandbox:write`, `sandbox:execute` and
  `sandbox:manage` permissions.
- Migration `1.20.0` adds nullable `assistant_run_id` to `rh_sandbox_session` so Assistant agent
  runs can reuse a sandbox session without colliding with runtime-run links.
- Asset bytes are stored under `right-hand.asset.storage-root` when
  `right-hand.asset.download-enabled` is true. Metadata remains in `rh_asset`; never expose
  storage keys through API responses. Assets created without local content return
  `ASSET_CONTENT_NOT_FOUND` for content reads.
- Asset downloads are capped by `right-hand.asset.max-download-bytes` (50 MiB default), may be
  restricted by `right-hand.asset.allowed-hosts`, never auto-follow redirects, and remove their
  stored file when the surrounding database transaction fails.

## Current State

- A rebuilt component-only frontend lives under the tracked `right-hand-web/` directory. It
  contains canvas components under `src/components/canvas/`, shared UI components migrated from
  the archived frontend's `src/components/common/` under `src/components/share/`, creation-step
  components under `src/components/steps/`, and the archived `create`, `previz`, `assistant`,
  `atoms`, and `case` groups under `src/components/<group>/`. The archived `studio` group is now
  under `src/components/studio/` (`composer/`, `director/`, `shell/`, `flow/`, `theme/`,
  `skills/`, `free/`, and top-level workspace files), and the archived layout components are under
  `src/components/layout/`. The missing canvas project collection/panel and publication components
  were added under `src/components/canvas/`. All of these are reusable UI components, not pages, and
  must not be migrated into `src/modules/` or given routes. The shared UI is grouped into
  `agent-conversation/`, `billing/`, `composer-send/`, `editor/`, `feedback/`, `liquid-orb/`,
  `media/`, `panels/`, `picker/`, `publication/`, and `viewport/`. Build configuration exists, but
  no page modules or placeholder routes are registered. Store state is migrated under
  `src/stores/` (`canvas/` with studio
  naming removed, plus `assistant-session.ts` and `app.ts`); the archived onboarding store is
  intentionally not migrated. Archival `hooks/` are migrated into `src/hooks/` following the
  archived grouping:
  root hooks directly under `src/hooks/`, and `assistant/`, `studio/`, `previz/`,
  `create-flow-extract-agents/` (formerly `createFlowExtractAgents/`), and
  `create-flow-route-steps/` (formerly `createFlowRouteSteps/`). Archival `types/` are flat under
  `src/types/` (for example `route-like.ts`, `flow.ts`, `canvas-skill-api.ts`, `assistant.ts`,
  `case-plaza.ts`, `notification.ts`, with the former `types/studio.ts` as
  `types/index.ts` and the former `types/index.ts` as `types/creation.ts`). Archival `utils/`
  are migrated into `src/utils/` following the archived grouping: root utilities directly under
  `src/utils/`, the general canvas utilities under `src/utils/canvas/`, and `assistant/`,
  `business/`, `previz/`, `quill/`, `compute/`, `studio/`, and `test-support/` (formerly
  `testSupport/`) subdirectories. Migration tests were copied with the files. Canvas authentication
  and creation persistence keys are centralized in `src/stores/canvas/storage-keys.ts`.
  The archived onboarding content/store and production recharge modal/consumption drawer are
  intentionally not migrated. Reusable shell and modal primitives needed by retained components
  live under `src/components/app/`, `src/components/home/`, `src/components/layout/`, and
  `src/components/modal-title-watermark.tsx`. Flow components render flow nodes through
  `StudioFlowComposerRouter` and do not import page modules. TypeScript uses the root
  `right-hand-web/tsconfig.json`, which
  extends the generated Umi config with `@/*`, `~/*`, `~/composables/*`, `next/*`, and Umi path
  aliases. ESLint uses `right-hand-web/.eslintrc.js` with ESLint 8.57.1, and ignores only the
  generated MediaPipe vision bundle under `src/assets/studio/emotion/vision/`. Code formatting
  uses Prettier 3.10.3 with `right-hand-web/.prettierrc.json` and `right-hand-web/.prettierignore`;
  run `npm run format` from `right-hand-web/` to format. UI styling uses one
  shared `antd-style` instance exported from
  `src/styles/antd-style.ts`, with design tokens exposed through `--ant-*` and `--right-hand-*`
  variables. Legacy global class and DOM contracts are owned by `createGlobalStyle` modules under
  `src/styles/`; they register with `src/styles/global-style-registry.tsx`, which renders every
  registered style once from the root `GlobalStyleHost`. New component-local styles should use
  `createStyles` or `createStaticStyles` instead of adding global modules. No project-owned Less,
  CSS, SCSS, Sass, or Stylus source files remain under `src/`; the only stylesheet import is the
  third-party `quill/dist/quill.snow.css` dynamically loaded by the rich-text editor mount. Home
  and Studio themes use pure TypeScript token configurations wrapped by the shared `ThemeProvider`
  and `StyleProvider`, without reading computed CSS variables at runtime. Local studio-prefixed
  names are removed from canvas, share,
  steps, create, previz, assistant, atoms, and case, while the studio and layout groups intentionally
  retain studio file and component names. Cross-group contracts were aligned during the studio
  migration: old canvas class names map to the current canvas classes, `.studio-workspace*` became
  `.canvas-workspace*`, `data-studio-free-theme*` became `data-canvas-free-theme*`,
  `data-studio-guide` became `data-guide`, and share classes such as
  `studio-publication-badge`, `studio-canvas-liquid-orb`, and `studio-chat-message` use their
  migrated share names. Remaining studio references are mostly file/component names, imports of
  still-unmigrated configuration, and backend tool codes `studio.previz.*`. Brand artwork colors in
  `src/components/atoms/right-hand-mark-styles.tsx` keep literal fallbacks but are overridable
  through the `--right-hand-*` tokens.
  Runtime media is stored under `src/assets/`: `src/assets/studio/` contains the audio reference
  cover, emotion preview model, face detector, and MediaPipe vision runtime; `src/assets/director/`
  contains the mannequin and 10 built-in prop models. Resources are imported through Umi asset
  modules or explicit `new URL` URL sets rather than copied to `public/`; the MediaPipe loader
  script is emitted as an asset by the `emotion-vision-runtime` rule in `config/config.ts`.
- Legacy global styles and fonts are migrated into `src/styles/` by domain (`fonts/`, `tokens/`,
  `base/`, `themes/`, `case/`, `steps/`, `create-flow/`, `feedback/`, and `viewport/`).
  `src/styles/application-styles.tsx` imports style modules in cascade order, and
  `src/styles/global-styles.tsx` provides the root height and margin reset; both are side-effect
  imports from `src/app.tsx`. `themes/surface/` replaces the former `v10/` directory while retaining
  the existing `v10` CSS selectors and variables. Font-family names remain unchanged for
  compatibility, while font files use kebab-case and are emitted from `src/styles/fonts/`.
- The previous frontend package was moved from `right-hand-web/` to `backup/`; `backup/` is
  git-ignored and retained only as local reference, not as the tracked project.
- The notes below describe that archived frontend under `backup/` (formerly
  `right-hand-web/`) with `@umijs/max@4.7.46` and a full
  fork of `the reference component suite`. Page implementations and page-local components live
  under `src/modules/<domain>/<page>/`; cross-page shared components remain under
  `src/components`. The fork was not replaced by simplified local UI.
- The frontend uses `react@19.3.1`, `react-dom@19.3.1`, Ant Design 6 (`antd@6.7.4` resolved by
  the lockfile), `antd-style@4.1.0`, `@ant-design/x@2.10.0`, `@xyflow/react@13.1.0`, TypeScript
  5.9.3, ESLint 8.57.1, and Vitest 5.1.2. The verified local runtime is Node 26.15.0 with npm
  11.21.3;
  `right-hand-web/package-lock.json` is the only lockfile.
- No page modules or routes are currently registered. `src/modules/` is removed, `config/config.ts`
  registers an empty route list, and no placeholder page is mounted. Migrated components, stores,
  hooks, types, utilities, and styles remain reusable source material until real pages are
  implemented. `src/app.tsx` provides the Umi runtime/theme container. Module entries must not
  re-export page implementations from `src/components`; only shared components, themes, hooks, and
  UI primitives may be imported from `src/components`.
- Localization follows BrainID's locale-file layout: Simplified Chinese and US English copy live
  directly in default-exported TypeScript dictionaries at `src/locales/zh-CN/zh-CN.ts` and
  `src/locales/en-US/en-US.ts`. The locale runtime under `src/locales/` provides interpolation,
  persistence (`right_hand:locale`), Ant Design locale selection, and React hooks; component copy
  must use translation keys instead of hardcoded strings.
- Canvas components live under `src/components/canvas`, Studio shell and composer components under
  `src/components/studio`, flow orchestration and composers under `src/components/studio/flow`,
  and Agent components under `src/components/assistant`,
  `src/components/share/agent-conversation`, and `src/components/studio/flow/agent`.
- The current flow implementations live under `src/components/studio/flow/composer` and
  `src/components/studio/flow/agent`; they are not mounted by any route. The pre-fork legacy flow
  runtime, pipeline, composer, and drawer have been removed during consolidation.
  `StudioFlowEditorDrawer` renders a built-in workspace that summarizes the active step's flow
  nodes and locates them on the canvas; it neither depends on a host-injected step renderer nor
  remounts node composers.
- `src/shims/` provides minimal `next`, `next/navigation`, `next/dynamic`, `next/link`,
  `next/image`, and `@ant-design/nextjs-registry` compatibility. `config/config.ts` must keep
  narrow `next/*` aliases before the broad `next` alias.
- Canvas graph state is held in `src/stores/canvas/ui.ts` and persisted in browser `localStorage`
  through `src/utils/studio/mock-api.ts`. The archived Agent session store is migrated at
  `src/stores/assistant-session.ts`.
- Browser storage keys use the `right_hand` prefix with lower snake-case segments.
- The anonymous local Agent uses the real `AgentConversationPanel` shell through
  `src/components/studio/shell/StudioLocalAssistantPanel.tsx`; it adds free-canvas nodes and does
  not expose flow creation. The production server-backed Agent path remains in the fork and is
  not called by the anonymous local component shell.
- Retained Studio topbar components expose only publishing/sharing and a local credit balance. The
  credit balance is fixed local experience data and does not call billing APIs. Login,
  registration, account settings, logout, recharge, and session components remain as source
  material only in `backup/` and are not imported or mounted.
- The backend is a runnable Spring Boot multi-project. Implemented capabilities include BrainID
  JWT authentication with local roles/permissions, browser authorization-code+PKCE login, local
  user/role/permission administration, projects and idempotent canvas operations with change
  feeds, model catalog with channels/routing/pools/libraries/licensing/skus and provider
  operations/balance monitoring/request logs, OpenAI-compatible image/text/media adapters,
  image generation tasks with retry/recovery and resumable SSE, assistant sessions/messages/
  streaming runs/delta resume/agent planning/tools/approvals/memory plus governance (budgets,
  input requests, artifacts, source imports, commands, quotes), skill catalog/versioning/drafts/
  dependencies/publication/runtime SSE and the versioned runtime-agent/generic runtime module,
  studio works/episodes/stage documents and TEXT/IMAGE/VIDEO/AUDIO/COMPOSITE generation jobs
  with writeback and job-event SSE, billing holds/settlement/refunds plus quotes/multipliers/
  adjustments/failure refunds, asset uploads/categories/audio/reference audio/style analysis/
  extraction/storage config with soft delete/restore/purge/GC, in-app notifications plus
  campaigns/notices/webhook delivery, audit logs with filters/export/retention, ticket-authenticated
  WebSocket signals with cluster outbox broadcast/history/presence/heartbeat, the realtime user
  event center (event inbox + SSE + tickets), compute nodes/reservations/queues and scene-assistant
  settings, and platform administration (settings/dictionaries/content operations/content review/
  dashboard/diagnostics/task monitor). The frontend still uses its anonymous browser-local canvas
  and does not call backend endpoints.
- Not yet implemented: frontend API integration (including wiring the browser login endpoints),
  async vendor-specific media job polling, generated-media asset ingestion, and publication
  marketplace workflows. The shipped `http-media-generation` adapter is synchronous.
- Platform-domain extensions deliberately keep several external integrations as persisted
  snapshots/state machines for now: vendor provider operations do not call external HTTP APIs,
  asset style analysis and text extraction have no worker, compute probe/health observations are
  submitted by an administrator rather than polled, and payments/recharges are out of scope per
  explicit instruction.
- The sandbox integration talks to Tencent Cloud Agent Runtime (AgentSandbox). In the default SDK
  auth mode it uses the official Tencent Cloud Java SDK `com.tencentcloudapi:tencentcloud-sdk-java-ags`
  (3.2.72, `AgsClient`) for the control plane: StartSandboxInstance, StopSandboxInstance,
  PauseSandboxInstance, ResumeSandboxInstance, UpdateSandboxInstance, DescribeSandboxInstances and
  AcquireSandboxInstanceToken, with credentials from TENCENTCLOUD_SECRET_ID /
  TENCENTCLOUD_SECRET_KEY (/ optional TENCENTCLOUD_SESSION_TOKEN), region from TENCENT_AGS_REGION and
  optional sdk-endpoint override. The legacy E2B API_KEY mode (TENCENT_AGS_API_KEY +
  auth-mode=API_KEY, E2B-compatible control-plane REST) is retained for compatibility. Code execution
  and file access use Tencent's E2B-compatible envd HTTP protocol (`{port}-{sandboxId}.{domain}`
  `/execute` NDJSON and `/files`) because the official Java SDK does not cover envd; envd tokens
  come from AcquireSandboxInstanceToken (or the API_KEY create/connect response) and are stored
  server-side only. The integration is enabled with RIGHT_HAND_SANDBOX_ENABLED=true (SDK auth is the
  default) (the API key is never stored or returned). When enabled, runtime AGENT runs create one
  sandbox session per run and loop over JSON tool plans (`sandbox_run_code`, `sandbox_run_command`,
  `sandbox_write_file`, `sandbox_read_file`) before terminating the session; when disabled, runtime
  agents keep the single text-provider turn. When enabled, the Assistant agent also registers the
  same four sandbox tools (resolved to an ACTIVE session linked by `assistant_run_id`) and terminates
  its sessions after terminal run transitions; when disabled those tool beans are not registered.

- Tencent Cloud TokenHub integration follows the aid-studio model-adapter pattern: generic
  protocol adapters plus data-driven model protocol bindings, not one Java client per model.
  The official SDK `com.tencentcloudapi:tencentcloud-sdk-java-tokenhub` (3.2.68) remains limited to
  model catalog/online endpoint management (`DescribeModelList` / `DescribeModelEndpointList`) in
  right-hand-model. Inference uses documented HTTP: protocol-level text adapters `tokenhub-chat`,
  `tokenhub-responses`, `tokenhub-anthropic-messages`, and one configurable adapter
  `tokenhub-configurable-http` for IMAGE/VIDEO/AUDIO media. `ModelCatalogService` loads the first
  matching `rh_model_protocol_binding.definition_json` (model capability + resolved protocol) into
  the image/media spec; the request carries it to the generic HTTP interpreter, which renders
  request templates (context vars, defaults, `$each` for reference media), follows task id →
  queryPath → status → resultUrlPaths with bounded polling, reads metadataPaths and maps errors
  through TokenHubErrorMapper. Adding a TokenHub model means adding a definition row, not code.
  Per-model TokenHub protocol classes introduced during development were removed. TextProvider
  contract includes reasoningContent/tool_calls/usage, tool & sampling options, default stream
  callbacks, retryAfter() and opt-in completeWithRetry/streamWithRetry; Image/Media requests carry
  references/operation/parameters, and Image/Media exceptions expose retryAfter().
- Tests cover graph mutations and connection failures, local Agent command proposals, local
  draft helpers, local studio prompt handoff, and core store transitions under
  `src/**/*.test.ts` and `src/**/*.test.tsx`.
- The current frontend has no login, registration, password recovery, account settings, or
  authentication route guard, and no active logout or session controls; it uses an anonymous
  local workspace. Any future sign-in must delegate to BrainID.
- Do not create speculative modules, packages, or directories beyond the approved backend
  scaffold and a concrete need.

## Language

- Use English for identifiers, code comments, commit messages, pull request text, and documents
  intended for agents or contributors.
- Use kebab-case for frontend source, style, and test filenames. Keep framework-reserved
  filenames and generated `.umi*` files unchanged.

## Change Management

- Keep changes scoped. Do not reformat, rename, or refactor untouched code.
- When a structural decision changes, update this file and the matching rule in the same change.
- Never commit secrets, credentials, private keys, or environment-specific values.

## Rule Loading

Read the matching rule under `.agents/rules/` before changing files:

- `code-style`, `defensive-programming`, `testing`, `comment`, `logging`: source and test changes.
- `dependencies`: adding, replacing, or removing a dependency.
- `security`, `encryption`, `authentication-session`: secrets, authorization, authentication,
  cryptography.
- `database`: schemas, migrations, storage names, cache keys.
- `web`, `api-routing`, `error-handling`: HTTP surfaces, routes, error translation.
- `frontend-ui`: frontend code, once a frontend exists.
- `commit`, `pull-request`: staging and committing, drafting a pull request.

Rules are mandatory. Report a conflict between a task and a rule instead of silently ignoring
either.

## Verification

- Run the full frontend verification from `right-hand-web/` after source, resource, contract, or
  build changes:

```text
npm ci
npm run setup
npm run typecheck
npm run lint
npm run format:check
npm test
npm run build
npm ls antd
```

- The component-only frontend currently registers no default page route. Once a page route is
  introduced, `npm run dev` must be used to confirm that the page loads without console errors
  when verifying UI wiring.
- Run the full backend verification from the repository root after backend build or module
  changes:

```text
./gradlew build
```

- Backend tests use H2 and Liquibase XML and do not require a live PostgreSQL or BrainID instance.
  Live startup requires PostgreSQL and BrainID OIDC configuration (see
  `right-hand-server/README.md`). Focused backend tests use
  `./gradlew :right-hand-server:test --tests <fully-qualified-test>`.
- Report only checks that actually ran. Never present a skipped or failed check as passing.
- A task is done only when every applicable check passes or the user explicitly waives it.

## Workflow

- Inspect the current repository state before adding abstractions or dependencies.
- State assumptions when the request leaves a decision open; prefer a question over a guess.
- Use the `review` skill for reviews and the `commit` skill only when the user asks to commit.
- Commit on `main` unless the user asks for a separate branch. Never push, amend, rebase, or
  rewrite history unless the user explicitly asks.