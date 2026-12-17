# Module Architecture Rules

These rules describe the module boundaries in this repository. The Gradle build files are the
source of truth for the current dependency graph.

## Ownership

- `right-hand-apps` is the only Spring Boot application and the composition root. It owns
  HTTP and WebSocket entry points, transport types and converters, security wiring, realtime
  connections, scheduled-job registration, and the Springdoc/OpenAPI setup. Domain modules never
  depend on `right-hand-apps`.
- Domain modules own their use cases, domain rules, and persistence. Do not read or write another
  module's repositories, entities, or tables. Cross-module calls use published services or domain
  events.
- `right-hand-support` is the business-free technical foundation. `right-hand-communal` holds
  thin cross-domain contracts such as `PageResult` and generation events. `right-hand-core` owns
  shared Spring/web/security infrastructure and must not depend on business modules.
- `right-hand-identity`, `right-hand-audit`, and `right-hand-realtime` must not depend on business
  domains. `right-hand-mgt` is the cross-domain operations layer: it may depend on domain
  modules, but no domain module may depend on it. Its dashboard and task-monitor read models use
  read-only `JdbcTemplate` aggregate queries; writes go through domain services.
- `right-hand-assistant` and `right-hand-runtime` may orchestrate domain APIs. Those domains must
  not depend on either orchestrator. `right-hand-assistant` may also use sandbox tools for its
  agent loop.
- Provider modules live under `right-hand-provider/`. Adapters depend on `provider-core` (and the
  Spring Web MVC client/transport they need), never on domain modules. `right-hand-generation`
  and other business callers use the provider contracts; task state, scheduling, billing, and
  retry stay in business modules.
- `api-docs` owns only OpenAPI generation/validation tooling and must not contain business code or
  depend on domain modules. It consumes the server fragment produced through
  `:right-hand-apps:generateOpenApiDocs`.

## Change Boundaries

- Add a module or a new Gradle project dependency only for a concrete capability. Record the
  architectural decision in `AGENTS.md` and the corresponding rule in the same change.
- Keep code inside the owning module's established Java namespace. Gradle module names and Java
  package names are separate: `right-hand-apps` uses `com.righthand.server.*` and
  `right-hand-mgt` uses `com.righthand.mgt.*`. Do not move domain logic into
  `right-hand-apps` or into the shared foundations.
- Do not create speculative packages, modules, or interfaces. Prefer a published service or an
  existing domain event before inventing a new cross-module abstraction.
- Shared technical concerns belong in `right-hand-support`, `right-hand-communal`, or
  `right-hand-core`; do not add catch-all `util`, `common`, or `misc` packages to domain modules.
