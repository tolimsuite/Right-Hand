# right-hand-sandbox

Tencent Cloud Agent Sandbox (Agent Runtime / AGS) integration. The control plane uses the official
Tencent Cloud Java SDK (`com.tencentcloudapi:tencentcloud-sdk-java-ags:3.2.72`, Cloud API 3.0,
`AgsClient`). Code and command execution and file access use the Agent Sandbox envd HTTP protocol.
The module owns sandbox session lifecycle, code and command execution, text file access, execution
history and expired-session cleanup.

## Configuration

`right-hand.sandbox.enabled` defaults to `false`. While disabled every service operation throws
`SANDBOX_NOT_CONFIGURED`, so the application and every other module start without provider
credentials.

| Property | Default | Purpose |
| --- | --- | --- |
| `right-hand.sandbox.enabled` | `false` | Enables the service and provider calls. |
| `right-hand.sandbox.cleanup-enabled` | `true` | Registers the expired-session scheduler. |
| `right-hand.sandbox.cleanup-delay-ms` | `60000` | Scheduler delay and initial delay. |
| `right-hand.sandbox.cleanup-batch-size` | `100` | Maximum sessions per cleanup sweep. |
| `right-hand.sandbox.max-code-length` | `100000` | Maximum code characters per execution. |
| `right-hand.sandbox.max-command-length` | `16384` | Maximum command characters per execution. |
| `right-hand.sandbox.max-output-chars` | `200000` | Per-stream output limit; truncation is flagged. |
| `right-hand.sandbox.max-file-bytes` | `1048576` | Maximum UTF-8 text file size. |
| `right-hand.sandbox.tencent.domain` | `ap-guangzhou.tencentags.com` | Sandbox traffic domain for envd URLs. |
| `right-hand.sandbox.tencent.auth-mode` | `SDK` | Control-plane authentication: `SDK` or `API_KEY`. |
| `right-hand.sandbox.tencent.region` | `ap-guangzhou` | Tencent Cloud region sent to the AGS API. |
| `right-hand.sandbox.tencent.secret-id-env` | `TENCENTCLOUD_SECRET_ID` | Environment value name holding the Tencent Cloud SecretId. |
| `right-hand.sandbox.tencent.secret-key-env` | `TENCENTCLOUD_SECRET_KEY` | Environment value name holding the Tencent Cloud SecretKey. |
| `right-hand.sandbox.tencent.session-token-env` | `TENCENTCLOUD_SESSION_TOKEN` | Optional environment value name holding the temporary credential SessionToken. |
| `right-hand.sandbox.tencent.sdk-endpoint` | unset | Optional `scheme://host[:port]` Cloud API endpoint override for tests and proxies. |
| `right-hand.sandbox.tencent.api-key-env` | `TENCENT_AGS_API_KEY` | Environment value name holding the API key, used only in `API_KEY` mode. |
| `right-hand.sandbox.tencent.default-template` | `code-interpreter-v1` | default sandbox template. |
| `right-hand.sandbox.tencent.default-timeout-seconds` | `300` | Default session timeout. |
| `right-hand.sandbox.tencent.max-timeout-seconds` | `86400` | Requested timeout upper bound. |
| `right-hand.sandbox.tencent.request-timeout-ms` | `60000` | Control-plane HTTP and SDK request timeout. |
| `right-hand.sandbox.tencent.execution-timeout-ms` | `600000` | envd HTTP timeout and command ceiling. |
| `right-hand.sandbox.tencent.command-timeout-seconds` | `300` | Subprocess timeout inside the command wrapper. |
| `right-hand.sandbox.tencent.api-base-url` | `https://api.{domain}` | Optional control-plane base URL override for `API_KEY` mode. |
| `right-hand.sandbox.tencent.envd-url-template` | `https://{port}-{sandboxId}.{domain}` | Optional envd URL override with `{sandboxId}`, `{port}`, `{domain}`. |

`auth-mode` defaults to `SDK`. In SDK mode the client reads SecretId and SecretKey at call time from
the Spring `Environment` under `secret-id-env` and `secret-key-env`, and the optional SessionToken
from `session-token-env`. Those values are never stored, returned or logged. Missing SecretId or
SecretKey values produce `SANDBOX_NOT_CONFIGURED` naming the missing environment variable, without
echoing any configured value. `TENCENT_AGS_API_KEY` is not consulted in SDK mode. In `API_KEY` mode
the existing E2B-compatible control-plane path reads its API key from `api-key-env` at call time.
Provider credential values are never stored, returned or logged. Configuration consistency is checked
when the settings bean is created. Credential value checks are deliberately deferred to the first
provider call.

`sdk-endpoint` is applied through `ClientProfile` / `HttpProfile`: the SDK has no public
`AgsClient.setEndpoint`; setting the HTTP profile protocol and endpoint selects the Cloud API 3.0
target. Without the override the SDK uses its default `ags.tencentcloudapi.com` endpoint. The SDK
client is cached per credential triple and recreated if those values change.

## Protocol

### Control plane in SDK mode

SDK mode calls the official Tencent Cloud API 3.0 actions through `AgsClient`:

- `StartSandboxInstance` with `ToolName` = template and `Timeout` = `<seconds>s`; then
  `AcquireSandboxInstanceToken` with the instance id returns the envd access `Token`,
  `TrafficToken` and `ExpiresAt`. A `STARTING` result is polled with `DescribeSandboxInstances` up
  to the configured request timeout before the token is acquired.
- `DescribeSandboxInstances` for `getSandbox` (an empty result maps to `SANDBOX_REMOTE_NOT_FOUND`).
- `PauseSandboxInstance`, `ResumeSandboxInstance` (followed by another
  `AcquireSandboxInstanceToken` so the stored envd tokens rotate), `UpdateSandboxInstance` for
  timeout changes, and `StopSandboxInstance` for kill. Kill treats a not-found provider response as
  already gone and returns false.

`TencentCloudSDKException` values are translated to stable `SANDBOX_*` domain errors using their
error code and message: not-found to `SANDBOX_REMOTE_NOT_FOUND`, invalid/missing parameters to
`SANDBOX_UPSTREAM_REJECTED`, credential failures to `SANDBOX_UPSTREAM_AUTH_FAILED`, limits to
`SANDBOX_RATE_LIMITED`, in-use resources to `SANDBOX_REMOTE_CONFLICT`, internal/unavailable
errors to `SANDBOX_UPSTREAM_UNAVAILABLE`, and other codes to `SANDBOX_UPSTREAM_ERROR`. Client-side
network failures map to `SANDBOX_UNAVAILABLE` and timeouts to `SANDBOX_TIMEOUT`.

### Control plane in API_KEY mode

The `API_KEY` mode keeps the E2B-compatible HTTP control plane as a compatibility path:
`POST /v2/sandboxes`, `GET /sandboxes/{id}`, `DELETE /sandboxes/{id}`,
`POST /sandboxes/{id}/pause`, `POST /v2/sandboxes/{id}/connect`, `POST /sandboxes/{id}/timeout`.
The v2 `connect` call is the current resume endpoint in E2B OpenAPI and the SDK. On 404/405 the
client falls back to the legacy `POST /sandboxes/{id}/resume`. It uses `X-API-KEY`, never follows
redirects and maps non-2xx responses to `SANDBOX_*` domain errors.

### envd data plane

The official Java SDK does not cover the E2B envd execution and file protocol, so both auth modes
use the Tencent-documented E2B-compatible HTTP endpoints directly:

- Code interpreter envd on port 49999: `POST /execute` with `E2b-Sandbox-Id`,
  `E2b-Sandbox-Port`, optional `X-Access-Token` and `E2B-Traffic-Access-Token` headers. The response
  is NDJSON with `stdout`, `stderr`, `result`, `error` and `number_of_executions` records.
- Files envd on port 49983: `GET /files?path=` returns UTF-8 text and `POST /files?path=` uploads
  `application/octet-stream` bytes.
- Session tokens returned by create, connect or resume are stored on the session row and refreshed
  after resume. `SandboxSessionView` and all HTTP responses omit both tokens.

## Command execution

`runCommand` is implemented through the code-interpreter `/execute` endpoint with a generated
Python wrapper, not through the envd Connect RPC process stream. The command is embedded as a
JSON string and parsed with `json.loads`; there is no string concatenation into Python source.
The wrapper runs `subprocess.run(["/bin/bash", "-lc", command], ...)` and prints a sentinel-prefixed
JSON payload with `exitCode`, `stdout`, `stderr`, truncation flags and `timedOut`. This choice
keeps one transport, needs only the default code-interpreter template and is reproducible in tests.
The wrapper is itself Python, so it requires a Python-capable code-interpreter template.

## Persistence and permissions

- `rh_sandbox_session`: owner, optional runtime run link or separate assistant run link
  (`assistant_run_id`), provider, template, provider sandbox id, server-only access tokens, state
  (`CREATING`, `ACTIVE`, `PAUSED`, `STOPPED`, `FAILED`), expiry, last use and error fields.
- `rh_sandbox_execution`: session and owner, mode (`CODE`, `COMMAND`), language, input text,
  status, stdout/stderr, result/error JSON, exit code, duration, truncation/timeout flags and
  execution count.
- Permissions: `sandbox:read`, `sandbox:write` and `sandbox:execute` for USER and ADMIN;
  `sandbox:manage` only for ADMIN (admin-wide session listing).

## Public API

The server exposes `/api/v1/sandbox/sessions` for create, list/detail, pause, resume, timeout,
delete, execute, commands, files and executions, plus `/api/v1/admin/sandbox/sessions`.

## Current limits

- Remote sandbox listing is not exposed; session listing is the local persisted view. `get` exists
  on the client but the HTTP detail endpoint reads the database.
- There is no idempotency key, automatic retry, background state reconciliation or provider
  metadata filter. A creation that times out after the provider accepted it can leave a provider
  sandbox without a local identifier until provider-side expiry.
- Only ACTIVE sessions can execute, use files or change timeout; PAUSED sessions must be resumed
  first. Resume uses the configured default timeout.
- envd tokens are acquired on create and again on resume only. There is no background token refresh
  or retry when a token expires while a session is ACTIVE.
- The SDK timeout accepts `5m`, `300s`, `1h` style strings; the client always sends `<seconds>s`.
- Cleanup processes one batch per scheduler run and only ACTIVE/PAUSED rows past `expires_at`;
  stale CREATING/FAILED rows are not swept.
- stdout and stderr are truncated independently to `max-output-chars`; result objects are kept
  whole. File access is text-only and capped by `max-file-bytes`.
