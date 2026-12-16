# right-hand-audit

Owns operation-audit recording and storage. It is a supporting module and must not depend on business domain modules.

## Current slice

`AuditRequestFilter` in `right-hand-server` records state-changing `/api/v1/**` requests (POST, PUT, PATCH, DELETE) after Spring Security and the handler complete. Rows in `rh_audit_log` store trace id, actor user id when authenticated, method, path, final status, outcome, duration, and time; request/response bodies and authorization headers are never recorded. Recording is best-effort: failures are logged and never fail the business response.

`GET /api/v1/audit-logs?page&size[&actorUserId=...]` lists records newest first and requires `audit:read`, seeded for ADMIN only. Requests rejected before the security filter chain reaches the handler are not audited. Paths longer than the column and unexpected container-level errors are logged/skipped rather than truncated or synthesized.

`GET /api/v1/audit-logs/export` also requires `audit:read` and streams matching rows newest first (`occurredAt` descending, then `id` descending). It accepts `format` (`csv` by default, or `ndjson`), optional `actorUserId`, optional inclusive `from` and `to` bounds as ISO-8601 instants, and optional `limit` between 1 and 10000 with a default of 10000. Rows are read and written in pages rather than loaded as one table result.

CSV responses use `Content-Type: text/csv;charset=UTF-8` and `Content-Disposition: attachment; filename=audit-logs.csv`. The header is `id,traceId,actorUserId,httpMethod,path,statusCode,outcome,durationMs,occurredAt`; commas, quotes and line breaks are quoted per RFC 4180, and a null `actorUserId` is written as an empty field. NDJSON responses use `Content-Type: application/x-ndjson` and `Content-Disposition: attachment; filename=audit-logs.ndjson`, with one JSON object per row carrying the same fields and ISO-8601 UTC timestamps. Invalid export input returns 400: unknown formats return `INVALID_EXPORT_FORMAT`, malformed instants return `INVALID_TIME`, `from` after `to` returns `INVALID_TIME_RANGE`, out-of-range limits return `INVALID_LIMIT`, and non-positive actor ids return `INVALID_ACTOR_USER_ID`.

Retention is configured with `right-hand.audit.retention-enabled` (default true), `right-hand.audit.retention-days` (default 90, must be at least 1) and `right-hand.audit.retention-delay-ms` (default 3600000, must be positive). When enabled, the scheduler runs the purge with the configured fixed and initial delay; each run bulk deletes rows whose `occurredAt` is strictly earlier than the current instant minus the retention window, returns the deleted row count, and logs only that count. The test profile disables the scheduler.

## Filtered audit query, detail, export filters and management

`rh_audit_log` gained a non-null `action` column (default `UNKNOWN` for pre-existing rows) derived from the audited HTTP method when a request is recorded: POST becomes `CREATE`, PUT/PATCH become `UPDATE` and DELETE becomes `DELETE`. `GET /api/v1/audit-logs` accepts, in addition to `page`/`size`, optional filters `actorUserId`, `action`, `outcome` (SUCCESS or FAILURE), `httpMethod`, `statusCode`, `traceId`, `path` (case-insensitive substring), and inclusive ISO-8601 `from`/`to` instants. Rows remain newest first (`occurredAt` descending, then `id` descending) and the response items now also carry `action`. Invalid filters return 400 with specific codes: `INVALID_ACTION`, `INVALID_OUTCOME`, `INVALID_STATUS_CODE`, `INVALID_HTTP_METHOD`, `INVALID_TRACE_ID`, `INVALID_PATH_FILTER`, `INVALID_TIME`, `INVALID_TIME_RANGE` and `INVALID_ACTOR_USER_ID`.

`GET /api/v1/audit-logs/{auditLogId}` returns one audit record for callers with `audit:read`; missing rows return 404 `AUDIT_LOG_NOT_FOUND`. `GET /api/v1/audit-logs/export` accepts the same new filters alongside `format`, `actorUserId`, `from`, `to` and `limit`. The CSV/NDJSON column set is unchanged for compatibility (it does not include `action`).

`POST /api/v1/audit-logs/retention/purge` requires the ADMIN-only `audit:manage` permission (permission id 86) and runs the configured retention purge immediately, returning `{deletedRows}`; the existing scheduled retention behavior and configuration are unchanged.
