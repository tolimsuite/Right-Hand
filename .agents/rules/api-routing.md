# API Routing Rules

These rules apply to every HTTP endpoint and generated URL in both stacks.

## Prefix and Versioning

- Business API routes start with the versioned prefix `/v1`. The Python agent API already uses it
  (`/v1/runs`); apply the same prefix when the Java public API is defined.
- The version has a single source of truth: the committed contract document, plus one shared
  constant per stack. Do not hardcode the full prefix in handlers or generated URLs.
- Do not expose an unprefixed alias for a business route.
- A version bump is a contract change: do not silently change paths under an existing version.

## Path Design

- Use lowercase kebab-case path segments and plural nouns for resources.
- Model resources as paths and operations as HTTP methods. Avoid verbs in paths for standard
  create, read, update, and delete operations.
- Use query parameters for filtering, sorting, and pagination; do not encode them as path
  segments.
- Keep identifiers opaque in paths; do not expose internal storage keys when a public identifier
  exists.

## Exemptions

- Health checks (`/health`), metrics, API documentation, and static resources may remain outside
  the prefix; keep the exemption list explicit and change it only with a recorded decision.

## Enforcement

- Enforce the prefix in one place per stack — routing configuration, interceptor, or filter — so
  a misconfigured handler cannot serve an unprefixed business route.
- Update tests and generated clients when routes change.
