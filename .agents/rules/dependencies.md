# Dependency and Library Rules

These rules apply whenever a dependency or third-party library is added, replaced, or removed.

## Approved Selection

- Java versions have one source of truth: `gradle/libs.versions.toml`. The root `build.gradle`
  applies the Spring Boot plugins from the catalog and imports the BOM; module build files
  reference libraries through catalog aliases without versions.
- Approved Java building blocks: Spring Boot 4.2 starters (use `spring-boot-starter-webmvc`;
  `spring-boot-starter-web` is deprecated), the PostgreSQL JDBC driver, Spring Data Redis
  (Streams and cache), and the Spring Framework modules managed by the BOM. Anything else needs an
  explicit decision recorded in `AGENTS.md`.
- Python dependencies are declared per workspace member in its `pyproject.toml`; member-to-member
  references use `{ workspace = true }` sources. Approved so far: FastAPI, uvicorn,
  pydantic / pydantic-settings, httpx, LangGraph, and websockets (agent member, CDP browser
  automation). Anything else needs a recorded decision.
- Java model channels: `cn.tolim:cuckoo4j-contract`, `cuckoo4j-core`, `cuckoo4j-provider`, and
  the `cuckoo4j-media-*` modules at 0.1.x are approved for `right-hand-plugin` only (multimodal
  generation planning and execution). LangChain4j (`dev.langchain4j:langchain4j-open-ai`, version
  in the catalog) is approved for `right-hand-plugin` LLM chat clients. Do not add these to
  `right-hand-communal` or `right-hand-domain`.
- Migrations: `spring-boot-starter-flyway` with `flyway-database-postgresql` (BOM-managed) is the
  approved migration tool; see `.agents/rules/database.md`.
- Use one library per concern. Do not add a second model gateway, HTTP client, settings library,
  or queue client alongside the approved ones.
- Approved build tooling: Gradle built-in plugins — JUnit Platform, dependency-management, and
  JaCoCo coverage verification (currently gating `right-hand-communal` and `right-hand-domain`).
  Do not add another coverage, linting, or static-analysis tool without a recorded decision.
- Do not import or expose a vendor SDK's bundled JSON, HTTP, logging, or utility libraries in
  application code; use the project's approved abstractions instead.
- Test-only dependencies follow the same approval rule.

## Governance

- Do not add a library outside the approved list without an explicit rule change recorded in the
  repository.
- State the concrete need for a new dependency in the change description.
- Declare versions in the single dependency management location: the version catalog
  (`gradle/libs.versions.toml`) for Java, each member `pyproject.toml` within the uv workspace
  for Python. Do not pin versions in individual Java module build files.
- Keep platform-managed versions versionless.
- Before adding a dependency, confirm the platform does not already provide the capability, and
  state why the existing options are insufficient.
