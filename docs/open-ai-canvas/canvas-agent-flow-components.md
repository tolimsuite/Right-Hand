# open-ai-canvas：画布 / Agent / 流程编排组件清单

> 来源：`/Users/byte/Downloads/open-ai-canvas-main/web/src/components`
> 技术底座：Vite + React 19 + Ant Design 6 + Zustand + `leafer-ui` + `tldraw` + `@excalidraw/excalidraw` + React Three Fiber + Pixi/Live2D
> 范围：画布、Agent、流程编排三个域；`components` 共 338 个 TSX，其中 `canvas/` 占 188 个。
> 配套：`canvas-files.md`（`components/canvas` 逐文件）、`components-inventory.md`（全量逐组件）。

## 0. 结论速览

- **画布引擎是自研 DOM 画布，不是 React Flow**：`canvas-viewport.tsx` 负责平移/缩放/框选，节点是绝对定位的 DOM（`canvas-node.tsx`），连线/选框/参考线由 **LeaferJS** 图形层（`canvas-leafer-graphics-layer.tsx`）绘制。
- **节点体系 = 13 种内置节点 + 插件节点**：图片、文本、绘图、分镜脚本、技能、生成配置、视频、音频、画框、全景、调色、媒体转换、批量创作表（`CanvasNodeType`）。
- **Agent 是云端 Agent**：`canvas-cloud-agent-*` 一整套面板/输入区/事件/发件箱/记忆/连接器，配合 `lib/canvas/agent-canvas-*` 的补丁、快照、撤销与操作契约；Live2D 头像由 Pixi 渲染。
- **流程编排有两条线**：① **短剧流水线**（`canvas-short-drama.ts` + `canvas-short-drama-entry.tsx`，5 步）；② **工作流构建器**（`lib/canvas/canvas-workflow-builder.ts`，10 种工作流节点，支持普通模型与 RunningHub）；云端的 `plan` 消息驱动 Agent 逐步执行。
- 画布还内置 **tldraw / Excalidraw** 绘图编辑器、**3D 预演（previs）工作台**、多人协作层、任务中心与历史面板。

| 域 | 主要目录 | TSX | 关键文件 |
| --- | --- | --- | --- |
| 画布 | `components/canvas/`（含 `nodes/`、`previs/`、`toolbars/`、`art-critique/`） | 188 | `canvas-viewport.tsx`、`canvas-node.tsx`、`canvas-leafer-graphics-layer.tsx` |
| Agent | `components/canvas/canvas-cloud-agent-*`、`canvas-agent-*`、`components/ai/`、`components/conversation/`、`components/mcp/` | ~35 | `canvas-cloud-agent-panel.tsx`、`canvas-cloud-agent-composer.tsx` |
| 流程编排 | `canvas-short-drama-entry.tsx`、`canvas-batch-table-node.tsx`、`lib/canvas/canvas-workflow*`、`lib/canvas/cloud-agent-plan.ts` | ~15 | `canvas-short-drama-entry.tsx`、`lib/canvas/canvas-workflow-builder.ts` |

## 1. 画布域

### 1.1 引擎与视口

| 文件 | 作用 |
| --- | --- |
| `canvas/canvas-viewport.tsx` | 视口容器：滚轮/触控板/双指缩放、抓手下平移、框选、拖放、右键、缩放边界 |
| `canvas/canvas-leafer-graphics-layer.tsx` | LeaferJS 图形层：连线、选择框、参考线、拖拽预览（underlay/overlay 双画布） |
| `canvas/canvas-connections.tsx` | 节点连线渲染与命中检测 |
| `canvas/canvas-connection-drafts.tsx` | 连线草稿（拖拽中的临时边） |
| `canvas/canvas-mini-map.tsx` | 小地图 |
| `canvas/canvas-zoom-controls.tsx` / `canvas-zoom-readout.tsx` | 缩放控制与百分比读数 |
| `canvas/canvas-overlay-layer.tsx` | 画布浮层 Portal 层 |
| `canvas/canvas-collaboration-layer.tsx` | 多人协作光标/选区 |
| `canvas/canvas-focus-mode-bar.tsx` | 专注模式栏 |
| `canvas/read-only-canvas-stage.tsx` | 只读分享画布舞台 |
| `canvas/canvas-appearance-controls.tsx` | 画布外观（背景/网格/主题） |
| `canvas/canvas-subtitle-overlay.tsx` / `canvas-subtitle-text.tsx` | 画布字幕叠加 |

相关逻辑（`lib/canvas/`）：`canvas-viewport.ts`、`canvas-leafer-viewport.ts`、`canvas-live-viewport.ts`、`canvas-wheel*.ts`、`canvas-selection.ts`、`canvas-spatial-index.ts`、`canvas-node-lod.ts`、`canvas-render-budget.ts`、`canvas-connection-policy.ts`、`canvas-connection-hit.ts`；状态在 `stores/canvas/*`。

### 1.2 节点体系

**13 种内置节点（`CanvasNodeType`）**

| 类型 | 标签 | 说明（`lib/canvas/node-registry`） |
| --- | --- | --- |
| `image` | 图片 | 图片生成/编辑结果 |
| `text` | 文本 | 文本内容节点 |
| `drawing` | 绘图 | tldraw / Excalidraw 绘图 |
| `script` | 分镜脚本 | 剧本/分镜脚本编辑 |
| `skill` | 技能 | 技能节点 |
| `config` | 生成配置 | 模型/参数配置 |
| `video` | 视频 | 视频生成/处理结果 |
| `audio` | 音频 | 音频生成/处理结果 |
| `frame` | 画框 | 画框/帧容器 |
| `panorama` | 全景 | 全景图/全景查看 |
| `colorgrade` | 调色 | 调色节点 |
| `media-conversion` | 转换 | 媒体格式转换 |
| `batch-table` | 批量创作表 | 批量参数行/批量生成 |

**节点渲染与工具**

| 文件 | 作用 |
| --- | --- |
| `canvas/canvas-node.tsx` | 节点外壳：拖拽、缩放、选中、悬浮工具栏、快捷操作、生成状态 |
| `canvas/canvas-node-content.tsx` / `canvas-node-media-content.tsx` / `canvas-node-status-content.tsx` | 内容/媒体/状态三种内容渲染 |
| `canvas/canvas-node-toolbar.tsx` | 节点悬浮工具条（工具定义来自 `tool-registry/definitions/node-hover-tools.tsx`） |
| `canvas/canvas-node-prompt-panel.tsx` / `canvas-node-prompt-config.ts` / `canvas-node-prompt-references.tsx` / `canvas-node-prompt-resize.tsx` | 节点提示词面板、配置、参考、尺寸 |
| `canvas/canvas-node-action-context.ts` / `canvas-node-graph-context.ts` | 节点动作上下文、上游节点图上下文 |
| `canvas/canvas-node-search-modal.tsx` | 节点搜索 |
| `canvas/canvas-node-*.dialog.tsx` | 节点弹窗族：裁剪、角度、相机、打光、情绪、标注、区域编辑、文本编辑、拆分、放大、图层分解、媒体版本、深度、增强、帧、片段、图像编辑 |
| `canvas/nodes/ai-art-critique-node.tsx` | AI 艺术点评节点 |
| `canvas/nodes/color-grade-node.tsx` | 调色节点 |
| `canvas/nodes/media-conversion-node.tsx` | 媒体转换节点 |
| `canvas/nodes/panorama-node.tsx` | 全景节点 |
| `canvas/canvas-batch-table-node.tsx` | 批量创作表节点（多行参数、批量提交） |
| `canvas/canvas-frame-node.tsx` | 画框节点 |
| `canvas/canvas-folder-card.tsx` / `canvas-folder-preview.tsx` | 文件夹卡片与预览 |
| `canvas/canvas-script-node.tsx` / `canvas-script-node-parts.tsx` / `canvas-script-editor.tsx` / `canvas-script-editor-production.tsx` | 剧本节点与编辑器 |
| `canvas/canvas-storyboard-assets-cell.tsx` | 分镜素材单元格 |
| `canvas/canvas-character-reference-node.tsx` | 角色参考节点 |

### 1.3 工具条与工具注册表

工具定义不在组件里，而在 `lib/canvas/tool-registry/definitions/`：

| 定义文件 | 内容 |
| --- | --- |
| `main-toolbar-tools.tsx` | 底部主工具条：框选/抓手、撤销/重做、添加节点、素材库、姿势库、画布外观、删除、清空 |
| `add-node-menu-tools.tsx` | 添加节点菜单：项目画风、文件夹、角色卡、世界引擎（3D）、工作流、上传、素材库、姿势库 |
| `node-hover-tools.tsx` | 节点悬浮工具：旋转、音频分离、详情、删除、重试、截帧、提取音频、生成成片、视频复刻、片段重生成、画质增强、深度视频、保存素材 |
| `selection-toolbar-tools.tsx` | 多选工具条动作 |

组件侧：`canvas/canvas-toolbar.tsx`（FloatingDock 主工具条）、`canvas/canvas-tool-menu.tsx`、`canvas/canvas-tool-popover.tsx`、`canvas/canvas-create-menu.tsx`、`canvas/toolbars/canvas-toolbar-more-menu.tsx`、`canvas/toolbars/toolbar-settings-modal.tsx`。

### 1.4 媒体与生成工具

| 文件 | 作用 |
| --- | --- |
| `canvas/canvas-image-preview.tsx` / `canvas-image-settings-popover.tsx` / `canvas-image-layer-controls.tsx` / `canvas-image-comparison.tsx` / `canvas-image-compare-modal.tsx` | 图片预览、设置、图层、对比 |
| `canvas/canvas-video-preview-play.css` 对应 `canvas-video-*.tsx` | 视频预览、深度、增强、帧、片段、草稿操作、提示词工具、设置浮层 |
| `canvas/canvas-audio-player.tsx` / `canvas-audio-settings-popover.tsx` / `canvas-audio-stem-dialog.tsx` / `canvas-audio-stem-task.tsx` | 音频播放、设置、分轨、分轨任务 |
| `canvas/canvas-media-version-modal.tsx` | 媒体版本切换 |
| `canvas/canvas-image-toolbar-tools.tsx` | 图片工具栏工具组 |
| `canvas/canvas-batch-generation-settings-dialog.tsx` | 批量生成设置 |
| `canvas/canvas-nine-grid-picker.tsx` / `canvas-grid-split-picker.tsx` | 九宫格选择、网格切分 |
| `canvas/canvas-size-picker.tsx` / `canvas-style-picker-modal.tsx` / `canvas-preset-picker.tsx` | 尺寸/风格/预设选择器 |
| `canvas/canvas-reference-picker.tsx` / `canvas-reference-audio-preview.tsx` | 参考选择与参考音频预览 |
| `canvas/canvas-emotion-workspace.tsx` / `canvas-node-emotion-panel.tsx` | 表情工作区与表情面板 |
| `canvas/canvas-panorama-config-modal.tsx` | 全景配置 |
| `canvas/canvas-collage-dialog.tsx` | 拼图 |
| `canvas/canvas-drawing-editor-modal.tsx` / `canvas-drawing-tldraw-editor.tsx` / `canvas-drawing-excalidraw-editor.tsx` | 绘图编辑器（tldraw / Excalidraw） |
| `canvas/canvas-pose-library-modal.tsx` | 姿势库 |

### 1.5 面板、任务、历史、分享

| 文件 | 作用 |
| --- | --- |
| `canvas/canvas-workspace-panel.tsx` | 工作区总面板 |
| `canvas/canvas-workspace-asset-panel.tsx` / `canvas-asset-tray.tsx` / `canvas-asset-tree.tsx` / `canvas-asset-view.tsx` | 素材面板、托盘、树、视图 |
| `canvas/canvas-workspace-history-panel.tsx` / `canvas-history-drawer.tsx` | 历史面板/抽屉 |
| `canvas/canvas-workspace-node-list-panel.tsx` | 节点列表面板 |
| `canvas/canvas-workspace-task-panel.tsx` / `canvas-workspace-task-list-item.tsx` | 任务面板与任务行 |
| `canvas/canvas-workspace-tool-panel.tsx` | 工具面板 |
| `canvas/canvas-active-task-panel.tsx` | 顶栏活跃任务浮层 |
| `canvas/canvas-share-modal.tsx` / `canvas-transfer-dialogs.tsx` | 分享、画布导入导出 |
| `canvas/canvas-project-card.tsx` / `canvas-delete-projects-dialog.tsx` | 项目卡与删除 |
| `canvas/canvas-project-asset-modal.tsx` / `canvas-workspace-personal-asset-preview.tsx` | 项目资产/个人资产预览 |
| `canvas/canvas-file-drop-overlay.tsx` / `canvas-file-upload-content.tsx` / `canvas-upload-modal.tsx` | 文件拖放、上传 |
| `canvas/canvas-context-menu.tsx` / `canvas-anchored-dropdown.tsx` / `canvas-mention-menu.tsx` | 右键菜单、锚定下拉、@ 菜单 |
| `canvas/canvas-node-toolbar.tsx` / `canvas-tool-popover.tsx` / `canvas-settings-popover.tsx` | 节点工具条、工具浮层、设置浮层 |

### 1.6 3D 预演（`canvas/previs/`，21 TSX）

| 文件 | 作用 |
| --- | --- |
| `previs-world-view.tsx` / `previs-world-panel.tsx` / `previs-world-toolbar.tsx` | 3D 世界视图、世界面板、世界工具条 |
| `previs-viewport.tsx` / `previs-viewport-dock.tsx` / `previs-viewport-rig.ts` / `previs-viewport-capture.ts` | 预演视口、停靠、相机架、截图 |
| `previs-canvas-dock.tsx` | 画布内预演 Dock |
| `previs-sequencer.tsx` | 序列器/时间线 |
| `previs-inspectors.tsx` | 检查器 |
| `previs-camera-move-section.tsx` / `previs-path-section.tsx` / `previs-path-menu.tsx` / `previs-point-menu.tsx` / `previs-travel-section.tsx` | 运镜、路径、点位、行进段编辑 |
| `previs-prop-library-panel.tsx` / `previs-prop-view.tsx` / `previs-prop-thumbnails.ts` | 道具库/道具视图/缩略图 |
| `previs-add-dialog.tsx` / `previs-onboarding.tsx` / `previs-mini-viewport.tsx` / `previs-monitor-window.ts` / `previs-view-toolbar.tsx` | 添加对话框、引导、迷你视口、监视窗、视图工具条 |
| `canvas-previs-node-panel.tsx` / `canvas-previs-workbench.tsx` | 节点面板、工作台 |
| `use-previs-actor-thumbnails.ts` / `use-previs-save-coordinator.ts` | 演员缩略图、保存协调 |

3D 相关运行时在 `lib/canvas/previs/`，三套编辑器中预演使用 React Three Fiber。

## 2. Agent 域

### 2.1 云端 Agent 面板

| 文件 | 作用 |
| --- | --- |
| `canvas/canvas-cloud-agent-panel.tsx` | Agent 主面板：会话、运行、页面控制、附件、技能、目标定位 |
| `canvas/canvas-cloud-agent-panel-parts.tsx` | 面板拆分子组件 |
| `canvas/canvas-cloud-agent-composer.tsx` | 输入区：场景胶囊、附件、@ 引用、/ 技能、发送/排队/停止 |
| `canvas/canvas-cloud-agent-chat-ui.tsx` | 消息渲染、计划清单、工具卡、追问 |
| `canvas/canvas-cloud-agent-events.ts` | Agent 事件桥（SSE/事件流） |
| `canvas/canvas-cloud-agent-outbox.ts` | 离线发件箱/重试 |
| `canvas/canvas-cloud-agent-memory-cards.tsx` | 长期记忆卡 |
| `canvas/canvas-cloud-agent-connectors.tsx` | 连接器（MCP 等）面板 |
| `canvas/canvas-cloud-agent-settings.tsx` | Agent 设置 |
| `canvas/canvas-cloud-agent-media-batch-bar.tsx` | 媒体批量操作条 |
| `canvas/canvas-cloud-agent-attachments.ts` | 附件模型与校验 |
| `canvas/canvas-agent-history.tsx` | 历史会话 |
| `canvas/canvas-agent-welcome.tsx` | 欢迎/空态 |
| `canvas/canvas-agent-reply-options.tsx` | 回复选项 |
| `canvas/canvas-agent-skill-library-modal.tsx` | 技能库 |
| `canvas/canvas-agent-image-approval-settings.tsx` / `canvas-agent-video-approval-settings.tsx` | 图片/视频生成审批设置 |
| `canvas/agent-avatar-video.tsx` | Live2D 头像视频（Pixi） |
| `canvas/agent-activity-icons.tsx` | 活动状态图标 |
| `canvas/agent-page-trail.tsx` | 页面轨迹（Agent 操作痕迹） |
| `canvas/use-agent-launcher-position.ts` / `use-agent-panel-dock.ts` / `use-agent-panel-layout.ts` / `use-agent-reasoning-preference.ts` | 启动器定位、面板停靠、布局、推理偏好 |

### 2.2 通用消息与语音

| 目录/文件 | 作用 |
| --- | --- |
| `components/ai/ai-message-markdown.tsx` | Markdown 消息渲染 |
| `components/ai/ai-message-code-block.tsx` | 代码块 |
| `components/ai/generation-tool-card.tsx` | 生成工具卡 |
| `components/ai/generation-phase-steps.tsx` | 生成阶段步骤 |
| `components/ai/message-reasoning.tsx` | 推理过程 |
| `components/ai/working-indicator.tsx` | 运行指示器 |
| `components/conversation/audio-waveform.tsx` | 音频波形 |
| `components/conversation/voice-recording-button.tsx` / `voice-recording-inline.tsx` | 录音按钮/内联录音 |

### 2.3 Agent 画布操作与定位

逻辑在 `lib/canvas/`（组件通过 context/回调消费）：

- `agent-canvas-actions.ts` — 解析工具调用，生成节点级动作（更新/创建/定位）
- `agent-canvas-patch.ts` / `agent-canvas-snapshot.ts` / `agent-canvas-undo.ts` — 画布补丁、快照、撤销
- `agent-canvas-focus.ts` / `canvas-agent-camera-follow.ts` — 聚焦与相机跟随
- `agent-operation-feed.ts` — 操作流
- `agent-context-usage.ts` / `agent-context-budget.ts` — 上下文用量/预算
- `agent-debug-export.ts` — 调试导出
- `cloud-agent-plan.ts` — 每轮计划清单（取最新 plan）
- `lib/agent-page-context.ts` / `lib/agent-page-controls.ts` — 页面级 Agent 上下文与控制

### 2.4 MCP

| 文件 | 作用 |
| --- | --- |
| `components/mcp/mcp-manager.tsx` | MCP 服务管理 |
| `components/mcp/mcp-connection-editor.tsx` | 连接编辑器 |
| `components/mcp/mcp-template-editor.tsx` | 模板编辑器 |
| `components/mcp/mcp-form.ts` | 表单定义 |

## 3. 流程编排域

### 3.1 短剧流水线（画布内引导式流程）

- 逻辑：`lib/canvas/canvas-short-drama.ts` — 定义 5 步：`style → story → storyboard → video → final`，按步骤创建节点与连线，记录进度到 localStorage。
- 组件：`canvas/canvas-short-drama-entry.tsx` — 画布内的流水线入口/进度条/空状态；`canvas/canvas-drama-sidebar.tsx` — 短剧侧栏；`canvas/canvas-drama-adopt-modal.tsx` — 短剧结果采纳。
- 相关：`lib/canvas/drama-canvas-projection.ts`、`chapter-asset-breakdown.ts`、`project-chapter-storyboard.ts`。

### 3.2 工作流构建器

- `lib/canvas/canvas-workflow-builder.ts` — 把工作流定义构建为画布快照，工作流节点种类：
  `text / script / styleboard / story_input / image / video / audio / character_cards / character_three_view / storyboard_video`
- `lib/canvas/canvas-workflow.ts` — 解析工作流渠道：`model | runninghub`（兼容旧节点）
- 组件入口：`canvas-create-menu` 的「工作流」项、`canvas-workflow` 相关工具（`add-node-menu-tools.tsx`）
- 工作流可视化组件（`components/` 根级）：
  - `workflow-graph-editor.tsx` — 工作流节点图编辑器
  - `workflow-field-mapping-editor.tsx` — 节点间字段映射编辑器
  - `workflow-test-workbench.tsx` — 工作流测试工作台

### 3.3 Agent 驱动的编排

- 云端 Agent 每轮输出 `plan` 清单（`cloud-agent-plan.ts`），配合工具调用逐步执行：
  1. 工具调用 → `agent-canvas-actions.ts` 解析为画布动作
  2. `canvas-operation-contract.ts` 的 `CanvasOperation`（add/update/delete node、connect、viewport、run_generation）落到画布
  3. `agent-canvas-patch/snapshot/undo` 保证可回滚
- 页面控制：`agent-page-context.ts` / `agent-page-controls.ts` 允许 Agent 切换页面、填表单、打开任务。

### 3.4 生成任务与批量编排

- `canvas/canvas-batch-table-node.tsx` + `canvas-batch-generation-settings-dialog.tsx` — 批量创作表：多行参数、逐行生成。
- `canvas/canvas-active-task-panel.tsx` / `canvas-workspace-task-panel.tsx` — 任务队列展示与取消。
- `lib/canvas/canvas-generation-submission.ts`、`canvas-generation-task-sync.ts`、`canvas-batch-*.ts`、`storyboard-materializer.ts` — 提交、同步、批量输入快照、分镜物化。
- `lib/canvas/task-ticker.ts` — 任务轮询节拍。

## 4. 组件关系图

```text
CanvasPage
├── CanvasViewport（自研视口：缩放/平移/框选）
│   ├── CanvasLeaferGraphicsLayer（LeaferJS：连线/选框/参考线）
│   ├── CanvasNode × N（DOM 节点 + CanvasNodeToolbar）
│   │   └── CanvasNodeContent / Media / Status
│   ├── CanvasMiniMap / ZoomControls / FocusModeBar
│   └── ReadOnlyCanvasStage（分享态）
├── CanvasToolbar（tool-registry 驱动）
│   └── CanvasCreateMenu / ToolMenu / ToolPopover
├── CanvasCloudAgentPanel（Agent）
│   ├── Composer / ChatUI / Outbox / Memory / Connectors
│   └── AgentActions → CanvasOperation（patch/snapshot/undo）
├── CanvasWorkspacePanel（资产/历史/任务/节点列表）
├── CanvasShortDramaEntry（5 步流水线）
├── CanvasBatchTableNode（批量编排）
└── PrevisWorkbench（3D 预演，R3F）
```

## 5. 与 aid-studio 的关键差异（迁移视角）

| 维度 | open-ai-canvas | aid-studio |
| --- | --- | --- |
| 画布引擎 | 自研 DOM + LeaferJS 图形层 | `@xyflow/react` |
| 节点渲染 | 绝对定位 DOM 节点 | React Flow `nodeTypes` |
| 连线 | LeaferJS Path + 自定义命中 | 自定义 `studioEnergy` 边 |
| Agent | 云端 Agent + 画布补丁/撤销 | Assistant 会话 + 产物采纳 |
| 流程 | 短剧 5 步流水线 + 工作流构建器 + Agent plan | `flowBinding` 节点 + 管线面板 + CreateFlowShell |
| 3D | previs 工作台（R3F） | director 导演台（R3F） |
| 绘图 | tldraw / Excalidraw 内嵌 | 无（Studio 以多媒体节点为主） |

## 6. 最小复用集

| 目标 | 最小文件集 |
| --- | --- |
| 自由画布骨架 | `canvas-viewport`、`canvas-leafer-graphics-layer`、`canvas-connections`、`canvas-node`、`canvas-toolbar`、`lib/canvas/viewport/connection/node-*`、`stores/canvas/*` |
| 节点 + 工具条 | `canvas-node*`、`canvas-node-toolbar`、`lib/canvas/tool-registry/*`、`lib/canvas/node-registry/*` |
| Agent 面板 | `canvas-cloud-agent-*`、`components/ai/*`、`lib/canvas/agent-canvas-*`、`cloud-agent-plan.ts`、`lib/agent-page-*` |
| 流程编排 | `canvas-short-drama*`、`lib/canvas/canvas-short-drama.ts`、`canvas-workflow-builder.ts`、`canvas-operation-contract.ts`、批量表组件 |
| 3D 预演 | `canvas/previs/*` + `lib/canvas/previs/*` |

## 7. 目录索引

```text
components/
├── ai/             # Agent 消息渲染（6）
├── assets/         # 素材库（4）
├── auth/           # 登录注册（16）
├── brand/          # 品牌（1）
├── canvas/         # 画布核心（188 TSX，含 nodes/previs/toolbars/art-critique）
├── conversation/   # 语音录制（3 + index.ts）
├── creation/       # 创作 Agent 卡（1）
├── feedback/       # 反馈（2）
├── layout/         # 应用外壳、工作区、团队、钱包、公告（41）
├── mcp/            # MCP 管理（3 + 表单）
├── payment/        # 支付（3）
├── prompt/         # 提示词编辑器（1）
├── skills/         # 技能浏览/推荐/运行时（4）
└── ui/             # 基础 UI（33，base/product/aceternity）
```
