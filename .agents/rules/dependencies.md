# Dependency and Library Rules

These rules apply whenever a dependency, plugin, or third-party library is added, replaced, or
removed.

## Single Version Catalog

- Declare dependency versions in `gradle/libs.versions.toml`; module build scripts reference the
  catalog through `libs.*` and carry no version literals. Platform-managed versions stay
  versionless.
- Keep Spring Boot artifacts aligned to the single `libs.versions.spring-boot` version. Do not
  add a separate version for a Spring component.
- Do not add a second dependency-management location or Gradle repository.

## Selection

- Use one library per concern. Do not add a second HTTP client, JSON library, settings library,
  queue client, model gateway, or utility library alongside the current choice.
- Before adding a dependency, confirm the JDK, Spring Boot, or an existing dependency does not
  already provide the capability, and state why it is insufficient.
- Prefer the JDK or Spring Boot starter over a new standalone library for thin capabilities.
- Do not import or expose a vendor SDK's bundled JSON, HTTP, logging, or utility libraries in
  application code; use the project's own abstractions instead.
- Test-only dependencies follow the same rule.

## Current Stack

The current catalog is the approved set: Spring Boot starters for Web MVC, validation, JPA,
security/OIDC login, Actuator, WebSocket, Liquibase, test, and Spring Security
test; springdoc OpenAPI Web MVC UI; PostgreSQL and H2; Jackson databind; JUnit Platform launcher;
and the Tencent Cloud Agent Sandbox and TokenHub SDKs. Add a new entry only after checking this
list and recording the need.

## Governance

- Do not add a library outside the current approved set without an explicit rule change recorded
  in the repository.
- State the concrete need for a new dependency in the change description.
- Remember that the repository has no frontend package; do not add Node, npm, or frontend build
  tooling to it.
