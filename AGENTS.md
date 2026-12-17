# Repository Instructions

## Scope

These instructions apply to the entire repository. A nested `AGENTS.md` overrides within its
directory.

Right-Hand is currently backend-only. There is no frontend package, Node/npm workspace, or
frontend build tooling, and there are no README files: use `AGENTS.md` and `.agents/` as the
contributor guidance. The removed frontend and other archived code exist only in git history and
are not the current design. Do not restore them, or rebuild the old architecture from history,
without an explicit project decision.

## Project

- Right-Hand is an AI canvas platform. The product scope covers canvas editing and operation
  sync, task orchestration and progress delivery, model channels and media generation, agent
  tools and memory, authentication, and operations.
- The repository contains the implemented Java/Spring Boot backend modules and the OpenAPI
  documentation pipeline. The contracts and services in the repository are the current
  architecture; do not infer the previous system's design from git history.
- When a structural decision changes, record it in this file and in the matching `.agents/rules/`
  file in the same change.

## Stack and Versions

- The Gradle multi-project is built from the repository root through the committed wrapper:
  Gradle 9.9.3, Java 25 toolchain, Spring Boot 4.2.0, Spring MVC, Spring Security OAuth2 Client
  with OIDC session login, Spring Data JPA (Hibernate 7.4.x), Liquibase XML, PostgreSQL (runtime),
  H2 (tests), springdoc 3.2.1, Jackson 3 (`tools.jackson.*`), JUnit 5, MockMvc, and AssertJ.
- `com.righthand.apps.RightHandApplication` is the deployable entry point; the root package is
  `com.righthand`. `right-hand-apps` is the only Spring Boot application module.
- The project version comes from the root `VERSIONS` file (`0.1.0` at present) and is applied to
  every project in the root `build.gradle`. `right-hand-support` generates
  `com.righthand.support.Version.VERSION` from that project version at build time. The same
  version is used in the API prefix and in the OpenAPI document path and `info.version`; changing
  it requires regenerating the contract under the new filename.
- All dependency versions live in `gradle/libs.versions.toml`; module build files reference them
  through the `libs.*` catalog. See `.agents/rules/dependencies.md`.
- Build output (`build/`), `.gradle/`, `.idea/`, and `.DS_Store` are ignored. Do not add generated
  build output or local IDE files to commits.

## Module Map

`settings.gradle` includes `api-docs`, the modules below, and the three provider projects. The
Gradle build files are the source of truth for module dependency edges.

Java module packages use flat, role-named subpackages directly under the owning module's root
namespace: `service`, `domain`, `entity`, `repository`, `configuration`, `security`, `web`, `tool`,
`storage`, and `tencent` as applicable. JPA entities live in `<module>.entity`, persistence
repositories in `<module>.repository`, Spring configuration/properties in
`<module>.configuration`, and services with their command/view records in `<module>.service`.
When a role package contains several sub-features, split it into lowercase feature
subpackages instead of leaving dozens of classes flat—for example `apps.endpoint.model.provider`,
`assistant.service.run`, `assistant.entity.session`, or `model.repository.balance`. Use the same
feature names across `service`, `entity`, and `repository` where they describe one concept, and
keep shared helpers such as paging utilities in the role package root.
Do not reintroduce umbrella `infrastructure`, `persistence`, or `config` package names. See
`.agents/rules/architecture.md`.

### Shared foundations

- `right-hand-support` - business-free shared foundations: the exception hierarchy
  (`DomainException` and its concrete subclasses), the generated `Version` constant, the
  shared `ApiPaths.API_PATH` prefix constant, pagination constraints (`PageValidator`), text
  validation (`TextValidator`), and SHA-256 helpers (`Sha256`).
- `right-hand-communal` - thin cross-domain contracts and events (`PageResult`, image-generation
  completed/failed/cancelled events), plus the central Liquibase changelog.
- `right-hand-core` - shared Spring/web/security infrastructure: `SecurityConfiguration`, OIDC
  login session and CSRF wiring, trace filter/context, error response types, and clock configuration.

### Domain modules

- `right-hand-identity` - BrainID OIDC integration, ID Token principal mapping, BrainID user-type
  sync, local users, roles, permissions, authorization policy checks, and the OIDC
  authorization-code+PKCE login flow.
- `right-hand-project` - projects and workspaces; workspace access checks.
- `right-hand-canvas` - canvas objects, mutation operations, operation results, and change feed;
  handles generation completion events for canvas updates.
- `right-hand-model` - model catalog, capabilities, protocol bindings, channels/routing, pools,
  libraries, provider operations and balance monitoring, request logs, and token-dance/model
  governance data.
- `right-hand-asset` - asset files, uploads, categories, custom assets, audio/reference audio,
  voice library, style analysis, text extraction, and local/remote storage with soft delete,
  restore, purge, and cleanup.
- `right-hand-billing` - billing accounts, balance history, quotes, pricing multipliers,
  adjustments, refunds, and ledger views. Payment channels/recharges are out of scope.
- `right-hand-generation` - image generation tasks, scheduling, dispatch, retry/recovery, and
  resumable generation event feeds. It orchestrates through provider contracts.
- `right-hand-assistant` - assistant sessions, messages, streaming runs and delta resume, agent
  planning, tool use, approvals, memory, budgets, input requests, artifacts, source imports,
  commands, and related governance.
- `right-hand-studio` - studio works, episodes, stage documents, and TEXT/IMAGE/VIDEO/AUDIO/
  COMPOSITE generation jobs with writeback and job-event SSE.
- `right-hand-skill` - skill catalog and lifecycle, drafts/versions, dependencies, resources,
  publication settings, executions/run events, input requests, and style analysis.
- `right-hand-runtime` - runtime agents, versions, bindings, catalog, grants, retirement, runs,
  run events, and the runtime sandbox agent loop.
- `right-hand-sandbox` - Tencent Cloud Agent Runtime (AgentSandbox) sessions and executions, code
  and file access, lifecycle cleanup, and the E2B-compatible protocol clients.
- `right-hand-compute` - compute nodes, probes/health, reservations, queues, and scene-assistant
  settings.
- `right-hand-audit` - operation audit logs, query/filter/export, and retention.
- `right-hand-notification` - in-app notifications and preferences, campaigns, notices,
  recipient directory, and signed webhook delivery with leases/retries.
- `right-hand-realtime` - realtime tickets, signal outbox and cluster polling, presence,
  heartbeat, the user event center, and resumable SSE feeds.
- `right-hand-mgt` - cross-domain management and operations: settings, dictionaries,
  content operations/reviews, dashboard, diagnostics, and task monitor. Read models may use
  read-only `JdbcTemplate` aggregates; writes go through domain services. Its Java namespace
  is `com.righthand.mgt.*`.

### Providers, delivery, and tooling

- `right-hand-provider/right-hand-provider-core` - provider contracts used by generation and
  other business callers.
- `right-hand-provider/right-hand-provider-openai` - OpenAI-compatible text/image/media adapter.
- `right-hand-provider/right-hand-provider-tokenhub` - TokenHub text/media protocol adapters and
  the configurable HTTP media interpreter.
- `right-hand-apps` - the only deployable Spring Boot application and composition root. It
  owns HTTP/WebSocket entry points, transport types and converters, security wiring, realtime
  connections, scheduled-job registration, and Springdoc configuration. Domain modules never
  depend on it. Its Java namespace is `com.righthand.apps.*`.
- `api-docs` - OpenAPI document merge/validation tooling only; it has no business code and
  depends on no domain module. Its Gradle tasks consume a server fragment file.

## Architecture Boundaries

See `.agents/rules/architecture.md` for the full boundary rules. Summary:

- `right-hand-apps` may depend on domain modules; no domain module may depend on the server.
  Domain modules own their use cases, rules, and persistence; never access another module's
  repositories, entities, or tables. Cross-module calls use published services or domain events.
- `right-hand-support`, `right-hand-communal`, and `right-hand-core` hold shared technical
  foundations only. `right-hand-core` must not depend on business modules.
- `right-hand-identity`, `right-hand-audit`, and `right-hand-realtime` must not depend on business
  domains. `right-hand-mgt` may depend on domain modules, but no domain module may depend on
  `right-hand-mgt`. `right-hand-assistant` and `right-hand-runtime` may orchestrate domain
  APIs; those domains must not depend on either orchestrator.
- Provider adapters depend only on `provider-core` and the Spring Web support they need; they
  must not depend on domain modules. Task state, scheduling, billing, and retry stay in business
  modules.
- `api-docs` may depend on Jackson and the Spring Boot BOM only, and reads the server fragment
  produced by `:right-hand-apps:generateOpenApiDocs`; it is not a business module.
- Add a project dependency or module only for a concrete capability. Keep new dependency edges
  acyclic and update the architecture description and this file when the structure changes.

## Identity and Security

- BrainID is the sole identity provider. Do not build local login, registration, password
  storage/recovery, verification-code login, or other parallel credential flows.
- `right-hand-identity` is the single boundary for BrainID OIDC/OAuth2 integration, local
  profiles, roles, permissions, and policy checks; resource-owning domains enforce ownership and
  workspace access.
- Authentication is exclusively interactive OIDC login through Spring Security's OAuth2/OIDC
  Client. There is no JWT resource-server path, no bearer-token API authentication, and no local
  credential login. `SecurityConfiguration` requires authentication by default; only its
  explicit allowlist and the OIDC login endpoints are public.
- Login starts at `/oauth2/authorization/brainid` and returns to
  `/login/oauth2/code/brainid`. `BRAINID_ISSUER_URI` is the per-application OIDC issuer from
  BrainID (including its app code); the redirect URI must exactly match the BrainID client's
  registered redirect URI. Spring Security discovers the endpoints, sends `state`, `nonce`, and
  PKCE, validates the ID Token (signature, issuer, audience, expiry, and nonce), maps its
  verified `iss` and `sub` claims to a local user, and stores the authentication in a
  server-side HTTP session. Do not decode or validate BrainID access tokens for Right-Hand APIs.
- New local users receive the seeded `USER` role; configured bootstrap mgt subjects receive
  `MGT`. Local permissions and the derived `usertype:admin` authority become Spring Security
  authorities. Successful login currently redirects to the versioned `/identity/me` endpoint.
- Business API requests authenticate with the session cookie, not an `Authorization: Bearer`
  token. The session cookie is HttpOnly and SameSite=Lax. CSRF protection is enabled with a
  readable `XSRF-TOKEN` cookie: state-changing requests must send its value in
  `X-XSRF-TOKEN`. Unauthenticated API requests return 401 JSON; authenticated permission or
  CSRF failures return 403 JSON. Do not disable CSRF or reintroduce bearer authentication.
- BrainID emits a `user_type` claim in its ID Token with the protocol values `user` or `admin`;
  that legacy word is BrainID's account classification,
  not the management module name (`right-hand-mgt`). Right-Hand reads and normalizes that
  claim, stores it as `rh_identity_user.user_type`, and exposes it as `userType` on
  `/identity/me` and `/mgt/users`. `user_type=admin` is the management-backend gate: the
  authenticated OIDC principal adds a dedicated `usertype:admin` authority, and the security filter
  chain requires it for `/mgt/**` and `/assistant/mgt/**` (including the `/mgt` management API
  subpaths). Admin principals also receive the effective permission set of the `MGT` role for
  that request and count as `isMgt()` for ownership checks; this derivation is not persisted as
  a role assignment. `user_type=user` is denied those management routes even when local MGT
  permissions are present. Other endpoints continue to use local roles and permissions. Never
  treat a client-supplied user type as trusted; it must come from the verified ID Token.
  BrainID's ID Token subject is its user id. Resolve local users by `(issuer, subject)`; the
  `(issuer, username)` fallback is retained only to link legacy local records created by an
  older access-token integration and must not become a separate authentication path.
- `SecurityConfiguration` is default-authenticated; only its explicit allowlist is public. Do
  not widen the allowlist without a security reason. See
  `.agents/rules/authentication-session.md` and `.agents/rules/security.md`.
- Live identity settings come from environment placeholders in `application.yml`:
  `BRAINID_ISSUER_URI`, `RIGHT_HAND_BOOTSTRAP_MGT_SUBJECTS`,
  `BRAINID_BROWSER_CLIENT_ID`, `BRAINID_BROWSER_CLIENT_SECRET`,
  `BRAINID_BROWSER_REDIRECT_URI`, and `BRAINID_BROWSER_SCOPES` (must include `openid`). Never
  commit real values or secrets.

## HTTP API and Errors

- All business HTTP routes live under the version-qualified prefix
  `/apis/right-hand.tolim.cn/{version}` (currently `/apis/right-hand.tolim.cn/0.1.0`). The
  single prefix constant is `com.righthand.support.ApiPaths.API_PATH`, defined as
  `"/apis/right-hand.tolim.cn/" + Version.VERSION`; the generated `Version.VERSION` comes from
  the root `VERSIONS` project version. Controllers build mappings from `ApiPaths.API_PATH`; do
  not hardcode the prefix or expose an unprefixed business alias. The generated contract
  validator allows `ApiPaths.API_PATH + "..."` and the explicit `/.well-known/...` exemption;
  `/ws/realtime`, `/oauth2/authorization/brainid`, `/login/oauth2/code/brainid`, `/v3/api-docs`,
  Swagger UI, Actuator health/info, and `/error` are operational surfaces outside the business
  API. The shared security allowlist and asset content URLs use the same constant.
- Successful resource responses return the representation directly. Stored-resource collections
  use `com.righthand.apps.api.PageResponse<T>`, whose fields are `items`, `page`, `size`, and
  `total` (the service layer's internal page carrier is `com.righthand.communal.page.PageResult`).
  Do not wrap success responses in `code`/`data` or a `success` flag.
- The single error envelope is `{code, message, traceId, fieldErrors}` as defined by
  `com.righthand.core.web.ApiErrorResponse`; `fieldErrors` contains `{field, message}` entries.
  HTTP status carries the failure class, and `X-Trace-Id` carries the same trace identifier as
  the body. Do not add another error shape. Boundary translation lives in
  `right-hand-apps/.../web` (`GlobalExceptionHandler`, `AssetUploadExceptionHandler`).
- SSE streams send committed generation/workspace events with the database as source of truth
  and resume from `afterSeq` or `Last-Event-ID`. Assistant streaming persists per-delta sequence
  numbers and exposes a resumable run-event stream; client disconnect cancels the active run and
  interrupts the provider stream. Realtime fan-out uses the database outbox plus polling
  (at-least-once; duplicates are possible).
- WebSocket `/ws/realtime?ticket=...` uses a one-time, short-lived, channel-scoped ticket issued
  after REST authorization. Optional `afterSeq` replays recent outbox signals; connections
  track presence and heartbeat. WebSocket messages carry channel signals only and never expose
  entities or storage keys.
- Detailed requirements are in `.agents/rules/api-routing.md`, `.agents/rules/web.md`, and
  `.agents/rules/error-handling.md`.

## OpenAPI Contract

- Contract: `api-docs/openapi/v3_0/apis_api_<version>.json` (currently `apis_api_0.1.0.json`);
  its filename, `info.version`, and the API path prefix all follow the root `VERSIONS` / Gradle
  project version. Every business operation path is
  `/apis/right-hand.tolim.cn/<version>/...`.
- The pipeline is two-stage: `:right-hand-apps:generateOpenApiDocs` runs the `api-docs`-tagged
  `ApiDocsGenerationTest` and writes the server fragment to
  `right-hand-apps/build/api-docs/server.json`; `:api-docs:generateOpenApiDocs` merges that
  fragment with `OpenApiDocumentMerger` and rewrites the contract;
  `:api-docs:validateOpenApiDocs` runs `OpenApiDocumentValidator`.
- The `api-docs` JUnit tag is excluded from the normal `:right-hand-apps:test` task. Do not
  rely on ordinary tests to refresh the contract.
- `:api-docs:check` and `:api-docs:assemble` depend on validation, so `./gradlew build` validates
  the existing contract but does not regenerate it. After changing a controller, request/response
  type, route, validation rule, or API annotation, run
  `./gradlew :api-docs:generateOpenApiDocs`, review the contract diff, and commit it with the
  code, then run `./gradlew :api-docs:validateOpenApiDocs` and the full build.
- Do not hand-edit JSON under `api-docs/openapi/`. The validator enforces OpenAPI 3.0 output,
  `Right-Hand` title/version, the allowed path prefix, unique stable operation IDs (no numeric
  auto-suffixes), responses on every operation, required path parameters, resolvable schema
  references, and no unreferenced schemas. See `.agents/rules/openapi.md` for the full rules.

## Data and Migrations

- PostgreSQL is the production relational store; H2 in PostgreSQL compatibility mode is used by
  tests. Both use Spring Data JPA. Do not introduce another relational, document, key-value,
  cache, or vector store without recording the decision here first. Realtime fan-out uses the
  existing database outbox and polling.
- Liquibase XML is the only schema source; JPA `ddl-auto` is `none`. The master changelog is
  `right-hand-communal/src/main/resources/db/right-hand-changelog-master.xml` and includes the
  versioned `db/x.y.z-changelog.xml` files through `1.21.0` today. Use `rh_changelog_table` and
  `rh_changelog_lock_table`. Never edit an applied changeset or add ad-hoc SQL schema files; add
  a new forward-only versioned file, include it in the master changelog, and follow
  `.agents/rules/database.md`. Destructive changes need an explicit backup/rollback plan.
- Table/column names use lower snake case with the existing `rh_` table prefix. Timestamps are
  timezone-aware UTC values. Foreign keys and indexes follow the existing changelog patterns.
- Asset bytes live under `right-hand.asset.storage-root` when local download is enabled;
  metadata remains in `rh_asset`. Never expose storage keys in API responses. Downloads are
  capped by `right-hand.asset.max-download-bytes` (50 MiB default), may be restricted by
  `right-hand.asset.allowed-hosts`, never auto-follow redirects, and remove their stored file
  when the surrounding database transaction fails. Missing local content returns
  `ASSET_CONTENT_NOT_FOUND`.
- Runtime defaults are in `right-hand-apps/src/main/resources/application.yml`; the test
  profile is `right-hand-apps/src/test/resources/application-test.yml`. Tests use H2 and
  Liquibase in the `test` profile and need no live PostgreSQL or BrainID instance. Live startup
  needs PostgreSQL and BrainID OIDC settings from the environment. Run
  `./gradlew :right-hand-apps:bootRun` to start the server (default port 8080 via
  `RIGHT_HAND_SERVER_PORT`). Database/settings names are environment placeholders in
  `application.yml`; never commit real credentials.

## Implementation Notes

- The sandbox integration is optional (`RIGHT_HAND_SANDBOX_ENABLED`, default false). In SDK auth
  mode it uses the Tencent Cloud Agent Runtime Java SDK for the control plane; the legacy E2B
  API_KEY mode is retained. Execution and file operations use Tencent's E2B-compatible envd
  HTTP protocol; envd tokens stay server-side. When enabled, runtime AGENT runs use the tools
  `sandbox_run_code`, `sandbox_run_command`, `sandbox_write_file`, and `sandbox_read_file` and
  terminate their sessions after terminal run transitions. The Assistant agent registers the
  same tools when enabled. When disabled, the sandbox tool beans are not registered.
- TokenHub catalog/online endpoint management uses the Tencent TokenHub SDK. Inference uses
  generic HTTP protocol adapters (`tokenhub-chat`, `tokenhub-responses`,
  `tokenhub-anthropic-messages`, and `tokenhub-configurable-http` for media); model rows carry
  the protocol definition in `rh_model_protocol_binding.definition_json`. Add a TokenHub model
  by adding a definition row, not a per-model Java protocol class. The configurable interpreter
  handles request templates, task-id/status/result paths, bounded polling, metadata, and
  error mapping through `TokenHubErrorMapper`.
- Provider boundary rules are in `.agents/rules/architecture.md`; the source of truth for
  exact configuration is `application.yml` and the owning module.

## Verification

- Run the full backend verification from the repository root after source, resource, contract,
  or build changes:

```bash
./gradlew build
```

- Focused tests: `./gradlew :<module>:test --tests <fully-qualified-test>` (for example
  `./gradlew :right-hand-apps:test --tests com.righthand.apps.SomeTest`). A focused run does
  not replace the full build before hand-off.
- OpenAPI changes: `./gradlew :api-docs:generateOpenApiDocs` and
  `./gradlew :api-docs:validateOpenApiDocs` (see OpenAPI Contract above). `build` validates the
  contract; it does not regenerate it.
- Tests use JUnit Platform + H2 + Liquibase; they do not require live external services. The
  test profile is defined in `application-test.yml`. There is no configured repository-wide
  Java formatter/linter task; match surrounding style.
- There is no frontend/Node/npm test suite in this repository. Do not run removed frontend
  commands; they are not verification for the current project.
- Also run `git diff --check` (and `git diff --cached --check` when staging). Report only checks
  that actually ran; never present skipped or failed checks as passing. A task is done only when
  every applicable check passes or the user explicitly waives it.

## Rule Loading

Read the matching files under `.agents/rules/` before changing code:

- `architecture` - module ownership, dependency boundaries, and cross-module access.
- `code-style`, `comment`, `defensive-programming`, `logging`, `testing` - Java source and tests.
- `dependencies` - adding, replacing, or removing a dependency or Gradle version.
- `api-routing`, `web`, `error-handling`, `openapi` - HTTP surfaces, errors, and the OpenAPI
  contract workflow.
- `database` - schemas, migrations, storage names, and asset storage.
- `security`, `authentication-session`, `encryption` - auth, tokens, secrets, authorization,
  and cryptography.
- `commit`, `pull-request` - staging/committing and pull requests.

`.agents/skills/review/SKILL.md` defines how to review; `.agents/skills/commit/SKILL.md` is the
commit workflow. Rules are mandatory. Report a conflict between a task and a rule instead of
silently ignoring either.

## Change Management and Workflow

- Keep changes scoped. Do not reformat, rename, or refactor untouched code.
- When a structural decision changes, update this file and the matching rule in the same change.
- Never commit secrets, credentials, private keys, or environment-specific values. Do not commit
  ignored output or generated files that were not intentionally regenerated.
- Do not create speculative modules, packages, or directories beyond a concrete need.
- Inspect the current repository state before adding abstractions or dependencies. State
  assumptions when a request leaves a decision open; prefer a question over a guess.
- Use the `review` skill for reviews and the `commit` skill only when the user explicitly asks to
  commit. Commit on `main` unless the user asks for a separate branch. Never push, amend, rebase,
  or rewrite history unless the user explicitly asks.
- Use English for identifiers, code comments, commit messages, pull request text, and documents
  intended for agents or contributors. Keep user-facing conversation in the user's language.
