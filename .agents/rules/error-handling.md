# Error Handling Rules

These rules define how failures are exposed to callers across controllers, services, and integration adapters.

## Error Types

- Use ServiceException from support (and existing counterparts such as UtilException or ApiCryptoException) for expected business failures. System defects may use runtime exceptions and be handled by the global handler.
- Do not use null, an empty collection, boolean false, or an error field in an otherwise successful response to signal failure, unless the existing endpoint contract explicitly works that way.
- Do not define multiple competing error-code systems. Use the existing HttpStatus and AjaxResult conventions.

## Boundaries

- Let the existing GlobalExceptionHandler (@RestControllerAdvice) map exceptions to error responses. Do not add try/catch in every controller and hand-build error envelopes.
- Services throw domain or business exceptions. Integration adapters translate external failures into project exceptions with useful context. Do not expose infrastructure exception details directly to clients.
- The global handler must not expose stack traces, SQL, class names, keys, or sensitive paths. Return only caller-relevant information. Include a request/trace ID where the existing logging and response conventions do.
- Asynchronous, MQ, and scheduled work has no HTTP boundary. Record failed state, retry count, or recovery information in the existing task model. Do not silently swallow failures.

## Logging and Validation

- Let Bean Validation and the global handler handle request validation failures. Do not repeat presence or length checks in controllers.
- Do not log expected business rejections repeatedly in every catch block. Handle the error once at the layer that can act on it.
- Follow .agents/rules/logging.md. Never log request bodies, tokens, passwords, keys, or full external responses.
- Follow the Internationalization section in AGENTS.md for user-facing messages when adding translatable text.
- Resolve exception and response text through cn.tolim.righthand.support.i18n.Messages.get with an error.<module>.<condition> key; do not hardcode prose in throw statements or message helper calls.

## Review

Confirm no competing error envelope bypasses the global handler. Confirm every catch block either translates errors with context or rethrows them, and every failure is observable to callers or task records.
