# Testing Rules

These rules apply to all backend and tooling tests.

## Required Coverage

- Add or update tests for every behavior change. A bug fix must include a regression test that
  demonstrates the failure.
- Do not weaken, delete, or skip a test merely to make a build pass.
- Treat smoke tests and context-loading tests as wiring checks, not as coverage for application
  behavior.
- Cover the failure paths of boundaries: invalid input, missing resources, conflicts, and
  permission denials.

## Location and Tools

- Put tests in the owning module at `src/test/java`, mirroring the production package and naming
  the test after the unit under test.
- Use JUnit 5 and AssertJ. Spring context and HTTP tests use Spring Boot Test and MockMvc as the
  existing tests do; module-local unit tests stay plain where no Spring context is needed.
- The test profile uses H2 in PostgreSQL compatibility mode and runs Liquibase. Tests do not
  require a live PostgreSQL or BrainID instance and must not call real external services.
- Name tests after the behavior and condition, not after the implementation. Assert observable
  behavior and the specific value or error.
- Keep tests deterministic and independent. Do not use sleep-based waiting; await an observable
  condition. Do not depend on execution order, wall-clock time, shared mutable files, or a live
  network.
- Tests must not weaken security controls: do not disable TLS verification, CSRF protection, or
  authorization checks to make a test pass.

## API Contract Tests

- Controller or API-shape changes require the OpenAPI contract to be regenerated and validated;
  see `.agents/rules/openapi.md`.
- `ApiDocsGenerationTest` is tagged `api-docs` and excluded from the normal server test task.
  Do not move that tag or run the contract generation through ordinary tests; use the documented
  Gradle tasks.

## Verification Commands

From the repository root, after source, resource, contract, or build changes:

```bash
./gradlew build
```

- Focused test: `./gradlew :<module>:test --tests <fully-qualified-test>`. Do not treat a focused
  run as a replacement for the full build before hand-off.
- OpenAPI: `./gradlew :api-docs:generateOpenApiDocs` and
  `./gradlew :api-docs:validateOpenApiDocs`. Regular `build` includes validation but does not
  regenerate the contract.
- Report any check that could not run and why. Never present an unexecuted check as passing.
