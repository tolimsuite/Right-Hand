# aid-studio：画布 / Agent / 流程编排组件清单

> 来源：`/Users/byte/Downloads/aid-studio-main/frontend/web/components`
> 技术底座：Next.js 16、React 19、`@xyflow/react` 12、Ant Design 6、Zustand 5、React Three Fiber 9、TipTap 3
> 范围：只覆盖「自由画布」「Agent」「流程编排」三个域；`steps/`、`common/` 仅收录与这三个域直接相关部分。
> 约定：`.tsx` 为视图组件，`use*.ts` 为状态/副作用 hooks，`*Ops.ts` 为业务操作模块；逻辑大量外置在同级或 `utils/studio`。

## 0. 结论速览

- **自由画布**：`StudioMode = 'free'`，核心是 `StudioCanvas`（基于 `@xyflow/react`），支持 11 种节点、3 种连线、分组、分区、模板与节点级生成/Agent。
- **流程编排**：`StudioMode = 'flow'`，同一画布通过 `flowBinding` 把节点绑定到 7 个制作步骤；另有独立的路由式创作流程 `CreateFlowShell`，被 `StudioFlowEditorDrawer` 嵌入复用。
- **Agent**：一套 Assistant 运行时（会话/审批/产物/预算），通过 `AgentConversationPanel`（通用会话壳）和 `StudioCanvasAssistantPanel`（画布助手）复用；节点级另有 `StudioNodeAgentDock`。
- 三个域共用同一批 Zustand store：`stores/studioUi`、`stores/creation`，以及 `types/studio` 里的 `StudioCanvasNode / StudioFlowEdge / StudioFlowBinding / StudioFlowStep`。

| 域 | 主目录 | 组件量（TSX） | 核心文件 |
| --- | --- | --- | --- |
| 画布 | `studio/canvas/`、`studio/free/`、`components/canvas/` | 约 100 | `StudioCanvas.tsx`、`StudioNodeCard.tsx` |
| Agent | `assistant/`、`common/agent-conversation/`、`studio/shell/StudioCanvasAssistant*` | 约 50 | `AssistantSessionPanel.tsx`、`StudioCanvasAssistantPanel.tsx` |
| 流程编排 | `studio/flow/`、`create/` | 约 50 | `StudioFlowRuntimeProvider.tsx`、`CreateFlowShell.tsx` |

---

## 1. 画布域

### 1.1 入口与外壳

| 文件 | 作用 |
| --- | --- |
| `studio/StudioWorkspace.tsx` | Studio 根组件：装配主题、Chrome、画布、左右面板、Agent Provider、Flow Runtime Provider、只读顶栏、任务恢复 |
| `studio/StudioModeGate.tsx` | 进入工作台前的模式门禁，目前只提供「自由画布」（`free`）入口 |
| `studio/StudioFirstVisitGuide.tsx` | 首次进入引导 |
| `studio/StudioStoryScriptAgentProvider.tsx` | 剧本 Agent 上下文（projectId / episodeId / 剧本 Agent 控制器），供画布与 Flow 共用 |
| `studio/canvas/StudioCanvas.tsx` | 画布主组件：React Flow 实例、节点/边渲染、选择、右键菜单、拖放导入、快捷键、缩放、LOD、Agent Dock 编排（约 2000+ 行） |
| `studio/shell/StudioTopbar.tsx` / `StudioLeftPanel.tsx` / `StudioRightPanel.tsx` | 工作区上/左/右外壳面板 |
| `studio/shell/StudioChromeSlot.tsx` | 画布 Chrome（工具条等）的 Portal 挂载槽 |
| `studio/theme/StudioFreeThemeProvider.tsx` / `StudioFreeThemeSwitch.tsx` | 自由画布主题（明暗/站点同步） |

### 1.2 React Flow 引擎配置（`StudioCanvas.tsx`）

| 配置 | 值 | 说明 |
| --- | --- | --- |
| `nodeTypes` | `studioNode → StudioNodeCard`、`studioGroup → StudioGroupCard` | 只有两种节点渲染器 |
| `edgeTypes` | `studioEnergy → StudioEnergyEdge` | 只有一种能量流动画边 |
| 背景 | `Background` + `BackgroundVariant`、`StudioFreeDotGrid` | 点阵网格背景 |
| 小地图 | `MiniMap` | 可开关 |
| 连接 | `ConnectionMode`、`handle` 半径/尺寸常量（`utils/studio/studioConnectionHandle`） | 支持拖拽连线、推荐边 |
| 选择 | `SelectionMode`、框选、`StudioSelectionConnection` | 多选与框选连线 |
| 平移/缩放 | `PanOnScrollMode`、`STUDIO_CANVAS_MIN_ZOOM/MAX_ZOOM`、`useStudioCanvasWheelZoom` | 滚轮缩放/平移 |
| 投影 | `createStudioFlowNodeProjector`、`filterStudioFlowCanvasVisibleNodes` | 把业务节点投影为 Flow 节点 |
| LOD | `STUDIO_FREE_CANVAS_CULLING_THRESHOLD = 64`、`studioNodeLod` | 小图保持挂载，大图按视口降级 |
| 版权 | `proOptions = { hideAttribution: true }` | 隐藏 React Flow 水印 |

### 1.3 节点类型（11 种，来自 `config/studioMeta.ts` 的 `STUDIO_NODE_META`）

| kind | 标签 | 说明 | 可生成 |
| --- | --- | --- | --- |
| `image` | 图片 | 角色、场景、道具与分镜画面 | 是 |
| `video` | 视频 | 镜头运动与动态画面结果 | 是 |
| `smart_edit` | 剪辑成片 | 把已有镜头剪成片 | 否 |
| `frame_breakdown` | 逐帧拉片 | 按分镜、动态与音乐反向拆解成片 | 否 |
| `text` | 文本 | 可整理与生成的文本内容 | 是 |
| `storyboard_script` | 分镜脚本 | 镜头拆解、调度与叙事结构 | 是 |
| `director` | 3D预演 | 3D 白模预演、机位、骨骼与灯光 | 是 |
| `style_library` | 风格库 | 向图片节点提供风格参考 | 否 |
| `official_asset` | 官方素材 | 向图片节点提供素材参考 | 否 |
| `voice` | 音频 | 对白、旁白、音乐与声音素材 | 是 |
| `note` | 备注 | 创作提示与协作说明 | 是 |

配套枚举（`types/studio.ts`）：

- **节点状态**：`empty / queued / generating / success / failed`
- **图片用途 `StudioImagePurpose`（15）**：`generic / character / scene / prop / storyboard / reference / hd / outpaint / crop / matting / erase / repaint / grid_storyboard / layer_separation / layer_extract`
- **视频用途 `StudioVideoPurpose`（11）**：`hd / subtitle_removal / reshoot / continuation / trim / crop / depth_capture / audio_separation / vocal_extraction / background_audio_extraction / subject_edit`
- **边的种类 `StudioEdgeKind`（3）**：`sequence`（顺序）/ `reference`（引用）/ `flow`（流程）
- **自治模式 `StudioAutonomyMode`（4）**：`structure / ask / semi / auto`

### 1.4 节点渲染组件（`studio/canvas/`）

| 文件 | 作用 |
| --- | --- |
| `StudioNodeCard.tsx` | 通用节点卡：Handle、缩放手柄、媒体预览、状态、空态、双击编辑、连接校验 |
| `StudioNodeContentHeader.tsx` / `StudioInlineNodeTitle.tsx` / `StudioNodeExternalTitle.tsx` | 节点标题/头部 |
| `StudioImageNodePreview.tsx` / `StudioVideoNodePreview.tsx` / `StudioAudioNodePreview.tsx` | 各媒体预览 |
| `StudioNodeGeneratingPreview.tsx` / `StudioNodeEmptyPreview.tsx` / `StudioNodeEmptyNextSteps.tsx` | 生成中与空节点引导 |
| `StudioNodeMediaPlaceholder.tsx` / `StudioNodeIcon.tsx` / `StudioNodeLabels.tsx` / `StudioStatusBadge.tsx` | 占位、图标、标签、状态徽标 |
| `StudioReadOnlyNodeCard.tsx` | 只读分享态节点 |
| `StudioGridStoryboardNodePreview.tsx` | 九宫格分镜组预览 |
| `StudioScriptNodePreview.tsx` / `StudioScriptNodeWorkspaceModal.tsx` | 分镜脚本节点与工作区弹窗 |
| `StudioStyleLibraryNodePreview.tsx` | 风格库节点 |
| `StudioFrameBreakdownNode.tsx` | 逐帧拉片节点 |
| `StudioZoneNode.tsx` | 分区（Zone）节点 |
| `StudioGroupCard.tsx` | 分组节点（子节点跟随移动/缩放） |
| `StudioCanvasLodLayer.tsx` | LOD 降级层 |

### 1.5 画布 Chrome：工具条、浮层、菜单

| 文件 | 作用 |
| --- | --- |
| `StudioCanvasToolbar.tsx` / `StudioCanvasToolbarButton.tsx` | 顶部主工具条（新增节点、模板、布局、过滤、撤销重做、免责声明、素材库） |
| `StudioCanvasControls.tsx` | 缩放/平移/小地图/吸附/主题等控制 |
| `StudioSelectionToolbar.tsx` | 多选工具条：复制、分组、保存素材、批量意图（`inferStudioFlowBatchIntent`）、合并九宫格 |
| `StudioNodeMediaToolbar.tsx` | 节点悬浮工具条：下载、复制、删除、预览、抠图/表情等 |
| `StudioNodeContextMenu.tsx` / `StudioPaneContextMenu.tsx` | 节点 / 空白画布右键菜单 |
| `StudioCanvasDropdownMenu.tsx` / `StudioCanvasPopover.tsx` / `StudioCanvasTooltip.tsx` | 下拉、浮层、Tooltip 基础件 |
| `StudioCanvasShortcutSheet.tsx` | 快捷键说明 |
| `StudioCanvasEmptyGuide.tsx` / `StudioCanvasEmptyOrb`（`shell/`） | 空画布引导与空态球 |
| `StudioMaterialLibraryModal.tsx` | 素材库弹窗（工具栏入口） |
| `StudioGridStoryboardToolbar.tsx` | 九宫格分镜工具条 |
| `StudioTextEditingToolbar.tsx` | 文本编辑工具条 |
| `StudioGroupToolbar.tsx` / `StudioGroupResizeHandles.tsx` / `StudioGroupColorPicker.tsx` / `StudioGroupExecutionDialog.tsx` | 分组工具栏、缩放手柄、颜色、批量执行 |
| `StudioNodeAgentDock.tsx` | 节点下方 Agent/生成 Dock（见 §2.7） |
| `StudioCanvasCollapse.tsx` / `StudioCanvasPopoverContext.ts` | 折叠与浮层上下文 |

### 1.6 连线与选择

| 文件 | 作用 |
| --- | --- |
| `StudioEnergyEdge.tsx` | 自定义能量流边：着色、流光、鼠标悬停 1 秒出现「剪断」 |
| `StudioPendingConnectionLine.tsx` | 拖拽中的待定连线 |
| `StudioSelectionConnection.tsx` | 框选区域批量连线 |
| `StudioEdgeAnimationLayer.tsx` | 边动画节流/视口感知层 |
| `StudioConnectionHandleGlyph.tsx` | 连接点图形 |
| `studioCanvasChromeMotion.ts` | Chrome 出现/隐藏动效 |

### 1.7 媒体编辑与专用工作区

| 文件 | 作用 |
| --- | --- |
| `StudioImageCropOverlay.tsx` / `StudioImageExpandOverlay.tsx` / `StudioImageMaskOverlay.tsx` / `StudioImageMaskChrome.tsx` / `StudioImageMattingSparkle.tsx` | 裁剪、扩图、蒙版、抠图交互 |
| `StudioImageGridOverlay.tsx` / `StudioImageGridChrome.tsx` / `StudioImageResultGallery.tsx` / `StudioImageEditDock.tsx` | 九宫格、结果画廊、图像编辑 Dock |
| `StudioVideoEditDock.tsx` / `StudioVideoClipDock.tsx` / `StudioVideoTransformDock.tsx` / `StudioVideoDepthIntro.tsx` / `StudioVideoSubjectEditor.tsx` | 视频编辑、片段、变换、深度、主体编辑 |
| `StudioSmartEditEditor.tsx` / `StudioSmartEditInspector.tsx` / `StudioSmartEditNode.tsx` / `StudioSmartEditPreview.tsx` / `StudioSmartEditShell.tsx` / `StudioSmartEditTracks.tsx` | 「剪辑成片」节点整套编辑器 |
| `emotion/StudioEmotionFaceOverlay.tsx` | 表情/人脸叠加层 |
| `layer-split/`（9 个文件） | 图层拆分（Split）与图层合成（Compose）两套 Chrome/Dock/Overlay/Toolbar + 恢复 |
| `touch-edit/`（5 个文件） | 触摸编辑 Dock/Overlay/区域菜单/顶部工具条 |

### 1.8 自由画布项目、分享与公开页

| 文件 | 作用 |
| --- | --- |
| `studio/free/CanvasProjectRuntimeContext.tsx` | 自由画布项目运行时上下文（保存/加载/协作） |
| `studio/free/CanvasSignedOutView.tsx` | 未登录视图 |
| `components/canvas/CanvasProjectPanel.tsx` / `CanvasProjectCollection.tsx` / `CanvasProjectAddDotField.tsx` | 画布项目面板、集合、新建卡片 |
| `components/canvas/CanvasAccessPage.tsx` | 画布访问页 |
| `components/canvas/CanvasReadonlySnapshot.tsx` | 只读快照 |
| `components/canvas/CanvasPublicationGallery.tsx` / `CanvasPublicationNav.tsx` / `CanvasPublicationPage.tsx` | 公开作品画廊/导航/详情 |
| `studio/shell/StudioCanvasPublicationModal.tsx` / `StudioCanvasPublishShare.tsx` / `StudioPublicationHistory.tsx` / `StudioPublicationStatus.tsx` | 画布发布与分享 |

### 1.9 画布依赖的 store / hooks / utils（逻辑所在）

- **stores**：`stores/studioUi`（nodes/edges/groups/viewport/history/选择/编辑会话/LOD）、`studioSmartEdit`、`studioGridStoryboardDrag`、`studioAudioEditor`、`studioLabels`、`studioQuoteReferenceIssues`
- **hooks/studio**：`useStudioWorkspace`、`useStudioCanvasWheelZoom`、`useStudioMediaInView`、`useStudioEscapeLayer`、`useStudioPanelPresence`、`useStudioCatalog`、`useStudioRemoteTaskRecovery`、`useCanvasProjectWorkspace`、`useStudioFlowApplyScript`、`useStudioFlowAutoPipeline`
- **utils/studio**（节选）：`studioNodeLod`、`studioNodePlacement`、`studioGraph`、`studioFlowCanvasProjection`、`studioPrepareFlowNodes`、`studioSelectionLayout`、`studioConnectionHandle`、`studioNodeAgentDockLayout`、`studioFlowRecommendations`、`studioFlowBatchSelection`、`studioCanvasFocus`、`studioCanvasFileDrop`、`studioDeletePolicy`、`studioOperationRun`

---

## 2. Agent 域

### 2.1 分层结构

1. **运行时/数据层**（组件外）：`hooks/assistant/*`、`utils/business/assistant.ts`、`utils/assistant/*`、`types/assistant-api.ts`、`AssistantSessionStore`
2. **通用会话壳**：`common/agent-conversation/*`（与业务无关的消息视口）
3. **助手业务 UI**：`assistant/*`（运行、审批、产物、来源、预算）
4. **画布接入**：`studio/shell/StudioCanvasAssistant*.tsx`、`StudioFreeAgentPanel`、`StudioNodeAgentDock`、`StudioStoryScriptAgentProvider`

### 2.2 入口与会话容器

| 文件 | 作用 |
| --- | --- |
| `assistant/AssistantEntryPanel.tsx` | 助手总入口（桌面/移动抽屉、历史会话选择） |
| `assistant/AssistantSessionPanel.tsx` | 会话主面板：消息、输入、附件、模型、预算、队列、错误协调 |
| `studio/shell/StudioCanvasAssistantPanel.tsx` | 画布助手面板：会话、模型/技能选择、确认区、采纳适配 |
| `studio/shell/StudioCanvasConversationPanel.tsx` | 画布内的会话布局壳 |
| `studio/shell/StudioFreeAgentPanel.tsx` | 自由画布 Agent 面板外壳（停靠/悬浮/钉住布局） |
| `common/agent-conversation/AgentConversationPanel.tsx` | 通用会话面板（标题、折叠、消息区、输入区插槽） |
| `common/agent-conversation/AgentConversationViewport.tsx` | 消息视口（滚动、加载更多、命令式 handle） |

### 2.3 对话渲染

| 文件 | 作用 |
| --- | --- |
| `assistant/AssistantConversationTimeline.tsx` | 时间线渲染：消息、引用、媒体结果组、「在画布中查看」 |
| `assistant/AssistantRunActivity.tsx` / `AssistantStepHistory.tsx` | 运行活动与步骤历史 |
| `common/agent-conversation/AgentThinkingPreview.tsx` / `AgentThinkingProcess.tsx` | 思考预览/思考过程 |
| `common/agent-conversation/AgentPausedRuntimeNotice.tsx` / `AgentResponseStoppedDivider.tsx` | 暂停提示、回复停止分隔 |
| `studio/shell/useCanvasAgentTypewriter.ts` | 画布助手打字机效果 |
| `studio/canvas/studioAssistantHistoryMenu.tsx` | 画布助手历史菜单 |

### 2.4 交互与审批

| 文件 | 作用 |
| --- | --- |
| `assistant/AssistantQuestionDeck.tsx` | Agent 追问的问题卡组 |
| `assistant/AssistantConfirmationSection.tsx` | 通用确认区（含审批 id、工具/模型信息） |
| `assistant/AssistantApprovalCard.tsx` | 审批卡（执行偏好、预算模式） |
| `assistant/AssistantEffectAction.tsx` | 效果动作（跳转/定位画布目标） |
| `assistant/AssistantRunBudgetEditor.tsx` | 运行预算编辑器（额度、报价、续期） |
| `studio/shell/StudioCanvasAssistantSettings.tsx` / `StudioCanvasAssistantModels.tsx` / `StudioCanvasAssistantSelect.tsx` | 画布助手设置、模型选择、选择器 |
| `studio/shell/StudioCanvasAssistantStart.tsx` / `StudioCanvasAssistantComposerTools.tsx` | 开始页与输入区工具 |
| `studio/shell/StudioCanvasAssistantAttachmentPicker.tsx` / `StudioCanvasAssistantAttachments.tsx` / `StudioCanvasAssistantBudget.tsx` | 附件与预算 |

### 2.5 运行态与结果

| 文件 | 作用 |
| --- | --- |
| `assistant/AssistantExecutionPanel.tsx` | 执行面板（恢复提示、预算、定位） |
| `assistant/AssistantRunActivity.tsx` | 运行活动流 |
| `assistant/AssistantTaskEta.tsx` | 预计完成时间 |
| `assistant/AssistantResultCards.tsx` | 任务卡、预算卡 |
| `assistant/AssistantConversationTimeline` 内的 `AssistantMediaResultGroup` | 媒体结果分组 |

### 2.6 产物与来源

| 文件 | 作用 |
| --- | --- |
| `assistant/AssistantArtifactsPanel.tsx` | 产物面板（按 run 聚合） |
| `assistant/AssistantArtifactReader.tsx` | 产物阅读器 |
| `assistant/AssistantArtifactAdoption.tsx` | 产物采纳（写入画布/业务） |
| `assistant/AssistantSeriesAdoptionPanel.tsx` / `AssistantSeriesPreview.tsx` | 系列项目预览与采纳 |
| `assistant/AssistantSourcesPanel.tsx` / `AssistantSourceImportPanel.tsx` / `AssistantSourceCoverage.tsx` | 来源列表、导入、覆盖率 |
| `common/publication/*` | 发布反馈/历史/状态（画布发布共用） |

### 2.7 画布节点级 Agent

| 文件 | 作用 |
| --- | --- |
| `studio/canvas/StudioNodeAgentDock.tsx` | 节点下方 Dock：节点生成 Composer、HD/深度/音频编辑面板、表情/多角度/打光 Dock、位置计算与展开 |
| `studio/canvas/StudioCanvasScriptAgentPanel.tsx` | 画布内剧本 Agent 面板 |
| `studio/StudioStoryScriptAgentProvider.tsx` | 剧本 Agent 控制器上下文（`useStoryScriptAgent`） |
| `studio/flow/agent/StudioFlowStoryScriptAgentShell.tsx` | Flow 模式下的剧本 Agent 外壳（复用 `AssistantEntryPanel` 与 `steps/story-script-agent`） |
| `steps/story-script-agent/StoryScriptAgentPanel.tsx` | 剧本 Agent 面板本体 |
| `steps/story-script-agent/StoryScriptAgentModelPicker.tsx` / `StoryScriptAgentSkillPicker.tsx` / `StoryScriptAgentInputRequestCard.tsx` / `StoryScriptEditConversation.tsx` | 模型/技能选择、输入请求卡、编辑对话 |

### 2.8 画布联动（采纳与定位）

- `utils/studio/canvasAssistantAdoption.ts` — 把助手产物写回画布节点
- `utils/studio/canvasAssistantEffects.ts` — 效果定位器（在画布中找到目标节点）
- `utils/studio/canvasAssistantReferenceSelection.ts` — 选择节点作为助手上下文引用
- `types/assistant-api` / `types/assistant-artifact` / `types/assistant-effects` / `types/assistant-budget` — 会话、产物、效果、预算协议

---

## 3. 流程编排域

### 3.1 两种编排模式

| 模式 | 载体 | 说明 |
| --- | --- | --- |
| `free` | `StudioCanvas` + `StudioNodeAgentDock` | 自由画布：任意节点、任意连线，不向步骤流程写数据 |
| `flow` | 同一 `StudioCanvas`，节点带 `flowBinding` | 流程画布：节点绑定到 7 个步骤/实体，配合分区与管线面板 |
| 路由式创作流程 | `CreateFlowShell` + `app/create/*` 页面 | 经典步骤路由（侧栏 + 流程条 + 工具栏），被 Studio 抽屉复用 |

### 3.2 Flow 运行时

| 文件 | 作用 |
| --- | --- |
| `studio/flow/StudioFlowRuntimeProvider.tsx` | Flow 运行时：加载项目/分集、灌注 creation store、节点图对账（reconciler）、监听「打开编辑器」事件、弹窗宿主 |
| `studio/flow/StudioFlowRuntimeScopeBoundary.tsx` | 运行时作用域边界（错误隔离） |
| `studio/flow/StudioFlowPublishExportProvider.tsx` | 发布/导出上下文 |
| `studio/flow/StudioFlowEditorDrawer.tsx` | 编辑抽屉：动态加载 `app/create/*` 七个步骤页，复用 CreateFlow 逻辑 |
| `studio/flow/StudioFlowDeliveryMenu.tsx` | 交付菜单 |
| `studio/flow/StudioFlowDeliveryMenu` + `agent/StudioFlowDeliveryPanel.tsx` | 交付摘要（镜头、完成/失败节点、任务数、成片状态） |

### 3.3 Flow UI 组件

| 文件 | 作用 |
| --- | --- |
| `studio/flow/agent/StudioFlowPipelinePanel.tsx` | 管线面板：阶段状态机（开始/下一阶段/持久化） |
| `studio/flow/agent/StudioFlowSeriesSplitWizard.tsx` | 系列分集向导 |
| `studio/flow/agent/StudioFlowStoryScriptAgentShell.tsx` | 剧本 Agent 外壳 |
| `studio/flow/agent/StudioFlowAutoPipelineBanner.tsx` | 自动管线提示条 |
| `studio/flow/agent/StudioFlowSetupSummary.tsx` | 配置摘要 |
| `studio/flow/agent/StudioFlowAgentContextCard.tsx` | Agent 上下文卡 |
| `studio/flow/composer/StudioFlowComposerRouter.tsx` | 按 `flowBinding` 路由到对应 Composer |
| `studio/flow/composer/StudioFlowStepComposer.tsx` | 步骤通用 Composer（带步骤统计） |
| `studio/flow/composer/StudioFlowGlobalSettingComposer.tsx` / `StudioFlowStoryScriptComposer.tsx` / `StudioFlowStoryboardComposer.tsx` / `StudioFlowStoryboardVideoComposer.tsx` / `StudioFlowDubbingComposer.tsx` / `StudioFlowPreviewComposer.tsx` / `StudioFlowRpsAssetComposer.tsx` | 各步骤/实体专用 Composer |
| `studio/flow/composer/StudioFlowModalHost.tsx` | Flow 弹窗宿主 |

### 3.4 画布上的流程投影

- **7 个分区（`DEFAULT_STUDIO_ZONES`）**：`01 项目配置`、`02 剧本创作`、`03 素材准备`、`04 分镜脚本`、`05 分镜视频`、`06 音画同步`、`07 成品预览`
- **6 套模板（`STUDIO_TEMPLATES`）**：`short-drama`（短剧标准管线）、`asset-board`（角色场景资产板）、`skill-story-structure`、`skill-assets`、`skill-unit-chain`、`skill-diagnose`
- **`StudioFlowBinding`**：节点绑定 `role: 'step' | 'item'`、`step`（7 步）、`entityType`（`project / story_script / rps_asset / storyboard / storyboard_video / dubbing / preview`）
- **流程边**：`StudioEdgeKind = 'flow'` 与 `reference / sequence` 并列，颜色与语义由 `edgeColor` 区分
- 相关工具：`studioFlowCanvasProjection`（可见性投影）、`studioFlowProject`（载入）、`studioFlowReconciler`（对账）、`studioFlowBatchSelection`（批量意图）、`studioFlowRecommendations`（推荐边）

### 3.5 CreateFlow（路由式步骤编排）

| 文件 | 作用 |
| --- | --- |
| `create/CreateFlowShell.tsx` | 创作流程壳：侧栏、流程条、工具栏、SSE 挂起/恢复、步骤导航、发布导出上下文 |
| `create/create-flow-shell/CreateFlowShellOverlays.tsx` | 流程级弹窗/浮层 |
| `create/create-flow-shell/CreateFlowStepStrip.tsx` / `CreateFlowToolbar.tsx` | 步骤条与工具栏 |
| `create/create-flow-shell/CreateFlowSkeleton.tsx` / `CreateFlowShellSkeleton.tsx` / `CreateFlowStepLoading.tsx` | 骨架屏与步骤加载态 |
| `create/create-flow-shell/CreateFlowLazyComponents.ts` | 懒加载组件表 |
| `create/create-flow-shell/useCreateFlowGlobalTasks.ts` / `useCreateFlowPublishExport.ts` / `useCreateFlowPublishGuide.ts` | 全局任务、发布导出、发布引导 |
| `create/SeriesScriptImport.tsx` / `SeriesAssetDesignModal.tsx` / `SeriesProjectAssetCard.tsx` | 系列项目创建与资产 |

### 3.6 步骤 → 组件映射

| 步骤（`StudioFlowStep`） | 页面（`app/create/*`） | 主要组件 |
| --- | --- | --- |
| `global-setting` | `/create/global-setting` | `steps/GlobalSetting`、`steps/global-setting/*` |
| `story-script` | `/create/story-script` | `steps/StoryScript`、`steps/story-script-agent/*` |
| `scene-character` | `/create/scene-character` | `steps/SceneCharacterProp`、`steps/scene-character-prop/*` |
| `storyboard-script` | `/create/storyboard-script` | `steps/StoryboardScript`、`steps/storyboard-script/*` |
| `storyboard-video` | `/create/storyboard-video` | `steps/StoryboardVideo`、`steps/storyboard-video/*` |
| `dubbing` | `/create/dubbing` | `steps/Dubbing`、`steps/dubbing/*` |
| `preview` | `/create/preview` | `steps/VideoPreview`、`steps/video-preview/*` |

### 3.7 数据流与恢复机制

1. `StudioFlowRuntimeProvider` 通过项目/分集接口载入数据 → 灌注 `stores/creation` 与 `stores/studioUi`。
2. `reconcileStudioFlowGraph` 把后端数据与画布节点对账，生成/修正 `flowBinding` 节点。
3. 任务通过 SSE 跟随（`useTaskSseFollow`），切步或卸载时挂起，回到该步骤时恢复；生成状态落盘到作品 scope。
4. `StudioFlowEditorDrawer` 内的步骤页共享 `createFlowShellContext`，与路由式流程行为一致。
5. 交付：`StudioFlowDeliveryPanel` 汇总完成/失败节点与导出状态，`StudioFlowPublishExportProvider` 负责发布导出。

---

## 4. 组件关系图

```text
StudioWorkspace
├── StudioFreeThemeProvider / StudioChromeProvider / CanvasProjectRuntimeProvider
├── StudioFlowRuntimeProvider            ← 项目/分集加载、图对账、弹窗宿主
│   ├── StudioStoryScriptAgentProvider   ← 剧本 Agent 控制器
│   └── StudioSkillWorkspaceProvider
├── Shell
│   ├── StudioTopbar / StudioLeftPanel / StudioRightPanel
│   ├── StudioCanvasAssistantPanel       ← 助手（Agent 域）
│   └── StudioFreeAgentPanel
├── StudioCanvas (ReactFlow)
│   ├── StudioNodeCard (studioNode)
│   │   ├── 媒体预览 / 空态 / 生成中 / LOD
│   │   └── StudioNodeAgentDock          ← 节点级 Agent/生成
│   ├── StudioGroupCard (studioGroup)
│   ├── StudioEnergyEdge (studioEnergy)
│   ├── Toolbars / Menus / Overlays
│   └── Flow 投影（zones + flowBinding 节点）
└── StudioFlowEditorDrawer → app/create/* 步骤页（CreateFlowShell 体系）
```

## 5. 复用/迁移视角的最小集

| 目标 | 最小文件集 | 前置依赖 |
| --- | --- | --- |
| 只做自由画布 | `StudioWorkspace`、`StudioCanvas`、`StudioNodeCard`、`StudioGroupCard`、`StudioEnergyEdge`、工具条/控制/菜单、`stores/studioUi`、`types/studio`、`utils/studio/*` | `@xyflow/react`、zustand、antd |
| 只做 Agent 面板 | `common/agent-conversation/*`、`assistant/AssistantSessionPanel/EntryPanel`、`hooks/assistant/*`、`utils/business/assistant.ts`、`types/assistant-*` | assistant 后端接口 |
| 只做节点级生成 | `StudioNodeCard`、`StudioNodeAgentDock`、`studio/composer/*Composer`、`stores/studioUi` | 生成 API、模型目录 |
| 只做流程编排 | `StudioFlowRuntimeProvider`、`StudioFlowComposerRouter`、`StudioFlowStepComposer`、`StudioFlowEditorDrawer`、`create/CreateFlowShell`、`app/create/*` 与 `steps/*` | 项目/分集/任务 API、creation store |

高耦合点（迁移时必须一起搬）：`types/studio.ts`、`stores/studioUi.ts`、`stores/creation.ts`、`config/studioMeta.ts`、`utils/studio/*`、助手相关 `types/assistant-*` 与 hooks。

## 6. 附：目录索引

```text
components/
├── assistant/                     # Agent 业务 UI（21 TSX）
├── common/
│   ├── agent-conversation/        # 通用会话壳
│   ├── liquid-orb/                # 助手空态液态球
│   └── composer-send/             # 发送按钮（助手输入共用）
├── canvas/                        # 画布项目列表 / 公开页
├── create/                        # CreateFlowShell + 系列项目
├── steps/                         # 7 个制作步骤（flow 复用）
└── studio/
    ├── StudioWorkspace.tsx        # 工作区根
    ├── StudioModeGate.tsx         # free/flow 门禁
    ├── StudioStoryScriptAgentProvider.tsx
    ├── canvas/                    # 自由画布（约 100 TSX）
    ├── composer/                  # 各形态输入与生成面板
    ├── director/                  # 3D 导演台（画布节点能力）
    ├── flow/                      # 流程编排
    ├── free/                      # 自由画布运行时上下文
    ├── shell/                     # 外壳 + 画布助手
    ├── skills/                    # 技能工作区
    └── theme/                     # 画布主题
```
