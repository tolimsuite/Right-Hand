# Logging Rules

These rules apply when adding, modifying, or reviewing log statements.

## Levels and Style

- Use the existing SLF4J setup (commonly Lombok @Slf4j). Do not use System.out, System.err, or printStackTrace.
- ERROR: a failure that prevented the requested outcome and needs operator attention. WARN: a recoverable anomaly or degraded path that still completes. INFO: lifecycle and notable state changes. DEBUG: troubleshooting detail.
- Do not log normal control flow or expected business rejections at WARN or ERROR.
- Resolve log text through cn.tolim.righthand.support.i18n.Messages.get("log.<module>.<condition>", args) and keep the MessageFormat placeholders in the i18n bundles. Do not pass a hardcoded sentence to a logger. A log line should identify the operation, target, and outcome without gratuitous concatenation.
- Do not add banners, separators, or multi-line log messages. Pass the throwable as the last argument rather than embedding a stack trace string.

## Sensitive Data

- Never log passwords, tokens, cookies, keys, captcha values, session identifiers, full request headers/bodies, personal data, or sensitive file contents.
- Do not log sensitive SQL parameter values or include credentials in exception messages.
- Use existing request IDs, trace IDs, and task IDs for correlation. Avoid leaking business data.

## Behavior

- Log a failure once, at the layer that can act on it. Do not repeat the same log in every layer.
- Background jobs, MQ consumers, and scheduled tasks must leave searchable failure information or state. Do not silently skip failures.
- Do not log without limit in tight loops; aggregate or lower the level when needed.
- Follow the existing logback and application.yml configuration. Do not change global log levels inside business code.

## Review

Check level selection, sensitive-data exposure, whether operators can locate failures, and consistency with existing repository logging conventions.
