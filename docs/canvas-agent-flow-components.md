# Right-Hand：画布 / Agent / 流程编排组件清单

状态：规划基线。Right-Hand 目前没有源代码、构建工具、测试或已提交契约。本文描述目标组件选择与边界，不代表已经实现。前端框架基线为 `@umijs/max@4.7.46`，源码根为 `src/`；文中未特别标注的 `components/*`、`hooks/*`、`stores/*`、`utils/*`、`types/*` 均指 `src/` 下对应目录。当前应用只挂载自由画布；流程编排组件保留在源码中，不作为当前产品入口。

配套文档：[components-inventory.md](components-inventory.md)、[hooks-and-dependencies.md](hooks-and-dependencies.md)、[package-json.md](package-json.md)、[studio-canvas-files.md](studio-canvas-files.md)。

采用顺序：Right-Hand 产品规则优先；画布、Agent、流程编排以 `aid-studio` 为主参考；`open-ai-canvas` 只补任务中心、记忆、MCP、资产生命周期、模型渠道、便携传输和诊断等缺口。

## 0. 结论速览

- **画布**：采用 `aid-studio` 的单 React Flow 方案。一个 `StudioCanvas` 注册 `studioNode`、`studioGroup` 和一个可见边渲染器；节点由通用壳加内容组件组成。P0 节点为 `image`、`video`、`text`、`voice`，P1 增加 `note`、`storyboard_script`、`style_library`、`official_asset`，P2 才是 `director`、`smart_edit`、`frame_breakdown`。
- **Agent**：采用 `aid-studio` 的 Assistant 会话运行时和 UI 分层。画布助手、流程助手、通用助手共用同一套会话、命令、事件、审批、预算、产物和采纳契约；不建第二套聊天系统。
- **流程编排**：采用 `aid-studio` 的 `flowBinding` 与七步制作流程。自由画布、流程画布和路由式创作流程共用同一个 React Flow 画布与同一套步骤编辑器；不引入 `open-ai-canvas` 的 DOM/Leafer 画布或五步本地流水线。
- **Gap 补充**：跨项目任务中心、用户记忆、MCP、资产库与资产生命周期、模型/渠道管理、便携传输、诊断与支持来自 `open-ai-canvas`，但只适配其信息架构和服务语义，不搬其画布引擎。
- **优先级**：P0 在 Phase 4 结束前完成；P1 在 Phase 6 结束前完成 V1；P2 放在 Phase 7 或明确延期，不阻塞 V1。P1 组件可以提前实现，但 P0 验收不得依赖 P2。

阶段口径：Phase 0 决策与契约；Phase 1 本地工作区基础（当前前端不登录）；Phase 2 自由画布；Phase 3 生成、任务与资产；Phase 4 Agent 纵切；Phase 5 流程编排；Phase 6 V1 运营与加固；Phase 7 V1 后可选 P2。

## 1. 架构边界

| 边界 | 决策 |
| --- | --- |
| 前端框架 | 使用 `@umijs/max@4.7.46` 的显式配置路由与运行时。页面在 `src/modules`，路由表为 `config/routes.ts`，运行时入口为 `src/app.tsx`，应用布局为 `src/layouts/index.tsx`；不单独声明 `umi` |
| 画布引擎 | 只使用一个 `@xyflow/react` 画布实例。不得引入 LeaferJS、tldraw、Excalidraw、Pixi 画布或第二套流程图画布 |
| 图事实 | 只保留一个权威画布图。React Flow 节点和边是持久化图的投影，不是第二份事实来源 |
| 命令路径 | 用户与 Agent 的画布修改都走命名操作、`baseRevision`、对象版本和幂等 `CanvasMutationBatch`；Agent 不得直写 store 或数据库 |
| Agent 会话 | 画布、流程、通用助手共用一套 `AssistantSession`、命令、事件、审批、预算、产物和 adoption 契约 |
| 流程业务状态 | 步骤、实体、状态、计数和任务来自服务端；客户端只拥有布局、选择、分组和临时编辑器状态 |
| 流式协议 | Agent 会话使用可恢复 WebSocket 投影；媒体任务使用每任务一条可恢复 SSE。流关闭不等于成功 |
| 前端访问 | 当前前端不做登录、注册、找回密码、账号设置或认证路由守卫；默认匿名本地工作区。后端认证/多租户接口如保留，不接入当前前端 UI |
| 组件体系 | Ant Design 6 + `@ant-design/x` 展示 primitive + `antd-style` token 适配；`@ant-design/x` 不持有会话状态，不引入 shadcn、React Aria Components 或第二套基础组件 |
| 重型能力 | 3D、媒体、Live2D 依赖已纳入基线并按路由懒加载；对应功能仍按 P2 或明确延期，不进入 P0/P1 关键路径 |

`antd-img-crop` 只用于 `StudioImageCropUpload` 的图片上传前裁剪；节点内的裁剪、扩图、蒙版和重绘仍走图像操作链，不能把上传裁剪组件当作画布编辑器。

## 2. 域与目标目录

| 域 | 目标目录 | 核心组件 | 优先级 |
| --- | --- | --- | --- |
| 画布 | `components/studio/`、`components/studio/canvas/` | `StudioWorkspace`、`StudioCanvas`、`StudioNodeCard`、`StudioGroupCard`、`StudioEnergyEdge` | P0 |
| 节点生成 | `components/studio/composer/`、`components/studio/canvas/` | `StudioNodeAgentDock`、各 Composer、图片/视频/音频预览 | P0 |
| Agent | `components/assistant/`、`components/common/agent-conversation/`、`components/studio/shell/` | `AssistantSessionPanel`、`StudioCanvasAssistantPanel`、`AgentConversationPanel` | P0 |
| 流程 | `components/studio/flow/`、`components/create/`、`src/modules/create/` | `StudioFlowRuntimeProvider`、`StudioFlowComposerRouter`、`CreateFlowShell` | P1 |
| 任务/资产 | `components/task/`、`components/assets/` | `TaskCenter`、`TaskDetailModal`、`AssetLibrary`、`AssetPicker` | P0/P1 |
| 模型运营 | `components/admin/` | `ModelCatalog` 面向用户；`ChannelAdmin`、`ProtocolCatalog` 属于 P2 独立管理端，不进入当前匿名前端 | P0/P2 |

## 3. 画布域

### 3.1 入口与外壳

| 目标组件 | 职责 | 参考 |
| --- | --- | --- |
| `StudioWorkspace` | 装配主题、顶栏、左右面板、画布、运行时 Provider、只读顶栏和任务恢复 | `aid-studio` `studio/StudioWorkspace.tsx` |
| `StudioModeGate` | 进入工作台前的模式门禁；先只开放自由画布，流程模式随后接入 | `aid-studio` `studio/StudioModeGate.tsx` |
| `StudioCanvas` | 唯一 React Flow 边界：节点/边注册、选择、拖拽、缩放、连接、右键、快捷键、LOD 挂载 | `aid-studio` `studio/canvas/StudioCanvas.tsx` |
| `CanvasProjectRuntimeContext` | 自由画布项目运行时：加载、保存、revision、个人视口和恢复 | `aid-studio` `studio/free/CanvasProjectRuntimeContext.tsx` |
| `StudioTopbar` / `StudioLeftPanel` / `StudioRightPanel` | 工作区顶栏、左面板、右面板；面板可替换，不成为领域模型 | `aid-studio` `studio/shell/` |
| `StudioChromeSlot` | 画布工具条等 Chrome 的 Portal 挂载槽 | `aid-studio` `studio/shell/StudioChromeSlot.tsx` |
| `StudioFirstVisitGuide` | 首次使用画布与 Agent 的引导 | `aid-studio` `studio/StudioFirstVisitGuide.tsx` |

### 3.2 React Flow 配置

| 配置 | 目标值 | 说明 |
| --- | --- | --- |
| `nodeTypes` | `studioNode → StudioNodeCard`、`studioGroup → StudioGroupCard` | 只有两个节点渲染器；业务节点类型由注册表分发 |
| `edgeTypes` | `studioEnergy → StudioEnergyEdge` | 只有一种可见边渲染器，内部区分 `sequence`、`reference`、`flow` |
| 背景 | `Background` + 点阵网格 | 与 Studio 视觉一致 |
| 小地图 | `MiniMap` | 可开关，P1 |
| 选择 | React Flow 多选 + 框选 + 选择镜像 | 选择状态必须回到图 store |
| 连接 | `ConnectionMode` + 统一连接策略 | 源/目标类型、环路、删除依赖都校验 |
| 投影 | `studioFlowCanvasProjection` / `projectStudioFlowNodes` | 业务图投影为 React Flow 节点 |
| LOD | P2，测量后再启用 | `STUDIO_FREE_CANVAS_CULLING_THRESHOLD = 64` 只作为实验证据 |

第一版不注册 zone 节点。`StudioZoneNode.tsx` 在参考项目中没有进入运行时注册表，`zoneId` 只作为元数据保留。

### 3.3 节点类型与上线节奏

| 阶段 | kind | 标签 | 说明 |
| --- | --- | --- | --- |
| P0 | `image` | 图片 | 角色、场景、道具、分镜画面 |
| P0 | `video` | 视频 | 镜头运动与动态画面 |
| P0 | `text` | 文本 | 可编辑、可整理的文本内容 |
| P0 | `voice` | 音频 | 对白、旁白、音乐与声音素材；kind 沿用 `voice`，不新增 `audio` 别名 |
| P1 | `note` | 备注 | 创作提示与协作说明 |
| P1 | `storyboard_script` | 分镜脚本 | 镜头拆解、调度与叙事结构 |
| P1 | `style_library` | 风格库 | 向图片节点提供风格参考 |
| P1 | `official_asset` | 官方素材 | 向图片节点提供素材参考 |
| P2 | `director` | 3D 预演 | 白模、机位、骨骼与灯光 |
| P2 | `smart_edit` | 剪辑成片 | 将已有镜头装配成片 |
| P2 | `frame_breakdown` | 逐帧拉片 | 反向拆解分镜、动态与音乐 |

目标节点状态为 `empty / queued / generating / success / failed / cancelled`；前五种与 `aid-studio` 对齐，`cancelled` 是 Right-Hand 新增的显式取消状态。所有节点共用一个 `StudioNodeCard` 外壳；只有测量出的交互约束才允许新增独立 React Flow 类型。

### 3.4 画布 Chrome 与工具

| 目标组件 | 职责 | 优先级 |
| --- | --- | --- |
| `StudioCanvasToolbar` | 新增节点、模板、上传、布局、过滤、撤销/重做、素材库、帮助 | P0 |
| `StudioCanvasControls` | 缩放、平移、小地图、吸附、边可见性、主题 | P0 |
| `StudioSelectionToolbar` | 多选布局、分组、复制、删除、批量意图 | P1 |
| `StudioNodeMediaToolbar` | 节点悬浮工具：预览、下载、复制、删除、替换、检查、定位 | P0 |
| `StudioNodeContextMenu` / `StudioPaneContextMenu` | 节点与空白画布右键菜单 | P0/P1 |
| `StudioCanvasShortcutSheet` | 键盘快捷键说明 | P1 |
| `StudioCanvasEmptyGuide` | 空态模板、起始操作与 Agent 入口 | P1 |
| `StudioMaterialLibraryModal` | 素材库弹窗 | P1 |
| `StudioGroupToolbar` / `StudioGroupResizeHandles` | 分组移动、缩放、颜色与批量执行 | P1 |

### 3.5 连线、选择与历史

| 目标组件 | 职责 | 优先级 |
| --- | --- | --- |
| `StudioEnergyEdge` | 一套可见边：颜色、流光、悬停剪断；内部区分顺序、引用、流程 | P0 |
| `StudioPendingConnectionLine` | 拖拽中的临时连线 | P0 |
| `StudioSelectionConnection` | 框选区域批量连线 | P1 |
| `ConnectionPolicy` | 允许的源/目标类型、边语义、环路与删除校验 | P0 |
| `StudioGroupCard` | 子节点包含、整体移动、自动布局、分组校验 | P1 |
| `CanvasHistory` | 本地撤销/重做、事务分组、按图规模限制历史 | P0 |
| `SaveStatus` | 脏数据、保存中、已保存、冲突、离线、重试 | P0 |

### 3.6 延期画布能力

- 图片裁剪、扩图、擦除、重绘、HD、九宫格：P2。
- 视频 HD、深度、裁切、重切、去字幕、主体编辑：P2。
- 音频裁剪、变速、配音、音乐、源分离：P2。
- `smart_edit`、`frame_breakdown`、layer split、touch edit、emotion、multi-angle、director：P2。
- 多人 presence、协作光标、协作编辑租约：P2。Phase 4 采纳使用的是操作级目标租约，不是多人协作编辑租约。

## 4. Agent 域

### 4.1 分层

```text
AssistantSessionRuntime
  ├─ 权威快照、命令、事件、恢复、预算、审批
  ├─ common/agent-conversation/*     通用会话壳
  ├─ assistant/*                     Agent 业务 UI
  └─ studio/shell/*                  画布助手接入
```

### 4.2 组件清单

| 层级 | 目标组件 | 职责 | 优先级 |
| --- | --- | --- | --- |
| 运行时 | `AssistantSessionRuntime` | 会话生命周期、权威快照、事件游标、命令、恢复、能力与写入所有权 | P0 |
| 入口 | `AssistantEntryPanel` | 桌面/移动助手入口、历史会话选择 | P0 |
| 会话 | `AssistantSessionPanel` | 消息、输入、附件、模型、预算、队列、错误协调 | P0 |
| 通用壳 | `AgentConversationPanel` / `AgentConversationViewport` | 标题、折叠、滚动所有权、历史加载、输入区插槽 | P0 |
| 画布助手 | `StudioCanvasAssistantPanel` | 画布内会话、模型/技能选择、确认区、采纳适配 | P0 |
| 画布布局 | `StudioCanvasConversationPanel` / `StudioFreeAgentPanel` | 画布内会话布局、停靠/悬浮/钉住 | P0 |
| 时间线 | `AssistantConversationTimeline` | 消息、引用、工具卡、媒体结果组、定位操作 | P0 |
| 活动 | `AssistantRunActivity` / `AssistantStepHistory` | 安全活动流与步骤历史 | P1 |
| 思考 | `AgentThinkingPreview` | 公开推理摘要、折叠、减少动效 | P1 |
| 问题 | `AssistantQuestionDeck` | 结构化问题、草稿、冲突、提交、挂起 | P1 |
| 审批 | `AssistantApprovalCard` / `AssistantConfirmationSection` | 计划与操作审批、报价、预算模式、过期时间 | P0 |
| 预算 | `AssistantRunBudgetEditor` | 运行上限、单次上限、TTL、续费、耗尽 | P0 |
| 执行 | `AssistantExecutionPanel` | 暂停、恢复、停止、重试、恢复提示 | P1 |
| 产物 | `AssistantArtifactsPanel` / `AssistantArtifactReader` | 不可变产物、分块阅读、来源覆盖 | P1 |
| 采纳 | `AssistantArtifactAdoption` | `FINALIZED`、完整读取、CAS、幂等、完整回执 | P1 |
| 定位 | `AssistantEffectAction` | 重新解析服务端 effect 后定位画布或流程目标 | P1 |
| 节点级 | `StudioNodeAgentDock` | 节点下方生成/Agent Dock、位置计算、展开 | P1 |
| 记忆 | `MemorySettingsPane` / `MemoryRevisionList` / `AgentMemoryUpdateCard` | `off / review / auto`、修订、批准/拒绝/撤销/导出；Agent 事件卡与设置页分离 | P1 |
| MCP | `MCPManager` / `MCPConnectionEditor` | 个人连接、allowlist、健康、配额与审计 | P2 |

### 4.3 Agent 不变量

- Run 状态、媒体任务状态、预算状态是三个独立投影，不能折叠成一个 loading。
- 报价、审批、计划、操作、任务、产物是独立对象；`quote` 不是任务状态。
- 客户端不得构造、编辑或重放权威报价与预算金额。
- 上下文引用按内容身份或 revision 冻结；目标变化必须显式报冲突。
- 定位与采纳分离。采纳必须确认产物 `FINALIZED`、完整读取正文、使用独立幂等键，并校验完整回执。
- 画布变更工具只能封装命名图操作，通过 `CanvasMutationBatch` 执行；不得建立 Agent 私有画布写入器。
- 同一 `clientRequestId` 必须绑定规范 `bodyDigest`；服务端拒绝同键不同载荷。
- V1 只采纳已保存的自由画布 `text` 节点；媒体节点采纳延期。

## 5. 流程编排域

### 5.1 三种模式

| 模式 | 载体 | 说明 |
| --- | --- | --- |
| 自由画布 | `StudioCanvas` + `StudioNodeAgentDock` | 任意节点、任意连线，不写步骤流程 |
| 流程画布 | 同一 `StudioCanvas` + `flowBinding` | 节点绑定到七步流程与服务端实体 |
| 路由式创作流程 | `CreateFlowShell` + `src/modules/create/*` | 经典步骤路由，可被 `StudioFlowEditorDrawer` 复用 |

### 5.2 运行时与外壳

| 目标组件 | 职责 | 优先级 |
| --- | --- | --- |
| `StudioFlowRuntimeProvider` | 加载项目/分集、注水 state、对账图、监听打开编辑器、弹窗宿主 | P1 |
| `StudioFlowRuntimeScopeBoundary` | 运行时错误隔离 | P1 |
| `StudioFlowPublishExportProvider` | 发布/导出上下文 | P1 |
| `StudioFlowEditorDrawer` | 动态加载七步页面，复用 CreateFlow 逻辑 | P1 |
| `StudioFlowDeliveryMenu` / `StudioFlowDeliveryPanel` | 交付菜单、完成/失败/任务/成片摘要 | P1 |
| `CreateFlowShell` | 侧栏、步骤条、工具栏、加载、未保存保护、步骤导航 | P1 |
| `CreateFlowStepStrip` / `CreateFlowToolbar` | 步骤条与工具栏 | P1 |
| `CreateFlowSkeleton` / `CreateFlowStepLoading` | 骨架屏与步骤加载态 | P1 |

### 5.3 流程 UI 与 Composer

| 目标组件 | 职责 | 优先级 |
| --- | --- | --- |
| `StudioFlowPipelinePanel` | 从流程/任务权威状态派生阶段、下一步、阻塞、重试和交付就绪 | P1 |
| `StudioFlowAutoPipelineBanner` | 自动推进进度、暂停、恢复、失败和服务端 checkpoint | P2 |
| `StudioFlowSetupSummary` | 项目/分集配置摘要与缺失输入 | P1 |
| `StudioFlowAgentContextCard` | 提供给 Agent 的当前实体与 revision | P1 |
| `StudioFlowComposerRouter` | 按 `flowBinding` 路由到步骤/实体 Composer | P1 |
| `StudioFlowStepComposer` | 共享步骤表单壳、计数、保存、校验 | P1 |
| 各步骤 Composer | `GlobalSetting`、`StoryScript`、`RpsAsset`、`Storyboard`、`StoryboardVideo`、`Dubbing`、`Preview` | P1 |
| `StudioFlowModalHost` | 流程弹窗宿主 | P1 |

### 5.4 七步流程

| 步骤 key | 实体类型 | 页面/组件 |
| --- | --- | --- |
| `global-setting` | `project` | `steps/GlobalSetting`、`steps/global-setting/*` |
| `story-script` | `story_script` | `steps/StoryScript`、`steps/story-script-agent/*` |
| `scene-character` | `rps_asset` | `steps/SceneCharacterProp`、`steps/scene-character-prop/*` |
| `storyboard-script` | `storyboard` | `steps/StoryboardScript`、`steps/storyboard-script/*` |
| `storyboard-video` | `storyboard_video` | `steps/StoryboardVideo`、`steps/storyboard-video/*` |
| `dubbing` | `dubbing` | `steps/Dubbing`、`steps/dubbing/*` |
| `preview` | `preview` | `steps/VideoPreview`、`steps/video-preview/*` |

### 5.5 投影、对账与流水线

- `StudioFlowBinding`：`role`（`step` / `item`）、`step`、`entityType`、`projectId`、`episodeId`、可选 `serverId`、可选 `assetType`、`bindingKey`。未落库实体可以暂缺 `serverId`，但不得伪造。
- `studioFlowProject.ts`：加载项目、分集、剧本、资产组、分镜、视频、配音、预览和任务，生成步骤节点与条目节点。
- `studioFlowReconciler.ts`：服务端业务字段优先；本地布局、选择、分组保留；部分失败保留为显式占位。
- `studioFlowCanvasProjection.ts`：过滤只控制用途或空节点，应用角色相关可见性。
- 手动流程的阶段状态是流程/任务权威状态的投影，不需要 `FlowPipelineRun`。
- 自动推进是 P2，必须有服务端持久化 `FlowPipelineRun` 与 checkpoint；浏览器 localStorage checkpoint 不能作为事实来源。

### 5.6 模板口径

`aid-studio` 只有两个画布预设：`short-drama` 与 `asset-board`；另有四个预设 skill：`skill-story-structure`、`skill-assets`、`skill-unit-chain`、`skill-diagnose`。它们不是六个模板，也不是 `FlowDefinition` 模板。Right-Hand 的流程模板必须由版本化 `FlowDefinition` 提供，`asset-board` 不能描述成第二种流程模板。

## 6. 组件关系

```text
StudioWorkspace
├─ StudioFreeThemeProvider / CanvasProjectRuntimeContext
├─ StudioFlowRuntimeProvider
│  ├─ StudioFlowComposerRouter
│  ├─ StudioFlowPipelinePanel
│  └─ StudioFlowEditorDrawer → src/modules/create/*
├─ StudioTopbar / StudioLeftPanel / StudioRightPanel
│  └─ StudioCanvasAssistantPanel
├─ StudioCanvas
│  ├─ StudioNodeCard
│  │  ├─ 媒体预览 / 空态 / 生成中 / 状态
│  │  └─ StudioNodeAgentDock
│  ├─ StudioGroupCard
│  ├─ StudioEnergyEdge
│  ├─ 工具条 / 右键菜单 / 浮层
│  └─ 流程投影节点与受管边
└─ CreateFlowShell → 七步页面
```

## 7. 最小采用集

| 目标 | 最小组件/模块 | 优先级 | 依赖 |
| --- | --- | --- | --- |
| 自由画布 | `StudioWorkspace`、`StudioCanvas`、`StudioNodeCard`、`StudioGroupCard`、`StudioEnergyEdge`、工具条/菜单、`stores/studioUi`、`types/studio`、`utils/studio/*` | P0 | React Flow、Zustand、Ant Design |
| 节点生成 | `StudioNodeAgentDock`、`StudioNodeComposer`、模型/参数/报价、`useCanvasGenerationQuote`、任务 SSE | P0 | 模型目录、任务 API |
| Agent 面板 | `AgentConversationPanel`、`AssistantSessionPanel`、`AssistantApprovalCard`、`AssistantRunBudgetEditor`、`AssistantArtifactsPanel`、assistant hooks | P0/P1 | Assistant API、WebSocket、预算 |
| 流程编排 | `StudioFlowRuntimeProvider`、`StudioFlowComposerRouter`、`StudioFlowStepComposer`、`StudioFlowEditorDrawer`、`CreateFlowShell`、七步页面 | P1 | 项目/分集/任务 API |
| 流程自动推进 | `StudioFlowAutoPipelineBanner`、服务端 `FlowPipelineRun`、协调 worker | P2 | Phase 5 稳定后 |
| 3D/媒体工作台 | `DirectorNodeEntry`、`StudioSmartEditNode`、`StudioFrameBreakdownNode` | P2 | 单独能力评审 |

## 8. `open-ai-canvas` 缺口补充

| 缺口 | 采用内容 | Right-Hand 适配 | 优先级 |
| --- | --- | --- | --- |
| 任务中心 | 任务列表、网格、状态/类型/项目筛选、分组重试、详情、日志、请求/模型/资产关联 | 适配 Right-Hand 任务契约；画布同步放在独立 adapter | P1 |
| 用户记忆 | 记忆卡、提案、修订、删除、导出 | 只做用户可见、可逆的 `off/review/auto` | P1 |
| 资产库 | 搜索、文件夹、标签、分页、存储统计、归档、回收站、资源引用、资产包 | 资源账本先行；画布只通过选择器引用 | P1/P2 |
| 资产版本 | 不可变资源版本、恢复、复制、角色参考 | 在资产库稳定后补足 | P2 |
| 模型运营 | 逻辑模型、渠道、协议、健康、价格档位、服务商目录、插件生命周期 | 只借 P2 管理端 UX；当前匿名前端不接入 | P2 |
| MCP | 连接管理、模板、健康、工具发现 | 个人/工作区窄路径，必须 allowlist、加密、审计 | P2 |
| 便携传输 | 画布/资产 manifest、导入导出、校验 | 校验依赖闭包、checksum、路径与 ID 重写 | P2 |
| 诊断 | 任务/请求/模型/结算关联、日志、导出 | 只输出脱敏最小数据；深度导出 P2 | P2 |

## 9. 参考注意事项

- `aid-studio` 的 zone 元数据存在，但运行时只注册 `studioNode`、`studioGroup` 和 `studioEnergy`；可见 zone 是可选展示，不是已实现节点。
- `aid-studio` 当前是两个画布预设加四个预设 skill，不是六个模板。
- `aid-studio` 的自动流水线包含浏览器本地 checkpoint；Right-Hand 不接受其作为生产事实。
- `open-ai-canvas` 使用自研 DOM + LeaferJS 画布、五步本地流水线和云端 Agent 补丁体系，这些都不进入 Right-Hand 核心。
- 参考清单偏前端，不能证明后端、安全、许可和运营已经完整。
- 两个源仓库是 MIT，但字体、模型、品牌资源、Live2D、tldraw 和媒体编解码器可能有独立条款。

## 10. 明确排除

- 第二套画布引擎：LeaferJS、tldraw、Excalidraw、3D world engine。Pixi/Live2D 只用于 Live2D 头像层，不承担画布渲染。
- 第二套 Agent 会话模型或第二套流程图画布引擎。
- `open-ai-canvas` 的五步短剧流水线、localStorage checkpoint、云端 Agent 画布补丁/撤销体系。
- 支付、推荐、电商、案例广场、流量分析、广泛插件市场。
- 3D director/previs、smart edit、frame breakdown、图层拆分、音频分轨、多人实时协作作为 P0/P1 依赖。
