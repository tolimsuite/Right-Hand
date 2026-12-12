# Right-Hand Proto API（Java ↔ Python 内部流式通道）

契约版本：1.0.0；protobuf 包名：`right_hand.agent.v1`；契约文件：
`right_hand/agent/v1/run_stream.proto`；buf 模块配置：`buf.yaml`。

本文件是 Java ↔ Python 内部 run-delta 通道的唯一契约事实源（gRPC/protobuf，v1）。
与 `contracts/openapi/apis_api_agent_v1.json` 的分工：OpenAPI 仍是全部请求/响应类 API 的
唯一事实源；本契约只替换控制面与 AI 面之间的内部流式传输，公网 SSE 面不变。

冻结三件事：

1. 流式语义：一次 `StreamRun` 对应一次 run；响应流为 0 到多个 `delta`，随后恰好一个
   `completed`；`completed.response.status` 只取终态（SUCCEEDED / FAILED / CANCELLED）。
2. 事件映射：`run.delta` → `StreamRunResponse.delta`，`run.completed` →
   `StreamRunResponse.completed`（载荷与 OpenAPI `RunResponse` 一致）。
3. 字段信封：`RunRequest` / `RunResponse` / `Operation` / `TaskCheckpoint` 与 OpenAPI v1
   同名 schema 逐字段对齐，包括冻结的 `Operation` 信封与 `TaskStatus` 状态机。

通用约定：时间为 RFC 3339（UTC），proto 侧使用 `google.protobuf.Timestamp`；id 一律为
小写 UUID 字符串；proto3 无法表达 OpenAPI 的 `required` 列表，必填规则由接收端按 OpenAPI
schema 校验；`options` 与 `Operation.params` 以 `google.protobuf.Struct` 承载任意 JSON，
`FieldPrecondition.expected` 以 `google.protobuf.Value` 承载任意 JSON 值；内部 token 经
call metadata `x-right-hand-token` 传递。

决策（2026-12-12，已接受）：内部 run-delta 通道采用 gRPC server-streaming + protobuf。
token 级增量是跨面最高频流量，JSON/SSE 解析与逐事件 HTTP 开销在高频下占主导。
落地分三阶段：契约（本版）→ 运行时接入（Python server + Java client，保留 HTTP/SSE 回退）
→ 下线内部 SSE 消费路径。公网客户端始终使用 HTTP/SSE，不受影响。

v1.0（初始版）变更记录：

- 新增 `RunStreamService.StreamRun` 与 `StreamRunRequest` / `StreamRunResponse` /
  `RunDelta` / `RunCompleted`；
- `delta` 事件携带 `taskId` / `seq` / `channel` 与 `text`，与 SSE `RunDeltaEvent` 对齐；
- 镜像 `RunResponse`、`TaskStatus`、`ErrorResponse`、`TaskCheckpoint`、`CheckpointArtifact`
  与 `Operation` 信封（target / params / preconditions / idempotencyKey / canvasVersion）。

## 服务

| RPC | 请求 | 响应（流） | 说明 |
| --- | --- | --- | --- |
| `RunStreamService.StreamRun` | `StreamRunRequest` | `stream StreamRunResponse` | 提交一次 Agent 运行；0..N 个 `delta` 后恰好 1 个 `completed`；终态语义与 OpenAPI `/runs` 一致，仍在运行等错误沿用 HTTP 面语义（RUN_IN_PROGRESS） |

## 事件映射

| OpenAPI / SSE 事件 | proto 字段 | 说明 |
| --- | --- | --- |
| `run.delta`（`RunDeltaEvent`） | `StreamRunResponse.delta` | `taskId` / `seq` / `channel`（plan、text）/ `delta` 逐一对应；`text` 为本段增量文本，服务端可按 64 字符合并后发送，`seq` 仍单调递增 |
| `run.completed`（`RunResponse`） | `StreamRunResponse.completed.response` | 终态信封；`replayed=true` 表示命中历史终态回执（幂等重放） |

## 消息

### StreamRunRequest

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `task_id` | string（uuid） | 是 | 控制面任务 id，同时作为提交幂等键 |
| `canvas_id` | string（uuid） | 是 | 画布 id |
| `canvas_version` | int64（≥0） | 是 | 客户端提交任务时的画布版本 |
| `prompt` | string（≥1） | 是 | 用户指令 |
| `options` | `google.protobuf.Struct` | 否 | 模型 / 模态等透传选项 |
| `checkpoint` | `TaskCheckpoint` | 否 | 续跑检查点；与 OpenAPI 双向携带语义一致 |

### StreamRunResponse

`oneof event`：`delta`（`RunDelta`）或 `completed`（`RunCompleted`），二者互斥。

### RunDelta

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `task_id` | string（uuid） | 是 | 所属任务 |
| `seq` | int64（≥1） | 是 | 流内单调递增序号，从 1 开始 |
| `channel` | `DeltaChannel` | 是 | 增量所属阶段 |
| `text` | string（≥1） | 是 | 本段增量文本 |

`DeltaChannel`：`DELTA_CHANNEL_PLAN`（规划文本）、`DELTA_CHANNEL_TEXT`（最终产出文本）。

### RunCompleted

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `response` | `RunResponse` | 是 | 终态信封 |

### RunResponse

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `task_id` | string（uuid） | 是 | 任务 id |
| `status` | `TaskStatus` | 是 | 终态：SUCCEEDED / FAILED / CANCELLED |
| `operations` | repeated `Operation` | 是 | 按数组顺序原子应用；空数组表示无需变更画布 |
| `error` | `ErrorResponse` | 否 | 失败或审批拦截时的错误 |
| `replayed` | bool | 否 | true 表示命中历史终态回执 |
| `checkpoint` | `TaskCheckpoint` | 否 | FAILED 且携带检查点表示可续跑 |

### TaskStatus

允许的迁移：PENDING → RUNNING；RUNNING → SUCCEEDED | FAILED | RETRYING；
RETRYING → RUNNING；非终态（PENDING / RUNNING / RETRYING）→ CANCELLED。
SUCCEEDED、FAILED 与 CANCELLED 为终态，不可再迁移。枚举值：
`TASK_STATUS_PENDING`、`TASK_STATUS_RUNNING`、`TASK_STATUS_RETRYING`、
`TASK_STATUS_SUCCEEDED`、`TASK_STATUS_FAILED`、`TASK_STATUS_CANCELLED`。

### ErrorResponse

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `code` | string | 机器可读错误码（与 OpenAPI 错误码一致，例如 AGENT_TOOL_APPROVAL_REQUIRED） |
| `message` | string | 人类可读消息 |
| `trace_id` | string | 追踪 id（可缺省） |

### TaskCheckpoint

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `provider_task_ids` | repeated string | 是 | 渠道侧任务 id |
| `artifacts` | repeated `CheckpointArtifact` | 是 | 已产出产物 |
| `resume_token` | string | 否 | 渠道侧不透明续跑句柄 |
| `updated_at` | `google.protobuf.Timestamp` | 是 | 检查点更新时间（UTC） |

### CheckpointArtifact

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `uri` | string | 产物地址 |
| `sha256` | string | 64 位小写十六进制摘要 |
| `size_bytes` | int64（≥0） | 产物体积 |

### Operation

画布操作信封，字段冻结；params 内的具体结构由画布操作类型注册表定义。
同一批 operations 严格按数组顺序、在一个事务内原子应用；任一操作校验失败则整批拒绝。

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `operation_id` | string（uuid） | 是 | 操作自身的全局唯一 id |
| `task_id` | string（uuid） | 是 | 产生该操作的任务 id |
| `type` | string | 是 | 操作类型，命名约定 `<domain>.<action>`（如 element.add） |
| `target` | `OperationTarget` | 是 | 操作目标 |
| `params` | `google.protobuf.Struct` | 是 | 与 type 对应的参数载荷 |
| `preconditions` | `OperationPreconditions` | 否 | 应用前置条件 |
| `idempotency_key` | string（8..128） | 是 | 幂等键；(canvasId, idempotencyKey) 全局去重 |
| `canvas_version` | int64（≥0） | 是 | 操作基线的画布版本，不一致则整批拒绝 |

### OperationTarget

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `canvas_id` | string（uuid） | 目标画布 |
| `element_id` | string（uuid） | 目标元素 id；新增元素时省略 |

### OperationPreconditions

`snapshot_hash` 与 `fields` 至少提供其一；`fields` 提供时至少含一个元素；
两者都提供时必须全部通过，否则整批拒绝。

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `snapshot_hash` | string | 目标画布快照 sha256；应用前与当前快照比对 |
| `fields` | repeated `FieldPrecondition` | 字段级前置条件 |

### FieldPrecondition

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `path` | string | 目标元素内的字段路径（如 content.text） |
| `expected` | `google.protobuf.Value` | 期望现值；`null` 表示期望字段不存在或为 null |

## 校验与工具链

- `buf.yaml`：lint 使用 STANDARD，breaking 使用 FILE；
- 校验命令：`buf lint contracts/proto`、`buf breaking contracts/proto --against '.git#branch=main'`；
- 当前开发环境没有 buf / protoc / grpcio-tools，以上命令未能本地执行；代码生成配置随运行时
  接入（阶段 2）一并提交。
