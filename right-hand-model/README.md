# right-hand-model

Owns the model catalog: capabilities, protocol bindings, provider and channel configuration, and routing metadata. It does not contain inference provider SDK calls, task execution, or billing ledger logic; the TokenHub management-plane SDK integration below is limited to catalog administration. `ModelCatalogService` resolves enabled `IMAGE` and `TEXT` models against enabled providers, returning the provider protocol, base URL, API key environment name, and unit cost used by orchestration modules. `requireMediaModel(capability, modelCode)` provides the same resolution for media capabilities such as `VIDEO`, `AUDIO`, and `COMPOSITE`, verifying that the model is enabled, its capability matches, and its provider is enabled before returning a `MediaModelSpec`. It also lists the public catalog of enabled models on enabled providers without exposing provider connection details.

## TokenHub SDK management

The module exposes catalog-management operations backed by the official Tencent Cloud TokenHub Java SDK (`com.tencentcloudapi:tencentcloud-sdk-java-tokenhub:3.2.68`). `TokenHubSdkGateway` uses `TokenhubClient` for `DescribeModelList` and `DescribeModelEndpointList` only. The SDK has no inference operation: inference is owned by `right-hand-provider/right-hand-provider-tokenhub` through the protocol-level TokenHub HTTP text adapters (`tokenhub-chat`, `tokenhub-responses`, `tokenhub-anthropic-messages`) and the config-driven `tokenhub-configurable-http` adapter. Per-model TokenHub protocols are data in `rh_model_protocol_binding.definition_json`, not Java clients. Catalog sync writes `AiModelEntity` rows consumed by that provider and the rest of the model catalog; it does not send inference requests.

### Configuration

`TokenHubModelProperties` binds the `right-hand.model.tokenhub` prefix and is enabled by `TokenHubModelConfiguration`.

| Property | Default | Purpose |
| --- | --- | --- |
| `region` | `ap-guangzhou` | Tencent Cloud API region used for TC3 signing. |
| `secretIdEnv` | `TENCENTCLOUD_SECRET_ID` | Name of the environment variable that holds the SecretId. |
| `secretKeyEnv` | `TENCENTCLOUD_SECRET_KEY` | Name of the environment variable that holds the SecretKey. |
| `sessionTokenEnv` | `TENCENTCLOUD_SESSION_TOKEN` | Optional name of the environment variable that holds a temporary session token. |
| `endpoint` | empty | Optional SDK endpoint override. Empty uses the SDK default `tokenhub.tencentcloudapi.com`; tests set an absolute local URL here. |
| `requestTimeoutMs` | `30000` | SDK read/write timeout in milliseconds, rounded up to whole seconds. |
| `connectTimeoutMs` | `5000` | SDK connect timeout in milliseconds, rounded up to whole seconds. |

Credentials are read from the Spring `Environment` when an SDK call is made; no secret value is configured in this module. A missing SecretId or SecretKey fails with `TOKENHUB_SDK_NOT_CONFIGURED`, and the message names only the relevant environment variable. The optional session token is added to `Credential` when present. When `endpoint` is set, the gateway applies its scheme and authority to `HttpProfile` before constructing `TokenhubClient`.

### Management API

All routes are under `/api/v1`, require `model:manage`, and first require the path's model provider to exist (`MODEL_PROVIDER_NOT_FOUND`) and its protocol to start with `tokenhub` (`NOT_TOKENHUB_PROVIDER`).

| Method | Path | Result |
| --- | --- | --- |
| `GET` | `/api/v1/model-providers/{providerId}/tokenhub/models?modelType=&page=0&size=20` | A `PageResponse` of models from `DescribeModelList`. `modelType` is optional and, when set, must be one of `Text`, `Vision`, `Multimodal`, `Speech`, `Embedding` (exact SDK spelling) or returns `INVALID_TOKENHUB_MODEL_TYPE`. The gateway sets `Limit=size` and `Offset=page*size`. |
| `GET` | `/api/v1/model-providers/{providerId}/tokenhub/endpoints?page=0&size=20` | A `PageResponse` of provisioned inference services from `DescribeModelEndpointList`: `endpointId`, `endpointName`, `modelId`, `modelName`, `status`, `modelStatus`, `serviceType`, `chargeType`, `paymentEnabled`, `modelChargeUnit`, `stopReason`, `rpm`, `tpm`. |
| `POST` | `/api/v1/model-providers/{providerId}/tokenhub/models/sync` | Imports matching models from `DescribeModelList` into `rh_model` and returns the summary below. |

Model items contain `modelId`, `modelName`, `displayName`, `modelType`, `status`, `brand`, `provider`, `description` and `suggestedCapability`. `suggestedCapability` is only a hint: it is `TEXT` for `Text` and `null` for every other type. The caller confirms the actual Right-Hand capability in the sync request.

The sync body fields are:

- `modelType`: optional; defaults to `Text`; one of the five SDK model type names.
- `capability`: required, non-blank, at most 32 characters, for example `TEXT`.
- `enabled`: optional boolean; defaults to `true`.
- `unitCost`: optional number; defaults to `0`; must be non-negative with at most four decimal places; stored with four decimal places.
- `modelIds`: optional string array limiting the imported models to these SDK `ModelId` values.

The sync fetches all pages with `Limit=100` before opening the database transaction, then applies the `modelType` request filter, the `modelIds` filter (empty or absent means no filter) and keeps only `status = "online"`. `modelCode` is the SDK `ModelId`, the id used as the inference `model` parameter; `ModelName` is only a label. The display name is `DisplayName`, then `ModelName`, then `ModelId`, truncated to 128 characters. New rows use the requested `capability`, `unitCost`, `enabled` and one timestamp. All inserts happen in one transaction. An existing `rh_model.model_code` is never updated, whether it belongs to this provider or another one, and is counted as `skippedExisting`.

The sync response contains `scanned`, `imported`, `skippedExisting`, `skippedNotOnline` and `importedModelIds`. `scanned` is the number of unique candidates after both filters; every candidate is counted once as imported, skipped because its model code exists, or skipped because its status is not `online`. A concurrent insert of the same globally unique model code is retried once and then reported as conflict `TOKENHUB_MODEL_SYNC_CONFLICT`.

### SDK errors
