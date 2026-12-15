# Right-Hand：组件依赖的 Hooks 与支撑模块

状态：规划基线。本文列出组件背后的 hooks、stores、types、utils、Provider 与 API 适配层，说明哪些从 `aid-studio` 采用、哪些由 `open-ai-canvas` 补足。前端采用 `@umijs/max@4.7.46`，源码根为 `src/`；文中未特别标注的 `components/*`、`hooks/*`、`stores/*`、`utils/*`、`types/*` 均指 `src/` 下对应目录。

配套文档：[canvas-agent-flow-components.md](canvas-agent-flow-components.md)、[components-inventory.md](components-inventory.md)、[package-json.md](package-json.md)、[studio-canvas-files.md](studio-canvas-files.md)。

参考来源：`aid-studio` 的 `frontend/web` 下 `hooks/`、`stores/`、`types/`、`utils/`；`open-ai-canvas` 的 `web/src` 下 `hooks/`、`stores/`、`services/`、`lib/`。

## 0. 分层约定

```text
components/*（视图）
  ├─ hooks/*（行为与生命周期）
  ├─ stores/*（Zustand 功能状态）
  ├─ utils/studio|assistant|canvas（纯逻辑）
  ├─ utils/business/*（领域 API）
  └─ types/*（契约）
```

规则：

- hook 只编排状态和副作用，不直接拼接服务商请求。
- store 持有功能状态，不成为全局可变 service locator。
- 纯逻辑放 `utils/`，便于脱离 React 测试。
- 所有服务端读取和命令都经过类型化 adapter。
- 画布、Agent、流程 store 必须感知匿名本地工作区、项目和会话 scope；当前前端不建立登录态。

## 1. Assistant 运行时 Hooks

| 目标 hook | 参考 | 职责 | 优先级 |
| --- | --- | --- | --- |
| `useAssistantSession` | `aid-studio` `hooks/assistant/useAssistantSession.ts` | 会话快照、命令、事件、恢复、分页 | P0 |
| `useAssistantApprovalState` | `useAssistantApprovalState.ts` | 审批状态、报价、预算模式、过期 | P0 |
| `useAssistantAutomaticPlanning` | `useAssistantAutomaticPlanning.ts` | 自动规划授权；默认关闭 | P1 |
| `useAssistantBudgetExpiryRefresh` | `useAssistantBudgetExpiryRefresh.ts` | 预算过期刷新 | P0 |
| `useAssistantBudgetRenewal` | `useAssistantBudgetRenewal.ts` | 预算续期 | P1 |
| `useAssistantComposerDraft` | `useAssistantComposerDraft.ts` | 输入草稿与恢复 | P0 |
| `useAssistantExecution` | `useAssistantExecution.ts` | 暂停、恢复、停止、重试 | P0 |
| `useAssistantQuestionDrafts` | `useAssistantQuestionDrafts.ts` | 问题草稿、冲突、保存 | P1 |

支撑要求：

- 命令持久化 `clientRequestId`、原始 body 与规范 `bodyDigest`。
- 同一键不同摘要由服务端拒绝，客户端不得自动换键重试。
- 事件游标缺口强制快照恢复；轮询回退复用同一分页与快照模型。
- 多标签页写入需要 write ownership；丢失 writer 必须先重载权威。

## 2. 画布与 Studio Hooks

### 2.1 工作区与运行时

| 目标 hook | 参考 | 职责 | 优先级 |
| --- | --- | --- | --- |
| `useStudioWorkspace` | `hooks/studio/useStudioWorkspace.ts` | 工作区装配、保存、恢复、冲突 | P0 |
| `useCanvasProjectWorkspace` | `hooks/studio/useCanvasProjectWorkspace.ts` | 项目/画布快照、revision、个人视口 | P0 |
| `useStudioCommands` | `hooks/studio/useStudioCommands.ts` | 工作区命令分发 | P0 |
| `useStudioRemoteTaskRecovery` | `hooks/studio/useStudioRemoteTaskRecovery.ts` | 刷新后恢复远程任务 | P0 |
| `useStudioNotifications` | `hooks/studio/useStudioNotifications.ts` | 工作区通知 | P1 |
| `useStudioPanelPresence` | `hooks/studio/useStudioPanelPresence.ts` | 面板在场与布局 | P1 |
| `useStudioEscapeLayer` | `hooks/studio/useStudioEscapeLayer.ts` | Esc 层级管理 | P0 |
| `useStudioModels` | `hooks/studio/useStudioCatalog.ts` | 按媒体类型读取模型目录、默认模型与重新加载 | P0 |
| `useStudioCanvasModelPreload` | `hooks/studio/useStudioCatalog.ts` | 画布图片/视频模型池预热 | P0 |
| `useStudioPreferredModelCode` | `hooks/studio/useStudioPreferredModelCode.ts` | 首选模型 | P1 |

### 2.2 视口与交互

| 目标 hook | 参考 | 职责 | 优先级 |
| --- | --- | --- | --- |
| `useStudioCanvasWheelZoom` | `hooks/studio/useStudioCanvasWheelZoom.ts` | 滚轮/触控板缩放 | P0 |
| `useStudioMediaInView` | `useStudioMediaInView.ts` | 媒体可见性调度 | P0 |
| `useStudioComposerPopupLayout` | `useStudioComposerPopupLayout.ts` | Composer 浮层定位 | P0 |
| `useStudioContextMenuPlacement` | `useStudioContextMenuPlacement.ts` | 右键菜单定位 | P0 |

### 2.3 报价与生成

| 目标 hook | 参考 | 职责 | 优先级 |
| --- | --- | --- | --- |
| `useBillingQuote` | `hooks/useBillingQuote.ts` | 通用防抖权威报价 | P0 |
| `useCanvasQuote` | `hooks/studio/useCanvasQuote.ts` | 画布报价聚合 | P0 |
| `useCanvasGenerationQuote` | `hooks/studio/useCanvasGenerationQuote.ts` | 生成报价 | P0 |
| `useCanvasBillingQuote` | `hooks/studio/useCanvasBillingQuote.ts` | 计费视图 | P0 |
| `useCanvasQuoteReferencePreparation` | `useCanvasQuoteReferencePreparation.ts` | 报价参考素材准备与校验 | P1 |
| `useCanvasImageQuote` / `useCanvasVideoToolQuote` | 同名 hooks | 图片/视频工具报价 | P1/P2 |

报价规则：报价是提交前的独立权威对象，不是任务状态；客户端不可编辑；提交前复核模型、参数、引用、过期和预算。

### 2.4 节点与媒体动作

| 目标 hook | 参考 | 职责 | 优先级 |
| --- | --- | --- | --- |
| `useStudioImageActions` | `hooks/studio/useStudioImageActions.ts` | 图片节点动作 | P0 |
| `useStudioVideoOperation` | `useStudioVideoOperation.ts` | 视频节点操作 | P1 |
| `runStudioAudioOperation` | `hooks/studio/useStudioAudioOperation.ts` | 音频节点的裁剪、变速、重配操作函数；不是 React hook | P1 |
| `useStudioScriptNodeSave` | `useStudioScriptNodeSave.ts` | 脚本节点保存 | P1 |
| `useStudioStoryboardRecommendedDuration` | `useStudioStoryboardRecommendedDuration.ts` | 分镜推荐时长 | P1 |
| `useStudioLayerSplitActions` | `useStudioLayerSplitActions.ts` | 图层拆分 | P2 |
| `useSmartEditGeneration` / `useSmartEditExport` / `useSmartEditLock` | `hooks/studio/` | 智能剪辑 | P2 |
| `useThreePrevizSession` / `useVirtualCameraHost` / `useVirtualCameraGuest` | `hooks/studio/` | 3D 预演 | P2 |

### 2.5 画布助手接入

| 目标 hook | 参考 | 职责 | 优先级 |
| --- | --- | --- | --- |
| `useCanvasAssistantComposerDraft` | `hooks/studio/useCanvasAssistantComposerDraft.ts` | 画布助手草稿 | P0 |
| `useCanvasAssistantContextSync` | `useCanvasAssistantContextSync.ts` | 选择与上下文同步 | P0 |
| `useCanvasAssistantIdentity` | `useCanvasAssistantIdentity.ts` | 助手身份与 scope | P0 |
| `useCanvasAssistantModels` | `useCanvasAssistantModels.ts` | 画布助手模型目录 | P0 |
| `useCanvasSkillCatalog` / `useAssistantSkillDirectory` | 同名 hooks | 技能目录 | P1 |
| `useCanvasAgentCollaborationDemand` | `useCanvasAgentCollaborationDemand.ts` | 协作需求与暂停 | P2 |

### 2.6 动效与扩展运行时

| 目标 hook | 参考 | 职责 | 优先级 |
| --- | --- | --- | --- |
| `useGSAP` | `aid-studio` `hooks/useGSAP.ts` | 动态加载 GSAP，校验可用性与 SSR 边界 | P1 |
| `useMotion` | `aid-studio` `hooks/useMotion.ts` | GSAP scope、时间线、清理和减少动效 | P1 |
| `useLive2DAvatar` | `open-ai-canvas` `services/live2d-loader.ts`；Right-Hand 新增 hook | Live2D 模型懒加载、可见性和单实例调度 | P2 |
| `useMediaComposition` | Right-Hand 新增 | 封装 mediabunny/WebAV 初始化、进度、取消和释放 | P2 |
| `useBackgroundRemoval` | Right-Hand 新增 | 封装 `@imgly/background-removal` 模型、显存和取消 | P2 |
| `useVisionTasks` | `open-ai-canvas` `services/pose-runtime`；Right-Hand 新增 hook | MediaPipe 模型、视频帧限流和结果清理 | P2 |

## 3. 任务与流

| 目标 hook | 参考 | 职责 | 优先级 |
| --- | --- | --- | --- |
| `waitUserTaskSseTerminal` | `aid-studio` `hooks/useTaskSseFollow.ts` | 每任务一条 SSE、恢复、终态等待 | P0 |
| `createTaskStream` | `hooks/useTaskStream.ts` | 框架无关的任务流句柄与订阅 | P0 |
| `isTaskOngoingStatus` | `hooks/useTaskOngoing.ts` | 任务进行中状态判定 | P0 |
| `useCreateFlowTaskSseBoundary` | `hooks/useCreateFlowTaskSseBoundary.ts` | 流程步骤 SSE 边界 | P1 |
| `useTaskElapsed` | `open-ai-canvas` `hooks/use-task-elapsed.ts` | 任务用时 | P2 |

要求：SSE 关闭后必须拉取一次 `task/detail`；断连不等于失败，迟到结果只接受匹配的任务/Run 身份。

## 4. 流程与 CreateFlow Hooks

### 4.1 Flow

| 目标 hook | 参考 | 职责 | 优先级 |
| --- | --- | --- | --- |
| `useStudioFlowNodeTask` | `hooks/studio/useStudioFlowNodeTask.ts` | 流程节点任务 | P1 |
| `useStudioFlowApplyScript` | `useStudioFlowApplyScript.ts` | 应用剧本到流程 | P1 |
| `useStudioFlowBatchActions` | `useStudioFlowBatchActions.ts` | 流程批量操作 | P1 |
| `useStudioFlowPublishExport` | `useStudioFlowPublishExport.ts` | 发布/导出 | P1 |
| `useStudioFlowRpsAssetActions` | `useStudioFlowRpsAssetActions.ts` | 角色/场景/道具动作 | P1 |
| `useStudioFlowStoryboardImageActions` | `useStudioFlowStoryboardImageActions.ts` | 分镜图动作 | P1 |
| `useStudioFlowStoryboardVideoActions` | `useStudioFlowStoryboardVideoActions.ts` | 分镜视频动作 | P1 |
| `useStudioFlowAutoPipeline` | `useStudioFlowAutoPipeline.ts` | 自动流水线；服务端 `FlowPipelineRun` | P2 |

### 4.2 CreateFlow 路由

采用 `aid-studio` `hooks/createFlowRouteSteps/` 的职责拆分：

| 模块 | 职责 | 优先级 |
| --- | --- | --- |
| `navigationActions.ts` | 上一步/下一步/跳转 | P1 |
| `stepClick.ts` | 步骤点击与未保存保护 | P1 |
| `stepData.ts` | 剧本/分镜数据拉取与保存 | P1 |
| `stepStatus.ts` | 步骤状态与完成规则 | P1 |
| `stepSubmit.ts` | 步骤提交 | P1 |
| `types.ts` | 路由/步骤类型 | P1 |
| `useCreateFlowRouteEffects.ts` | scope 变化、加载、失效 | P1 |
| `useCreateFlowRouteStepEffects.ts` | 单步副作用 | P1 |
| `viewState.ts` | 视图状态 | P1 |

`createFlowExtractAgents/` 属于智能提取 P2，不在 V1 关键路径。

## 5. Stores

| 目标 store | 参考 | 职责 | 优先级 |
| --- | --- | --- | --- |
| `stores/studioUi.ts` | `aid-studio` `stores/studioUi.ts` | 画布中枢：节点/边/分组/视口/选择/历史/编辑会话 | P0 |
| `stores/assistantSession.ts` | `aid-studio` `AssistantSessionStore` | Agent 会话、命令、事件、预算、产物投影 | P0 |
| `stores/studioLabels.ts` | `stores/studioLabels.ts` | 节点标签 | P1 |
| `stores/studioQuoteReferenceIssues.ts` | `stores/studioQuoteReferenceIssues.ts` | 报价参考问题 | P1 |
| `stores/flowProject.ts` | 改造 `stores/creation.ts` | 当前项目/分集的流程状态，按 scope 隔离 | P1 |
| `stores/studioSmartEdit.ts` | `stores/studioSmartEdit.ts` | 智能剪辑 | P2 |
| `stores/studioAudioEditor.ts` | `stores/studioAudioEditor.ts` | 音频编辑 | P2 |
| `stores/studioGridStoryboardDrag.ts` | `stores/studioGridStoryboardDrag.ts` | 九宫格拖拽 | P2 |

`stores/studioUi` 和参考项目的大型 `creation` store 不能原样照搬。Right-Hand 要按项目/分集 scope 隔离，避免全局单例泄漏上一个项目的数据。

## 6. Types 与契约

| 目标类型文件 | 核心契约 | 优先级 |
| --- | --- | --- |
| `types/studio.ts` | `StudioCanvasNode`、`StudioEdgeKind`、`StudioGroup`、`StudioNodeKind`、`StudioFlowBinding` | P0 |
| `types/canvas-api.ts` | `CanvasObjectRecord`、`CanvasSnapshot`、`CanvasMutationBatch`、`CanvasChange`、`CanvasView` | P0 |
| `types/assistant-api.ts` | `AssistantSession`、`AssistantCommand`（含 `bodyDigest`）、`AssistantEvent`、`AssistantRun` | P0 |
| `types/assistant-artifact.ts` | 产物 revision、状态、内容 hash、完整读取门禁 | P1 |
| `types/assistant-effects.ts` | `OBSERVED / CREATED / UPDATED / ADOPTED`、定位状态 | P1 |
| `types/assistant-budget.ts` | 上限、预留、结算、TTL、续期 | P0 |
| `types/task.ts` | `GenerationQuote`、`GenerationTask`、`TaskEvent`、`TaskResult` | P0 |
| `types/asset.ts` | `AssetRecord`、`AssetCollection`、`AssetReference`、`AssetUpload` | P0 |
| `types/model.ts` | `ModelRelease`、`ChannelConfig`、`ProtocolRelease` | P0 |
| `types/flow.ts` | `FlowDefinition`、`FlowInstance`、`FlowStepState`、`FlowBinding`、`FlowLayout`、`FlowPipelineRun` | P1 |

关键不变量：

- `quote` 是提交前授权对象，不属于 `GenerationTask.status`；任务从 `submitted` 开始。
- `AssistantCommand` 必须持久化 body 与 `bodyDigest`；同键不同摘要拒绝。
- 产物采纳必须 `FINALIZED`、完整读取、独立幂等键、完整回执。
- `FlowPipelineRun` 只用于自动推进；手动流水线从步骤/任务权威状态派生。
- 采纳目标租约是操作级租约，不是多人协作编辑租约。

## 7. `utils/studio` 纯逻辑

| 分组 | 目标模块 | 职责 | 优先级 |
| --- | --- | --- | --- |
| 图与节点 | `studioGraph.ts`、`studioNodeKind.ts`、`studioNodePlacement.ts`、`studioPrepareFlowNodes.ts` | 图投影、节点元数据、布局 | P0 |
| 连接 | `studioConnectionHandle.ts`、`studioLibraryLink.ts`、`studioDeletePolicy.ts` | Handle、连接策略、删除依赖 | P0 |
| 分组 | `studioGroup.ts`、`studioSelectionLayout.ts` | 分组成员、移动、布局 | P1 |
| 视口 | `studioCanvasFocus.ts`、`studioCanvasFileDrop.ts`、`studioNodeLod.ts` | 聚焦、拖放、LOD | P0/P2 |
| 流程 | `studioFlowProject.ts`、`studioFlowReconciler.ts`、`studioFlowCanvasProjection.ts`、`studioFlowRecommendations.ts`、`studioFlowBatchSelection.ts` | 加载、对账、可见性、推荐、批量 | P1 |
| 画布运行时 | `canvasWorkspaceAdapter.ts`、`canvasWorkspaceMutations.ts`、`canvasWorkspaceSnapshotLoader.ts` | 快照、变更、恢复 | P0 |
| Agent 联动 | `canvasAssistantAdoption.ts`、`canvasAssistantEffects.ts`、`canvasAssistantReferenceSelection.ts` | 采纳、定位、引用 | P1 |
| 样式/Chrome | `studioCanvasChromeMotion.ts` 等 | 仅保留首版需要的动效 | P2 |

不要一次迁移 245 个 `utils/studio` 文件。按 P0 自由画布、P1 流程、P2 媒体编辑三批引入，每批有测试。

## 8. `utils/assistant`、`utils/canvas`、`utils/business`

### 8.1 Assistant

| 模块组 | 职责 | 优先级 |
| --- | --- | --- |
| 会话适配 | 快照、命令、事件分页、恢复 | P0 |
| 审批/预算 | 报价、审批、预留、结算、续期 | P0 |
| 上下文 | 节点/资产/流程/来源引用与冲突 | P0 |
| 产物/采纳 | 完整读取、CAS、幂等、回执 | P1 |
| Effect | 服务端定位与目标解析 | P1 |

### 8.2 Canvas

`utils/canvas/` 保留自由画布领域逻辑：节点/边导出、引用、快照、个人视口、发布快照。不要复制 `open-ai-canvas` 的 `lib/canvas/` 194 个模块；只借资产、任务、记忆、MCP 的领域语义。

### 8.3 Business

目标 API 模块：

| 模块 | 职责 | 优先级 |
| --- | --- | --- |
| `shared.ts` | 通用请求与错误 | P0 |
| `auth.ts` | 未来登录；当前前端不接入 | 延期 |
| `project.ts` | 项目/工作区 | P0 |
| `canvas.ts` / `canvasConversation.ts` | 画布图、视口、会话 | P0 |
| `assistant.ts` | 会话、命令、事件、审批、产物 | P0 |
| `billing.ts` | 报价、预算、结算 | P0 |
| `generation.ts` / `task.ts` | 生成任务、SSE、资源登记 | P0 |
| `model.ts` | 模型目录、能力、渠道 | P0 |
| `media.ts` / `asset.ts` | 媒体与资产账本 | P0/P1 |
| `script.ts` / `storyboard.ts` / `voice.ts` / `rps.ts` | 流程实体 | P1 |
| `notification.ts` / `skill.ts` | 通知、技能 | P1 |

### 8.4 扩展运行时支撑

| 支撑模块 | 职责 | 依赖 | 优先级 |
| --- | --- | --- | --- |
| `services/live2dLoader.ts` | 模型清单、版本、加载、销毁和单实例调度 | `pixi.js`、`pixi-live2d-display` | P2 |
| `services/mediaComposition.ts` | 媒体输入、时间线、合成、导出、取消与资源释放 | `mediabunny`、`@webav/*` | P2 |
| `services/backgroundRemoval.ts` | 本地模型准备、抠图任务、进度和取消 | `@imgly/background-removal` | P2 |
| `services/visionTasks.ts` | 人脸/姿态模型、帧采样、推理和结果归一化 | `@mediapipe/tasks-vision` | P2 |
| `styles/theme/antdStyle.ts` | Ant Design token、`createStyles` 与 `ThemeProvider` 的桥接；保持单一 token 来源 | `antd-style` | P0 |
| `components/studio/composer/image/StudioImageCropUpload.tsx` | 图片上传前裁剪、比例、旋转和结果归一化；不承担节点内图像编辑 | `antd-img-crop` | P1 |
| `utils/motion/` | GSAP 注册、scope、减少动效和时间线回收 | `gsap` | P1 |
| `services/canvasTransfer.ts` | 便携包压缩、校验、分享码和导入校验 | `pako`、`qrcode` | P2 |

`@ant-design/x` 只进入 `components/assistant/message/` 的展示层，不新增 hook/store。`antd-style` 只消费 Ant Design token，不能另建一套颜色、间距或圆角变量。`antd-img-crop` 只用于上传前裁剪，裁剪结果仍进入统一上传与资产登记链。`sortablejs` 和 `masonic` 的视图状态留在对应组件内，不升级为 Canvas 或 Agent 的权威状态。

## 9. `open-ai-canvas` Gap 支撑

| 缺口 | 目标支撑模块 | 参考 | 优先级 |
| --- | --- | --- | --- |
| 任务中心 | `services/taskCenter.ts`、`TaskCenter`、`TaskDetailModal`、`TaskLogViewer` | `pages/tasks/index.tsx`、`services/api/task-center`、`services/generation-*` | P1 |
| 记忆 | `services/agentMemory.ts`、`MemorySettingsPane`、`MemoryRevisionList`、`AgentMemoryUpdateCard` | `pages/settings/agent-memory-pane.tsx`、`services/api/agent-memory.ts`、`services/api/agent-memories.ts` | P1 |
| MCP | `services/mcp.ts`、`MCPManager`、`MCPConnectionEditor` | `services/api/agent-mcp`、`components/mcp/` | P2 |
| 资产 | `services/assets.ts`、`services/assetRepair.ts`、`AssetLibrary`、`AssetVersionHistory`；`primaryVersionId` 进入 V1 契约 | `pages/assets/`、`services/api/resources`、`generation-asset-repository`、`external-asset-sources`、`project-asset-sync`、`user-data-sync`、`canvas-asset-repair` | P1/P2 |
| 模型运营 | `services/adminModels.ts`、`ChannelAdmin`、`ProtocolCatalog`、`ProviderCatalogWizard`、`PluginAdmin` | `pages/admin/channels/`、`pages/admin/request-protocols/`、`pages/admin/plugins/` | P2 |
| 传输 | `services/assetPackageTransfer.ts`、`services/canvasProjectTransfer.ts` | `pages/assets/asset-transfer.ts`、`services/canvas-transfer.ts` | P2 |
| 诊断 | `services/diagnostics.ts`、`DiagnosticsPanel` | `pages/settings/diagnostics-panel.tsx`、`services/diagnostics/*` | P2 |

### 9.1 任务中心 API 与视图边界

任务中心至少需要以下能力，不能只保留一个列表壳：

| 能力 | 目标模块 | 说明 | 优先级 |
| --- | --- | --- | --- |
| 创建任务 | `createGenerationTask` / `services/taskCenter.ts` / `TaskCreateDialog` | 由 Composer 发起，任务从 `submitted` 开始；报价不写入任务状态 | P1 |
| 列表与分页 | `listGenerationTasks` adapter | 支持项目过滤、活动任务过滤、游标或页码 | P1 |
| 实时订阅 | `subscribeGenerationTasks` + `waitUserTaskSseTerminal` | 列表订阅与单任务终态等待分离 | P1 |
| 详情与日志 | `queryGenerationTask` / `listTaskLogs` / `TaskDetailModal` / `TaskLogViewer` | 结果、参数、来源、成本、日志、关联 ID | P1 |
| 供应商恢复 | `recoverGenerationTaskMedia` adapter | 只处理匹配任务身份和 provider 的结果 | P1 |
| 诊断入口 | `TaskDiagnosticsAction` | 任务级导出在 P2 诊断面板完成后启用 | P2 |

画布 store 同步、选中跳转和任务目标定位由 `services/taskCenter.ts` 之外的画布 adapter 负责，任务 API 不直接写 `studioUi`。

`team-asset-publication` 只有在可信身份体系和团队权限边界落地后才单独评估，明确不进入当前无登录前端或 P1 验收。

这些模块只借信息架构与领域分层。Right-Hand 的请求 envelope、错误码、服务端校验、幂等和审计必须按自己的契约实现。

## 10. Providers 与 Context

| Provider/Context | 职责 | 优先级 |
| --- | --- | --- |
| `CanvasProjectRuntimeContext` | 自由画布项目运行时、保存/加载/恢复 | P0 |
| `AssistantSessionRuntime` | Agent 会话与事件运行时 | P0 |
| `StudioFlowRuntimeProvider` | 项目/分集、图对账、步骤编辑事件 | P1 |
| `StudioFlowPublishExportProvider` | 发布/导出 | P1 |
| `StudioStoryScriptAgentProvider` | 剧本 Agent 控制器 | P1 |
| `StudioWorkspaceModalProvider` | 工作区模态宿主 | P0 |
| `StudioComposerPresentationContext` | Composer 展示状态 | P1 |

Provider 只提供 scope 明确的运行时；不要用全局 context 代替状态管理。

## 11. 依赖关系与恢复边界

```text
components/*
  ├─ hooks/* ─ stores/*
  ├─ utils/studio|assistant|canvas
  ├─ utils/business/* ─ HTTP/SSE/WebSocket clients
  └─ types/*
```

必须单独测试的边界：

- 命令响应丢失：按请求 ID 查询，不换键。
- 同键不同 `bodyDigest`：拒绝。
- WebSocket 缺口：快照恢复，不重复消息/任务。
- SSE 关闭：拉一次任务详情，不判定成功。
- 画布 revision 冲突：保留草稿、重载权威、显式重试。
- 流程部分失败：保留上次安全数据，标记失败，不删除。
- 产物采纳：`FINALIZED`、完整读取、CAS、幂等回执。
- 预算过期/耗尽：停止执行，保留状态。
- 陈旧上下文：保留草稿，返回冲突码。

## 12. 迁移注意

1. `StudioCanvas.tsx`、`stores/studioUi.ts`、`useCanvasProjectWorkspace.ts` 都是大文件，不能整文件照搬；先拆出投影、命令、持久化、协作和渲染边界。
2. `aid-studio` 使用文件路由；Right-Hand 改为 Umi Max：页面放 `src/modules`，路由表放 `config/routes.ts`，运行时入口为 `src/app.tsx`，应用布局为 `src/layouts/index.tsx`。在 `config/config.ts` 与 `tsconfig.json` 中把 `@/*` 指向 `src/*`，不要沿用 `app/` 页面目录。
3. `hooks/assistant` 与 `hooks/studio` 是原 Vue composable 的平移，粒度细；迁移时按领域整体搬，避免只搬一半。
4. SSE 与任务恢复集中在 hooks；后端未就绪时先做 typed mock，不改变契约。
5. `stores/creation` 不能直接作为全局单例；Right-Hand 按项目/分集 scope 隔离。
6. 报价链路统一走“防抖 + 权威报价 + 单飞 + 提交前复核”，不能各自实现。
7. 任何 Agent 画布写入必须走命名图操作；`agent-canvas-patch` 式私有写入不采用。
8. `open-ai-canvas` 的 `lib/canvas` 194 个模块、`services` 185 个模块不整体迁移；只按缺口引入资产、任务、记忆、MCP、模型运营和诊断支撑。
9. 不要同时保留 Quill 与 TipTap；统一 TipTap。
10. 不要同时保留 GSAP、Motion 和多套 CSS 动画；首版 CSS transition，确有必要再引入一个引擎。
11. `src/.umi/` 是 `max setup` 生成物，不手改、不提交；路由或配置变化后重新生成，再运行 `tsc --noEmit`。
12. Umi Max 的 `access` 插件不启用：不创建 `src/access.ts`，不配置 `loginPath` 或认证路由守卫；当前无登录，匿名本地工作区由 `LocalWorkspaceProvider` 管理。
