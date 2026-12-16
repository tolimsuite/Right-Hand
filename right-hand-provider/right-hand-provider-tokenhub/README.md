# right-hand-provider-tokenhub

Tencent Cloud TokenHub provider adapters. The module depends only on `right-hand-provider-core`. The design follows the aid-studio model-provider pattern: a small number of protocol-level adapters, while per-model differences are data in the model protocol binding definition, not a new Java client per model.

## Two layers

### Protocol-level text clients

These work for any TokenHub model that supports the corresponding official protocol, with no per-model code:

| protocol | client | API |
| --- | --- | --- |
| `tokenhub-chat` | `TokenHubTextProviderClient` | OpenAI Chat Completions, `/v1/chat/completions` (stream + non-stream) |
| `tokenhub-responses` | `TokenHubResponsesTextProviderClient` | OpenAI Responses, `/v1/responses` (stream + non-stream) |
| `tokenhub-anthropic-messages` | `TokenHubAnthropicTextProviderClient` | Anthropic Messages, `/v1/messages` with `x-api-key` + `anthropic-version: 2023-06-01` (stream + non-stream) |

They normalize the base URL (`.../v1` or root, trailing slash), send a Bearer TokenHub API Key (Anthropic uses `x-api-key`), map `reasoning_content`, `tool_calls`, `usage` and stream events into the provider-core contract, and use `TokenHubErrorMapper` for business error codes. `TextProviderRequest.options()` carries tools, tool choice, parallel calls, temperature, topP, maxTokens, penalties, seed, reasoning effort and extra parameters. `TextProviderMessage` can carry assistant tool calls and tool results. Anthropic `max_tokens` is `options().maxTokens()` when set, with 4096 only as the fallback.

### Configurable HTTP media client

One protocol, `tokenhub-configurable-http` (`TokenHubConfigurableHttpProviderClient`), implements `ImageProviderClient` and `MediaProviderClient` (audio/video). All model-specific image, video, audio and 3D guides are expressed as a per-model protocol-binding definition JSON rather than a dedicated Java class.

The definition is stored in the existing `rh_model_protocol_binding.definition_json` row whose `capability_code` and `protocol` match the model invocation. `ModelCatalogService` loads the first matching binding (by sort order) and exposes it as `ImageModelSpec.protocolDefinitionJson` / `MediaModelSpec.protocolDefinitionJson`; the provider requests carry it as `protocolDefinitionJson`. The adapter validates the definition and renders the request template with the invocation context.

Definition shape:

```json
{
  "operations": {
    "generate": {
      "path": "/v1/wand/magi-video/generation",
      "body": {
        "model": "${model}",
        "parts": [{"type": "text", "text": "${prompt}"}],
        "duration": "${parameters.duration:10}",
        "aspectRatio": "${parameters.aspectRatio:16:9}"
      },
      "task": {
        "idPath": "id",
        "queryPath": "/v1/wand/magi-video/tasks/{taskId}",
        "statusPath": "status",
        "successStatuses": ["succeeded"],
        "failureStatuses": ["failed", "canceled"],
        "resultUrlPaths": ["output.videoUrl"],
        "errorCodePaths": ["error.code"],
        "errorMessagePaths": ["error.message"]
      }
    }
  },
  "operations": {
    "edit": {
      "path": "/v1/some-image/edits",
      "body": {
        "model": "${model}",
        "prompt": "${prompt}",
        "images": {"$each": "referenceImages", "$as": "url", "$template": {"image_url": "${url}"}}
      },
      "task": {"resultUrlPaths": ["data[].url"]}
    }
  },
  "defaultOperation": "generate",
  "metadataPaths": {"requestId": "request_id", "usage": "usage"}
}
```

(Only one `operations` object is valid; the example shows both operation names inside one object.)

- `operations.<name>.path` is required and starts with `/v1`. `operation` comes from `ImageProviderRequest.operation()`, or `parameters.operation` for media; otherwise `defaultOperation` or the sole operation is used.
- The body is a JSON template. `${expr}` substitutes a typed value; nested paths such as `${parameters.duration}` work; a missing value can have a default with `${expr:default}`. `{"$each":"referenceImages","$as":"url","$template":{...}}` builds repeated array entries. Context variables: `model`, `prompt`, `size`, `capability`, `operation`, `providerCode`, `referenceImages`, `referenceVideos`, `referenceAudios`, `parameters`. Null/missing values are omitted from the rendered object.
- A response with `task.*Path` matching `resultUrlPaths` returns directly (sync). Otherwise `idPath` (default `id`) is treated as a task id; the adapter GETs `queryPath` (with `{taskId}` replaced), checks `statusPath` against the success/failure status arrays, and polls with bounded timeout. Unrecognized non-failure statuses continue polling until the deadline. Failure statuses raise `TOKENHUB_MEDIA_TASK_FAILED` with code/message from the configured paths; timeout raises `TOKENHUB_MEDIA_TASK_TIMEOUT`.
- HTTP non-2xx errors (including TokenHub numeric/string codes and `Retry-After`) go through `TokenHubErrorMapper`; image/media exceptions preserve `retryable()` and now expose `retryAfter()` as well. The formatted `Retry-After` text remains in the message. Invalid definitions return `TOKENHUB_INVALID_REQUEST`; non-JSON is `TOKENHUB_INVALID_RESPONSE`.
- `metadataPaths` maps metadata keys to response paths (strings, numbers, objects or arrays), e.g. usage/requestId. `taskId` and `requestId` are also captured when present.
- Definition `task.pollIntervalMs` / `pollTimeoutMs` can override the defaults `right-hand.provider.tokenhub.media-poll-interval-ms` / `media-poll-timeout-ms`. HTTP connect/read defaults are `media-connect-timeout-ms` and `media-read-timeout-ms`.

## Contract changes

- `TextProviderResult(content, reasoningContent, toolCalls, usage)` keeps the old `TextProviderResult(String content)` constructor.
- `TextProviderUsage`, `TextProviderToolCall`, `TextProviderToolCallDelta`, `TextProviderTool`, `TextProviderOptions` are available; `TextProviderRequest` has an `options()` field and still has its original 5-argument constructor.
- `StreamingTextProviderClient.DeltaListener` keeps `onDelta(String)` and adds default `onReasoningDelta`, `onToolCallDelta`, `onUsage`.
- `TextProviderException.retryAfter()`, `ImageProviderException.retryAfter()`, `MediaProviderException.retryAfter()` are `Duration`; all old constructors are retained. `retryable()` is unchanged.
- Auto retry is opt-in: `TextProviderClient.completeWithRetry(request, TextProviderRetryPolicy)` and `StreamingTextProviderClient.streamWithRetry(...)`, with `TextProviderRetryPolicy.NONE` / `DEFAULT`. `retryAfter()` takes precedence over exponential backoff. Streaming retry only happens before the first emitted event. Plain `complete()` / `stream()` do not retry so existing callers still decide via `retryable()` / `Retry-After`.
- `ImageProviderRequest` now has `referenceImages`, `operation` (`generate`/`edit`), `parameters`, `protocolDefinitionJson`; `MediaProviderRequest` has reference image/video/audio lists, `parameters`, `protocolDefinitionJson`. Old constructors remain. `StreamingMediaProviderClient` is the generic TTS streaming contract; the configurable HTTP client currently supports the request/response interpreter above and is not a TTS streaming implementation.
- `ThreeDProviderClient` / `ThreeDProviderRequest` / `ThreeDProviderResult` remain in provider-core; there is no production 3D dispatcher yet.

## What was removed

The previous per-model `tokenhub-<vendor>-image`, `tokenhub-<vendor>-video`, `tokenhub-<vendor>-tts`, `tokenhub-*-asr`, and `tokenhub-*-3d` protocol classes and their tests were removed. Those protocol names were introduced in this same workstream and were never a stable public API. Configure the generic `tokenhub-configurable-http` protocol and a binding definition instead. The OpenAI Chat/Responses/Anthropic protocol clients remain.

## Error mapping and tests

`TokenHubErrorMapper` accepts both string and numeric `error.code`, Anthropic `error.type`, and `reqid`; 401 → `TOKENHUB_AUTH_FAILED`, 403 → `TOKENHUB_PERMISSION_DENIED`, 402/401007/401008/403004 → `TOKENHUB_INSUFFICIENT_BALANCE`, 400004/401006/400005 → `TOKENHUB_MODEL_NOT_FOUND`, 400/413 → `TOKENHUB_INVALID_REQUEST`, 429 → `TOKENHUB_RATE_LIMITED` (retryable), 451 → `TOKENHUB_CONTENT_FILTERED`, 5xx/timeouts → `TOKENHUB_UPSTREAM_UNAVAILABLE` (retryable), otherwise `TOKENHUB_REQUEST_FAILED`.

```sh
./gradlew --no-daemon :right-hand-provider:right-hand-provider-tokenhub:test
```

The generic adapter test covers template rendering (defaults and `$each` references), operation selection (generate/edit), sync URL extraction, async polling/status paths, terminal failure with error code, and `Retry-After`→`retryAfter()`. Text-adapter tests cover the three text protocols plus options, tool messages and retry. All use local `HttpServer` mocks; no TokenHub credentials are required.

## References

- [Language-model API overview](https://cloud.tencent.com/document/product/1823/130079)
- [Chat Completions fields](https://cloud.tencent.com/document/product/1823/135872) · [Responses fields](https://cloud.tencent.com/document/product/1823/135873) · [Anthropic Messages fields](https://cloud.tencent.com/document/product/1823/135874)
- [TokenHub API error codes](https://cloud.tencent.com/document/product/1823/131595) · [API usage notes](https://cloud.tencent.com/document/product/1823/130078)
