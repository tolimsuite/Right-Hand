<p align="center">
  <img src="assets/Right-Hand.svg" alt="RightHand" width="88" height="88">
</p>

<h1 align="center">RightHand</h1>

<p align="center">
  <strong>One backend for AI-native creative production.</strong>
</p>

<p align="center">
  Models, agents, Skills, media tasks, assets, and billing share one modular platform.<br>
  RightHand is the backend service for the 右手 AI product.
</p>

<p align="center">
  <img alt="Java 25" src="https://img.shields.io/badge/Java-25-orange.svg">
  <img alt="Spring Boot 4.2" src="https://img.shields.io/badge/Spring_Boot-4.2-6DB33F.svg">
  <img alt="Gradle 9.9" src="https://img.shields.io/badge/Gradle-9.9-02303A.svg">
  <img alt="OpenAPI 3.0.1" src="https://img.shields.io/badge/OpenAPI-3.0.1-6BA539.svg">
</p>

<p align="center">
  <a href="README.md"><strong>English</strong></a> · <a href="README.zh-CN.md">简体中文</a>
</p>

<p align="center">
  <a href="#quick-start">Quick start</a> ·
  <a href="#architecture">Architecture</a> ·
  <a href="#repository-layout">Repository layout</a> ·
  <a href="#configuration">Configuration</a> ·
  <a href="#build-and-verification">Build and verification</a> ·
  <a href="#api-documentation">API documentation</a> ·
  <a href="#contributing">Contributing</a> ·
  <a href="#security">Security</a> ·
  <a href="CHANGELOG.md">Changelog</a>
</p>

## What is RightHand

RightHand (右手 AI) is a modular backend for AI-native creative production. It connects model
providers, agent runtimes, built-in Skills, project and canvas workflows, image/video/audio
generation, assets, and billing in one Spring Boot platform.

This repository contains the backend only. The application is assembled from Gradle modules with
one Spring Boot entry point in `right-hand-apps`. There is no bundled frontend, deployment stack,
or online updater in this repository. The current version is `0.1.0-SNAPSHOT`.

RightHand is an internal enterprise system. Users sign in through BrainID OIDC: they are
redirected to BrainID and returned to RightHand. Local registration or password sign-in, WeChat QR
sign-in, real-name verification, account-security features, personal profiles, department, post,
or dictionary management, recharge, and invitation features are not part of the system.

## Capabilities

- **Agents and Skills.** Agent and assistant runtimes, tool execution, context and artifact
  handling, streaming sessions, and built-in Skill packages with validated manifests.
- **Creative pipelines.** Image, video, and audio generation adapters, storyboards, canvas,
  previz, composition, prompt libraries, and asset management.
- **Media orchestration.** Task queues and leases, provider callbacks, task compensation, model
  catalogs, and request/model health diagnostics.
- **BrainID sign-in.** Authentication is delegated to BrainID through OIDC: users are
  redirected to BrainID to sign in and returned to RightHand. Accounts use `usertype` to distinguish
  ordinary users from administrators.
- **Billing and credits.** Billing snapshots, quotes, credit consumption, and balance records.
- **Administration and security.** API envelope encryption, dynamic configuration, diagnostics,
  audit support, and management APIs.
- **API contracts.** OpenAPI 3.0.1 generation from controllers with validation built into the
  Gradle build.

## Architecture

```text
right-hand-apps (RightHandApplication, HTTP port 8080)
  ├── right-hand-consumer    customer/public HTTP, WebSocket, SSE, MQ consumption
  ├── right-hand-mgt         management HTTP endpoints
  └── right-hand-application-all
        ├── right-hand-application-core    domains, services, mappers, entities
        └── right-hand-application-quartz  Quartz jobs and scheduling
                  │
                  ▼
        right-hand-core → right-hand-communal → right-hand-support
                  │
                  ▼
    PostgreSQL · Redis/Redisson · optional RocketMQ · object storage · model providers
```

`right-hand-apps` is the only startup entry point and holds the runtime configuration.
`right-hand-consumer` exposes customer and public routes; `right-hand-mgt` exposes management
routes. Reusable business logic lives in `right-hand-application-core`, while scheduled work lives
in `right-hand-application-quartz`.

PostgreSQL and Redis are required at startup. RocketMQ is optional and disabled by default
(`rocketmq.enabled=false`). Object-storage, notification, and model-provider integrations are
configured through the application and the dynamic configuration tables.

The `api-docs` module is documentation-only. It scans compiled controllers from
`right-hand-consumer` and `right-hand-mgt` by reflection, without starting a Spring context or
connecting to PostgreSQL, Redis, or RocketMQ.

## Repository layout

| Path | Purpose |
| --- | --- |
| `right-hand-support/` | Shared result envelopes, exceptions, enums, utilities, and crypto helpers |
| `right-hand-communal/` | Shared adapters and configuration managers for storage, messaging, notifications, and external integrations |
| `right-hand-core/` | Spring infrastructure: security, sign-in integration, data sources, Redis, MyBatis-Plus, interceptors, global exceptions |
| `right-hand-application/right-hand-application-core/` | Main business domains, services, mappers, and entity models |
| `right-hand-application/right-hand-application-quartz/` | Quartz schedules, fixed jobs, and task administration |
| `right-hand-application/right-hand-application-all/` | Aggregation module for application-core and application-quartz |
| `right-hand-consumer/` | Customer/public HTTP endpoints, WebSocket/SSE streams, and MQ consumers |
| `right-hand-mgt/` | Management HTTP endpoints |
| `right-hand-apps/` | Entry point, runtime configuration, and resources |
| `api-docs/` | OpenAPI generator, validator, and committed contract |
| `gradle/libs.versions.toml` | Central library and plugin version catalog |
| `AGENTS.md`, `.agents/` | Repository instructions, rules, and commit/review skills |

## Quick start

### Requirements

- JDK 25.
- PostgreSQL and Redis reachable from the runtime environment.
- Optional: RocketMQ when `ROCKETMQ_ENABLED=true`.
- Use the bundled Gradle wrapper (`./gradlew`); it downloads Gradle 9.9.3 automatically.

### Build

```bash
./gradlew clean build --rerun-tasks --warning-mode all --console=plain
```

The current build applies the `java-library` plugin to `right-hand-apps`, not the Spring Boot
plugin. It produces standard JVM jars; no `bootRun` or executable Boot jar task is configured.
Start `cn.tolim.righthand.apps.RightHandApplication` from an IDE or your deployment runtime with
the `right-hand-apps` runtime classpath and the required environment variables. The default HTTP
port is `8080` and the default active profile is `druid`.

The repository does not contain SQL migrations. The target database must already contain the
Right-Hand schema and the matching permission data. After the brand migration, database tables,
columns, permissions, configuration keys, and environment variables use the RightHand naming
shown below.

### Core environment variables

| Variable | Default | Purpose |
| --- | --- | --- |
| `DB_HOST` / `DB_PORT` | `localhost` / `5432` | PostgreSQL connection |
| `DB_NAME` | `right_hand` | Database name |
| `DB_USERNAME` / `DB_PASSWORD` | `right_hand` / required | PostgreSQL credentials |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` | Redis connection |
| `REDIS_USERNAME` / `REDIS_PASSWORD` | empty | Optional Redis ACL credentials |
| `REDIS_DATABASE` | `0` | Redis database index |
| `TOKEN_SECRET` | required | Token signing secret |
| `RIGHT_HAND_PROFILE` | `D:/right-hand/uploadPath` | File upload directory; override for the deployment OS |
| `ROCKETMQ_ENABLED` | `false` | Enables optional RocketMQ integration |
| `ROCKETMQ_NAMESERVER` | `127.0.0.1:9876` | RocketMQ NameServer when enabled |
| `BRAINID_OIDC_ISSUER` | required for sign-in | BrainID OIDC issuer; OIDC endpoints are resolved from its discovery document |
| `BRAINID_OIDC_CLIENT_ID` / `BRAINID_OIDC_CLIENT_SECRET` | required for sign-in | BrainID OIDC client credentials |
| `BRAINID_OIDC_REDIRECT_URI` | derived from request | Registered callback URL; defaults to `/auth/brainid/callback` |
| `RIGHT_HAND_SSO_SUCCESS_REDIRECT` | `/` | Frontend URL to receive the returned `token` query parameter after sign-in |
| `BRAINID_OIDC_SCOPES` | `openid profile email` | Requested OIDC scopes |

Other application settings live in `right-hand-apps/src/main/resources/application.yml` (and the
`druid` profile in `application-druid.yml`). The property namespace is `right-hand.*`; environment
overrides use the `RIGHT_HAND_*` prefix. Keep secrets in environment variables or a secret
manager, never in the repository.

## Configuration

- Runtime configuration is in `right-hand-apps/src/main/resources/application.yml`; datasource
  settings are in `application-druid.yml`.
- Dynamic settings are stored in `right_hand_config` rows grouped by category and name. Some
  configuration managers cache values and refresh on their own interval, so not every database
  change is immediately visible.
- Brand naming is consistent across contracts: English identifiers use RightHand / rightHand /
  right-hand / right_hand / RIGHT_HAND, and the Chinese brand is 右手 AI.
- Sign-in starts at `GET /auth/brainid/login`; BrainID returns to `GET /auth/brainid/callback`.
  After success the browser is redirected to the configured frontend URL with a `token` query
  parameter. BrainID `user_type` maps to the account user type and determines administrator access.
  Sign-in through the configured BrainID OIDC provider is required; use `POST /auth/logout` to end the
  local token session.
- API envelope encryption is controlled by the `api_crypto` configuration category. Static
  include/exclude path patterns are configured under `right-hand.api-crypto.path`.
- The repository has no SQL migration scripts. Existing deployments must align table and column
  names, permission codes, configuration keys, and environment variables with the current code.

### Heart upstream HTTP relay integration (optional)

RightHand keeps the model SKUs, ProviderClient request construction, business tasks, and billing for text,
image, audio, and video. Heart only relays the already-built upstream HTTP request by `routeKey` and
injects upstream credentials; it does not run prompt enrichment, harness, or quality gates. `HEART` mode
applies to all model types (text, image, audio, video) with no modality allowlist.

- In Heart's `memory-gateway/configs/models/registry.<vendor>.json`, configure `route_key` and
  `upstream.base_url` (or `upstream.base_url_env`) / `upstream.api_key_env` for the model, and set
  `MEMORY_GATEWAY_SERVICE_TOKEN`. All four modalities share the same `upstream` configuration.
- Configure RightHand with `RIGHT_HAND_HEART_ENABLED=true`, `RIGHT_HAND_HEART_BASE_URL`,
  `RIGHT_HAND_HEART_SERVICE_TOKEN` (the same service token as Heart), and optional
  `RIGHT_HAND_HEART_TENANT_ID` and timeouts. `GET /right-hand/right-hand-model/heart-routes` lists
  Heart routes; `relayReady` tells whether a route has `upstream` configured. Each route also carries
  `modality`, `task`, `availability`, and a capability summary (`maxDurationSeconds`, `resolutions`,
  `aspectRatios`, `dimensions`, `contextLength`, and related flags). That is route-catalog metadata;
  it does not replace parameter constraints in a RightHand model capability definition.
- Save the model with `invocationMode=HEART` and a `heartRouteKey`; capability bindings do not need
  their protocols changed. At runtime RightHand rewrites the selected model's `baseUrl` to
  `{RIGHT_HAND_HEART_BASE_URL}/api/v1/upstream/{heartRouteKey}`, sets `apiKey` to the Heart service
  token, and uses `Authorization: Bearer` — keeping the original protocol, apiSuffix, and
  ProviderClient request construction. Heart replaces the auth header with the route's upstream
  credential, forwards the path, query, headers, and body, and returns the upstream status/headers/body
  including streamed responses. HEART mode clears the provider's `extraHeadersJson` / `extraQueryJson`;
  configure any required static upstream headers in Heart's `upstream.extra_headers`. For upstream protocols
  that require request signing (for example Jimeng), the generic relay does not re-sign requests; add
  signing support in Heart or postpone HEART mode for those protocols.
- A `HEART` model keeps `providerId` / `providerCode` for existing validation and protocol selection,
  but that provider's upstream `baseUrl` / `apiKey` is not used. User billing, credits, and quotes
  remain in RightHand.
- For an immediate cutover, first make sure Heart has `upstream` configured for every `route_key`, then
  run `UPDATE right_hand_ai_model SET invocation_mode='HEART', heart_route_key='<route_key>' WHERE id=...;`.
- Before upgrading, add two columns manually:
  `ALTER TABLE right_hand_ai_model ADD COLUMN invocation_mode varchar(16) NOT NULL DEFAULT 'DIRECT', ADD COLUMN heart_route_key varchar(128) NULL;`.
  To roll back, set `invocation_mode` to `DIRECT`; the original call protocol needs no restoration,
  and the two columns can then be dropped.

## Build and verification

```bash
./gradlew clean build --rerun-tasks --warning-mode all --console=plain
```

The full build compiles every module, runs the available tests, packages artifacts, checks Java
formatting, and validates the committed OpenAPI contract.

```bash
./gradlew spotlessApply   # format all Java sources
./gradlew spotlessCheck   # verify formatting; included in the build
```

Formatting is enforced by Spotless with Palantir Java Format. Versions are managed in
`gradle/libs.versions.toml`.

Current automated tests live in `right-hand-support` (five test classes, 15 tests) and
`right-hand-application-core` (Heart gateway tests: two test classes, five tests). Other modules
currently have no test sources. Do not treat a `NO-SOURCE` test result as coverage.

## API documentation

The OpenAPI 3.0.1 contract is committed at:

`api-docs/openapi/v3_0/apis_api_0.1.0-SNAPSHOT.json`

Regenerate it from compiled controllers:

```bash
./gradlew :api-docs:generateOpenApiDocs
```

Validate the committed contract:

```bash
./gradlew :api-docs:validateOpenApiDocs
```

The current contract contains 1,010 paths, 1,077 operations, and 94 schemas. Generation and
validation are separate: rerun generation after changing endpoint paths, parameters, DTOs,
`@Operation`, or `@Tag` metadata. Do not edit the generated JSON by hand.

## Contributing

Read `AGENTS.md`, the rules under `.agents/rules/`, and the available review/commit skills under
`.agents/skills/` before changing code. Use `./gradlew spotlessApply` for Java changes, keep the
module dependency direction, and do not add modules without explicit approval. Update both the
English and Chinese changelog entries for notable changes.

## Security

Do not report security vulnerabilities in public issues. Contact the repository owners privately
with reproduction steps and the affected version. Never commit credentials, tokens, private keys,
or production data.

## Changelog

See `CHANGELOG.md` for the English changelog or `CHANGELOG.zh.md` for the Chinese version.