# right-hand-server

The only deployable backend module and Spring Boot entry point (`com.righthand.server.RightHandApplication`).

It owns HTTP endpoints, transport types and converters, exception translation, scheduled-job registration, and application configuration. Domain rules and persistence belong in domain modules. Authenticated principals come from BrainID rather than a local login or account system.

## Required runtime configuration

- `RIGHT_HAND_DATABASE_URL`, `RIGHT_HAND_DATABASE_USERNAME`, `RIGHT_HAND_DATABASE_PASSWORD` for PostgreSQL.
- `BRAINID_ISSUER_URI`, `BRAINID_JWK_SET_URI`, `BRAINID_AUDIENCE` for BrainID access-token validation.
- `RIGHT_HAND_BOOTSTRAP_ADMIN_SUBJECTS` for comma-separated BrainID subjects that receive the local `ADMIN` role on first use.
- `BRAINID_BROWSER_LOGIN_ENABLED` (default false), `BRAINID_BROWSER_CLIENT_ID`, `BRAINID_BROWSER_CLIENT_SECRET`, `BRAINID_BROWSER_REDIRECT_URI`, `BRAINID_BROWSER_SCOPES`, `BRAINID_BROWSER_STATE_TTL_SECONDS`, and `BRAINID_BROWSER_STATE_CLEANUP_INTERVAL_MS` configure the stateless browser authorization-code+PKCE endpoints.
- `RIGHT_HAND_GENERATION_SCHEDULING_ENABLED` defaults to `true`; tests disable the scheduler and invoke the dispatcher explicitly.
- `RIGHT_HAND_GENERATION_RECOVERY_TIMEOUT_SECONDS`, `RIGHT_HAND_GENERATION_RECOVERY_BATCH_SIZE`, and `RIGHT_HAND_GENERATION_RECOVERY_DELAY_MS` control stale-task recovery.
- `RIGHT_HAND_GENERATION_MAX_ATTEMPTS` and `RIGHT_HAND_GENERATION_RETRY_BACKOFF_SECONDS` control retryable provider failures.
- `RIGHT_HAND_ASSISTANT_RECOVERY_ENABLED`, `RIGHT_HAND_ASSISTANT_RECOVERY_TIMEOUT_SECONDS`, `RIGHT_HAND_ASSISTANT_RECOVERY_BATCH_SIZE`, and `RIGHT_HAND_ASSISTANT_RECOVERY_DELAY_MS` control stuck assistant-run recovery.
- `RIGHT_HAND_ASSISTANT_AGENT_MAX_ATTEMPTS` and `RIGHT_HAND_ASSISTANT_AGENT_RETRY_BACKOFF_MS` control retryable agent LLM failures.
- `RIGHT_HAND_SKILL_RECOVERY_ENABLED`, `RIGHT_HAND_SKILL_RECOVERY_TIMEOUT_SECONDS`, `RIGHT_HAND_SKILL_RECOVERY_BATCH_SIZE`, and `RIGHT_HAND_SKILL_RECOVERY_DELAY_MS` control stuck skill-run recovery.
- `RIGHT_HAND_ASSET_DOWNLOAD_ENABLED` defaults to `true`; `RIGHT_HAND_ASSET_STORAGE_ROOT` defaults to `./data/assets`.
- `RIGHT_HAND_ASSET_MAX_DOWNLOAD_BYTES` defaults to 50 MiB; `RIGHT_HAND_ASSET_ALLOWED_HOSTS` is a comma-separated optional host allowlist.
- `RIGHT_HAND_ASSET_CLEANUP_ENABLED`, `RIGHT_HAND_ASSET_CLEANUP_DELAY_MS`, `RIGHT_HAND_ASSET_CLEANUP_BATCH_SIZE`, and `RIGHT_HAND_ASSET_ORPHAN_GRACE_SECONDS` control soft-delete cleanup retry and orphan-file GC.
- `RIGHT_HAND_ASSET_STORAGE_PROVIDER` (`LOCAL` default or `HTTP_REMOTE`), `RIGHT_HAND_ASSET_RESTORE_GRACE_SECONDS`, and the `RIGHT_HAND_ASSET_REMOTE_*` base URL/token/allowed-hosts settings control storage and restore; remote URLs must be configured before enabling `HTTP_REMOTE`.
- `RIGHT_HAND_REALTIME_STREAM_TIMEOUT_MS` defaults to 300000 for SSE streams.
- `RIGHT_HAND_REALTIME_TICKET_TTL_MS` and `RIGHT_HAND_REALTIME_TICKET_CLEANUP_INTERVAL_MS` default to 30000 for WebSocket tickets.
- `RIGHT_HAND_REALTIME_CLUSTER_POLLING_ENABLED`, `...CLUSTER_POLL_MS`, `...HISTORY_LIMIT`, `...HEARTBEAT_INTERVAL_MS`, `...PRESENCE_TTL_MS`, `...PRESENCE_CLEANUP_INTERVAL_MS`, and `...INSTANCE_ID` control clustered outbox broadcast, history replay, presence, and heartbeat.
- `RIGHT_HAND_REALTIME_OUTBOX_RETENTION_ENABLED`, `...HOURS`, `...DELAY_MS`, and `...BATCH_SIZE` control deletion of expired realtime outbox rows.
- `RIGHT_HAND_AUDIT_RETENTION_ENABLED`, `RIGHT_HAND_AUDIT_RETENTION_DAYS`, and `RIGHT_HAND_AUDIT_RETENTION_DELAY_MS` control audit retention; export is available at `GET /api/v1/audit-logs/export`.
- `RIGHT_HAND_NOTIFICATION_DELIVERY_ENABLED`, `...DELIVERY_DELAY_MS`, `...DELIVERY_BATCH_SIZE`, `...DELIVERY_MAX_ATTEMPTS`, `...RETRY_BACKOFF_SECONDS`, and `RIGHT_HAND_NOTIFICATION_WEBHOOK_ALLOWED_HOSTS` control webhook delivery. Set the allowlist in production; an empty list permits any host.
- `RIGHT_HAND_NOTIFICATION_DELIVERY_LEASE_SECONDS`, `...INSTANCE_ID`, and `RIGHT_HAND_NOTIFICATION_WEBHOOK_SIGNING_SECRET` control cross-instance delivery leases and HMAC signing of webhook payloads.
- `TOKENHUB_REGION` (default `ap-guangzhou`), `TOKENHUB_SECRET_ID_ENV` / `TOKENHUB_SECRET_KEY_ENV` / `TOKENHUB_SESSION_TOKEN_ENV` (defaults `TENCENTCLOUD_SECRET_ID` / `TENCENTCLOUD_SECRET_KEY` / `TENCENTCLOUD_SESSION_TOKEN`, the names of the environment values that hold the Tencent Cloud API credential used by the TokenHub official SDK), `TOKENHUB_SDK_REQUEST_TIMEOUT_MS`, `TOKENHUB_SDK_CONNECT_TIMEOUT_MS`, and `TOKENHUB_WAIT_TIMEOUT` (optional `X-Tokenhub-Wait-Timeout`, e.g. `120s`) configure TokenHub.
- `RIGHT_HAND_SANDBOX_ENABLED` (default false), `RIGHT_HAND_SANDBOX_AUTH_MODE` (`SDK` default, or `API_KEY`), `TENCENTCLOUD_SECRET_ID`, `TENCENTCLOUD_SECRET_KEY`, optional `TENCENTCLOUD_SESSION_TOKEN`, `TENCENT_AGS_REGION` (default `ap-guangzhou`), `TENCENT_AGS_API_KEY` (only in `API_KEY` mode), `TENCENT_AGS_DOMAIN` (default `ap-guangzhou.tencentags.com`), `RIGHT_HAND_SANDBOX_TEMPLATE` (default `code-interpreter-v1`), `RIGHT_HAND_SANDBOX_DEFAULT_TIMEOUT_SECONDS`, `RIGHT_HAND_SANDBOX_MAX_TIMEOUT_SECONDS`, `RIGHT_HAND_SANDBOX_REQUEST_TIMEOUT_MS`, `RIGHT_HAND_SANDBOX_EXECUTION_TIMEOUT_MS`, `RIGHT_HAND_SANDBOX_COMMAND_TIMEOUT_SECONDS`, `RIGHT_HAND_SANDBOX_CLEANUP_ENABLED`, `RIGHT_HAND_SANDBOX_CLEANUP_DELAY_MS`, `RIGHT_HAND_SANDBOX_CLEANUP_BATCH_SIZE`, `RIGHT_HAND_SANDBOX_MAX_CODE_LENGTH`, `RIGHT_HAND_SANDBOX_MAX_COMMAND_LENGTH`, `RIGHT_HAND_SANDBOX_MAX_OUTPUT_CHARS` and `RIGHT_HAND_SANDBOX_MAX_FILE_BYTES` configure the Tencent Agent Sandbox integration.

Run the packaged application with `java -jar right-hand-server/build/libs/right-hand-server-0.1.0.jar`.

## Model provider bootstrap

The backend reads providers and image models from `rh_model_provider` and `rh_model`. They can be created and updated through `/api/v1/model-providers` and `/api/v1/models` with the `model:manage` permission, or seeded directly. Providers using protocol `openai-compatible-image` call `{base_url}/images/generations`. Set `api_key_env` to the name of an environment variable; the server resolves that variable at dispatch time and never stores the secret in the database.

Text models use capability `TEXT` and protocol `openai-compatible-text` (`POST {base_url}/chat/completions`, non-streaming and streaming SSE). Assistant completions charge the model `unit_cost` once per run; this is a fixed per-run price, not token-based billing.

Browser login (when enabled) uses `POST /api/v1/auth/browser/authorization-requests` and `GET /api/v1/auth/browser/callback`. The callback returns a verified BrainID access token in a `no-store` response; no application-side cookie/session is created and the client sends the token as a Bearer credential on API calls. Register the configured `redirect-uri` with BrainID.

```sql
INSERT INTO rh_model_provider (code, display_name, protocol, base_url, api_key_env, enabled, created_at, updated_at)
VALUES ('openai-compatible', 'OpenAI compatible', 'openai-compatible-image', 'https://api.openai.com/v1', 'OPENAI_API_KEY', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);
INSERT INTO rh_model (provider_id, model_code, display_name, capability, unit_cost, enabled, created_at, updated_at)
SELECT id, 'gpt-image-1', 'GPT Image', 'IMAGE', 1.0000, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM rh_model_provider WHERE code = 'openai-compatible';
```

## Tencent Cloud TokenHub

TokenHub inference uses the TokenHub API Key (`TENCENTCLOUD` is not that key): create an API
Key in the TokenHub console (Guangzhou and Singapore keys are not interchangeable). The API
gateway base URL is `https://tokenhub.tencentmaas.com/v1` (backup `.cn`) or
`https://tokenhub-intl.tencentmaas.com/v1` (backup `.cn`), and OpenAI paths use
`Authorization: Bearer <key>` (Anthropic `/v1/messages` uses `x-api-key` plus
`anthropic-version: 2023-06-01`). Separately, the official Java SDK
`com.tencentcloudapi:tencentcloud-sdk-java-tokenhub:3.2.68` handles only model catalog and
online-endpoint management (`DescribeModelList` / `DescribeModelEndpointList`) using
`TENCENTCLOUD_SECRET_ID` / `TENCENTCLOUD_SECRET_KEY`; it has no inference operation.

Model adaptation follows the aid-studio pattern: protocol-level adapters plus data-driven
model protocol bindings, not a Java client per model. `tokenhub-chat`, `tokenhub-responses`
and `tokenhub-anthropic-messages` are protocol-level text adapters. `tokenhub-configurable-http`
is a single configurable HTTP adapter for image/media operations: its request path, body
template, reference media arrays, task polling/status rules, result URL paths and metadata
paths come from the matched `rh_model_protocol_binding.definition_json`. `ModelCatalogService`
selects the first binding for the model's capability and resolved protocol and passes that
JSON to the provider request. There are no per-model TokenHub endpoint classes. See
`right-hand-provider-tokenhub/README.md` for the definition schema and template examples.

The official SDK catalog endpoints (require `model:manage`) remain:
- `GET /api/v1/model-providers/{providerId}/tokenhub/models?modelType=&page=&size=`
- `GET /api/v1/model-providers/{providerId}/tokenhub/endpoints?page=&size=`
- `POST /api/v1/model-providers/{providerId}/tokenhub/models/sync`

Configure the SDK with `TOKENHUB_REGION`, `TOKENHUB_SECRET_ID_ENV` / `TOKENHUB_SECRET_KEY_ENV`
/ `TOKENHUB_SESSION_TOKEN_ENV` (defaults point at `TENCENTCLOUD_SECRET_ID`, etc.), and
optional timeout variables in `application.yml`. Configure the configurable HTTP media
adapter with `right-hand.provider.tokenhub.media-poll-interval-ms`,
`media-poll-timeout-ms`, `media-connect-timeout-ms`, `media-read-timeout-ms` (env overrides
as declared in `application.yml`) and, for model values, the matching binding's `definition_json`.

The text contract exposes `reasoningContent`, `toolCalls`, `usage` on `TextProviderResult`,
stream callbacks, `TextProviderException.retryAfter()`, and opt-in `completeWithRetry` /
`streamWithRetry`. Text/image/media exceptions retain `retryable()` and now expose
`retryAfter()` as `Duration`. Image/media requests carry reference-media lists,
`parameters`, `operation` (image) and the binding definition JSON; the existing contracts are
otherwise unchanged. The previous per-model TokenHub protocol names were not a stable API and
were removed in favor of definitions.

## Agent sandbox

The runtime agent execution path can use Tencent Cloud Agent Runtime (AgentSandbox) sandboxes. The
control plane calls the official Tencent Cloud Java SDK
(`com.tencentcloudapi:tencentcloud-sdk-java-ags:3.2.72`, Cloud API 3.0 through `AgsClient`); code
execution and file access use the Tencent-documented E2B-compatible envd HTTP protocol.

SDK mode is the default. Prepare a code-interpreter sandbox tool in the Tencent Cloud Agent sandbox
console, create a Tencent Cloud API credential with AGS permissions, and set:

```text
TENCENTCLOUD_SECRET_ID=<Tencent Cloud SecretId>
TENCENTCLOUD_SECRET_KEY=<Tencent Cloud SecretKey>
TENCENTCLOUD_SESSION_TOKEN=<optional temporary credential SessionToken>
TENCENT_AGS_REGION=ap-guangzhou
TENCENT_AGS_DOMAIN=ap-guangzhou.tencentags.com
RIGHT_HAND_SANDBOX_ENABLED=true
RIGHT_HAND_SANDBOX_TEMPLATE=code-interpreter-v1
```

`TENCENT_AGS_REGION` maps to `right-hand.sandbox.tencent.region`;
`right-hand.sandbox.tencent.auth-mode` defaults to `SDK` (`RIGHT_HAND_SANDBOX_AUTH_MODE` overrides
it). SecretId, SecretKey and the optional temporary SessionToken are read at call time from the
environment values named by `secret-id-env`, `secret-key-env` and `session-token-env` (defaults
`TENCENTCLOUD_SECRET_ID`, `TENCENTCLOUD_SECRET_KEY`, `TENCENTCLOUD_SESSION_TOKEN`). SDK mode does not
use `TENCENT_AGS_API_KEY`.

The legacy E2B-compatible REST control plane remains available for compatibility:

```text
RIGHT_HAND_SANDBOX_AUTH_MODE=API_KEY
TENCENT_AGS_API_KEY=<Tencent Agent Sandbox API key>
TENCENT_AGS_DOMAIN=ap-guangzhou.tencentags.com
RIGHT_HAND_SANDBOX_ENABLED=true
RIGHT_HAND_SANDBOX_TEMPLATE=code-interpreter-v1
```

With the sandbox enabled, every runtime AGENT run creates a sandbox linked by `runtimeRunId`, loops
over the text provider's JSON tool plans (`sandbox_run_code`, `sandbox_run_command`,
`sandbox_write_file`, `sandbox_read_file`) and terminates the session after the run. The Assistant
agent exposes the same four sandbox tools when enabled, linking sessions by `assistant_run_id` and
cleaning them up at terminal run transitions (cancel/stop/recovery included). When disabled (the
default), runtime agents keep the original single text-provider turn and the Assistant tools are
not registered. The generic sandbox API
lives under `/api/v1/sandbox/sessions` (create/list/get/pause/resume/timeout/delete, execute code,
run commands, read/write files, execution history); it requires `sandbox:read`/`sandbox:write`/
`sandbox:execute`. The official Java SDK covers the control plane in SDK mode; the envd execution
and file HTTP protocol stays E2B-compatible because the Java SDK does not include it. `api-base-url`,
`sdk-endpoint` and `envd-url-template` under `right-hand.sandbox.tencent` are optional overrides used
by tests and proxies. See `right-hand-sandbox/README.md` for protocol details.

Set a balance before submitting work. A user's billing account is created on the first `GET /api/v1/billing/account` call with zero available and zero frozen balance:

```sql
UPDATE rh_billing_account SET available_balance = 100.0000 WHERE user_id = 1;
```
