# Right-Hand `studio/canvas` 文件明细

状态：规划基线。本文描述目标 `src/components/studio/canvas/` 的文件职责、参考来源和上线优先级。目标文件名沿用 `aid-studio` 的 Studio canvas 命名，便于逐文件对照。

Umi Max 约定：源码根为 `src/`，页面在 `src/modules`，路由表在 `config/routes.ts`，运行时入口为 `src/app.tsx`，应用布局为 `src/layouts/index.tsx`，Umi 配置在 `config/config.ts`。本文中未写前缀的 `components/*`、`hooks/*`、`stores/*`、`utils/*`、`types/*` 路径均指 `src/` 下对应目录；`src/.umi/` 是生成物，不手改、不提交。

配套文档：[canvas-agent-flow-components.md](canvas-agent-flow-components.md)、[components-inventory.md](components-inventory.md)、[hooks-and-dependencies.md](hooks-and-dependencies.md)、[package-json.md](package-json.md)。

约定：

- **采用**：保持参考文件职责，按 Right-Hand 契约接线。
- **改造**：保留交互形状，重写状态、服务端契约或安全边界。
- **新增**：参考项目没有直接对应文件。
- **延期**：P2 或明确非目标。
- P0 在 Phase 4 结束前完成；P1 在 Phase 6 结束前完成 V1；P2 在 Phase 7 或之后。

## 1. 画布引擎与入口

| 目标文件 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- |
| `StudioCanvas.tsx` | 唯一 React Flow 实例：节点/边注册、视口、选择、拖拽、连接、右键、快捷键、文件拖放、LOD 挂载、节点 Agent Dock 编排 | `aid-studio` `studio/canvas/StudioCanvas.tsx` | 改造/P0 |
| `StudioCanvasLodLayer.tsx` | 大图降级层；测量后再启用 | `aid-studio` `StudioCanvasLodLayer.tsx` | 采用/P2 |
| `StudioCanvasCollapse.tsx` | 画布折叠/展开状态 | `aid-studio` `StudioCanvasCollapse.tsx` | 采用/P1 |
| `StudioCanvasPopoverContext.ts` | 浮层关闭与层级上下文 | `aid-studio` `StudioCanvasPopoverContext.ts` | 采用/P0 |
| `studioCanvasChromeMotion.ts` | Chrome 出现/隐藏动效 | `aid-studio` 同名文件 | 采用/P2 |

`StudioCanvas` 必须只注册：

- `studioNode → StudioNodeCard`
- `studioGroup → StudioGroupCard`
- `studioEnergy → StudioEnergyEdge`

不注册 zone 节点。`zoneId` 仅作为布局/流程元数据。

## 2. 节点外壳与内容

### 2.1 通用外壳

| 目标文件 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- |
| `StudioNodeCard.tsx` | Handle、缩放手柄、选中、状态、媒体操作、双击编辑、连接校验 | `aid-studio` `StudioNodeCard.tsx` | 改造/P0 |
| `StudioNodeContentHeader.tsx` | 节点标题、头部动作 | `StudioNodeContentHeader.tsx` | 采用/P0 |
| `StudioInlineNodeTitle.tsx` | 行内标题编辑 | `StudioInlineNodeTitle.tsx` | 采用/P0 |
| `StudioNodeExternalTitle.tsx` | 外部标题 | `StudioNodeExternalTitle.tsx` | 采用/P1 |
| `StudioNodeIcon.tsx` | 节点类型图标 | `StudioNodeIcon.tsx` | 采用/P0 |
| `StudioNodeLabels.tsx` | `StudioNodeLabelPicker`、`StudioNodeLabelDecoration`、`StudioCanvasLabels`：标签选择、装饰和分组 | `StudioNodeLabels.tsx` | 采用/P1 |
| `StudioStatusBadge.tsx` | 状态徽标 | `StudioStatusBadge.tsx` | 采用/P0 |
| `StudioNodeMediaPlaceholder.tsx` | 媒体占位/加载 | `StudioNodeMediaPlaceholder.tsx` | 采用/P0 |
| `StudioNodeGeneratingPreview.tsx` | 生成中状态 | `StudioNodeGeneratingPreview.tsx` | 采用/P0 |
| `StudioNodeEmptyPreview.tsx` | 空节点 | `StudioNodeEmptyPreview.tsx` | 采用/P1 |
| `StudioNodeEmptyNextSteps.tsx` | 空节点下一步 | `StudioNodeEmptyNextSteps.tsx` | 采用/P1 |
| `StudioReadOnlyNodeCard.tsx` | 只读分享节点 | `StudioReadOnlyNodeCard.tsx` | 采用/P2 |

### 2.2 媒体内容

| 目标文件 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- |
| `StudioImageNodePreview.tsx` | 图片预览、结果、空/生成中 | `aid-studio` 同名文件 | 采用/P0 |
| `StudioVideoNodePreview.tsx` | 视频预览、封面、播放、下载/替换 | `aid-studio` 同名文件 | 采用/P0 |
| `StudioAudioNodePreview.tsx` | 音频播放、时长、替换/下载 | `aid-studio` 同名文件 | 采用/P0 |
| `StudioTextNodeEditor.tsx` | `contentEditable` 文本编辑、正文、背景样式、保存与展开 | `aid-studio` `StudioTextNodeEditor.tsx` | 改造/P0 |
| `StudioGridStoryboardNodePreview.tsx` | 九宫格分镜组 | `aid-studio` 同名文件 | 延期/P2 |
| `StudioScriptNodePreview.tsx` | 分镜脚本预览 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioScriptNodeWorkspaceModal.tsx` | 分镜脚本工作区 | `aid-studio` 同名文件 | 采用/P1 |
| `StudioNoteNodeContent.tsx` | 便签节点；从 `StudioNodeCard` 的 note 分支拆出 | `aid-studio` `StudioNodeCard.tsx` note 分支 | 拆分/新增 P1 |
| `StudioStyleLibraryNodePreview.tsx`（同时服务 `official_asset`） | 风格库与官方素材共用预览 | `aid-studio` `StudioStyleLibraryNodePreview.tsx` | 采用/P1 |
| `StudioFrameBreakdownNode.tsx` | 逐帧拉片 | `aid-studio` 同名文件 | 延期/P2 |
| `StudioZoneNode.tsx` | zone 节点 | `aid-studio` 同名文件 | 不进入注册表/P2 |

内容文件只负责展示与内容动作。Handle、选中、尺寸、状态、媒体入口、定位高亮由 `StudioNodeCard` 统一负责。

## 3. 分组

| 目标文件 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- |
| `StudioGroupCard.tsx` | 分组标题、颜色、边界、子节点包含、整体移动 | `aid-studio` `StudioGroupCard.tsx` | 采用/P1 |
| `StudioGroupToolbar.tsx` | 分组操作条 | `StudioGroupToolbar.tsx` | 采用/P1 |
| `StudioGroupResizeHandles.tsx` | 分组缩放手柄 | `StudioGroupResizeHandles.tsx` | 采用/P1 |
| `StudioGroupColorPicker.tsx` | 分组颜色 | `StudioGroupColorPicker.tsx` | 采用/P1 |
| `StudioGroupExecutionDialog.tsx` | 分组批量执行 | `StudioGroupExecutionDialog.tsx` | 延期/P2 |

分组约束：

- 子节点属于同一工作区。
- 移动分组带动子节点。
- 自动布局重算分组边界。
- 删除分组不隐式删除子节点，必须显式确认。
- 禁止循环包含和跨工作区分组。

## 4. 工具条、浮层、菜单与提示

| 目标文件 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- |
| `StudioCanvasToolbar.tsx` | 顶部主工具条：新增、模板、上传、布局、过滤、撤销/重做、素材库、帮助 | `aid-studio` 同名文件 | 采用/P0 |
| `StudioCanvasToolbarButton.tsx` | 工具条按钮 | 同名文件 | 采用/P0 |
| `StudioCanvasControls.tsx` | 缩放、平移、小地图、吸附、边、主题 | 同名文件 | 采用/P0 |
| `StudioSelectionToolbar.tsx` | 多选布局、分组、复制、删除、批量意图 | 同名文件 | 采用/P1 |
| `StudioNodeMediaToolbar.tsx` | 节点悬浮媒体操作 | 同名文件 | 采用/P0 |
| `StudioNodeContextMenu.tsx` | 节点右键菜单 | 同名文件 | 改造/P0 |
| `StudioPaneContextMenu.tsx` | 空白画布右键菜单 | 同名文件 | 采用/P1 |
| `StudioCanvasShortcutSheet.tsx` | 快捷键说明 | 同名文件 | 采用/P1 |
| `StudioCanvasEmptyGuide.tsx` | 空态引导与 Agent 入口 | 同名文件 | 采用/P1 |
| `StudioMaterialLibraryModal.tsx` | 素材库弹窗 | 同名文件 | 改造/P1 |
| `StudioTextEditingToolbar.tsx` | 文本编辑工具条 | 同名文件 | 采用/P1 |
| `StudioCanvasDropdownMenu.tsx` | 下拉菜单基础件 | 同名文件 | 采用/P0 |
| `StudioCanvasPopover.tsx` | 浮层基础件 | 同名文件 | 采用/P0 |
| `StudioCanvasTooltip.tsx` | Tooltip 基础件 | 同名文件 | 采用/P0 |

所有浮层优先基于 Ant Design；不得再引入第二套 primitive 体系。

## 5. 连线、连接与选择

| 目标文件 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- |
| `StudioEnergyEdge.tsx` | 唯一可见边：颜色、流光、悬停剪断 | `aid-studio` 同名文件 | 改造/P0 |
| `StudioPendingConnectionLine.tsx` | 拖拽中的临时连线 | 同名文件 | 采用/P0 |
| `StudioSelectionConnection.tsx` | 框选区域批量连线 | 同名文件 | 采用/P1 |
| `StudioEdgeAnimationLayer.tsx` | `StudioEdgeAnimationProvider`：边动画节流/视口感知；不注册第二套边渲染器 | 同名文件 | 延期/P2 |
| `StudioConnectionHandleGlyph.tsx` | 连接点图形 | 同名文件 | 采用/P0 |

`StudioEnergyEdge` 在运行时区分 `sequence`、`reference`、`flow` 三种语义，但只注册一个 React Flow edge type。禁止为每种语义建立独立渲染器。

连接策略由 `utils/studio/studioConnectionHandle.ts`、`studioLibraryLink.ts` 和 `ConnectionPolicy` 统一校验：

- 源/目标类型是否允许。
- 是否形成环路。
- 删除节点时相连边如何处理。
- 流程绑定节点是否允许自由连线。
- 引用节点是否已失效。

## 6. 节点级 Agent 与编辑 Dock

| 目标文件 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- |
| `StudioNodeAgentDock.tsx` | 节点下方生成/Agent Dock：Composer、媒体工具、位置计算、展开 | `aid-studio` 同名文件 | 改造/P1 |
| `StudioCanvasScriptAgentPanel.tsx` | 画布内剧本 Agent | 同名文件 | 采用/P1 |
| `studioAssistantHistoryMenu.tsx` | 画布助手历史菜单 | 同名文件 | 采用/P1 |
| `useCanvasAgentTypewriter.ts` | 画布助手打字机效果 | `studio/shell/useCanvasAgentTypewriter.ts` | 采用/P1 |

Dock 不持有生成权威。提交走 `StudioNodeComposer` + 任务契约；Agent 修改画布走命名图操作与 `CanvasMutationBatch`，不得直接操纵 `studioUi` store。

## 7. 流程投影相关文件

这些文件不在 `components/studio/canvas/`，但决定画布投影，必须与 canvas 文件同步设计：

| 目标文件 | 职责 | 参考 | 方式/优先级 |
| --- | --- | --- | --- |
| `utils/studio/studioFlowProject.ts` | 从服务端实体生成流程节点与受管边 | `aid-studio` 同名文件 | 改造/P1 |
| `utils/studio/studioFlowReconciler.ts` | 合并服务端业务字段与本地布局 | 同名文件 | 改造/P1 |
| `utils/studio/studioFlowCanvasProjection.ts` | 可见性过滤、角色相关投影 | 同名文件 | 改造/P1 |
| `utils/studio/studioPrepareFlowNodes.ts` | React Flow 节点投影 | 同名文件 | 改造/P1 |
| `utils/studio/studioFlowRecommendations.ts` | 推荐边/下一步 | 同名文件 | 采用/P1 |
| `utils/studio/studioFlowBatchSelection.ts` | 流程批量选择 | 同名文件 | 采用/P1 |
| `config/studioMeta.ts` | 节点/步骤展示元数据、尺寸、标签 | 同名文件 | 改造/P0 |
| `types/studio.ts` | `StudioCanvasNode`、`StudioEdgeKind`、`StudioFlowBinding` | 同名文件 | 改造/P0 |

流程节点通过 `StudioFlowBinding` 绑定：

- `role: 'step' | 'item'`
- `step`
- `entityType`
- `projectId`
- `episodeId`
- 可选 `serverId`
- 可选 `assetType`
- `bindingKey`（跨刷新稳定）

投影与 reconcile 规则：

- 服务端业务字段、状态、计数、实体 ID、任务引用优先。
- 本地位置、尺寸、可见性、分组、选择保留。
- 用户创建的自由节点与边保留。
- 未知/失败实体变为显式占位，不渲染成删除。
- 仅有布局的占位不能当作成功业务快照。

## 8. 媒体编辑工作区（P2）

### 8.1 图片

| 目标文件 | 职责 |
| --- | --- |
| `StudioImageCropOverlay.tsx` / `StudioImageExpandOverlay.tsx` | 裁剪、扩图 |
| `StudioImageMaskOverlay.tsx` / `StudioImageMaskChrome.tsx` | 蒙版、擦除 |
| `StudioImageMattingSparkle.tsx` | 抠图交互 |
| `StudioImageGridOverlay.tsx` / `StudioImageGridChrome.tsx` | 九宫格 |
| `StudioImageResultGallery.tsx` | 结果画廊 |
| `StudioImageEditDock.tsx` | 图片编辑 Dock |

### 8.2 视频

| 目标文件 | 职责 |
| --- | --- |
| `StudioVideoEditDock.tsx` | 视频编辑 Dock |
| `StudioVideoClipDock.tsx` | 片段操作 |
| `StudioVideoTransformDock.tsx` | 变换 |
| `StudioVideoDepthIntro.tsx` | 深度入口 |
| `StudioVideoSubjectEditor.tsx` | 主体编辑 |

### 8.3 Smart edit / layer split / touch / emotion

| 目录 | 文件组 | 决策 |
| --- | --- | --- |
| `studio/canvas/` smart edit | `StudioSmartEditEditor`、`StudioSmartEditInspector`、`StudioSmartEditNode`、`StudioSmartEditPreview`、`StudioSmartEditShell`、`StudioSmartEditTracks` | P2，延期 |
| `studio/canvas/layer-split/` | Split/Compose 的 Chrome、Dock、Overlay、Toolbar、恢复 | P2，延期 |
| `studio/canvas/touch-edit/` | 触摸编辑 Dock/Overlay/菜单 | P2，延期 |
| `studio/canvas/emotion/` | 表情/人脸叠加 | P2，延期 |

这些文件不得进入 P0/P1 的依赖闭包。

## 9. 样式与 token

`aid-studio` 的 Studio 样式面很大，不能整目录复制。Right-Hand 首批只建立：

| 目标文件 | 职责 |
| --- | --- |
| `styles/tokens/studio.css` | 画布颜色、间距、圆角、阴影、动效、z-index |
| `styles/studio/shell.css` | 顶栏、左右面板、Chrome 槽 |
| `styles/studio/canvas.css` | 画布背景、视口、选择、连接 |
| `styles/studio/node.css` | 节点壳、媒体、状态、标题 |
| `styles/studio/edge.css` | 边、连接点、动画 |
| `styles/studio/group.css` | 分组框、手柄、标题 |
| `styles/studio/toolbar.css` | 工具条、菜单、浮层 |

一个 token 来源；画布 token 扩展产品 token。不要同时维护 Tailwind 原子类和一套独立 Studio CSS 设计系统。

## 10. 画布目录之外的必需依赖

| 模块 | 目标文件 | 职责 |
| --- | --- | --- |
| 画布 store | `stores/studioUi.ts` | 节点/边/分组/视口/选择/历史/编辑会话 |
| 类型 | `types/studio.ts`、`types/canvas-api.ts` | 图、节点、边、绑定、快照、变更 |
| 元数据 | `config/studioMeta.ts` | 节点尺寸、标签、默认能力 |
| 工作区 hook | `hooks/studio/useStudioWorkspace.ts` | 加载/保存/恢复/冲突 |
| 项目 hook | `hooks/studio/useCanvasProjectWorkspace.ts` | 项目快照、revision、个人视口 |
| 任务终止等待 | `hooks/useTaskSseFollow.ts` 的 `waitUserTaskSseTerminal` | 任务 SSE、终态等待 |
| 任务流 | `hooks/useTaskStream.ts` 的 `createTaskStream` | 框架无关的任务流句柄 |
| 任务状态 | `hooks/useTaskOngoing.ts` 的 `isTaskOngoingStatus` | 进行中判定 |
| 任务恢复 | `hooks/studio/useStudioRemoteTaskRecovery.ts` | 刷新后恢复 |
| 连接策略 | `utils/studio/studioConnectionHandle.ts`、`studioLibraryLink.ts`、`studioDeletePolicy.ts` | 连接、删除依赖 |
| 节点布局 | `utils/studio/studioNodePlacement.ts`、`studioSelectionLayout.ts` | 布局 |
| Agent 联动 | `utils/studio/canvasAssistantAdoption.ts`、`canvasAssistantEffects.ts` | 采纳、定位 |
| API | `utils/business/canvas.ts`、`assistant.ts`、`generation.ts`、`task.ts` | 服务端契约 |
| 主题适配 | `styles/theme/antdStyle.ts` | `antd-style` 的 token、`createStyles` 与 `ThemeProvider` 桥接；不另建 token 体系 |
| 上传前裁剪 | `components/studio/composer/image/StudioImageCropUpload.tsx` | 封装 `antd-img-crop`，裁剪结果走统一上传链；不替代画布图像编辑 |

## 11. 文件集与上线顺序

### P0：自由画布

`StudioCanvas`、`StudioNodeCard`、`StudioNodeContentHeader`、`StudioInlineNodeTitle`、`StudioImageNodePreview`、`StudioVideoNodePreview`、`StudioAudioNodePreview`、`StudioTextNodeEditor`、`StudioNodeMediaPlaceholder`、`StudioNodeGeneratingPreview`、`StudioStatusBadge`、`StudioCanvasToolbar`、`StudioCanvasControls`、`StudioNodeMediaToolbar`、`StudioNodeContextMenu`、`StudioEnergyEdge`、`StudioPendingConnectionLine`、`StudioConnectionHandleGlyph`、`StudioCanvasPopoverContext`、`StudioCanvasDropdownMenu`、`StudioCanvasPopover`、`StudioCanvasTooltip`。

### P1：分组、流程与节点 Agent

`StudioGroupCard`、`StudioGroupToolbar`、`StudioGroupResizeHandles`、`StudioGroupColorPicker`、`StudioSelectionToolbar`、`StudioPaneContextMenu`、`StudioCanvasShortcutSheet`、`StudioCanvasEmptyGuide`、`StudioMaterialLibraryModal`、`StudioTextEditingToolbar`、`StudioScriptNodePreview`、`StudioScriptNodeWorkspaceModal`、`StudioStyleLibraryNodePreview`、`StudioNoteNodeContent`、`StudioNodeAgentDock`、`StudioCanvasScriptAgentPanel`、`StudioCanvasCollapse`、`useCanvasAgentTypewriter`、`studioAssistantHistoryMenu`。

### P2：重型能力

`StudioCanvasLodLayer`、`StudioReadOnlyNodeCard`、`StudioGridStoryboardNodePreview`、`StudioFrameBreakdownNode`、`StudioImage*` 编辑文件、`StudioVideo*` 编辑文件、`StudioSmartEdit*`、`layer-split/`、`touch-edit/`、`emotion/`、`StudioCanvasChromeMotion`。

## 12. 不采用/不注册

- `StudioZoneNode` 不注册为 React Flow 节点；只保留 `zoneId` 元数据。
- `StudioSmartEdit*`、`layer-split/`、`touch-edit/`、`emotion/` 不进入首版路径。
- 不复制 `open-ai-canvas` 的 `canvas-viewport`、LeaferJS 图形层、tldraw/Excalidraw 编辑器。
- 不引入第二套边渲染器、第二套节点壳、第二套分组实现。
- 不复制整套约六十个 Studio CSS 文件。
- Live2D 头像、3D 预演和媒体合成不注册为画布渲染引擎；它们只能作为节点内容或独立工作区挂载。
- 不在 canvas 目录内实现服务商请求、报价计算、权限判断或数据库访问。

## 13. 实现顺序

1. 建立 types、store、图投影和 `StudioCanvas` 最小骨架。
2. 接 `image`、`text`、`video`、`voice` 四种节点与通用壳。
3. 接工具栏、控制、节点菜单、边、连接策略、保存与历史。
4. 接节点 Composer、报价、任务 SSE、结果登记。
5. 接分组、流程投影、reconciler、七步页面与节点 Agent Dock。
6. 测量性能后再决定 LOD、边动画、媒体工作台和 3D。
