# studio/canvas 逐文件明细

> 来源：`aid-studio-main/frontend/web/components/studio/canvas`
> 共 105 个 TS/TSX 文件 + 10 个 CSS。按职责分组，逐文件列出导出与用途。
> 配套文档：`aid-studio-canvas-agent-flow-components.md`（画布/Agent/流程域总览）。

## 1. 画布引擎与入口

| 文件 | 导出 | 说明 |
| --- | --- | --- |
| `StudioCanvas.tsx` | `StudioCanvas`、`prepareStudioVisibleEdges` | 画布主组件：React Flow 实例、节点/边注册、选择与框选、拖拽导入、快捷键、缩放、LOD、右键菜单、Agent Dock/编辑 Dock 编排（2000+ 行） |
| `StudioCanvasLodLayer.tsx` | `StudioCanvasLodLayer`、`StudioCanvasLodLayerHandle` | 视口 LOD 降级层，按缩放级别重算节点渲染精度 |
| `StudioCanvasCollapse.tsx` | `StudioCanvasCollapse` | 画布折叠/展开过渡容器，双向过渡期间保留内容 |
| `StudioEditorSourceGuard.tsx` | `StudioEditorSourceGuard` | 编辑器来源守卫：草稿保持挂载但禁止把旧坐标静默应用到新数据 |
| `StudioFreeDotGrid.tsx` | `StudioFreeDotGrid`、`StudioFreeDotGridHandle`、`StudioFreeDotBirth`、`StudioFreeDotFrame`、`StudioFreeDotLattice` | 自由画布点阵背景：点阵生成、点亮/呼吸动效 |
| `studioCanvasChromeMotion.ts` | `revealStudioCanvasChrome` | 画布 Chrome 出现动效工具（锚点变化时触发一次） |

## 2. 节点渲染（`studioNode` 类型）

| 文件 | 导出 | 说明 |
| --- | --- | --- |
| `StudioNodeCard.tsx` | `StudioNodeCard` | 通用节点卡：Handle、`NodeResizeControl`、媒体预览、状态、空态、连接校验、双击打开编辑 |
| `StudioNodeContentHeader.tsx` | `StudioNodeContentHeader` | 节点内容头部（标题、状态、操作位） |
| `StudioInlineNodeTitle.tsx` | `StudioInlineNodeTitle` | 节点内联可编辑标题 |
| `StudioNodeExternalTitle.tsx` | `StudioNodeExternalTitle`、`StudioImagePendingPreview` | 节点外部标题 + 图片待生成预览 |
| `StudioNodeLabels.tsx` | `StudioNodeLabels`、`StudioNodeLabelPicker`、`StudioNodeLabelDecoration`、`StudioCanvasLabels` | 节点标签体系：选取器、装饰、画布标签层 |
| `StudioNodeIcon.tsx` | `StudioNodeIcon` | 节点类型图标（含音频音符描边） |
| `StudioStatusBadge.tsx` | `StudioStatusBadge` | 节点状态徽标（empty/queued/generating/success/failed） |
| `StudioMediaPreview.tsx` | `StudioMediaPreview`、`isImagePreviewUrl` | 通用媒体预览（图片/视频/音频），运行时 OSS URL |
| `StudioImageNodePreview.tsx` | `StudioImageNodePreview` | 图片节点预览 |
| `StudioVideoNodePreview.tsx` | `StudioVideoNodePreview` | 视频节点预览 |
| `StudioAudioNodePreview.tsx` | `StudioAudioNodePreview` | 音频节点预览与播放 |
| `StudioNodeMediaPlaceholder.tsx` | `StudioNodeMediaPlaceholder` | 媒体占位图 |
| `StudioNodeGeneratingPreview.tsx` | `StudioNodeGeneratingPreview`、`studioGeneratingProgress`、`studioGeneratingStage`、`useStudioGeneratingReducedMotion`、`StudioNodeGeneratingPreviewProps` | 生成中动效：进度、阶段、降级动效 |
| `StudioNodeGenerationSurface.tsx` | `StudioNodeGenerationSurface` | 生成画布：成功且媒体就绪前保持显影层 |
| `StudioNodeEmptyPreview.tsx` | `StudioNodeEmptyPreview` | 空节点预览 |
| `StudioNodeEmptyNextSteps.tsx` | `StudioNodeEmptyNextSteps`、`StudioNodeEmptyNextStepsHandle` | 空节点「下一步」指引（不拦截标题点击） |
| `StudioImageResultGallery.tsx` | `StudioImageResultGallery` | 图片结果多图画廊 |
| `StudioGridStoryboardNodePreview.tsx` | `StudioGridStoryboardNodePreview` | 九宫格分镜组节点预览 |
| `StudioStyleLibraryNodePreview.tsx` | `StudioStyleLibraryNodePreview` | 风格库节点预览 |
| `StudioScriptNodePreview.tsx` | `StudioScriptNodePreview`、`copyStudioScriptText` | 分镜脚本节点预览与复制 |
| `StudioScriptNodeWorkspaceModal.tsx` | `StudioScriptNodeWorkspaceModal` | 脚本节点全屏工作区弹窗 |
| `StudioFrameBreakdownNode.tsx` | `StudioFrameBreakdownNode` | 逐帧拉片节点 |
| `StudioZoneNode.tsx` | `StudioZoneNode` | 分区（Zone）节点 |
| `StudioReadOnlyNodeCard.tsx` | `StudioReadOnlyNodeCard` | 只读分享态节点（不挂编辑器 hooks） |
| `StudioNodeGenerationSurface` 相关 | — | 见上 |

## 3. 分组（`studioGroup` 类型）

| 文件 | 导出 | 说明 |
| --- | --- | --- |
| `StudioGroupCard.tsx` | `StudioGroupCard` | 分组卡片：标题、颜色、子节点数量、选中态 |
| `StudioGroupResizeHandles.tsx` | `StudioGroupResizeHandles` | 分组角点缩放（自管 pointer 捕获，不依赖 RF `NodeResizeControl`） |
| `StudioGroupColorPicker.tsx` | `StudioGroupColorPicker` | 分组颜色选择 |
| `StudioGroupToolbar.tsx` | `StudioGroupToolbar`、`StudioGroupToolbarHandle` | 分组悬浮工具条（取消分组、执行等） |
| `StudioGroupExecutionDialog.tsx` | `StudioGroupExecutionDialog` | 分组批量执行对话框 |
| `StudioVerticalResizeHandles.tsx` | `StudioVerticalResizeHandles` | 业务节点（如分镜组）的竖直缩放柄 |

## 4. 工具条、浮层、菜单、提示

| 文件 | 导出 | 说明 |
| --- | --- | --- |
| `StudioCanvasToolbar.tsx` | `StudioCanvasToolbar`、`studioToolbarControlOrder` | 顶部主工具条：新增节点、模板、布局、过滤、撤销重做、素材库、免责声明 |
| `StudioCanvasToolbarButton.tsx` | `StudioCanvasToolbarButton`、`StudioCanvasToolbarButtonProps` | 工具条按钮（图标 + 可选文字，统一灰态） |
| `StudioCanvasControls.tsx` | `StudioCanvasControls` | 缩放档位、适配视图、小地图、吸附、主题切换等控制 |
| `StudioAddNodeMenuLabel.tsx` | `StudioAddNodeMenuLabel` | 「新增节点」菜单项标签 |
| `NodeGeneratorControls.tsx` | `NodeGeneratorControls` | 节点生成控制（模型/参数入口） |
| `StudioCanvasDropdownMenu.tsx` | `StudioCanvasDropdownMenu`、`StudioCanvasDropdownPopover`、`StudioCanvasDropdownItem`、`STUDIO_CANVAS_DROPDOWN_POPOVER_CLASS` | 画布统一下拉/浮层菜单 |
| `StudioCanvasPopover.tsx` | `StudioCanvasPopover`、`STUDIO_CANVAS_POPOVER_MOTION` | 画布统一浮层：定位、边界翻转、展开动效 |
| `StudioCanvasPopoverContext.ts` | `StudioCanvasPopoverCloseContext` | 关闭最近浮层的上下文 |
| `StudioCanvasTooltip.tsx` | `StudioCanvasTooltip`、`StudioCanvasTooltipProps` | 画布统一 Tooltip（可相对交互子元素定位） |
| `StudioCanvasShortcutSheet.tsx` | `StudioCanvasShortcutSheet` | 快捷键说明面板 |
| `StudioCanvasEmptyGuide.tsx` | `StudioCanvasEmptyGuide`、`StudioCanvasEmptyGuideMenuMode`、`StudioCanvasEmptyGuideMenuHandler`、`StudioCanvasEmptyGuideProps` | 空画布引导：模板、快捷动作 |
| `StudioCanvasLiquidOrb.tsx` | `StudioCanvasLiquidOrb` | 画布空态液态球（助手入口视觉） |
| `StudioMaterialLibraryModal.tsx` | `StudioMaterialLibraryModal`、`StudioMaterialPick` | 素材库弹窗与选中结果类型 |
| `StudioGridSplitMenu.tsx` | `StudioGridSplitMenu` | 九宫格拆分菜单 |
| `StudioStoryboardCompositionMenu.tsx` | `StudioStoryboardCompositionMenu` | 图片头栏「分镜构图」：派生下游节点并写入构图模式 |
| `StudioFlowAssetGallery.tsx` | `StudioFlowAssetGallery` | Flow 素材画廊（服务端素材 URL 只读展示） |

## 5. 连线、连接与选择

| 文件 | 导出 | 说明 |
| --- | --- | --- |
| `StudioEnergyEdge.tsx` | `StudioEnergyEdge`、`StudioEnergyConnectionLine` | 自定义能量流边（贝塞尔路径、着色、流光、悬停剪断）与连接线 |
| `StudioPendingConnectionLine.tsx` | `StudioPendingConnectionLine` | 拖拽中的待定连线 |
| `StudioSelectionConnection.tsx` | `StudioSelectionConnection`、`StudioSelectionConnectionHandle` | 框选后批量连线 |
| `StudioConnectionHandleGlyph.tsx` | `StudioConnectionHandleGlyph` | 连接点图形 |
| `StudioEdgeAnimationLayer.tsx` | `StudioEdgeAnimationProvider`、`useStudioEdgeAnimation`、`useStudioEdgeAnimationViewport` | 边动画节流与视口感知 |
| `StudioSelectionToolbar.tsx` | `StudioSelectionToolbar`、`StudioSelectionToolbarHandle` | 多选工具条：复制、分组、保存素材、Flow 批量意图、合并九宫格 |

## 6. 右键菜单

| 文件 | 导出 | 说明 |
| --- | --- | --- |
| `StudioNodeContextMenu.tsx` | `StudioNodeContextMenu` | 节点右键菜单 |
| `StudioPaneContextMenu.tsx` | `StudioPaneContextMenu`、`StudioPaneContextMenuProps` | 空白画布右键菜单（新增/粘贴/视图） |

## 7. 节点级 Agent 与编辑 Dock

| 文件 | 导出 | 说明 |
| --- | --- | --- |
| `StudioNodeAgentDock.tsx` | `StudioNodeAgentDock`、`StudioNodeAgentDockHandle` | 节点下方 Agent/生成 Dock：挂载 Node Composer、HD/深度/音频面板、表情/打光/多角度 Dock，负责停靠位置与展开 |
| `StudioCanvasScriptAgentPanel.tsx` | `StudioCanvasScriptAgentPanel` | 画布内的剧本 Agent 会话面板（复用 Assistant 运行时） |
| `studioAssistantHistoryMenu.tsx` | `studioAssistantHistoryItems`、`ASSISTANT_HISTORY_MORE_KEY` | 助手历史菜单构建（会话与节点壳共用） |
| `StudioNodeMediaToolbar.tsx` | `StudioNodeMediaToolbar`、`StudioNodeMediaToolbarHandle` | 节点悬浮媒体工具条：下载、复制、删除、预览、编辑入口 |
| `StudioNodeMediaImageTools.tsx` | `StudioNodeMediaImageTools` | 图片类工具按钮组 |
| `StudioNodeMediaVideoTools.tsx` | `StudioNodeMediaVideoTools` | 视频类工具按钮组 |
| `StudioNodeMediaAudioTools.tsx` | `StudioNodeMediaAudioTools` | 音频类工具按钮组 |
| `StudioTextNodeEditor.tsx` | `StudioTextNodeEditor` | 文本节点内编辑器 |
| `StudioTextEditingToolbar.tsx` | `StudioTextEditingToolbar`、`StudioTextEditingToolbarHandle` | 文本编辑悬浮工具条 |

## 8. 图片编辑工作区

| 文件 | 导出 | 说明 |
| --- | --- | --- |
| `StudioImageEditDock.tsx` | `StudioImageEditDock`、`StudioImageEditDockHandle` | 图片编辑总 Dock（模式切换、提交/取消） |
| `StudioImageCropOverlay.tsx` | `StudioImageCropOverlay`、`StudioImageCropToolbar` | 裁剪交互层与工具条 |
| `StudioImageExpandOverlay.tsx` | `StudioImageExpandOverlay`、`StudioImageExpandToolbar` | 扩图交互层与工具条 |
| `StudioImageExpandParamSelect.tsx` | `StudioImageExpandParamSelect` | 扩图参数选择（比例/方向） |
| `StudioImageMaskOverlay.tsx` | `StudioImageMaskOverlay`、`StudioImageMaskOverlayHandle` | 蒙版绘制交互层 |
| `StudioImageMaskChrome.tsx` | `StudioImageMaskTopToolbar`、`StudioImageMaskBottomToolbar` | 蒙版上/下工具条 |
| `StudioImageGridOverlay.tsx` | `StudioImageGridOverlay` | 九宫格切割交互层 |
| `StudioImageGridChrome.tsx` | `StudioImageGridBottomToolbar` | 九宫格底部工具条 |
| `StudioImageMattingSparkle.tsx` | `StudioImageMattingSparkle` | 抠图进行中的星光流光动效 |
| `StudioImageToolParamPopover.tsx` | `StudioImageToolParamPopover` | 图片工具单项参数浮层（比例/清晰度/张数/精细度） |

## 9. 视频编辑工作区

| 文件 | 导出 | 说明 |
| --- | --- | --- |
| `StudioVideoEditDock.tsx` | `StudioVideoEditDock`、`StudioVideoEditDockHandle` | 视频编辑总 Dock（重拍/续写/裁剪/去字幕等入口） |
| `StudioVideoClipDock.tsx` | `StudioVideoClipDock`、`StudioVideoClipDockHandle` | 视频片段裁剪 Dock |
| `StudioVideoTransformDock.tsx` | `StudioVideoTransformDock` | 视频变换（缩放/平移）Dock |
| `StudioVideoDepthIntro.tsx` | `StudioVideoDepthIntro` | 深度视频引导弹层 |
| `StudioVideoSubjectEditor.tsx` | `StudioVideoSubjectEditor` | 视频主体编辑（分割/替换主体） |

## 10. 智能剪辑（Smart Edit）

| 文件 | 导出 | 说明 |
| --- | --- | --- |
| `StudioSmartEditNode.tsx` | `StudioSmartEditNode` | 「剪辑成片」节点渲染 |
| `StudioSmartEditShell.tsx` | `StudioSmartEditShell`、`smartEditDockBounds` | 智能剪辑外壳：原生 dialog 管理顶层、焦点与弹层容器 |
| `StudioSmartEditEditor.tsx` | `StudioSmartEditEditorHost` | 编辑器宿主（轨道 + 预览 + 时间线） |
| `StudioSmartEditTracks.tsx` | `StudioSmartEditTracks` | 轨道渲染与拖拽 |
| `StudioSmartEditPreview.tsx` | `StudioSmartEditPreview`、`StudioSmartEditSourcePreview` | 成片预览 / 源素材预览 |
| `StudioSmartEditInspector.tsx` | `StudioSmartEditInspector` | 属性检查器 |

## 11. 图层拆分与合成（layer-split/）

| 文件 | 导出 | 说明 |
| --- | --- | --- |
| `StudioLayerSplitChrome.tsx` | `StudioLayerSplitChrome`、`StudioLayerSplitChromeHandle` | 图层拆分界面外壳（顶层工具条 + 画布锚定） |
| `StudioLayerSplitDock.tsx` | `StudioLayerSplitDock` | 拆分操作 Dock（拆分层级、提交） |
| `StudioLayerSplitOverlay.tsx` | `StudioLayerSplitOverlay` | 拆分交互覆盖层 |
| `StudioLayerSplitTopToolbar.tsx` | `StudioLayerSplitTopToolbar` | 拆分顶部工具条 |
| `StudioCanvasLayerSplitDock.tsx` | `StudioCanvasLayerSplitDock` | 画布内拆分 Dock 挂载 |
| `StudioCanvasLayerSplitRecovery.tsx` | `StudioCanvasLayerSplitRecovery` | 拆分结果恢复：把受保护任务结果物化为资源 |
| `StudioLayerComposeChrome.tsx` | `StudioLayerComposeChrome`、`StudioLayerComposeChromeHandle` | 图层合成界面外壳 |
| `StudioLayerComposeDock.tsx` | `StudioLayerComposeDock` | 合成操作 Dock |
| `StudioLayerComposeOverlay.tsx` | `StudioLayerComposeOverlay` | 合成覆盖层（拖出判定） |
| `StudioLayerComposeTopToolbar.tsx` | `StudioLayerComposeTopToolbar` | 合成顶部工具条 |

## 12. 触摸编辑（touch-edit/）

| 文件 | 导出 | 说明 |
| --- | --- | --- |
| `StudioTouchEditDock.tsx` | `StudioTouchEditDock`、`StudioTouchEditDockHandle` | 触摸编辑总 Dock |
| `StudioTouchEditOverlay.tsx` | `StudioTouchEditOverlay` | 触摸编辑覆盖层（区域绘制） |
| `StudioTouchEditContentDock.tsx` | `StudioTouchEditContentDock` | 内容编辑 Dock |
| `StudioTouchEditRegionMenu.tsx` | `StudioTouchEditRegionMenu` | 区域操作菜单 |
| `StudioTouchEditTopToolbar.tsx` | `StudioTouchEditTopToolbar` | 触摸编辑顶部工具条 |

## 13. 表情（emotion/）

| 文件 | 导出 | 说明 |
| --- | --- | --- |
| `emotion/StudioEmotionFaceOverlay.tsx` | `StudioEmotionFaceOverlay` | 节点内人脸/表情定位叠加层 |

## 14. 样式文件

| 文件 | 对应组件 |
| --- | --- |
| `studio-canvas-collapse.css` | `StudioCanvasCollapse` |
| `studio-canvas-popover.css` | `StudioCanvasPopover` / 下拉浮层 |
| `studio-audio-tools.css` | 音频节点工具 |
| `studio-node-labels.css` | 节点标签 |
| `studio-group-execution.css` | 分组批量执行 |
| `studio-smart-edit-editor.css` | 智能剪辑编辑器 |
| `studio-video-subject.css` | 视频主体编辑 |
| `studio-video-transform.css` | 视频变换 Dock |
| `emotion/StudioEmotionFaceOverlay.css` | 表情叠加层 |
| `touch-edit/studio-touch-edit.css` | 触摸编辑 |

## 15. 关键依赖（画布目录之外）

- `@/stores/studioUi`：节点/边/分组/视口/历史/选择/编辑会话（画布状态中枢）
- `@/types/studio`：`StudioCanvasNode`、`StudioFlowEdge`、`StudioFlowBinding`、`StudioNodeKind`、`StudioImagePurpose`、`StudioVideoPurpose`
- `@/config/studioMeta`：`STUDIO_NODE_META`（11 种节点）、`STUDIO_TEMPLATES`（6 套模板）、`DEFAULT_STUDIO_ZONES`（7 个分区）
- `@/utils/studio/*`：LOD、布局、连接、投影、连线动画、删除策略、Agent Dock 布局
- `@/components/studio/composer/*`：`StudioNodeAgentDock` 挂载的 Node Composer 与 HD/深度/表情/打光面板
