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

### Heart full AI orchestration integration

RightHand is the business layer: it owns users, projects, tasks, assets, credits, quotes and billing. Model inference is orchestrated by Heart. RightHand submits the raw requirement, model route and business context to `POST /api/v1/generation/tasks`; Heart performs prompt parsing and enhancement, memory, harness selection, routing, provider adaptation, quality gates and response post-processing.

- Every active model must have a `heartRouteKey`. RightHand saves `invocationMode=HEART`; the legacy direct-provider path is not a supported model configuration.
- Configure `RIGHT_HAND_HEART_ENABLED=true`, `RIGHT_HAND_HEART_BASE_URL`, `RIGHT_HAND_HEART_SERVICE_TOKEN` (the same service token as Heart), and optional `RIGHT_HAND_HEART_TENANT_ID` and timeouts.
- Heart's model registry is the only authority for model capabilities, parameter schemas and rules, protocol bindings and parameter mappings. `GET /api/v1/models/registry` exposes these as `capability_definitions` with camelCase nested keys; RightHand parses them into its runtime DTOs and hydrates every model view from Heart.
- RightHand persists no capability definitions. The `right_hand_ai_model_capability` and `right_hand_ai_model_protocol_binding` tables are no longer read or written, and the old capability/protocol editing endpoints have been removed. Editing capability definitions belongs in Heart. The old NewAPI model-import and the entire TokenDance catalog subsystem (controller, catalog service and bundled snapshots) have been removed; remaining TokenDance code is limited to the provider account/client integration. Audio model capability templates also moved to Heart's `configs/models/registry.audio.json`; RightHand no longer bundles `official-audio-catalog.json` and loads audio templates from Heart. Only provider protocol schemas, error mappings and vendor metadata remain under `resources/provider/audio`.
- Legacy columns on `right_hand_ai_model` such as `capability_json`, `param_mapping_json`, `supports_duration`, `default_duration_seconds`, `max_output_count` and the other flat capability flags are no longer mapped by MyBatis. They are read-only, transient views hydrated from Heart and are not written on save.
- `GET /right-hand/right-hand-model/heart-routes` lists Heart routes and their capability summary. Save requests are rejected when a model has no Heart route, when Heart has no capability definitions for the route, or when the request tries to change definitions that Heart owns.
- Billing execution remains in RightHand. Pricing metadata attached to a capability binding is carried through the Heart definition for RightHand's own quotes and settlement; Heart does not execute billing.
- Volcengine (ByteDance) models are grouped by `vendor: "volcengine"`; `provider` remains the technical adapter key (`doubao`, `seedance`, `seedream`). Their route keys use the `volcengine:` prefix (for example `volcengine:doubao-seedance-2-5-260628`). The old `right-hand.text.doubao`, `right-hand.video.seedance-pro/lite` and `right-hand.video.mock` routes are retired; before upgrade, remap existing `right_hand_ai_model.heart_route_key` values to the new Volcengine routes (for example old seedance-pro to `volcengine:doubao-seedance-2-5-260628`, old seedance-lite to `volcengine:doubao-seedance-2-5-flash-261115`, and any mock route to a real configured model).

#### Migrating existing capability data

1. Assign each active RightHand model a `heart_route_key` that exists in Heart.
2. Run Heart's `scripts/migrate_right_hand_model_catalog.py` to copy structured capability and protocol-binding rows (or convert legacy `capability_json`) into the Heart registry `capability_definitions`.
3. Review and restart Heart, then verify `GET /api/v1/models/registry` contains the definitions before cutting over RightHand.
4. After a backup and migration verification, remove the retired columns and tables manually. This repository has no SQL migration runner:

```sql
ALTER TABLE right_hand_ai_model
  DROP COLUMN capability_json,
  DROP COLUMN param_mapping_json,
  DROP COLUMN image_refine,
  DROP COLUMN supports_text_input,
  DROP COLUMN supports_system_prompt,
  DROP COLUMN supports_image_input,
  DROP COLUMN supports_multi_image_input,
  DROP COLUMN max_output_count,
  DROP COLUMN default_output_count,
  DROP COLUMN supports_aspect_ratio,
  DROP COLUMN supports_size_preset,
  DROP COLUMN supports_duration,
  DROP COLUMN supports_first_frame,
  DROP COLUMN supports_last_frame,
  DROP COLUMN default_size_code,
  DROP COLUMN default_aspect_ratio,
  DROP COLUMN default_duration_seconds;
DROP TABLE right_hand_ai_model_protocol_binding;
DROP TABLE right_hand_ai_model_capability;
```

These statements are deployment-specific; validate a backup and the running schema before applying them. The code no longer reads or writes those columns or tables after upgrade.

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
`right-hand-application-core` (Heart gateway, model capability and audio template tests: seven test classes, 14 tests). Other modules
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