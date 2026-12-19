# Defensive Programming Rules

These rules apply to production and test code.

## Principle

- Validate once at a system boundary: inbound requests, configuration, external payloads, files, messages, and rows read from storage. Trust validated invariants after that boundary.
- Impossible states should fail explicitly and early. Do not hide defects behind defaults, empty results, or log-only handling.
- Add guards only for inputs or states that can actually occur. Do not add parameters, overloads, flags, or abstractions for hypothetical callers.
- Defensive programming is not swallowing exceptions. If this layer cannot handle an error, let it propagate to the layer that owns error handling.

## Required

- Validate inbound requests with Jakarta Bean Validation and @Valid or @Validated. Validate and translate external payloads at integration adapters.
- Enforce invariants in constructors, factories, or value objects so callers do not repeat the same checks.
- Throw domain exceptions with specific context and cause (for example ServiceException). Do not return null as a failure signal on normal paths.
- Return an empty collection only when empty is a valid answer. Do not mask errors with an empty collection.
- If background work or recovery must isolate failures per item, keep the failed state in the existing task or recovery model. Do not silently continue.

## Prohibited

- Redundant null checks for collaborators guaranteed by injection or types.
- Repeating the same validation in controller, service, and mapper layers.
- Empty catch blocks; catch blocks that only log and continue; arbitrary fallback defaults; unbounded retries.
- Catching overly broad exceptions to turn system failures into client errors.
- Adding abstractions or compatibility branches for future callers that do not exist.

## Review

- For every new condition, try/catch, default, or retry, name the concrete input that reaches it. Remove it when you cannot.
- For every new failure path, confirm callers can observe the failure and no partial state is left behind.
