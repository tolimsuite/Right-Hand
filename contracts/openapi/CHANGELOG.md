# Right-Hand Agent API 变更记录

契约文件：`contracts/openapi/apis_api_agent_v1.json`。

## 版本历史

## v1.1（增量、向后兼容）
- Operation.preconditions：字段级前置条件与快照哈希栅栏；
- 幂等回执：同一 taskId 命中已完成结果时返回原终态结果并置 replayed=true；
- SSE 顺序与重放：事件 id 为按 task 单调递增序号，支持 Last-Event-ID 重放，新增 task.snapshot 首帧；
- TaskCheckpoint：失败可续跑，RunRequest 与 RunResponse 双向携带。
## v1.2（增量、向后兼容）
- TaskStatus 增加 CANCELLED：非终态均可取消，SUCCEEDED / FAILED / CANCELLED 为终态且不可再迁移；
- 新增 POST /apis/right-hand.tolim.cn/v1/runs/{taskId}/cancel：幂等取消，终态（非 CANCELLED）返回 409，未知 taskId 返回 404。
## v1.3（增量、向后兼容）
- 新增 POST /apis/right-hand.tolim.cn/v1/runs/stream：text/event-stream 流式运行，事件为 run.delta（token 增量）与 run.completed（终态 RunResponse）；
- SSE 事件类型增加 task.delta：Java 将 Python 的 token 增量转发给客户端，载荷为 SseTaskDeltaData。
## v1.4（增量、向后兼容）
- 新增 POST /apis/right-hand.tolim.cn/v1/kernel/chat：记忆内核的对话 / 生成入口，固定顺序为内容门禁 → 记忆召回 → 模型生成 → user / assistant 双写入库；
- 新增 POST /apis/right-hand.tolim.cn/v1/kernel/recall 与 POST /apis/right-hand.tolim.cn/v1/kernel/remember：调用方自托管生成（Java 媒体任务 / 模型通道）的召回与写回阶段；
- 记忆作用域经 X-Team-Id / X-Agent-Id / X-User-Id 请求头传递，缺省为 *。
## v1.5（路径迁移、破坏性）
- 所有业务路径统一到 /apis/right-hand.tolim.cn/v1，Java 公共 API 与 Python Agent API 使用同一前缀；
- 探活 /health、指标与 API 文档端点保留在前缀之外；本次迁移不保留旧路径别名。
## v1.6（增量、向后兼容）
- 契约补齐 Python AI 平面其余 HTTP 面：/skills、/memory/*（含新增 /memory/citations）、/knowledge/* 与 /mcp；
- POST /apis/right-hand.tolim.cn/v1/runs 与 /runs/stream 明确“同一 taskId 运行中返回 409”（code 为 RUN_IN_PROGRESS），完成后的请求仍回放原终态；
- OperationPreconditions.fields 约束为 minItems 1：空数组即便同时携带 snapshotHash 也不合法；
- 记忆 / 知识 / MCP 路径补充作用域头（X-Team-Id / X-Agent-Id / X-User-Id）与同名查询参数。
v1.7（增量、向后兼容）知识 RAG 补充：
- 新增 POST /apis/right-hand.tolim.cn/v1/knowledge/ingest：文档摄取，清洗 → 语义边界切片 → 可选向量化，
  成功返回 201 与 Location；不支持的 mediaType 返回 415（KNOWLEDGE_UNSUPPORTED_MEDIA_TYPE）；
- 新增 GET /apis/right-hand.tolim.cn/v1/knowledge/sources：分页列出知识源及其切片 / 向量化统计；
  DELETE /apis/right-hand.tolim.cn/v1/knowledge/sources/{path}：删除页面、切片与出链，成功返回 204，不存在返回 404；
- POST /apis/right-hand.tolim.cn/v1/knowledge/search 保留页级 BM25 的 hits，并新增 chunks：
  切片级混合检索（BM25 与向量以 RRF 融合），携带 chunkId 与 knowledge:// 引用供回答标注来源。
v1.8（增量、向后兼容）定时任务与工具人工确认：
- 新增 GET / POST /apis/right-hand.tolim.cn/v1/automations、DELETE /apis/right-hand.tolim.cn/v1/automations/{name}、
  POST /apis/right-hand.tolim.cn/v1/automations/{name}/run：cron 自动化任务的查询、登记、删除与手动触发；
  cron 为五段表达式，按分钟粒度评估；进程启动时轮询调度启用的任务；
- 工具人工确认（HITL）：RIGHT_HAND_TOOL_APPROVAL_REQUIRED 配置的工具名前缀命中时，该工具不执行，
  run 以 AGENT_TOOL_APPROVAL_REQUIRED 失败并返回携带 resumeToken 的 checkpoint，等待提示经
  SSE run.delta 的 plan 通道输出；新增
  POST /apis/right-hand.tolim.cn/v1/runs/{taskId}/tool-approvals/{token}/approve 与
  POST /apis/right-hand.tolim.cn/v1/runs/{taskId}/tool-approvals/{token}/reject；
- 批准后携带同一 checkpoint 重新提交 /apis/right-hand.tolim.cn/v1/runs 继续执行该工具；拒绝后该调用以
  tool_approval_rejected 结果回灌模型并继续运行；等待中的 run 不缓存回执，重复提交会重新进入等待。
v1.9（增量、向后兼容）会话持久化、转向指令与检索预算：
- 新增 POST /apis/right-hand.tolim.cn/v1/sessions/{sessionId}/enable 与
  POST /apis/right-hand.tolim.cn/v1/sessions/{sessionId}/disable：切换会话启用状态，
  停用会话上的新运行在开始前以 CANCELLED 终止；会话状态持久化在数据目录，进程重启后保留；
- 新增 POST /apis/right-hand.tolim.cn/v1/sessions/{sessionId}/steering：向会话注入转向指令，
  在该会话下一次运行的规划（plan）阶段前取出并追加到提示词；未知会话返回 404（SESSION_NOT_FOUND）；
- GET /apis/right-hand.tolim.cn/v1/memory/recall 增加可选 budget 与 charBudget 查询参数
  （默认与 TurnSearchBudget 一致：budget=3、charBudget=0 表示不限），检索次数与返回文本量受限；
- run 回执、会话与自动化任务改为文件持久化：进程重启后回执可继续回放 / 取消，登记的任务继续调度；
- Python 侧路径参数统一为契约命名的 taskId / sessionId；
- ErrorResponse 示例补齐 v1.8 起实际使用的工具审批与自动化错误码。
