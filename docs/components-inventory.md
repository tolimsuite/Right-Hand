# Right-Hand `components` 组件明细

状态：规划基线。本文按目标目录列出组件、职责、参考来源与优先级；目标路径是建议布局，第一份实现落地时必须同步记录到 `AGENTS.md`。前端采用 `@umijs/max@4.7.46`，源码根为 `src/`；文中所有 `components/*`、`hooks/*`、`stores/*`、`utils/*`、`types/*`、`styles/*` 目标路径均指 `src/` 下对应目录。当前应用只挂载自由画布；流程编排组件保留在源码中，不作为当前产品入口。

配套文档：[canvas-agent-flow-components.md](canvas-agent-flow-components.md)、[hooks-and-dependencies.md](hooks-and-dependencies.md)、[package-json.md](package-json.md)、[studio-canvas-files.md](studio-canvas-files.md)。

约定：

- **采用**：尽量保持参考组件的职责与拆分。
- **改造**：保留交互形状，但重写服务端契约、状态或安全边界。
- **新增**：参考项目没有直接对应实现，按 Right-Hand 契约补足。
- **延期**：P2 或明确非目标。
- 组件名沿用 `aid-studio`；下表中的 `components/` 目标路径在 Umi 中实际位于 `src/components/`。
- P0 在 Phase 4 结束前完成；P1 在 Phase 6 结束前完成 V1；P2 在 Phase 7 或之后，不阻塞 V1。P1 组件可以提前实现，但 P0 验收不得依赖 P2。

## 1. 平台壳与本地工作区

Umi Max 的运行时入口是 `src/app.tsx`，应用布局是 `src/layouts/index.tsx`。`src/app.tsx` 的 `rootContainer` 负责组合 `AppProviders`、Ant Design `ConfigProvider`、`LocalWorkspaceProvider` 和错误边界；`src/layouts/index.tsx` 负责渲染 `AppShell`。`config/config.ts` 只放 Umi 配置与别名，`src/.umi/` 是 `max setup` 生成物，不手改、不提交。

| 目标组件 | 目标路径 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- | --- |
| `AppProviders` | `components/app/app-providers.tsx` | Ant Design `ConfigProvider`、`antd-style` 主题适配、请求客户端、错误边界、模态宿主、功能可用性；当前不接认证会话 | `aid-studio` `components/app/*`；`open-ai-canvas` `web/src/components/layout/app-providers.tsx` | 改造/P0 |
| `AppShell` | `components/layout/app-shell.tsx` | 全局导航、工作区切换、通知、路由出口；当前无账户菜单 | `aid-studio` `layout/` | 改造/P0 |
| `LocalWorkspaceProvider` | `components/workspace/local-workspace-provider.tsx` | 匿名/本地工作区、项目列表、当前工作区持久化 | Right-Hand 新增 | 新增/P0 |
| `WorkspaceSwitcher` | `components/layout/workspace-switcher.tsx` | 本地工作区选择与项目导航；不做登录态或角色门禁 | Right-Hand 新增 | 新增/P1 |
| `NotificationCenter` | `components/notifications/notification-center.tsx` | 任务、审批、系统通知 | `aid-studio` 通知；`open-ai-canvas` 任务 UX | 改造/P1 |
| `FeedbackPanel` | `components/feedback/feedback-panel.tsx` | 用户反馈与安全诊断上下文 | `open-ai-canvas` `feedback/` | 采用/P2 |

当前前端明确不实现登录、注册、找回密码、账号设置和认证路由守卫。默认使用匿名本地工作区；后端如保留认证/多租户接口，也不接入当前前端 UI。不使用 Max 的 `access` 路由权限或 `loginPath`，不创建 `src/access.ts`。以下组件只作为未来账号体系参考，不进入当前 `package.json`、路由或 P0/P1 验收：

| 未来组件 | 参考路径 | 当前决策 |
| --- | --- | --- |
| `LoginPanel` | `components/auth/login-panel.tsx` | 暂不实现 |
| `RecoveryPanel` | `components/auth/recovery-panel.tsx` | 暂不实现 |
| `RouteGuard` | `components/auth/route-guard.tsx` | 暂不实现 |
| `AccountSettings` | `components/account/account-settings.tsx` | 暂不实现 |
| `UserAndRoleAdmin` | `components/admin/UserAndRoleAdmin.tsx` | 暂不实现；未来独立管理端再评估 |

## 2. 画布核心

### 2.1 工作区与入口

| 目标组件 | 目标路径 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- | --- |
| `StudioWorkspace` | `components/studio/StudioWorkspace.tsx` | 页面级装配：主题、Chrome、画布、面板、Provider、只读顶栏、任务恢复 | `aid-studio` `studio/StudioWorkspace.tsx` | 采用/P0 |
| `StudioModeGate` | `components/studio/StudioModeGate.tsx` | `free` / `flow` 模式门禁；当前应用只进入自由画布，流程模式不注册入口 | `aid-studio` `studio/StudioModeGate.tsx` | 采用/P0 |
| `CanvasProjectRuntimeContext` | `components/studio/free/CanvasProjectRuntimeContext.tsx` | 项目加载、保存、revision、个人视口、协作边界 | `aid-studio` `studio/free/CanvasProjectRuntimeContext.tsx` | 改造/P0 |
| `StudioTopbar` | `components/studio/shell/StudioTopbar.tsx` | 项目标题、保存状态、发布与本地积分；不提供登录、注册或账户入口 | `aid-studio` `studio/shell/StudioTopbar.tsx` | 采用/P0 |
| `StudioLeftPanel` | `components/studio/shell/StudioLeftPanel.tsx` | 项目/节点/资产导航 | `aid-studio` `studio/shell/StudioLeftPanel.tsx` | 采用/P0 |
| `StudioRightPanel` | `components/studio/shell/StudioRightPanel.tsx` | Agent、属性、任务面板插槽 | `aid-studio` `studio/shell/StudioRightPanel.tsx` | 采用/P0 |
| `StudioChromeSlot` | `components/studio/shell/StudioChromeSlot.tsx` | 工具条等 Chrome 的 Portal 挂载槽 | `aid-studio` `studio/shell/StudioChromeSlot.tsx` | 采用/P0 |
| `StudioFirstVisitGuide` | `components/studio/StudioFirstVisitGuide.tsx` | 首次使用引导；当前按 fork 保留 `driver.js` 路径 | `aid-studio` `studio/StudioFirstVisitGuide.tsx` | 采用/P2 |
| `StudioWorkspaceModalProvider` | `components/studio/shell/StudioWorkspaceModalProvider.tsx` | 工作区级模态宿主 | `aid-studio` `studio/shell/StudioWorkspaceModalProvider.tsx` | 采用/P0 |

### 2.2 画布引擎与节点外壳

| 目标组件 | 目标路径 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- | --- |
| `StudioCanvas` | `components/studio/canvas/StudioCanvas.tsx` | 唯一 React Flow 边界：注册、视口、选择、拖拽、连接、右键、快捷键、投影、LOD 挂载 | `aid-studio` `studio/canvas/StudioCanvas.tsx` | 改造/P0 |
| `StudioNodeCard` | `components/studio/canvas/StudioNodeCard.tsx` | 通用节点壳：Handle、缩放手柄、选中、状态、媒体操作、双击编辑 | `aid-studio` `studio/canvas/StudioNodeCard.tsx` | 改造/P0 |
| `StudioNodeContentHeader` | `components/studio/canvas/StudioNodeContentHeader.tsx` | 节点标题与头部动作 | `aid-studio` `StudioNodeContentHeader.tsx` | 采用/P0 |
| `StudioInlineNodeTitle` | `components/studio/canvas/StudioInlineNodeTitle.tsx` | 行内标题编辑 | `aid-studio` `StudioInlineNodeTitle.tsx` | 采用/P0 |
| `StudioNodeExternalTitle` | `components/studio/canvas/StudioNodeExternalTitle.tsx` | 节点外部标题 | `aid-studio` `StudioNodeExternalTitle.tsx` | 采用/P1 |
| `StudioNodeIcon` / `StudioNodeLabelPicker` / `StudioNodeLabelDecoration` / `StudioCanvasLabels` / `StudioStatusBadge` | `components/studio/canvas/` | 图标、标签选择、标签装饰与标签分组、状态徽标 | `aid-studio` `StudioNodeIcon.tsx`、`StudioNodeLabels.tsx`、`StudioStatusBadge.tsx` | 采用/P0 |
| `StudioNodeMediaPlaceholder` | `components/studio/canvas/StudioNodeMediaPlaceholder.tsx` | 媒体占位与加载态 | `aid-studio` 同名文件 | 采用/P0 |
| `StudioNodeEmptyPreview` / `StudioNodeEmptyNextSteps` | `components/studio/canvas/` | 空节点引导 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioNodeGeneratingPreview` | `components/studio/canvas/StudioNodeGeneratingPreview.tsx` | 生成中状态 | `aid-studio` 同名文件 | 采用/P0 |
| `StudioReadOnlyNodeCard` | `components/studio/canvas/StudioReadOnlyNodeCard.tsx` | 只读分享态节点 | `aid-studio` 同名文件 | 采用/P2 |

### 2.3 节点内容

| 目标组件 | 目标路径 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- | --- |
| `StudioImageNodePreview` | `components/studio/canvas/StudioImageNodePreview.tsx` | 图片预览、结果画廊、空/生成中状态 | `aid-studio` 同名文件 | 采用/P0 |
| `StudioVideoNodePreview` | `components/studio/canvas/StudioVideoNodePreview.tsx` | 视频预览、封面、播放、下载/替换 | `aid-studio` 同名文件 | 采用/P0 |
| `StudioAudioNodePreview` | `components/studio/canvas/StudioAudioNodePreview.tsx` | 音频播放、时长、替换/下载 | `aid-studio` 同名文件 | 采用/P0 |
| `StudioTextNodeEditor` | `components/studio/canvas/StudioTextNodeEditor.tsx` | `contentEditable` 文本编辑、正文、背景样式、保存与展开 | `aid-studio` `StudioTextNodeEditor.tsx` | 改造/P0 |
| `StudioNoteNodeContent` | `components/studio/canvas/StudioNoteNodeContent.tsx` | 轻量便签；从 `StudioNodeCard` 的 note 分支拆出 | `aid-studio` `StudioNodeCard.tsx` note 分支 | 拆分/新增 P1 |
| `StudioScriptNodePreview` | `components/studio/canvas/StudioScriptNodePreview.tsx` | 分镜脚本表格预览 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioScriptNodeWorkspaceModal` | `components/studio/canvas/StudioScriptNodeWorkspaceModal.tsx` | 分镜脚本工作区 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioStyleLibraryNodePreview`（同时服务 `official_asset`） | `components/studio/canvas/StudioStyleLibraryNodePreview.tsx` | 风格库与官方素材节点的统一预览；不建立第二个素材预览组件 | `aid-studio` `StudioStyleLibraryNodePreview.tsx` | 采用/P1 |
| `StudioGridStoryboardNodePreview` | `components/studio/canvas/StudioGridStoryboardNodePreview.tsx` | 九宫格分镜组 | `aid-studio` 同名文件 | 延期/P2 |
| `DirectorNodeEntry` | `components/studio/director/DirectorNodeEntry.tsx` | 3D 导演台入口；由 `StudioNodeCard` 的 `director` 分支挂载 | `aid-studio` `studio/director/DirectorNodeEntry.tsx` | 延期/P2 |
| `StudioSmartEditNode` | `components/studio/canvas/StudioSmartEditNode.tsx` | 时间线成片 | `aid-studio` `StudioSmartEditNode.tsx` | 延期/P2 |
| `StudioFrameBreakdownNode` | `components/studio/canvas/StudioFrameBreakdownNode.tsx` | 逐帧拉片 | `aid-studio` `StudioFrameBreakdownNode.tsx` | 延期/P2 |

所有节点内容只负责展示和内容特定动作；选择、Handle、尺寸、状态、媒体入口等交互由 `StudioNodeCard` 负责，禁止在每个内容组件中复制。

### 2.4 分组

| 目标组件 | 目标路径 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- | --- |
| `StudioGroupCard` | `components/studio/canvas/StudioGroupCard.tsx` | 分组标题、颜色、边界、子节点包含、移动 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioGroupToolbar` | `components/studio/canvas/StudioGroupToolbar.tsx` | 分组操作 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioGroupResizeHandles` | `components/studio/canvas/StudioGroupResizeHandles.tsx` | 分组缩放 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioGroupColorPicker` | `components/studio/canvas/StudioGroupColorPicker.tsx` | 分组颜色 | `aid-studio` 同名文件 | 采用/P1 |

分组子节点必须属于同一工作区；移动分组时子节点跟随；自动布局重算分组边界；不得出现循环包含。

### 2.5 工具条、菜单与浮层

| 目标组件 | 目标路径 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- | --- |
| `StudioCanvasToolbar` | `components/studio/canvas/StudioCanvasToolbar.tsx` | 添加节点、模板、上传、排列、撤销/重做、过滤、素材库、帮助 | `aid-studio` 同名文件 | 采用/P0 |
| `StudioCanvasControls` | `components/studio/canvas/StudioCanvasControls.tsx` | 缩放、适配、小地图、吸附、边可见性、主题 | `aid-studio` 同名文件 | 采用/P0 |
| `StudioSelectionToolbar` | `components/studio/canvas/StudioSelectionToolbar.tsx` | 多选布局、分组、复制、删除、批量意图 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioNodeMediaToolbar` | `components/studio/canvas/StudioNodeMediaToolbar.tsx` | 节点悬浮媒体操作 | `aid-studio` 同名文件 | 采用/P0 |
| `StudioNodeContextMenu` | `components/studio/canvas/StudioNodeContextMenu.tsx` | 节点命令与破坏性操作 | `aid-studio` 同名文件 | 改造/P0 |
| `StudioPaneContextMenu` | `components/studio/canvas/StudioPaneContextMenu.tsx` | 画布空白菜单 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioCanvasShortcutSheet` | `components/studio/canvas/StudioCanvasShortcutSheet.tsx` | 快捷键说明 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioCanvasEmptyGuide` | `components/studio/canvas/StudioCanvasEmptyGuide.tsx` | 空态模板与 Agent 入口 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioMaterialLibraryModal` | `components/studio/canvas/StudioMaterialLibraryModal.tsx` | 素材库弹窗 | `aid-studio` 同名文件 | 改造/P1 |
| `StudioTextEditingToolbar` | `components/studio/canvas/StudioTextEditingToolbar.tsx` | 文本编辑工具条 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioCanvasDropdownMenu` / `StudioCanvasPopover` / `StudioCanvasTooltip` | `components/studio/canvas/` | 基础下拉、浮层、提示 | `aid-studio` 同名文件 | 采用/P0 |

### 2.6 连线与选择

| 目标组件 | 目标路径 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- | --- |
| `StudioEnergyEdge` | `components/studio/canvas/StudioEnergyEdge.tsx` | 唯一可见边渲染器 | `aid-studio` 同名文件 | 改造/P0 |
| `StudioPendingConnectionLine` | `components/studio/canvas/StudioPendingConnectionLine.tsx` | 拖拽中的临时连线 | `aid-studio` 同名文件 | 采用/P0 |
| `StudioSelectionConnection` | `components/studio/canvas/StudioSelectionConnection.tsx` | 框选批量连线 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioEdgeAnimationProvider` | `components/studio/canvas/StudioEdgeAnimationLayer.tsx` | 视口感知的边动画运行时与 context；不注册第二套边渲染器 | `aid-studio` `StudioEdgeAnimationLayer.tsx` | 延期/P2 |
| `ConnectionPolicy` | `utils/studio/studioConnectionPolicy.ts` | 源/目标类型、环路、删除依赖校验 | `aid-studio` library link 与 graph utilities | 新增/P0 |

### 2.7 历史、保存与兼容

| 目标组件 | 目标路径 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- | --- |
| `CanvasHistory` | `stores/studioUi.ts` 的历史 slice | 撤销/重做、事务分组、逆操作批次 | `aid-studio` `stores/studioUi` | 改造/P0 |
| `SaveStatus` | `components/studio/shell/SaveStatus.tsx` | 脏数据、保存中、已保存、冲突、离线、重试 | `aid-studio` save state | 新增/P0 |
| `StudioCanvasLodLayer` | `components/studio/canvas/StudioCanvasLodLayer.tsx` | 大图降级层 | `aid-studio` 同名文件 | 延期/P2 |
| `StudioZoneNode` | 不进入首批注册表 | zone 元数据可选展示 | `aid-studio` `StudioZoneNode.tsx` | 不采用运行时/P2 |

## 3. 节点 Composer 与生成控件

| 目标组件 | 目标路径 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- | --- |
| `StudioNodeComposer` | `components/studio/composer/StudioNodeComposer.tsx` | Prompt、参考、模型、参数、报价、提交、取消 | `aid-studio` `studio/composer/` | 改造/P0 |
| `StudioComposerPromptEditor` | `components/studio/composer/StudioComposerPromptEditor.tsx` | 富 Prompt、mention、粘贴、键盘提交 | `aid-studio` `StudioComposerPromptEditor.tsx` | 采用/P0 |
| `StudioModelPicker` | `components/studio/composer/StudioModelPicker.tsx` | 模型、能力、成本、健康、最近选择 | `aid-studio` model picker | 采用/P0 |
| `StudioParamsPopover` / `StudioComposerAdvancedSettings` | `components/studio/composer/` | 比例、时长、分辨率、质量、数量、seed 与高级参数 | `aid-studio` `StudioParamsPopover.tsx`、`StudioComposerAdvancedSettings.tsx` | 采用/P0 |
| `StudioComposerAttachmentStrip` / `StudioComposerReferenceCards` | `components/studio/composer/` | 画布节点、资产、上传参考与校验 | `aid-studio` 同名文件 | 改造/P1 |
| `StudioComposerUploadButton` | `components/studio/composer/StudioComposerUploadButton.tsx` | 拖拽、粘贴、文件选择、进度、MIME/大小校验 | `aid-studio` 同名文件 | 采用/P0 |
| `StudioImageCropUpload` | `components/studio/composer/image/StudioImageCropUpload.tsx` | 图片上传前裁剪、比例、旋转与结果校验；封装 `antd-img-crop`，复用现有上传链 | Right-Hand 新增；`antd-img-crop` | 新增/P1 |
| `StudioCreditSendButton` | `components/studio/composer/StudioCreditSendButton.tsx` | 报价、禁用原因、排队、提交、取消、失败恢复 | `aid-studio` 同名文件 | 改造/P0 |
| `StudioImageActionPanel` | `components/studio/composer/image/` | 裁剪、扩图、擦除、重绘、HD、宫格 | `aid-studio` image panels | 延期/P2 |
| `StudioVideoActionPanel` | `components/studio/composer/video/` | HD、深度、裁切、去字幕、主体编辑 | `aid-studio` video panels | 延期/P2 |
| `StudioAudioActionPanel` | `components/studio/composer/audio/` | 裁剪、变速、配音、源分离 | `aid-studio` audio panels | 延期/P2 |

## 4. Agent 组件

### 4.1 会话与入口

| 目标组件 | 目标路径 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- | --- |
| `AssistantSessionRuntime` | `stores/assistantSession.ts` | 会话快照、命令、事件、恢复、能力、写入所有权 | `aid-studio` `AssistantSessionStore` | 改造/P0 |
| `AssistantEntryPanel` | `components/assistant/AssistantEntryPanel.tsx` | 桌面/移动入口、历史会话 | `aid-studio` 同名文件 | 采用/P0 |
| `AssistantSessionPanel` | `components/assistant/AssistantSessionPanel.tsx` | 会话主面板：消息、输入、附件、模型、预算、队列、错误 | `aid-studio` 同名文件 | 改造/P0 |
| `StudioCanvasAssistantPanel` | `components/studio/shell/StudioCanvasAssistantPanel.tsx` | 画布助手：会话、技能、确认、采纳适配 | `aid-studio` 同名文件 | 改造/P0 |
| `StudioCanvasConversationPanel` | `components/studio/shell/StudioCanvasConversationPanel.tsx` | 画布会话布局壳 | `aid-studio` 同名文件 | 采用/P0 |
| `StudioFreeAgentPanel` | `components/studio/shell/StudioFreeAgentPanel.tsx` | 自由画布 Agent 停靠/悬浮/钉住 | `aid-studio` 同名文件 | 采用/P0 |
| `AgentConversationPanel` | `components/common/agent-conversation/AgentConversationPanel.tsx` | 通用会话面板 | `aid-studio` 同名文件 | 采用/P0 |
| `AgentConversationViewport` | `components/common/agent-conversation/AgentConversationViewport.tsx` | 消息视口、滚动、加载更多 | `aid-studio` 同名文件 | 采用/P0 |

### 4.2 对话与交互

| 目标组件 | 目标路径 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- | --- |
| `AssistantConversationTimeline` | `components/assistant/AssistantConversationTimeline.tsx` | 消息、引用、工具卡、媒体结果组、定位 | `aid-studio` 同名文件 | 改造/P0 |
| `AssistantRunActivity` | `components/assistant/AssistantRunActivity.tsx` | 安全活动流 | `aid-studio` 同名文件 | 采用/P1 |
| `AssistantStepHistory` | `components/assistant/AssistantStepHistory.tsx` | 步骤、尝试、任务、错误、产物引用 | `aid-studio` 同名文件 | 采用/P1 |
| `AgentThinkingPreview` | `components/common/agent-conversation/AgentThinkingPreview.tsx` | 公开推理摘要 | `aid-studio` 同名文件 | 采用/P1 |
| `AgentPausedRuntimeNotice` | `components/common/agent-conversation/AgentPausedRuntimeNotice.tsx` | 暂停提示 | `aid-studio` 同名文件 | 采用/P1 |
| `AssistantQuestionDeck` | `components/assistant/AssistantQuestionDeck.tsx` | 问题卡组、草稿、冲突、提交/挂起 | `aid-studio` 同名文件 | 改造/P1 |
| `AssistantConfirmationSection` | `components/assistant/AssistantConfirmationSection.tsx` | 通用确认区 | `aid-studio` 同名文件 | 改造/P0 |
| `AssistantApprovalCard` | `components/assistant/AssistantApprovalCard.tsx` | 计划/操作审批、预算模式、过期 | `aid-studio` 同名文件 | 改造/P0 |
| `AssistantRunBudgetEditor` | `components/assistant/AssistantRunBudgetEditor.tsx` | 预算上限、TTL、续期、耗尽 | `aid-studio` 同名文件 | 改造/P0 |
| `AssistantEffectAction` | `components/assistant/AssistantEffectAction.tsx` | 定位服务端 effect | `aid-studio` 同名文件 | 改造/P1 |
| `AssistantExecutionPanel` | `components/assistant/AssistantExecutionPanel.tsx` | 暂停、恢复、停止、重试、恢复提示 | `aid-studio` 同名文件 | 采用/P1 |

### 4.3 产物、来源与记忆

| 目标组件 | 目标路径 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- | --- |
| `AssistantArtifactsPanel` | `components/assistant/AssistantArtifactsPanel.tsx` | 按 Run 聚合的不可变产物 | `aid-studio` 同名文件 | 改造/P1 |
| `AssistantArtifactReader` | `components/assistant/AssistantArtifactReader.tsx` | 分块正文、媒体、来源覆盖 | `aid-studio` 同名文件 | 采用/P1 |
| `AssistantArtifactAdoption` | `components/assistant/AssistantArtifactAdoption.tsx` | `FINALIZED`、完整读取、CAS、幂等、完整回执；V1 仅采纳已保存自由画布 `text` 节点 | `aid-studio` 同名文件 | 改造/P1 |
| `AssistantSourcesPanel` | `components/assistant/AssistantSourcesPanel.tsx` | 来源列表与覆盖 | `aid-studio` 同名文件 | 采用/P2 |
| `AssistantSourceImportPanel` | `components/assistant/AssistantSourceImportPanel.tsx` | 文档导入、解析、版本化 | `aid-studio` 同名文件 | 延期/P2 |
| `AssistantMediaResultGroup` | `components/assistant/AssistantMediaResultGroup.tsx` | 媒体结果分组 | `aid-studio` timeline 内部组件 | 采用/P1 |
| `MemorySettingsPane` | `components/settings/MemorySettingsPane.tsx` | `off/review/auto`、文档、修订、撤销、导出 | `open-ai-canvas` `pages/settings/agent-memory-pane.tsx` | 改造/P1 |
| `MemoryRevisionList` | `components/settings/MemoryRevisionList.tsx` | 修订列表、变更对比、批准/拒绝/撤销 | `open-ai-canvas` memory revision UX | 改造/P1 |
| `AgentMemoryUpdateCard` | `components/assistant/AgentMemoryUpdateCard.tsx` | Agent 事件驱动的事件卡，不复制设置页状态 | `open-ai-canvas` cloud-agent memory cards | 改造/P1 |
| `MCPManager` | `components/mcp/MCPManager.tsx` | MCP 连接、模板、健康、工具发现 | `open-ai-canvas` `mcp/mcp-manager.tsx` | 改造/P2 |
| `MCPConnectionEditor` | `components/mcp/MCPConnectionEditor.tsx` | 连接参数、secret 引用、allowlist | `open-ai-canvas` `mcp/mcp-connection-editor.tsx` | 改造/P2 |

### 4.4 消息基础组件

`AssistantMarkdown`、`AssistantCodeBlock`、`AssistantToolCard`、`AssistantWorkingIndicator` 等消息基础组件从 `aid-studio` 的 assistant/conversation 组件抽取，目标放在 `components/assistant/message/`。气泡、输入等展示 primitive 使用 `@ant-design/x`，但会话、命令、审批、预算和产物状态仍只由 `AssistantSessionRuntime` 持有。消息组件只负责安全渲染，Markdown 必须经过受限渲染器，禁止任意 HTML。

## 5. 流程编排组件

### 5.1 运行时与外壳

| 目标组件 | 目标路径 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- | --- |
| `StudioFlowRuntimeProvider` | `components/studio/flow/StudioFlowRuntimeProvider.tsx` | 项目/分集加载、状态注水、图对账、编辑器事件、弹窗宿主 | `aid-studio` 同名文件 | 改造/P1 |
| `StudioFlowRuntimeScopeBoundary` | `components/studio/flow/StudioFlowRuntimeScopeBoundary.tsx` | 运行时错误隔离 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioFlowPublishExportProvider` | `components/studio/flow/StudioFlowPublishExportProvider.tsx` | 发布/导出状态 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioFlowEditorDrawer` | `components/studio/flow/StudioFlowEditorDrawer.tsx` | 七步编辑器抽屉 | `aid-studio` 同名文件 | 改造/P1 |
| `StudioFlowDeliveryMenu` | `components/studio/flow/StudioFlowDeliveryMenu.tsx` | 交付菜单 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioFlowDeliveryPanel` | `components/studio/flow/agent/StudioFlowDeliveryPanel.tsx` | 完成/失败/任务/成片摘要 | `aid-studio` 同名文件 | 采用/P1 |

### 5.2 流程 UI 与 Composer

| 目标组件 | 目标路径 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- | --- |
| `StudioFlowPipelinePanel` | `components/studio/flow/agent/StudioFlowPipelinePanel.tsx` | 从权威流程/任务状态派生阶段、下一步、阻塞、重试 | `aid-studio` 同名文件 | 改造/P1 |
| `StudioFlowAutoPipelineBanner` | `components/studio/flow/agent/StudioFlowAutoPipelineBanner.tsx` | 自动推进、暂停、恢复、失败、checkpoint | `aid-studio` 同名文件 | 改造/P2 |
| `StudioFlowSetupSummary` | `components/studio/flow/agent/StudioFlowSetupSummary.tsx` | 配置摘要与缺失输入 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioFlowAgentContextCard` | `components/studio/flow/agent/StudioFlowAgentContextCard.tsx` | Agent 当前实体与 revision | `aid-studio` 同名文件 | 采用/P1 |
| `StudioFlowComposerRouter` | `components/studio/flow/composer/StudioFlowComposerRouter.tsx` | 按绑定路由 Composer | `aid-studio` 同名文件 | 改造/P1 |
| `StudioFlowStepComposer` | `components/studio/flow/composer/StudioFlowStepComposer.tsx` | 步骤通用表单壳 | `aid-studio` 同名文件 | 改造/P1 |
| `StudioFlowGlobalSettingComposer` | `components/studio/flow/composer/` | 项目配置 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioFlowStoryScriptComposer` | `components/studio/flow/composer/` | 剧本 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioFlowRpsAssetComposer` | `components/studio/flow/composer/` | 角色/场景/道具 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioFlowStoryboardComposer` | `components/studio/flow/composer/` | 分镜脚本 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioFlowStoryboardVideoComposer` | `components/studio/flow/composer/` | 分镜视频 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioFlowDubbingComposer` | `components/studio/flow/composer/` | 配音 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioFlowPreviewComposer` | `components/studio/flow/composer/` | 成品预览 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioFlowModalHost` | `components/studio/flow/composer/StudioFlowModalHost.tsx` | 流程弹窗宿主 | `aid-studio` 同名文件 | 采用/P1 |

### 5.3 路由式 CreateFlow

| 目标组件 | 目标路径 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- | --- |
| `CreateFlowShell` | `components/create/CreateFlowShell.tsx` | 侧栏、步骤条、工具栏、加载、未保存保护、发布导出上下文 | `aid-studio` 同名文件 | 改造/P1 |
| `CreateFlowStepStrip` | `components/create/create-flow-shell/CreateFlowStepStrip.tsx` | 七步步骤条 | `aid-studio` 同名文件 | 采用/P1 |
| `CreateFlowToolbar` | `components/create/create-flow-shell/CreateFlowToolbar.tsx` | 流程工具栏 | `aid-studio` 同名文件 | 采用/P1 |
| `CreateFlowShellOverlays` | `components/create/create-flow-shell/CreateFlowShellOverlays.tsx` | 流程弹窗/浮层 | `aid-studio` 同名文件 | 采用/P1 |
| `CreateFlowSkeleton` / `CreateFlowStepLoading` | `components/create/create-flow-shell/` | 骨架与步骤加载 | `aid-studio` 同名文件 | 采用/P1 |

### 5.4 七步页面

| 步骤 | 目标页面/组件 | 参考 |
| --- | --- | --- |
| `global-setting` | `src/modules/create/global-setting` + `steps/GlobalSetting` | `aid-studio` 同名页面 |
| `story-script` | `src/modules/create/story-script` + `steps/StoryScript` | `aid-studio` 同名页面 |
| `scene-character` | `src/modules/create/scene-character` + `steps/SceneCharacterProp` | `aid-studio` 同名页面 |
| `storyboard-script` | `src/modules/create/storyboard-script` + `steps/StoryboardScript` | `aid-studio` 同名页面 |
| `storyboard-video` | `src/modules/create/storyboard-video` + `steps/StoryboardVideo` | `aid-studio` 同名页面 |
| `dubbing` | `src/modules/create/dubbing` + `steps/Dubbing` | `aid-studio` 同名页面 |
| `preview` | `src/modules/create/preview` + `steps/VideoPreview` | `aid-studio` 同名页面 |

## 6. 任务与资产组件

| 目标组件 | 目标路径 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- | --- |
| `ActiveTaskPanel` | `components/task/ActiveTaskPanel.tsx` | 当前工作区任务、进度、目标 | `aid-studio` task list；`open-ai-canvas` active task panel | 改造/P0 |
| `TaskCenter` | `components/task/TaskCenter.tsx` | 跨项目任务列表、状态/类型/项目筛选、列表与网格切换、分页 | `open-ai-canvas` `pages/tasks/index.tsx` | 改造/P1 |
| `TaskCreateDialog` | `components/task/TaskCreateDialog.tsx` | 从 Composer/Agent 接收已确认报价并创建任务 | Right-Hand 新增 | 新增/P1 |
| `TaskStatusFilterBar` | `components/task/TaskStatusFilterBar.tsx` | 任务统计、状态筛选、活动任务入口 | `open-ai-canvas` `task-status-filter.tsx` | 采用/P1 |
| `TaskGroupHeader` | `components/task/TaskGroupHeader.tsx` | 按画布/项目分组、组内失败重试 | `open-ai-canvas` `task-group-header.tsx` | 采用/P1 |
| `TaskDetailModal` | `components/task/TaskDetailModal.tsx` | 结果、提示词、日志、参数、模型、成本、关联 ID | `open-ai-canvas` `pages/tasks/task-detail-modal.tsx` | 改造/P1 |
| `TaskLogViewer` | `components/task/TaskLogViewer.tsx` | 日志分页、级别筛选、脱敏与复制 | `open-ai-canvas` task log API | 新增/P1 |
| `TaskDiagnosticsAction` | `components/task/TaskDiagnosticsAction.tsx` | 任务级诊断导出入口；后端未就绪时禁用 | `open-ai-canvas` `task-detail-modal.tsx` | 新增/P2 |
| `TaskSupportPanel` | `components/task/TaskSupportPanel.tsx` | 深度请求/模型/资产/结算关联 | `open-ai-canvas` task/log UX | 新增/P2 |
| `AssetLibrary` | `components/assets/AssetLibrary.tsx` | 搜索、文件夹、标签、分页、归档/回收站、模板与存储统计；团队发布不在当前匿名前端范围 | `open-ai-canvas` `pages/assets/index.tsx` | 改造/P1 |
| `AssetFilterGroup` | `components/assets/AssetFilterGroup.tsx` | 类型、分类、项目、存储状态筛选 | `open-ai-canvas` `asset-library-panels.tsx` | 改造/P1 |
| `AssetCard` | `components/assets/AssetCard.tsx` | 预览、选择、下载、重命名、删除与版本入口 | `open-ai-canvas` `asset-library-cards.tsx` | 改造/P1 |
| `AssetDrawer` | `components/assets/AssetDrawer.tsx` | 资产详情、来源、引用、标签与保留期 | `open-ai-canvas` `asset-library-panels.tsx` | 改造/P1 |
| `AssetStorageUsage` | `components/assets/AssetStorageUsage.tsx` | 存储用量、配额与清理入口 | `open-ai-canvas` `asset-storage-usage.tsx` | 改造/P1 |
| `AssetPicker` | `components/assets/AssetPicker.tsx` | 选择资产或插入画布 | `aid-studio` material library；`open-ai-canvas` picker | 改造/P1 |
| `AssetUpload` | `components/assets/AssetUpload.tsx` | 批量上传、MIME/大小校验、进度、去重、重试 | `open-ai-canvas` `asset-batch-upload-modal.tsx`；`aid-studio` upload paths | 改造/P0 |
| `ProjectAssetDrawer` | `components/assets/ProjectAssetDrawer.tsx` | 项目资源与生成结果 | `aid-studio` project assets | 采用/P1 |
| `MediaViewer` | `components/media/MediaViewer.tsx` | 图片/视频/音频查看与对比 | `aid-studio` media previews | 采用/P1 |
| `AssetVersionHistory` | `components/assets/AssetVersionHistory.tsx` | 不可变版本、`primaryVersionId`、恢复与复制 | `open-ai-canvas` asset version services | 新增/P2 |
| `CharacterReference` | `components/assets/CharacterReference.tsx` | 画布/资产适配器：角色身份、服装、声音与参考，不并入通用资产版本 | `open-ai-canvas` `canvas-character-reference-node.tsx`、`lib/canvas/canvas-character-reference.ts` | 新增/P2 |
| `AssetPackageTransfer` | `components/assets/AssetPackageTransfer.tsx` | 仅资产包的导入导出、清单、checksum 与路径重写 | `open-ai-canvas` `pages/assets/asset-transfer.ts` | 新增/P2 |
| `CanvasProjectTransfer` | `components/studio/canvas/CanvasProjectTransfer.tsx` | 画布/项目便携包，依赖画布快照、租约和资源清单 | `open-ai-canvas` `canvas-transfer-dialogs.tsx`、`services/canvas-transfer.ts` | 新增/P2 |

### 6.1 设置、记忆与诊断

| 目标组件 | 目标路径 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- | --- |
| `DiagnosticsPanel` | `components/settings/DiagnosticsPanel.tsx` | 时间窗、任务/项目 scope、预览、脱敏导出 | `open-ai-canvas` `pages/settings/diagnostics-panel.tsx` | 改造/P2 |
| `DiagnosticsBundlePreview` | `components/settings/DiagnosticsBundlePreview.tsx` | 导出前的最小化内容预览与范围提示 | `open-ai-canvas` diagnostics API | 新增/P2 |

## 7. 模型与运营组件

以下管理组件不属于当前匿名前端。`ModelCatalog` 是面向用户的能力目录；`ChannelAdmin`、`ProtocolCatalog`、`PluginAdmin` 等只在未来具备可信管理边界时进入独立 P2 管理端，当前不提供登录、凭证编辑或角色门禁。

| 目标组件 | 目标路径 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- | --- |
| `ModelCatalog` | `components/models/ModelCatalog.tsx` | 可见模型、能力、价格档、健康、可用性 | `aid-studio` model catalog；`open-ai-canvas` model browser | 改造/P0 |
| `ModelCapabilityEditor` | `components/admin/ModelCapabilityEditor.tsx` | 能力 schema、默认值、限制、校验 | `open-ai-canvas` `components/model-capability-editor.tsx` | 改造/P2 |
| `ProtocolCatalog` | `components/admin/ProtocolCatalog.tsx` | 不可变协议版本、发布历史与兼容性 | `open-ai-canvas` `pages/admin/request-protocols/` | 改造/P2 |
| `ChannelAdmin` | `components/admin/ChannelAdmin.tsx` | 渠道组、凭证引用、模型、路由、可用性；不进入当前匿名前端 | `open-ai-canvas` `pages/admin/channels/` | 改造/P2 |
| `ProviderCatalogWizard` | `components/admin/ProviderCatalogWizard.tsx` | 服务商发现、验证与安装向导 | `open-ai-canvas` `provider-catalog-wizard.tsx` | 采用/P2 |
| `PluginAdmin` | `components/admin/PluginAdmin.tsx` | 插件上传、可用性、安装与卸载；V1 默认不开放第三方插件 | `open-ai-canvas` `pages/admin/plugins/` | 延期/P2 |
| `PricingAndHealth` | `components/admin/PricingAndHealth.tsx` | 价格档、成本预览、健康、连接测试 | `open-ai-canvas` channel operations | 改造/P2 |
| `AdminShell` | `components/admin/AdminShell.tsx` | 运营导航与审计操作；当前匿名本地模式不提供用户角色门禁 | `open-ai-canvas` admin shell | 改造/P2 |
| `AuditAndRequestLogs` | `components/admin/AuditAndRequestLogs.tsx` | 审计轨迹、请求/任务/模型关联 | `open-ai-canvas` logs | 改造/P2 |

## 8. 共享基础

| 组件/模块 | 路径 | 职责 |
| --- | --- | --- |
| `StudioCanvasTooltip` / `StudioCanvasPopover` / `StudioCanvasDropdownMenu` | `components/studio/canvas/` | 画布基础浮层，优先基于 Ant Design |
| `composer-send` | `components/common/composer-send/` | 发送/停止/排队按钮 |
| `aspect-ratio-picker` | `components/common/aspect-ratio-picker/` | 宽高比选择 |
| `skill-picker` | `components/common/skill-picker/` | Agent 技能选择 |
| `liquid-orb` | `components/common/liquid-orb/` | Agent 空态视觉 |
| `AgentConversation` 基础消息组件 | `components/assistant/message/` | Markdown、代码块、工具卡、媒体结果 |
| 语义 token | `styles/tokens/` | 颜色、间距、圆角、阴影、字体、动效、z-index |
| `antd-style` 主题适配 | `styles/theme/antdStyle.ts` | `createStyles`、`ThemeProvider` 与 Ant Design token 的桥接；不另建 token 体系 |

只抽取有第二个使用方的 primitive。不要整仓复制 `aid-studio` 约六十个 Studio CSS 文件；先提取 token 和画布、节点、分组必需样式。

## 9. 扩展依赖的组件落点

以下依赖已确认需要。它们可以按阶段启用并懒加载，但必须有明确落点，不能只出现在 `package.json`。

| 依赖 | 目标组件/模块 | 落点与边界 | 阶段 |
| --- | --- | --- | --- |
| `antd-style` | `AppThemeProvider` / `styles/theme/antdStyle.ts` | 在 `src/app.tsx` 的 `rootContainer` 中接入 Ant Design `ConfigProvider`；只消费同一套语义 token，不建立第二套样式体系 | P0 |
| `antd-img-crop` | `StudioImageCropUpload` | `components/studio/composer/image/` 的上传前裁剪；结果仍走 `AssetUpload`/Composer 上传链，不承担节点内扩图、蒙版或重绘 | P1 |
| `pixi.js`、`pixi-live2d-display` | `Live2DAvatar` | `components/agent/Live2DAvatar.tsx` + `services/live2dLoader.ts`；用于 Agent 头像或后台预览，不作为画布引擎 | P2 |
| `@ant-design/x` | `AssistantMessagePrimitives` | `components/assistant/message/` 的气泡、输入和附件展示；不得持有会话、审批、预算或产物状态 | P0 |
| `gsap` | `useGSAP` / `useMotion` | 统一封装 GSAP 加载、scope、清理和减少动效；Chrome、浮层和引导使用，简单状态仍用 CSS | P1 |
| `three`、`@react-three/fiber`、`@react-three/drei` | `DirectorNodeEntry` / `PrevizViewport` | `components/studio/director/` 的 3D 预演，路由级懒加载 | P2 |
| `mediabunny`、`@webav/av-canvas`、`@webav/av-cliper`、`@webav/av-recorder` | `StudioSmartEditNode` / `MediaCompositor` | 浏览器端媒体合成、裁剪和录制；只服务媒体工作台 | P2 |
| `@imgly/background-removal` | `BackgroundRemovalAction` | `components/studio/composer/image/` 的抠图动作，模型资源显式版本化 | P2 |
| `@mediapipe/tasks-vision` | `VisionTaskOverlay` | `components/studio/canvas/vision/` 的人脸/姿态结果叠加，必须校验模型许可 | P2 |
| `sortablejs`、`react-sortablejs` | `SortableList` | `components/common/sortable-list/`；流程步骤、分镜条目和资产列表排序 | P1 |
| `masonic` | `VirtualizedAssetGrid` | `components/assets/VirtualizedAssetGrid.tsx`；资产库与画廊虚拟化 | P1 |
| `pako`、`qrcode` | `AssetPackageTransfer` / `CanvasProjectTransfer` | 资产包与画布项目包分开压缩、校验 checksum 和路径；分享码只处理非敏感 manifest | P2 |

`Live2DAvatar`、`VisionTaskOverlay` 和 `MediaCompositor` 均不得进入 P0/P1 依赖闭包，也不得成为画布渲染层或第二套状态源。

## 10. 组件契约与验收

组件就绪必须满足：

- 边界、输入、输出、失败态和数据 scope 已记录。
- loading、空、错误、取消、过期、离线状态在适用时可见。
- 键盘与焦点行为明确；对话框关闭后焦点返回触发控件。
- 画布修改不直写 store，统一走命名图操作与幂等批次。
- Agent 组件不构造或编辑报价、预算、权限和采纳结果。
- 流程组件不把缺失数据渲染成删除或空的成功状态。
- 服务端契约有版本，或明确标记为仅本地。
- 没有为同一关注点引入第二套组件实现。

## 11. 延期与排除

- `StudioZoneNode` 不进入首批运行时；`zoneId` 只保留为元数据。
- `director`、`smart_edit`、`frame_breakdown`、九宫格、图层拆分、触摸编辑、表情、多角度、打光：P2。
- 图片/视频/音频高级编辑面板：P2。
- tldraw、Excalidraw、LeaferJS、3D world engine：不进入核心；Pixi/Live2D 只用于 Live2D 头像层，不作为画布引擎。
- 支付、充值、推荐、电商、案例广场、公开画廊、流量分析：不进入 V1。
- 第二套 Agent 会话、第二套流程引擎、第二套基础组件库：禁止。
