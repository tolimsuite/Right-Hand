# Repository Instructions

## Scope

These instructions apply to the entire Right-Hand repository. A more specific AGENTS.md in a nested directory takes precedence for that part of the tree.

## Project

- Project name: Right-Hand. Chinese brand name: 右手 AI.
- Stack: Gradle 9.9.3, Java 25, Spring Boot 4.2.0, MyBatis-Plus, Druid, Redis/Redisson, Quartz, and optional RocketMQ.
- Group: cn.tolim. Application version: defined once in the root `VERSIONS` file and read by the root `build.gradle`. Do not hardcode the version elsewhere.
- The repository contains the Java backend modules, the API contract, and the frontend clients under `right-hand-web/` (`web` for the Next.js user client and `admin` for the Vite admin console). Deployment helpers live under `deploy/`. Do not add new top-level frontend applications or business modules without explicit user approval.
- Fixed module layout: nine business leaf modules plus the api-docs documentation module. Adding, splitting, or removing business modules requires explicit user approval. If a module seems missing, report a suggestion; do not create it yourself.

### Modules

| Module | Package root | Responsibility |
|---|---|---|
| right-hand-support | cn.tolim.righthand.support | Shared result envelopes, exceptions, enums, utilities, and cryptography helpers |
| right-hand-communal | cn.tolim.righthand.communal | Shared adapters and configuration managers for file, messaging, notification, and external integrations |
| right-hand-core | cn.tolim.righthand.core | Spring infrastructure: security, BrainID sign-in integration, Druid, MyBatis-Plus, Redis, interceptors, global exception handling |
| right-hand-application:right-hand-application-core | cn.tolim.righthand.application.core | Main business domains, entities, mappers, and service implementations; the platform subpackage holds shared platform-level domains |
| right-hand-application:right-hand-application-quartz | cn.tolim.righthand.application.quartz | Quartz scheduling, fixed jobs, and job administration |
| right-hand-application:right-hand-application-all | No business package | Aggregation only: application-core plus application-quartz |
| right-hand-consumer | cn.tolim.righthand.consumer | Customer/public HTTP, WebSocket, SSE, and MQ consumption |
| right-hand-mgt | cn.tolim.righthand.mgt | Management HTTP endpoints |
| right-hand-apps | cn.tolim.righthand.apps | Startup entry point, runtime configuration, and resources |
| api-docs | cn.tolim.righthand.apidocs | OpenAPI generation and validation only; no business code |

### Frontend layout

| Path | Stack | Responsibility |
|---|---|---|
| `right-hand-web/web` | Next.js + React + TypeScript | User-facing creation workspace |
| `right-hand-web/admin` | Vite + React + TypeScript | Platform administration console |

Required dependency direction:

- right-hand-communal depends on right-hand-support.
- right-hand-core depends on right-hand-communal.
- application-core depends on right-hand-core.
- application-quartz depends on application-core.
- application-all depends on application-core and application-quartz.
- consumer and mgt depend on application-all.
- apps depends on consumer, mgt, application-all, and application-quartz.
- api-docs uses compiled consumer and mgt classes only to generate the contract.

Do not put business logic in entry modules or api-docs. consumer and mgt handle HTTP/WS transport only; reusable business logic belongs in application-core.

### Startup and Runtime

- Entry point: right-hand-apps/src/main/java/cn/tolim/righthand/apps/RightHandApplication.java.
- Keep scanBasePackages = "cn.tolim.righthand" on the entry point and keep @MapperScan("cn.tolim.righthand.**.mapper") in ApplicationConfig. Do not narrow component scanning back to the apps package.
- Default configuration comes from right-hand-apps/src/main/resources/application.yml (profile: druid, port 8080) and application-druid.yml.
- The configuration namespace is right-hand.*, and the environment variable prefix is RIGHT_HAND_*. Do not restore an old brand prefix.
- Every HTTP API route uses the fixed prefix `/apis/right-hand.tolim.cn/v1` from `RightHandConstants.API_PATH`; prefix class-level controller mappings and non-controller route strings (security, callbacks, WebSocket, filters) with the same prefix. Do not repeat `/api/` or `right-hand-` path segments after it; configuration endpoints use `/config/...`. The OpenAPI validator rejects paths outside the prefix or with those repeated segments.
- PostgreSQL and Redis are startup dependencies. RocketMQ is disabled by default (rocketmq.enabled defaults to false); do not assume it is running.
- Mapper scanning uses cn.tolim.righthand.**.mapper; mapper XML files are loaded from mapper/**/*Mapper.xml.

### Brand and Naming

- Use RightHand as the English brand. Use the case style that matches the identifier context: RightHandXxx (PascalCase), rightHandXxx (lowerCamel), right-hand-xxx (kebab), right_hand_xxx (snake_case), RIGHT_HAND_XXX (uppercase).
- Use 右手 AI as the Chinese brand name.
- Do not reintroduce the previous brand spelling or any case variant in new code, comments, messages, or documentation.
- Database table and column names, permission codes, configuration keys, and environment variables have been renamed according to the rules above. The repository contains no SQL migration files; do not assume existing databases, menu permission data, or external deployments have already been migrated. Describe the required migration or compatibility work whenever these contracts change.
- Keep official external URLs (upgrade manifests, official catalog, model APIs, repository URLs) as real addresses. Do not change them merely for branding; doing so breaks runtime fetches. Confirm a replacement address before changing one.

### Accounts and Sign-in

- RightHand is an internal enterprise system. Authentication is delegated to BrainID through OIDC: users are redirected to BrainID to sign in and returned to RightHand through the configured callback.
- Do not implement local registration or password sign-in, third-party social sign-in, real-name verification, an account-security center, personal profiles, or department, post, or dictionary modules.
- Use usertype to distinguish ordinary users from administrators.
- Recharge and invitation/referral features are out of scope. Do not add or reintroduce them.

## Build and Verification

- Use the repository's Gradle wrapper; do not depend on a system Gradle installation.
- Full verification command:

    ./gradlew clean build --rerun-tasks --warning-mode all --console=plain

It compiles every module, runs tests, assembles artifacts, and validates the committed OpenAPI contract.
- Frontend verification, from each application directory:

    cd right-hand-web/web && npm run typecheck
    cd right-hand-web/admin && npm run typecheck

  Use Node.js 22.x for the existing frontend lockfiles. Production builds use `npm run build` in each application.
- The build also runs spotlessCheck, which enforces Palantir Java Format across all Java sources. Run ./gradlew spotlessApply to format Java code after making changes.
- For faster iteration, ./gradlew compileJava is acceptable; still run the full command before handing off changes.
- Currently right-hand-support has five test classes and 15 tests, and right-hand-application-core has two Heart gateway test classes and five tests. Other modules have no test sources; do not treat NO-SOURCE as test coverage.
- Do not commit build/, .gradle/, .idea/, or personal environment files.
- Read .agents/rules/dependencies.md before adding dependencies.

## API Documentation

- Documentation module: api-docs. It contains only the generator, validator, and build wiring; it must not contain business code.
- Regenerate the contract from compiled controllers:

    ./gradlew :api-docs:generateOpenApiDocs

- Validate the committed contract:

    ./gradlew :api-docs:validateOpenApiDocs

- Contract file: api-docs/openapi/v3_0/apis_api_0.1.0-beta.1.json. The file name follows project.version.
- The generator scans the compiled Controller classes in right-hand-consumer and right-hand-mgt by reflection. It does not start a Spring application context or connect to PostgreSQL, Redis, or RocketMQ.
- Do not hand-edit the generated JSON. After changing endpoint paths, parameters, DTOs, @Operation, or @Tag metadata, regenerate and commit the contract.
- Generation and validation are separate: validate checks the contract's internal consistency and path/schema references; it does not detect whether the code has changed. Rerun generate after endpoint changes.
- validateOpenApiDocs is wired into check and assemble, so the root build validates the contract automatically.
- The document is OpenAPI 3.0.1. api-docs uses Swagger Core 2.2.56 Jakarta models and the Jackson 2 serializer. Do not mix in non-Jakarta Swagger Core 3.x artifacts. Read api-docs/build.gradle and .agents/rules/dependencies.md before changing those dependencies.

## Runtime Data and Skills

- Dynamic configuration is stored in tables such as right_hand_config, keyed by category/name. Some configuration is cached and refreshed by its Manager; do not assume every configuration change takes effect immediately.
- Built-in Skill resources live under right-hand-application/right-hand-application-core/src/main/resources/skills/.
- Skill manifest files are named right-hand-skill.json. Directories and codes use right-hand-* or right_hand_* naming.
- After modifying a Skill resource or file, recompute resources[].digest, masterDigest, and systemPromptDigest in the manifest (SHA-256, lowercase hexadecimal). Otherwise runtime verification fails.
- Business state changes normally flow through Service to Mapper. Use @Transactional for multi-table writes. Asynchronous and scheduled work must record or write back a terminal state.

## Internationalization

- Runtime message resources live in right-hand-support/src/main/resources/i18n/: messages.properties (default Chinese) and messages_en.properties (English). Both bundles must carry the same keys and placeholders; MessagesTest enforces parity.
- Resolve backend exceptions, response messages, logs, and Bean Validation messages through cn.tolim.righthand.support.i18n.Messages. Use keys in the error.<module>.<condition>, log.<module>.<condition>, validation.<module>.<condition>, and message.<module>.<condition> namespaces with MessageFormat placeholders ({0}, {1}, ...). Do not pass hardcoded prose to throw or a logger.
- Bean Validation annotations use message = "{validation.<module>.<condition>}".
- Locale resolution is RightHandLocaleResolver in right-hand-communal: the RIGHT_HAND_LOCALE cookie, then the BRAINID-locale cookie, then Accept-Language (zh/en), defaulting to Simplified Chinese. RightHandLocaleContextFilter exposes the request locale through LocaleContextHolder.
- Do not translate prompt, Skill, or model content, lookup tables, or external protocol values.
- Use 右手 AI as the Chinese brand name in Chinese copy.

## Rule Loading

Read the applicable rule files before changing files:

- .agents/rules/code-style.md before writing or changing source code.
- .agents/rules/dependencies.md before adding, replacing, or removing dependencies.
- .agents/rules/defensive-programming.md before writing or changing production or test code.
- .agents/rules/security.md before any security-related change.
- .agents/rules/authentication-session.md before changing BrainID sign-in, usertype, sessions, permissions, or public routes.
- .agents/rules/encryption.md before changing encryption, decryption, signing, digests, keys, or certificates.
- .agents/rules/web.md before changing HTTP/WS endpoints, request types, or response types.
- .agents/rules/api-routing.md before changing API paths, permission codes, or generated URLs.
- .agents/rules/database.md before changing tables, columns, mappers, transactions, caches, or data contracts.
- .agents/rules/error-handling.md before changing exception handling or error responses.
- .agents/rules/testing.md before adding or modifying tests or handing off a change.
- .agents/rules/comment.md before adding, modifying, or reviewing comments.
- .agents/rules/logging.md before adding or modifying logging.
- .agents/rules/commit.md before staging or committing.
- .agents/rules/pull-request.md before preparing a pull request.

These rules are mandatory for the relevant changes. Follow both this file and the rules; actual repository conventions take precedence over generic style preferences.

## Workflow

- Inspect existing code, configuration, and callers before adding abstractions or dependencies. Keep changes scoped; do not reformat or refactor unrelated code.
- Follow the existing layering and module dependency direction. Do not put mappers, transactions, or business branches in controllers.
- When changing endpoints, permissions, databases, or runtime configuration, state the impact on callers, data, and deployments.
- After changing code or resources, run the full verification command and report completion only when it passes. If verification cannot run, explain why; do not report unverified work as passing.
- Use .agents/skills/review/SKILL.md for code reviews. Use .agents/skills/commit/SKILL.md only when the user explicitly asks to commit.
- Make one coherent change per commit using Conventional Commits. Do not push, create a PR, rewrite history, or commit unless the user explicitly requests it.
