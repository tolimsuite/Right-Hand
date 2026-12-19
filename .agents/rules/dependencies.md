# Dependency and Library Rules

These rules apply whenever dependencies or third-party libraries are added, replaced, upgraded, or removed.

## Approved Sources

- Versions and library aliases live only in gradle/libs.versions.toml. Module build.gradle files reference libs.* and must not contain version literals.
- The root build uses the Spring Boot BOM (libs.spring.boot.dependencies). Keep platform-managed dependencies versionless in the catalog.
- Prefer libraries already in the catalog. Do not add a second library for a capability already covered.
- Test dependencies follow the same rules. The root build configures spring-boot-starter-test, the JUnit Platform Launcher, and test BOMs for every Java subproject.

## Adding or Changing a Dependency

- First confirm that existing dependencies and the Spring Boot platform do not provide the capability. State the concrete need and use in the change description.
- Add a version and library alias in gradle/libs.versions.toml, then reference it from the relevant module. Do not change a single module's classpath in isolation.
- Do not expose vendor SDK JSON, HTTP, logging, or utility classes as project public API. Use them through existing adapters.
- Do not create a Gradle module just to carry dependencies. The module structure is fixed by AGENTS.md; report missing modules as suggestions only.

## Current Constraints

- api-docs uses Swagger Core 2.2.56 Jakarta models with the Jackson 2 serializer, and excludes the non-Jakarta Swagger Core 3.x artifacts. Do not remove that isolation or mix both model families.
- springdoc-openapi-starter-webmvc-ui stays only in runtime modules that need it. Do not reintroduce the full starter into api-docs.
- When upgrading Spring Boot, MyBatis-Plus, Springdoc, Redisson, Druid, or another cross-module library, run the full verification command and update any compile fixes and catalog entries together.
- Do not commit local repository paths or jars that exist only on one machine.
