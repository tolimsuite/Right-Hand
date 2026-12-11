# Logging Rules

These rules apply whenever code writes a log statement.

## Levels

- ERROR: a failure that prevented the requested outcome and needs operator attention.
- WARN: a recoverable anomaly or a degraded path that still completes.
- INFO: lifecycle and security-relevant events such as startup, shutdown, task state
  transitions, operation applications, and authentication events once authentication exists.
- DEBUG: diagnostic detail, disabled by default, and never the only trace of a failure.
- Do not log expected control flow at WARN or ERROR.

## Format

- Java: SLF4J parameterized messages with `{}` placeholders; pass the exception as the last
  argument. Do not concatenate strings or call `toString()` to build a message.
- Python: the standard `logging` module with lazy format arguments; do not use `print()` in
  service code.
- Write one English, declarative line per event. No banners, separators, or multi-line messages.
- Render correlation fields such as `traceId`, `taskId`, and `canvasId` as structured key=value
  pairs or logging context, not embedded in prose.

## Content

- Never log secrets, tokens, passwords, session identifiers, full request or response bodies, or
  personal data that operations do not require.
- Log a failure once, in the layer that handles it. Do not log and rethrow.
- Include what an operator needs to act: operation, target identifier, and outcome.

## Correlation

- Correlation fields come from the project's request context through shared logging utilities.
- Keep the standard correlation keys in one place per stack. Do not invent ad-hoc keys; extend
  the shared definition instead.

## Prohibited

- `System.out`, `System.err`, `printStackTrace`, and Python `print` in service code.
- Logging inside tight loops without sampling or aggregation.
- Logging request headers or cookies at INFO or below.
