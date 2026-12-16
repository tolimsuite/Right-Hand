# right-hand-skill

Owns versioned skill identity, package resources, skill runs, run events, and input clarifications. Execution reuses generation and billing services rather than duplicating media task logic.

## Skill catalog and package resources

The module persists the global skill catalog and published skill versions in `rh_skill` and `rh_skill_version`, package resources in `rh_skill_resource`, and synchronous runs in `rh_skill_run` with per-step records in `rh_skill_run_step`. A skill has a unique `code`, is created with status `PUBLISHED`, and records the creating principal as `ownerUserId`; catalog access is global rather than owner-scoped.

The HTTP surface lives in `right-hand-server` under `/api/v1/skills`:

- `GET /api/v1/skills?page&size` lists paged skill summaries and requires `skill:read`.
- `GET /api/v1/skills/{skillId}` returns the skill with its published versions and requires `skill:read`.
- `POST /api/v1/skills` creates a skill and requires `skill:manage`.
- `POST /api/v1/skills/{skillId}/versions` publishes a version and requires `skill:manage`.
- `POST /api/v1/skill-versions/{versionId}/resources` creates a package resource and requires `skill:manage`. The body is `{path, contentType, content}` and the response is `201` with a `Location` header.
- `GET /api/v1/skill-versions/{versionId}/resources?page&size` lists paged resource metadata `(id, path, contentType, size, sha256, createdAt)` and requires `skill:read`. Items are ordered by path, then id.
- `GET /api/v1/skill-versions/{versionId}/resources/{resourceId}` returns the resource metadata plus `content` and requires `skill:read`.
- `DELETE /api/v1/skill-versions/{versionId}/resources/{resourceId}` removes the resource and requires `skill:manage`, returning `204`.

`skill:read` is seeded for USER and ADMIN; `skill:manage` is seeded for ADMIN only; `skill:execute` is seeded for USER and ADMIN. Publishing rejects malformed or trailing JSON in `manifestJson`, manifests longer than 65536 characters, non-SHA-256 digests, duplicate versions, and duplicate package digests within the same skill. Versions are trimmed and digests are normalized to lowercase. The version detail response includes `manifestJson`; any syntactically valid JSON value is accepted and stored as supplied.

Resource paths must be safe relative POSIX paths of at most 512 characters: no leading slash, no backslash, no empty, `.` or `..` path segments, no Windows drive prefix, and no control characters. Invalid paths fail with `400 INVALID_SKILL_RESOURCE_PATH`; missing paths or lengths are rejected by request validation. `contentType` must contain 1 to 128 characters. `content` may be any text up to 262144 characters and may be empty; `size` is the Java character count of the stored content and `sha256` is the lowercase SHA-256 hex digest of its UTF-8 bytes. A path can occur once per skill version; a duplicate returns `409 SKILL_RESOURCE_CONFLICT`. A missing version returns `404 SKILL_VERSION_NOT_FOUND`; a resource missing from the addressed version returns `404 SKILL_RESOURCE_NOT_FOUND`, even when it exists under another version.

## Synchronous skill execution

Execution runs a published skill version against an enabled TEXT model and persists the result in `rh_skill_run`. Single-step and multi-step runs share one HTTP surface in `right-hand-server`:

- `POST /api/v1/skill-versions/{versionId}/runs` requires `skill:execute` and accepts `{modelCode, input, clientRequestId, inputValues?}`. It returns `201` with `Location: /api/v1/skill-runs/{runId}` and the run representation. A missing version returns `404 SKILL_VERSION_NOT_FOUND`.
- `GET /api/v1/skill-runs/{runId}` requires `skill:read` and is limited to the run owner or an ADMIN; non-owners receive `403 SKILL_RUN_ACCESS_DENIED` and a missing run returns `404 SKILL_RUN_NOT_FOUND`.
- `GET /api/v1/skill-runs?page&size` requires `skill:read` and lists only the caller's own runs ordered by `createdAt` descending then `id` descending.
- `POST /api/v1/skill-runs/{runId}/provide-input` requires `skill:execute` and owner or ADMIN access; the body is `{values: [{name, value}]}`.
- `POST /api/v1/skill-runs/{runId}/cancel` requires `skill:execute` and owner or ADMIN access.

Run responses include `currentStep`, `totalSteps`, `missingInputs`, `inputValues`, and `steps`. A step entry carries `(id, stepNo, instruction, output, status, errorCode, errorMessage, createdAt, updatedAt)`. `inputValues` values and names must be non-blank strings of at most 128 and 2000 characters respectively; longer fields fail request validation.

### Manifest contract

Execution requires the version's `manifestJson` to be a JSON object. The optional system prompt is read from the string field `instructions`; the legacy field `systemPrompt` is used when `instructions` is absent or blank. When neither field yields text, the engine sends a default skill-execution system prompt.

The manifest supports these optional fields:

- `steps`: an array of step instructions. Each entry may be a non-blank string or an object `{"instruction": "..."}`; an empty array is treated as no explicit steps. At most 20 entries are accepted.
- `requiredInputs`: an array of objects `{"name": "...", "description": "...", "required": true}`. `name` is a non-blank string of at most 128 characters and must be unique within the manifest; `description` is an optional string; `required` is an optional boolean that defaults to `true`.

A malformed manifest, a non-object manifest, a non-string prompt field, an invalid `steps` or `requiredInputs` shape, a blank step instruction, duplicate input names, or an entry over the limits fails with `400 INVALID_SKILL_MANIFEST` before a run is created or a provider is called. All other manifest fields are ignored.

### Resources in the system prompt

At execution start the engine loads every resource of the run's skill version in path order and appends it to the system prompt after the manifest instructions in readable blocks:

```text
Skill resources:

--- Resource: references/guide.md (text/markdown) ---
<content>
```

The appended resource context is capped at 200000 characters (excluding the base instructions and framing markers). Resources beyond the cap are omitted and a resource crossing the cap is truncated, with explicit `[truncated]` and `[Additional skill resources were truncated.]` markers. The manifest instructions and resource context are sent with every step call.

### Single-step and multi-step execution

Without `steps`, execution keeps the original single-step behavior: one system message with the resolved prompt and resource context, one user message with `input` (plus provided inputs when present), and one provider call. A run without explicit steps stores `totalSteps = 1` and `currentStep = 1` once started; no `rh_skill_run_step` rows are created.

With `steps`, the engine calls `TextProviderClient` once per step in order and outside a database transaction. Every call carries the system prompt (manifest instructions plus resources), the original skill input and provided inputs, the instruction for the current step, and the full previous conversation: each earlier step instruction is a user message and each earlier step output is an assistant message. Each step is written to `rh_skill_run_step` as `SUCCEEDED` with `output_text`, or as `FAILED` with safe `error_code`/`error_message`; step rows are written after the provider returns. `rh_skill_run.current_step` and `total_steps` track progress. The last step's output becomes `rh_skill_run.output_text` and the run becomes `SUCCEEDED`/`SETTLED`.

Any step failure fails the run with `FAILED`/`REFUNDED` and the provider or domain error code and safe error message; already completed step rows are kept and the failed step is recorded. Remaining steps are not called. If a step returns after the run was cancelled or recovered, the run status guard drops that result without writing a step or settling.

### Billing and idempotency

Each run charges the selected TEXT model's `unitCost` once as a fixed per-run cost, regardless of how many steps the manifest defines; multi-step execution does not multiply the charge. Ledger entries use bizType `SKILL_RUN` and bizId equal to the run id. For a run that can start immediately, the create transaction stores `RUNNING`/`FROZEN` and reserves the hold; an insufficient balance rolls the entire transaction back. On success the run is stored as `SUCCEEDED`/`SETTLED` with the output and settled hold; on a provider or response error it becomes `FAILED`/`REFUNDED` with no output and a safe error code and message. A failed execution still responds `201` with the stored run representation and its `Location` header.

Runs are idempotent per owner and `clientRequestId`. Replaying the same version, model, and input returns the original run without another provider call or charge, even after input clarification changed the run's state; a different version, model, or input returns `409 SKILL_RUN_IDEMPOTENCY_CONFLICT`. Replayed `inputValues` are ignored because they do not alter the stored run; use `provide-input` to supply or change inputs for a waiting run.

### Input clarification

When the manifest declares required inputs, the create request may include `inputValues: [{name, value}]`. If any required input is still missing, the engine does not call a provider and does not freeze or charge: it stores a run with status `WAITING_INPUT` and billing status `UNBILLED` (a trace id and the model unit cost are recorded, `actualCost` stays zero), stores the supplied values in `input_values_json`, and returns `201` with the run representation. `missingInputs` lists the missing required input names, in manifest order, in the create response and in `GET /api/v1/skill-runs/{runId}`; `inputValues` echoes the stored name/value pairs. Supplying a value for an optional input is allowed and is included in the prompt. A required input counts as provided when its name is present in the stored values.

`POST /api/v1/skill-runs/{runId}/provide-input` accepts `{values: [{name, value}]}`. Names are trimmed; values are appended to the stored map, and a supplied name overwrites its previous value. If required inputs are still missing, the run stays `WAITING_INPUT`, the merged values are persisted, `missingInputs` is returned, and no provider or billing action occurs. Once all required inputs are present, the same request transitions the run to `RUNNING`, freezes the existing per-run hold if `unitCost > 0`, and executes single-step or multi-step synchronously; the response is the resulting run. An insufficient balance during that transition rolls back the input merge and leaves the run waiting.

Calling `provide-input` on a terminal run or a run that is still `RUNNING` is idempotent: it returns the current run unchanged and never triggers a second provider call, settlement, or charge. This also makes retrying a successful clarification safe. A `WAITING_INPUT` run that is cancelled becomes `CANCELLED` without any refund because no hold was created.

### Cancellation

`POST /api/v1/skill-runs/{runId}/cancel` is idempotent. A `RUNNING` run is locked, refunded through the billing service when a frozen positive-cost hold exists, and stored as `CANCELLED`/`REFUNDED` with error code `SKILL_RUN_CANCELLED` and message `Skill run was cancelled.`. A `WAITING_INPUT` run becomes `CANCELLED` and keeps billing status `UNBILLED` with no ledger entry. Already terminal runs are returned unchanged without touching their timestamps, billing entries, output, or error fields. Because execution and cancellation lock the run row, a local `running-record` remains consistent and only one transition can refund; after a provider returns, the completion path re-locks the run and checks that it is still `RUNNING` before writing a step, settling, or marking success. A late provider response after cancellation or timeout therefore cannot overwrite the terminal state. Cancellation does not interrupt an in-flight provider call; it prevents that call's result from being applied.

### Timeout recovery

`SkillRunRecoveryService` scans `RUNNING` runs whose `updated_at` is older than the configured timeout, re-locks each candidate in its own transaction, rechecks status and age, refunds a positive-cost frozen hold, and stores the run as `FAILED`/`REFUNDED` with error code `SKILL_RUN_TIMEOUT` and message `Skill run timed out before completion.`. Recovery is idempotent and never touches `WAITING_INPUT` or terminal runs; late provider results after recovery are ignored. `SkillRunRecoveryScheduler` invokes it on a fixed delay and is enabled when `right-hand.skill.recovery-enabled` is `true` (the default, absent property included); the test profile sets it to `false`. Tunables are `right-hand.skill.recovery-timeout-seconds` (default `300`, at least 1), `right-hand.skill.recovery-batch-size` (default `50`, at least 1), and `right-hand.skill.recovery-delay-ms` (default `30000`, not negative).

### Current execution limits

Execution is synchronous TEXT completion only. It supports no tool calls, memory, streaming, automatic retries, or per-step billing. A process failure after a reserve can leave a `RUNNING`/`FROZEN` run until recovery marks it timed out. Resource context is truncated at the documented budget. Step rows are written when a step reaches its outcome rather than while it is in flight, so a run interrupted mid-call has no row for the interrupted step. The fixed per-run charge is not recalculated from the model catalog after the run is created.
