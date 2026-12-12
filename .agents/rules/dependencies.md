# Dependency and Library Rules

These rules apply whenever a dependency or third-party library is added, replaced, or removed.

## Selection

- Use one library per concern. Do not add a second HTTP client, settings library, queue client,
  model gateway, or utility library alongside an approved one.
- Before adding a dependency, confirm the platform and the existing dependencies do not already
  provide the capability, and state why they are insufficient.
- Prefer the standard library over a dependency for thin capabilities.
- Do not import or expose a vendor SDK's bundled JSON, HTTP, logging, or utility libraries in
  application code; use the project's own abstractions instead.
- Test-only dependencies follow the same approval rule.

## Versions

- Declare every version in a single dependency-management location per stack. Build files
  reference dependencies through that declaration and carry no version literals.
- Keep platform-managed versions versionless.

## Governance

- Do not add a library outside the approved set without an explicit rule change recorded in the
  repository.
- State the concrete need for a new dependency in the change description.
