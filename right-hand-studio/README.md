# right-hand-studio

Owns the studio production pipeline foundation: works, episodes, ordered stage documents, ownership rules, and AI generation jobs that reuse the platform's text and image generation, billing, and event links.

## Production pipeline model

The pipeline has seven ordered stages:

1. `GLOBAL_SETTING`
2. `STORY_SCRIPT`
3. `SCENE_CHARACTER`
4. `STORYBOARD_SCRIPT`
5. `STORYBOARD_VIDEO`
6. `DUBBING`
7. `PREVIEW`

`rh_studio_work` stores work metadata, `status`, `current_step`, `version`, and soft deletion. `rh_studio_episode` stores episodes under a work with a unique `(work_id, episode_no)` pair. `rh_studio_stage_document` stores one JSON document per `(episode_id, stage)` with a monotonic `revision`. `rh_studio_generation_job` stores AI generation jobs scoped to an episode and owned by the episode owner.

Work and episode status values are `DRAFT`, `IN_PROGRESS`, and `COMPLETED`. New works and episodes start as `DRAFT` at `GLOBAL_SETTING` with `version` 1. The stage order is documentation and frontend guidance, not an enforced transition graph: any valid stage can be saved or advanced to independently.

## Versions and revisions

- Stage document `revision` starts at 1 on first write and increments by one on every successful overwrite.
- On first creation, `expectedRevision` may be omitted, 0, or 1; any other value returns `409 STUDIO_STAGE_REVISION_CONFLICT` and creates nothing. The created revision is always 1.
- When a document already exists, a supplied `expectedRevision` must equal the current revision or the write returns `409 STUDIO_STAGE_REVISION_CONFLICT`. Omitting `expectedRevision` performs an unconditional update to the current revision plus one.
- Saving a stage document increments the owning episode `version` and the work `version` and updates their `updatedAt` timestamps.
- Advancing an episode increments the episode `version`, updates the episode `current_step` to the requested stage, mirrors that stage onto the work `current_step`, and increments the work `version` and `updatedAt`.
- Creating an episode, saving or advancing a stage document, updating work metadata, and deleting a work each update the work `updatedAt` and increment the work `version`. Deleting a work also sets `deleted_at`; repeating the delete changes nothing. Metadata updates do not change `createdAt`.
- Work metadata updates replace all editable metadata fields; `title` is required on update. Work `status` is changed by the optional `status` field on update, and by the optional `status` field on advance, which applies it to both the episode and the work.
- Work-level optimistic concurrency is optional and backwards compatible: `PUT /api/v1/studio/works/{workId}` accepts `expectedVersion`, `POST /api/v1/studio/works/{workId}/episodes` and `POST /api/v1/studio/episodes/{episodeId}/advance` accept `expectedWorkVersion`. When supplied and different from the current work `version`, the request returns `409 STUDIO_WORK_VERSION_CONFLICT` without creating or changing anything. Omitting the field keeps the previous unconditional behavior. Successful mutations still increment the work `version` by one.

## Generation jobs

Generating a studio artifact creates one idempotent job under an episode. The job records the requested stage, artifact type, model code, input, optional size and canvas target, lifecycle state, billing state, fixed unit cost, actual cost, optional generation task reference, result fields, and safe error fields.

Valid stage values are the seven stages above; an unknown, blank, or missing stage returns `400 INVALID_STUDIO_STAGE`. Valid artifact types are `TEXT`, `IMAGE`, `VIDEO`, `AUDIO`, and `COMPOSITE`; an unknown value returns `400 INVALID_STUDIO_ARTIFACT_TYPE`.

Job `status` values are `PENDING` (an image job is submitted and awaits its generation task), `PROCESSING` (a direct text or SPI generation is in flight), `SUCCEEDED`, `FAILED`, and `CANCELLED`. `SUCCEEDED`, `FAILED`, and `CANCELLED` are terminal. Job `billingStatus` values are `UNBILLED` (no charge occurred), `FROZEN` (a hold exists), `SETTLED` (hold settled at fixed cost), `REFUNDED` (hold returned after failure or cancellation), and `DELEGATED` (billing is owned by the linked image generation task).

Idempotency is scoped to `(owner_user_id, client_request_id)` for the job owner (the episode owner). Resubmitting an identical normalized request returns the original job without calling a provider or charging again, including when the original job has failed, succeeded, or been cancelled. Reusing a `clientRequestId` with a different episode, stage, artifact type, model code, input, size, workspace, or node returns `409 STUDIO_GENERATION_IDEMPOTENCY_CONFLICT`. Failed and cancelled jobs are not retried automatically; `POST /api/v1/studio/generation-jobs/{jobId}/retry` starts a new attempt on the same job, or a new `clientRequestId` creates a separate job. Concurrent duplicate submissions are resolved by the unique constraint and return the winning job.

Job ownership follows the episode owner, including when an ADMIN submits on the owner's behalf; billing charges the episode owner's account. Job reads return the owner's job or allow ADMIN override.

### TEXT generation

- Resolves an enabled `TEXT` model and its enabled provider through `ModelCatalogService.requireTextModel`. Missing or disabled models return `404 MODEL_NOT_FOUND`; a disabled provider returns `404 MODEL_PROVIDER_NOT_FOUND`.
- Freezes the model's fixed `unit_cost` with `BillingService` under biz type `STUDIO_GENERATION` and `bizId = jobId` in a short transaction, then calls the `TextProviderClient` matching the model protocol outside any database transaction with a single `user` message containing the job input.
- On success settles the hold at the fixed cost, stores `result_text` and `result_json` (`{"text":"..."}` as JSON text), sets `status=SUCCEEDED`, `billingStatus=SETTLED`, `completedAt`, and writes the requested stage document in the same transaction (see Stage documents and results).
- On provider or generator failure refunds the hold, stores `status=FAILED`, `billingStatus=REFUNDED`, completion time, and a safe error code/message. Unexpected exceptions become `STUDIO_GENERATION_FAILED` with a fixed public message and never leak internal exception text. A missing protocol adapter fails the job with `PROVIDER_NOT_FOUND`; no provider is invented.
- Insufficient balance rejects the submission with `409 INSUFFICIENT_BALANCE` before a job is stored.

### IMAGE generation

- Resolves an enabled `IMAGE` model through `ModelCatalogService.requireImageModel`, creates the studio job, and calls `ImageGenerationService.submit` with the episode owner's principal, `prompt = input`, the request size and optional workspace/node target, and an owner-scoped image idempotency key derived from the studio job id.
- The studio job stores `generation_task_id` and `billingStatus=DELEGATED`. The image generation task performs its own hold, settlement, and refund under biz type `IMAGE_GENERATION`; the studio job never freezes or settles that money again. A logical uniqueness check refuses to bind one image generation task to more than one studio job.
- `ImageGenerationCompletedEvent`, `ImageGenerationFailedEvent`, and `ImageGenerationCancelledEvent` update the matching studio job inside the image task state-change transaction: success stores `result_asset_id` and `result_json` (`{"assetId":n,"imageUrl":"..."}` as JSON text), copies `actualCost`, and writes the requested stage document; final failure stores the image task's `errorCode`/`errorMessage` and zero actual cost; cancellation marks the studio job `CANCELLED` with `billingStatus=DELEGATED` and no studio ledger entry. Repeated or late events are ignored once the job is terminal, including `CANCELLED`.
- Studio job progress has its own database-backed event log and SSE stream (see Job events and progress SSE). The existing image generation routes with the returned `generationTaskId` remain available: `GET /api/v1/image-generations/{taskId}/events`, `GET /api/v1/image-generations/{taskId}/events/stream` (SSE), the event ticket endpoint, and the existing notification listeners. Those routes require `generation:read`, which is seeded for `USER` and `ADMIN` alongside the studio permissions. `POST /api/v1/image-generations/{taskId}/cancel` cancels a pending or processing image task and synchronizes a bound studio job.
- If image task submission fails before a task is created (for example invalid prompt/size, insufficient balance, or an inaccessible canvas target), the whole transaction rolls back and no studio job is stored.

### VIDEO, AUDIO, COMPOSITE and the StudioArtifactGenerator extension point

- `StudioArtifactGenerator` is the extension SPI. A Spring bean declares the `StudioArtifactType` it serves and returns a `StudioArtifactResult` (`resultText`, `resultJson`, `resultAssetId`) from `generate(StudioArtifactGenerationRequest)`. The request carries the job/episode/owner ids, stage, artifact type, input, size, optional workspace/node, and the resolved public model catalog view (`AvailableModelView`: model code, display name, capability, unit cost, provider code, provider display name, protocol).
- `VIDEO`, `AUDIO`, and `COMPOSITE` generators live under `right-hand-studio/src/main/java/com/righthand/studio/service/media`. They resolve an enabled media model through `ModelCatalogService.requireMediaModel(capability, modelCode)` and invoke the `MediaProviderClient` matching the model protocol; the OpenAI-compatible adapter uses protocol `http-media-generation`. Successful media results are stored as a structured `resultJson` containing `url`, `artifactType`, and optional `metadata`, which is written into the stage document. Without a registered generator for an artifact type, submitting such a job stores a `FAILED` job with `billingStatus=UNBILLED`, zero unit and actual cost, `errorCode=STUDIO_ARTIFACT_TYPE_UNSUPPORTED`, and no ledger entries or model lookup. The job still receives an id and can be read and listed.
- When a generator bean exists for the artifact type, the service resolves an enabled model whose capability equals the artifact type name from the available model catalog (missing model returns `404 MODEL_NOT_FOUND`), then uses the same fixed-cost freeze/settle/refund flow as TEXT under biz type `STUDIO_GENERATION`, with the generator invoked outside the database transaction. `StudioArtifactGenerationException` supplies a stable error code (for example `STUDIO_MEDIA_PROVIDER_UNAVAILABLE`); other unexpected exceptions become `STUDIO_GENERATION_FAILED` with a fixed public message. Registering more than one generator for the same artifact type fails loudly with an `IllegalStateException`.

### Stage documents and results

Successful jobs write their result into the requested stage document automatically in the same database transaction that marks them `SUCCEEDED`. The write-back applies to TEXT/generic direct success, IMAGE completion, and retry success; `FAILED`, `CANCELLED`, and failed retry attempts never touch the stage document.

- The stage document for `(job.episodeId, job.stage)` is created at revision 1 when absent and overwritten with `revision + 1` when present, using the same JSON validation (any valid JSON value, at most 1,048,576 characters), episode/work row locks, active-work check, and episode/work timestamp and version updates as `PUT /api/v1/studio/episodes/{episodeId}/stages/{stage}`.
- `content_json` equals `job.resultJson` verbatim when it is non-blank. Otherwise it is the structured JSON `{"resultText": <string|null>, "resultAssetId": <number|null>}`. TEXT results therefore produce `{"text":"..."}`, and IMAGE results produce `{"assetId":n,"imageUrl":"..."}`.
- The new document revision is recorded on the job as `appliedStageRevision`. The job is not marked `SUCCEEDED` unless the stage write succeeds, so the success state, stage document, and the job's recorded revision commit or roll back together.
- Repeated image completion events and idempotent submission replays do not increment the revision again: a terminal job ignores repeated events, and a job that already has `appliedStageRevision` never re-applies its result. A retry clears `appliedStageRevision` and writes the new successful result as the next revision when it succeeds.
- Manual stage reads and writes are unchanged: `GET` returns the latest generated document, `PUT` continues to honor `expectedRevision`, and both continue to increment episode/work versions.

### Job events and progress SSE

`rh_studio_generation_job_event` stores one row per job state change with a per-job `seq` starting at 1, `event_type`, `job_status`, `data_json`, and `created_at`. `data_json` is the safe public job snapshot (the same fields as the job representation, including `attemptNumber` and `appliedStageRevision`; it never contains the owner user id, billing trace id, or provider configuration). Event types are:

- `CREATED`: the job row was created (job snapshot status `PENDING`; for direct TEXT/generic jobs this is followed by `PROCESSING`).
- `PROCESSING`: a direct attempt started, including a retried direct attempt.
- `SUCCEEDED`, `FAILED`, `CANCELLED`: the job reached that terminal state; the `SUCCEEDED` snapshot includes the new `appliedStageRevision`.
- `RETRY`: an existing `FAILED` or `CANCELLED` job was reset for a new attempt (snapshot status `PROCESSING` for TEXT/generic, `PENDING` for IMAGE). A retried direct attempt emits `RETRY`, then `PROCESSING`, then its terminal event; a retried IMAGE job emits `RETRY` and later `SUCCEEDED` or `FAILED`.

`GET /api/v1/studio/generation-jobs/{jobId}/events/stream?afterSeq=0` is the unified progress stream:

- Requires `studio:read` and job access (owner or ADMIN). Missing job returns `404 STUDIO_GENERATION_JOB_NOT_FOUND`; another user's job returns `403 STUDIO_GENERATION_JOB_ACCESS_DENIED`. A missing `Last-Event-ID` uses `afterSeq` (default 0); a non-blank `Last-Event-ID` overrides `afterSeq`. Negative or non-integer cursors return `400 INVALID_AFTER_SEQ` or `400 INVALID_LAST_EVENT_ID`.
- The stream replays committed events with `seq > cursor` in order, then follows newly committed events from the database (woken after commit by an in-process broker, with a database polling fallback for other cluster instances). It closes after the terminal event (`SUCCEEDED`, `FAILED`, or `CANCELLED`) has been delivered. If the cursor is already at or beyond the last event of a terminal job, the stream closes without sending a frame.
- Each SSE frame has `id: <seq>`, `event: job`, and JSON data:

```json
{
  "seq": 2,
  "eventType": "SUCCEEDED",
  "jobStatus": "SUCCEEDED",
  "createdAt": "2026-12-16T00:00:00Z",
  "job": {
    "id": 1,
    "status": "SUCCEEDED",
    "attemptNumber": 1,
    "appliedStageRevision": 1
  }
}
```

The `job` object is the full job snapshot stored in `data_json` (the abbreviated example shows only selected fields). Streams time out after 300 seconds; clients reconnect with the last received `id` as `Last-Event-ID`.

### Cancel and retry

`POST /api/v1/studio/generation-jobs/{jobId}/cancel` (`studio:write`, owner or ADMIN) returns the job representation.

- Only non-terminal jobs (`PENDING` or `PROCESSING`) are cancelled. Cancelling a terminal job is idempotent: it returns the current representation unchanged (`SUCCEEDED`, `FAILED`, or already `CANCELLED`) with no new event and no second refund. A succeeded job is never flipped to `CANCELLED`.
- TEXT/generic: a `FROZEN` hold is refunded under `STUDIO_GENERATION` with `bizId=jobId` (once, protected by the billing trace), then the job becomes `CANCELLED` with `billingStatus=REFUNDED` (or `UNBILLED` for zero-cost jobs), `actualCost=0`, `errorCode=STUDIO_GENERATION_CANCELLED`, and an appended `CANCELLED` event.
- IMAGE: the service first calls `ImageGenerationService.cancel(taskId)` inside the same transaction. A `PENDING` or `PROCESSING` image task is set to `CANCELLED` with `billingStatus=REFUNDED`, `errorCode=GENERATION_CANCELLED`; its hold is refunded once under `IMAGE_GENERATION` and its `next_attempt_at` is cleared so the scheduler can never dispatch it again. The studio job is then `CANCELLED` with `billingStatus=DELEGATED` (billing stays delegated to the image task, which owns the refund) and `errorCode=STUDIO_GENERATION_CANCELLED`. No `STUDIO_GENERATION` ledger entry is created and the studio job never refunds a second time. If the image task was already `SUCCEEDED` or `FAILED`, it is left as-is and the studio job is reconciled from the task's current state (`SUCCEEDED` with stage write-back, or `FAILED`); an already terminal studio job is returned unchanged.
- After cancellation, late provider results and late `ImageGenerationCompletedEvent`/`ImageGenerationFailedEvent` messages are ignored: all completion paths check that the job is still `PROCESSING` (direct) or non-terminal (image), and terminal statuses include `CANCELLED`. A cancelled image task also blocks dispatcher completion because the dispatcher only completes `PROCESSING` tasks.
- `POST /api/v1/image-generations/{taskId}/cancel` (`generation:submit`, owner or ADMIN) exposes the same image task cancellation. It is idempotent for terminal tasks, appends image task event `CANCELLED`, and publishes `ImageGenerationCancelledEvent` so a bound studio job becomes `CANCELLED`/`DELEGATED`. It returns the image generation task representation.

`POST /api/v1/studio/generation-jobs/{jobId}/retry` (`studio:write`, owner or ADMIN) returns the job representation.

- Only `FAILED` or `CANCELLED` jobs may be retried. `SUCCEEDED`, `PENDING`, and `PROCESSING` jobs return `409 STUDIO_GENERATION_JOB_NOT_RETRYABLE`. The job row is locked for the reset, so concurrent retry requests are serialized: the first moves the job into a non-retryable active state and the others receive `409`.
- A retry resets result fields, error fields, `applied_stage_revision`, `actual_cost`, `completed_at`, and `generation_task_id`; increments `attempt_number`; and generates a new `billing_trace_id`. The model is resolved again (missing or disabled model returns `404 MODEL_NOT_FOUND` and leaves the job unchanged) and the current model unit cost is frozen.
- TEXT/generic: a short transaction moves the job to `PROCESSING` and reserves the new hold under the new `billing_trace_id` (insufficient balance returns `409 INSUFFICIENT_BALANCE` and rolls back, leaving the job in its prior terminal state). The provider or generator is invoked outside the transaction with the original stage, artifact type, model code, input, size, and canvas target. Success settles only the new hold and auto-writes the stage document; failure refunds only the new hold. Previous attempts' ledger entries and refunds are untouched. Events `RETRY`, `PROCESSING`, and the terminal result are appended.
- IMAGE: a short transaction resets the job to `PENDING`/`DELEGATED` and calls `ImageGenerationService.submit` with the original model, prompt, size, and canvas target but a new owner-scoped image idempotency key `studio-generation-job-{jobId}-attempt-{attemptNumber}` (attempt 1 keeps `studio-generation-job-{jobId}`). The new image task id replaces `generation_task_id`; the old task remains in the image task table with its original state but is no longer bound to the job. A `RETRY` event is appended. When the new task completes, the existing completion listener marks the job `SUCCEEDED` and writes the stage document, or marks it `FAILED`.

## HTTP API

All routes live under `/api/v1/studio` in `right-hand-server` and require BrainID authentication. Reads require `studio:read`; writes require `studio:write`. Both permissions are seeded for the `USER` and `ADMIN` roles by migration 1.7.0.

- `POST /api/v1/studio/works` creates a work and returns `201` with `Location: /api/v1/studio/works/{workId}` and the work detail. Body: `{title, description?, genre?, style?, aspectRatio?, scriptType?, creationMode?}`. Titles are required and limited to 200 characters; surrounding whitespace is trimmed when stored. Optional string fields are bounded by their column sizes (genre 64, style 128, aspectRatio 16, scriptType 32, creationMode 32).
- `GET /api/v1/studio/works?page&size` lists the caller's own, non-deleted works as a page object ordered by `updatedAt` descending, then `id` descending. ADMIN callers also see only their own works in this list.
- `GET /api/v1/studio/works/{workId}` returns the work detail with its episode summaries ordered by `episodeNo` ascending.
- `PUT /api/v1/studio/works/{workId}` replaces work metadata using the create body plus optional `status` and optional `expectedVersion`, and returns the work detail.
- `DELETE /api/v1/studio/works/{workId}` soft-deletes the work by setting `deleted_at` and returns `204`. Repeating the delete for an already deleted work is idempotent. Deleted works are excluded from reads and lists and return `404 STUDIO_WORK_NOT_FOUND`.
- `POST /api/v1/studio/works/{workId}/episodes` accepts `{title, episodeNo?, expectedWorkVersion?}` and returns `201` with `Location: /api/v1/studio/episodes/{episodeId}` and the episode detail. Without `episodeNo`, the next number is the current maximum plus one, starting at 1. A supplied number must be at least 1; a duplicate returns `409 STUDIO_EPISODE_NO_CONFLICT`.
- `GET /api/v1/studio/works/{workId}/episodes?page&size` returns a page of episode summaries ordered by `episodeNo` ascending.
- `GET /api/v1/studio/episodes/{episodeId}` returns the episode detail with `currentStep`, `status`, `version`, and stage summaries (persisted stage name, revision, and update time, ordered by the seven-stage order). Stage content is not included in summaries.
- `GET /api/v1/studio/episodes/{episodeId}/stages/{stage}` returns `{stage, contentJson, revision, updatedAt}` for a saved stage document. A missing document returns `404 STUDIO_STAGE_NOT_FOUND`.
- `PUT /api/v1/studio/episodes/{episodeId}/stages/{stage}` accepts `{contentJson, expectedRevision?}` and returns the stage document. `contentJson` is a string containing any valid JSON value, up to 1,048,576 characters; invalid or trailing JSON and oversized content return `400 INVALID_STAGE_CONTENT`. The value is stored and returned verbatim as a string.
- `POST /api/v1/studio/episodes/{episodeId}/advance` accepts `{stage, status?, expectedWorkVersion?}` and returns the episode detail after setting `currentStep`. An unknown, blank, or missing stage returns `400 INVALID_STUDIO_STAGE`; an unknown status returns `400 INVALID_STUDIO_STATUS`.
- `POST /api/v1/studio/episodes/{episodeId}/generation-jobs` accepts `{stage, artifactType, modelCode, input, size?, workspaceId?, nodeId?, clientRequestId}` and returns `201` with `Location: /api/v1/studio/generation-jobs/{jobId}` and the job representation. `workspaceId` and `nodeId` must be supplied together. `modelCode`, `input`, and `clientRequestId` are required; `input` is limited to 100,000 characters, `modelCode` and `clientRequestId` to 128, `size` to 32, and `nodeId` to 128. For TEXT the job completes synchronously before the response; for IMAGE it returns `PENDING` with `generationTaskId`; unsupported artifact types return a stored `FAILED` job.
- `GET /api/v1/studio/generation-jobs/{jobId}` returns the job representation for its owner or an ADMIN. A missing job returns `404 STUDIO_GENERATION_JOB_NOT_FOUND`; another user's job returns `403 STUDIO_GENERATION_JOB_ACCESS_DENIED`.
- `GET /api/v1/studio/episodes/{episodeId}/generation-jobs?page&size` returns a page of job representations for the episode ordered by `createdAt` descending, then `id` descending. Episode access rules apply.
- `POST /api/v1/studio/generation-jobs/{jobId}/cancel` cancels a `PENDING` or `PROCESSING` job and returns the job representation; terminal jobs are returned unchanged (idempotent).
- `POST /api/v1/studio/generation-jobs/{jobId}/retry` retries a `FAILED` or `CANCELLED` job, returning the reset job (`PENDING` for IMAGE, `SUCCEEDED`/`FAILED` for synchronous TEXT/generic). Other states return `409 STUDIO_GENERATION_JOB_NOT_RETRYABLE`.
- `GET /api/v1/studio/generation-jobs/{jobId}/events/stream?afterSeq=0` (also `Last-Event-ID`) streams committed job events as SSE (`id=<seq>`, `event: job`) and closes after the terminal event.
- `POST /api/v1/image-generations/{taskId}/cancel` cancels a pending or processing image task, refunds its hold, and synchronizes a bound studio job. It requires `generation:submit`.

Job response fields: `id`, `episodeId`, `stage`, `artifactType`, `modelCode`, `clientRequestId`, `input`, `size`, `workspaceId`, `nodeId`, `status`, `billingStatus`, `attemptNumber`, `appliedStageRevision`, `unitCost`, `actualCost`, `generationTaskId`, `resultAssetId`, `resultText`, `resultJson`, `errorCode`, `errorMessage`, `createdAt`, `updatedAt`, `completedAt`. Responses never include the owner's user identifier, billing trace id, or model provider configuration (protocol, base URL, API key environment).

Pagination defaults are `page=0` and `size=20` with a maximum size of 100. Invalid paging returns the shared error envelope with `INVALID_PAGE` or `INVALID_PAGE_SIZE`. Boundary validation returns `VALIDATION_FAILED` with `fieldErrors`.

## Ownership and errors

Work and episode reads and writes are allowed for the resource owner or an ADMIN. Non-owners receive `403 STUDIO_WORK_ACCESS_DENIED` for work routes and `403 STUDIO_EPISODE_ACCESS_DENIED` for episode routes. Missing works and episodes return `404 STUDIO_WORK_NOT_FOUND` and `404 STUDIO_EPISODE_NOT_FOUND`. Responses never include the owner's user identifier or other owner profile data. Errors use the repository's single `{code, message, traceId, fieldErrors}` envelope.

Generation job error codes include `INVALID_STUDIO_STAGE`, `INVALID_STUDIO_ARTIFACT_TYPE`, `INVALID_GENERATION_TARGET`, `MODEL_NOT_FOUND`, `MODEL_PROVIDER_NOT_FOUND`, `STUDIO_EPISODE_NOT_FOUND`, `STUDIO_EPISODE_ACCESS_DENIED`, `STUDIO_GENERATION_JOB_NOT_FOUND`, `STUDIO_GENERATION_JOB_ACCESS_DENIED`, `STUDIO_GENERATION_IDEMPOTENCY_CONFLICT`, `STUDIO_GENERATION_JOB_NOT_RETRYABLE`, `STUDIO_WORK_VERSION_CONFLICT`, `INVALID_AFTER_SEQ`, `INVALID_LAST_EVENT_ID`, and `INSUFFICIENT_BALANCE`. Stored job failure codes include provider codes, `PROVIDER_NOT_FOUND`, `PROVIDER_EMPTY_RESULT`, `PROVIDER_RESPONSE_TOO_LONG`, `STUDIO_ARTIFACT_TYPE_UNSUPPORTED`, `STUDIO_MEDIA_PROVIDER_UNAVAILABLE`, `STUDIO_GENERATION_CANCELLED`, and `STUDIO_GENERATION_FAILED`. cancelled image generation tasks use `GENERATION_CANCELLED`.

## Current limits

- VIDEO, AUDIO, and COMPOSITE route through the bundled `StudioArtifactGenerator` media beans and the media model/provider SPI. A deployment without a matching media protocol adapter stores a failed job with `STUDIO_MEDIA_PROVIDER_UNAVAILABLE` or the provider's error code. Artifact types without any registered generator still store a failed unbilled job.
- IMAGE jobs still depend on the existing image generation task for billing, dispatch, retry scheduling, and recovery; the studio job mirrors its completion, failure, and cancellation through events. A studio retry creates a new image generation task and leaves the previous task in the image task table, unbound from the job.
- TEXT generation invokes the provider synchronously within the request; a slow provider holds the HTTP request. The provider call itself runs outside any database transaction, and a processed job is never re-executed by an idempotent replay.
- Idempotent submission replay returns the stored job and does not re-execute it. Retrying a `FAILED` or `CANCELLED` job is explicit through the retry endpoint; concurrent retries are serialized by the job row lock and only one wins.
- Cancellation refunds the current attempt's hold and stops future dispatch, but it cannot interrupt a provider request that is already in flight; the late response is discarded. Cancelling a terminal job is idempotent and returns its current state.
- Automatic stage write-back requires the successful result to be usable as `contentJson`: `resultJson` must be valid JSON within the 1,048,576-character stage limit and the owning work must still be active. A failure there rolls back the success transaction so the job is not marked `SUCCEEDED`. Generated content is not schema-validated beyond valid JSON.
- Job event SSE uses an in-process broker plus database polling (one-second refresh), so cross-instance wakeups may take up to the polling interval; streams time out after 300 seconds and must reconnect with `Last-Event-ID`. Event rows accumulate per job without a retention cleanup task.
- There is no endpoint to rename or delete an episode, reorder episodes, or restore a soft-deleted work.
- Stage transitions and status values are not derived automatically from document content, and documents are not schema-validated beyond being any valid JSON value.
- All reads and writes are synchronous and single-work scoped; there are no collaboration permissions or published snapshots.

## Verification

From the repository root:

```text
./gradlew --no-daemon :right-hand-server:test --tests com.righthand.server.StudioPipelineIntegrationTest
./gradlew --no-daemon :right-hand-server:test --tests com.righthand.server.StudioGenerationIntegrationTest
./gradlew --no-daemon :right-hand-server:test --tests com.righthand.server.StudioGenerationLifecycleIntegrationTest
```
