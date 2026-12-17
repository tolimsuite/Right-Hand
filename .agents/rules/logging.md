# Logging Rules

These rules apply whenever code writes a log statement.

## Facility and Format

- Use SLF4J (`LoggerFactory.getLogger`) in Spring modules. The plain-Java `api-docs` CLI uses
  `System.Logger` because it runs outside a Spring context. Do not write to standard output or
  standard error in service code.
- Use parameterized messages (`log.info("Client error method={} path={} code={} traceId={}", ...)`);
  do not concatenate values into the format string.
- Write one English, declarative line per event. No banners, separators, or multi-line messages.
- Render correlation fields such as `traceId`, `taskId`, and resource identifiers as structured
  `key=value` pairs, ideally as lazy parameters. Do not embed them in prose.

## Levels

- ERROR: a failure that prevented the requested outcome and needs operator attention.
- WARN: a recoverable anomaly or a degraded path that still completes.
- INFO: lifecycle and security-relevant events such as startup, shutdown, task state transitions,
  and authentication events. The boundary handlers log client errors at INFO and unexpected
  errors at ERROR.
- DEBUG: diagnostic detail, disabled by default, and never the only trace of a failure.
- Do not log expected control flow at WARN or ERROR.

## Content and Correlation

- Never log secrets, tokens, passwords, session identifiers, full request or response bodies,
  cookies, or personal data that operations do not require.
- Log a failure once, in the layer that handles it. Do not log and rethrow.
- Include what an operator needs to act: operation, target identifier, and outcome.
- `TraceIdFilter` places the request trace id in the SLF4J MDC key `traceId`, adds the
  `X-Trace-Id` response header, and clears MDC in `finally`. `GlobalExceptionHandler` logs the
  request method, path, error code, and trace id. Preserve that flow instead of inventing
  ad-hoc correlation keys.
- Logging inside tight loops requires sampling or aggregation. Never log request headers or
  cookies at INFO or below.
