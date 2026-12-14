# open-ai-canvas `components/canvas` 逐文件明细

> 来源：`open-ai-canvas-main/web/src/components/canvas`

> 覆盖 188 个 TSX、29 个 TS，另含 21 个根级 CSS（previs 等子目录另有样式）。

> 画布为自研 DOM 视口 + LeaferJS 图形层，非 React Flow。

## 引擎与视口（14）

- `canvas/canvas-appearance-controls.tsx` — 画布外观（背景/网格/主题）（导出：CanvasAppearanceControls）
- `canvas/canvas-collaboration-layer.tsx` — 多人协作光标/选区层（导出：CanvasCollaborationLayer）
- `canvas/canvas-connection-drafts.tsx` — 连线草稿（拖拽中的临时边）（导出：CanvasConnectionDrafts）
- `canvas/canvas-connections.tsx` — 节点连线渲染与命中（导出：ConnectionPath、CanvasConnectionBeam、canvasConnectionPath 等）
- `canvas/canvas-focus-mode-bar.tsx` — 专注模式栏（导出：CanvasFocusModeBar）
- `canvas/canvas-leafer-graphics-layer.tsx` — LeaferJS 图形层：连线/选择框/参考线/拖拽预览（导出：CanvasLeaferGraphicsLayer）
- `canvas/canvas-mini-map.tsx` — 小地图（导出：Minimap）
- `canvas/canvas-overlay-layer.tsx` — 画布浮层 Portal 层（导出：CanvasOverlayLayerProvider、useCanvasOverlayLayer、CanvasOverlayLayerContainer）
- `canvas/canvas-subtitle-overlay.tsx` — 字幕叠加层（导出：CanvasSubtitleOverlay）
- `canvas/canvas-subtitle-text.tsx` — 字幕文本（导出：SubtitleHighlightedText）
- `canvas/canvas-viewport.tsx` — 视口交互：滚轮/触控板/双指缩放、平移、框选、拖放（导出：CanvasViewport、CanvasGrid）
- `canvas/canvas-zoom-controls.tsx` — 缩放控制（导出：CanvasZoomControls）
- `canvas/canvas-zoom-readout.tsx` — 缩放读数（导出：useCanvasZoomPercent、CanvasZoomReadout）
- `canvas/read-only-canvas-stage.tsx` — 只读分享画布舞台（导出：ReadOnlyCanvasStageProps、ReadOnlyCanvasStage）

## Agent 与云端助手（18）

- `canvas/agent-activity-icons.tsx` — Agent 活动状态图标（导出：AgentThinkGlyph、AgentInventoryGlyph、AgentDocumentGlyph 等）
- `canvas/agent-avatar-video.tsx` — Live2D 头像视频（Pixi）（导出：AgentAvatarVideo）
- `canvas/agent-page-trail.tsx` — Agent 页面轨迹（导出：AgentStatusCardData、parseAgentStatusCard、AgentStatusCard 等）
- `canvas/canvas-agent-history.tsx` — Agent 历史会话（导出：AgentHistory）
- `canvas/canvas-agent-image-approval-settings.tsx` — 图片生成审批设置（导出：CanvasAgentImageApprovalSettings）
- `canvas/canvas-agent-reply-options.tsx` — Agent 回复选项（导出：AgentReplyOptionCards）
- `canvas/canvas-agent-skill-library-modal.tsx` — Agent 技能库弹窗（导出：CanvasAgentSkillLibraryModal）
- `canvas/canvas-agent-video-approval-settings.tsx` — 视频生成审批设置（导出：CanvasAgentVideoApprovalSettings）
- `canvas/canvas-agent-welcome.tsx` — Agent 欢迎页（导出：AgentWelcome）
- `canvas/canvas-cloud-agent-chat-ui.tsx` — Agent 聊天渲染与计划清单（导出：CloudAgentPlanItem、CloudAgentFormOption、CloudAgentFormField 等）
- `canvas/canvas-cloud-agent-composer.tsx` — Agent 输入区（附件/@引用//技能/发送队列）（导出：MIN_AGENT_PROMPT_HEIGHT、MAX_AGENT_PROMPT_HEIGHT、clampAgentPromptHeight 等）
- `canvas/canvas-cloud-agent-connectors.tsx` — Agent 连接器（MCP 等）（导出：AgentMCPDestination、AgentConnectorsBar）
- `canvas/canvas-cloud-agent-media-batch-bar.tsx` — Agent 媒体批量操作条（导出：AgentMediaBatchBar）
- `canvas/canvas-cloud-agent-memory-cards.tsx` — Agent 长期记忆卡（导出：AgentMemoryUpdateCard、AgentSkillSuggestionCard）
- `canvas/canvas-cloud-agent-outbox.tsx` — 不能执行时的原因；null 表示可以执行。（导出：AgentOutboxPrimaryAction、AgentOutboxTray）
- `canvas/canvas-cloud-agent-panel-parts.tsx` — Agent 面板子组件（导出：AgentLauncher、AgentHeader、CONTEXT_PHASE_LABEL 等）
- `canvas/canvas-cloud-agent-panel.tsx` — 云端 Agent 主面板（导出：CanvasCloudAgentPanel）
- `canvas/canvas-cloud-agent-settings.tsx` — Agent 设置（导出：AGENT_PINNED_SKILL_LIMIT、AgentContextKey、SettingsSection 等）

## 节点与内容（30）

- `canvas/canvas-batch-table-node.tsx` — 批量创作表节点（导出：CanvasBatchTableNodeContent）
- `canvas/canvas-config-composer.tsx` — 生成配置输入（导出：CanvasConfigComposer）
- `canvas/canvas-config-node-panel.tsx` — 生成配置节点面板（导出：CanvasConfigNodePanel、WorkflowParameterControls、firstWorkflowParameterError）
- `canvas/canvas-frame-node.tsx` — 画框节点（导出：CanvasFrameNode）
- `canvas/canvas-node-angle-dialog.tsx` — 节点角度弹窗（导出：CanvasImageAngleParams、CanvasNodeAnglePanel）
- `canvas/canvas-node-annotation-dialog.tsx` — 节点标注弹窗（导出：CanvasImageAnnotationPayload、CanvasNodeAnnotationDialog）
- `canvas/canvas-node-camera-dialog.tsx` — 节点相机弹窗（导出：CanvasNodeCameraPanel）
- `canvas/canvas-node-content.tsx` — 节点内容渲染（导出：CanvasNodeContentProps、canvasNodeUsesCustomContent、canvasNodeRendersStatusContent 等）
- `canvas/canvas-node-crop-dialog.tsx` — 节点裁剪弹窗（导出：转发导出）
- `canvas/canvas-node-emotion-panel.tsx` — 节点表情面板（导出：CanvasImageEmotionPayload、CanvasEmotionCharacter、CanvasNodeEmotionPanel）
- `canvas/canvas-node-image-edit-dialog.tsx` — 节点图像编辑弹窗（导出：CanvasImageEditPayload、CanvasNodeImageEditDialog）
- `canvas/canvas-node-layer-decomposition-dialog.tsx` — 图层分解弹窗（导出：CanvasImageLayerDecompositionPayload、CanvasNodeLayerDecompositionDialog）
- `canvas/canvas-node-lighting-dialog.tsx` — 节点打光弹窗（导出：CanvasImageLightingOptions、buildLightingLabel、CanvasNodeLightingPanel）
- `canvas/canvas-node-media-content.tsx` — 节点媒体内容（导出：ImageNodeContent、EmptyImageContent、VideoNodeContent 等）
- `canvas/canvas-node-prompt-panel.tsx` — 节点提示词面板（导出：CanvasNodeGenerationMode、CanvasTheme、PROMPT_REFERENCE_SHELF_HEIGHT 等）
- `canvas/canvas-node-prompt-references.tsx` — 节点提示词参考（导出：ReferenceToolsPopover、ConnectedReferenceShelf、ReferenceThumbnail）
- `canvas/canvas-node-prompt-resize.tsx` — 提示词面板缩放（导出：PromptResizeHandle、clampExpandedModalSize、PromptModalResizeHandle 等）
- `canvas/canvas-node-region-edit-dialog.tsx` — 区域编辑弹窗（导出：CanvasImageRegionEditPayload、CanvasNodeRegionEditDialog）
- `canvas/canvas-node-resize-motion.tsx` — 节点缩放动效（导出：CanvasNodeResizeMotionProvider、useCanvasNodeResizeMotion、useCanvasNodeResizeStyle 等）
- `canvas/canvas-node-search-modal.tsx` — 节点搜索弹窗（导出：CanvasNodeSearchModal）
- `canvas/canvas-node-split-dialog.tsx` — 节点拆分弹窗（导出：CanvasImageSplitParams、CanvasNodeSplitDialog）
- `canvas/canvas-node-status-content.tsx` — 节点状态内容（导出：LoadingContent、ErrorContent、UnknownNodeContent）
- `canvas/canvas-node-text-edit-dialog.tsx` — 文本编辑弹窗（导出：CanvasImageTextLine、CanvasImageTextEditPayload、buildCanvasTextEditPrompt 等）
- `canvas/canvas-node-toolbar.tsx` — 节点悬浮工具条（导出：CanvasNodeToolbar、CanvasNodeInfoModal）
- `canvas/canvas-node-upscale-dialog.tsx` — 放大弹窗（导出：CanvasImageUpscaleParams、CanvasNodeUpscaleDialog）
- `canvas/canvas-node.tsx` — 节点外壳：拖拽/缩放/选中/悬浮工具/生成状态（导出：CanvasNode）
- `canvas/canvas-script-editor-production.tsx` — 剧本编辑器（成片制作）（导出：StoryboardShotProduction）
- `canvas/canvas-script-editor.tsx` — 剧本编辑器（导出：CanvasScriptEditor）
- `canvas/canvas-script-node-parts.tsx` — 剧本节点局部组件（导出：storyboardStepState、StoryboardMiniPipeline、GenerationBatchDetails 等）
- `canvas/canvas-script-node.tsx` — 剧本节点（导出：CanvasScriptNodeContent）

## 媒体与生成工具（39）

- `canvas/batch-generation-settings-dialog.tsx` — batchgenerationsettingsdialog（导出：BatchGenerationSettings、BatchGenerationSettingsDialog）
- `canvas/canvas-angle-scene.tsx` — 角度场景（导出：CanvasAngleScene）
- `canvas/canvas-audio-player.tsx` — 音频播放器（导出：CanvasAudioPlayer）
- `canvas/canvas-audio-settings-popover.tsx` — 音频设置浮层（导出：CanvasAudioSettingKey、CanvasAudioSettingsPopover）
- `canvas/canvas-audio-stem-dialog.tsx` — 音频分轨弹窗（导出：CanvasAudioStemDialog）
- `canvas/canvas-audio-stem-task.tsx` — 音频分轨任务（导出：CanvasAudioStemTask）
- `canvas/canvas-camera-control-popover.tsx` — 相机控制浮层（导出：CanvasCameraControlPopover）
- `canvas/canvas-choose-image-style-picker.tsx` — 图片风格选择器（导出：CanvasChooseImageStylePicker）
- `canvas/canvas-collage-dialog.tsx` — 拼图对话框（导出：CanvasCollageDialog）
- `canvas/canvas-drawing-editor-modal.tsx` — 绘图编辑器弹窗（导出：CanvasDrawingEditorModal）
- `canvas/canvas-drawing-excalidraw-editor.tsx` — Excalidraw 绘图编辑器（导出：CanvasDrawingExcalidrawEditor）
- `canvas/canvas-drawing-tldraw-editor.tsx` — tldraw 绘图编辑器（导出：CanvasDrawingTldrawEditor）
- `canvas/canvas-emotion-workspace.tsx` — 表情工作区（导出：CanvasEmotionWorkspace）
- `canvas/canvas-grid-split-picker.tsx` — 网格切分选择器（导出：CanvasGridSplitPicker）
- `canvas/canvas-image-compare-modal.tsx` — 图片对比弹窗（导出：CanvasImageCompareModal）
- `canvas/canvas-image-comparison.tsx` — 图片对比（导出：CanvasImageComparison）
- `canvas/canvas-image-layer-controls.tsx` — 图片图层控制（导出：CanvasImageLayerControls）
- `canvas/canvas-image-preview.tsx` — 图片预览（导出：CanvasImagePreview）
- `canvas/canvas-image-settings-popover.tsx` — 图片设置浮层（导出：CanvasImageSettingsPopover）
- `canvas/canvas-image-toolbar-tools.tsx` — 图片工具栏工具组（导出：buildImageToolbarTools、NineGridMenuItem、getNineGridMenuItems）
- `canvas/canvas-markdown-text-preview.tsx` — Markdown 文本预览（导出：MarkdownTextPreview）
- `canvas/canvas-media-version-modal.tsx` — 媒体版本弹窗（导出：CanvasMediaVersionModal）
- `canvas/canvas-nine-grid-picker.tsx` — 九宫格选择器（导出：CanvasNineGridPicker）
- `canvas/canvas-panorama-config-modal.tsx` — 全景配置弹窗（导出：PanoramaProjection、PanoramaSourceMode、PanoramaReferenceImage 等）
- `canvas/canvas-portrait-texture-popover.tsx` — 人像纹理浮层（导出：CanvasPortraitTexturePopover）
- `canvas/canvas-pose-library-modal.tsx` — 姿势库弹窗（导出：CanvasPoseLibraryModal）
- `canvas/canvas-prompt-font-size-control.tsx` — 提示词字号控制（导出：CanvasPromptFontSizeControl）
- `canvas/canvas-prompt-optimizer-drawer.tsx` — 提示词优化抽屉（导出：CanvasPromptOptimizerDrawer）
- `canvas/canvas-reference-audio-preview.tsx` — 参考音频预览（导出：CanvasReferenceAudioPreview）
- `canvas/canvas-video-depth-dialog.tsx` — 视频深度弹窗（导出：CanvasVideoDepthDialog）
- `canvas/canvas-video-draft-actions.tsx` — 视频草稿操作（导出：CanvasVideoDraftActions）
- `canvas/canvas-video-enhance-dialog.tsx` — 视频增强弹窗（导出：CanvasVideoEnhanceDialog）
- `canvas/canvas-video-frame-dialog.tsx` — 视频截帧弹窗（导出：CanvasVideoFrameParams、CanvasVideoFrameDialog）
- `canvas/canvas-video-preview-image.tsx` — 视频预览图（导出：CanvasVideoPreviewImage）
- `canvas/canvas-video-prompt-tools.tsx` — 视频提示词工具（导出：CanvasVideoPromptTools）
- `canvas/canvas-video-segment-dialog.tsx` — 视频片段弹窗（导出：CanvasVideoSegmentItem、CanvasVideoSegmentParams、CanvasVideoSegmentDialog）
- `canvas/canvas-video-settings-popover.tsx` — 视频设置浮层（导出：CanvasVideoSettingsPopover）
- `canvas/canvas-workspace-video-thumbnail.tsx` — 视频缩略图（导出：CanvasWorkspaceVideoThumbnail）
- `canvas/character-media-library.tsx` — 素材库分页查询：只保留已同步到云端、可被角色卡绑定的素材，滚到底部自动加载下一页。（导出：CanvasMediaTitles、CharacterImageLibrary、CharacterVoiceLibrary）

## 资产、项目与工作区（37）

- `canvas/asset-picker-modal.tsx` — 选择结果转画布插入：角色卡需要读一次当前版本（形象、声音、设定），其它素材同步转换。（导出：InsertAssetPayload、AssetPickerModal、assetPickerSelectionToInsertPayloads 等）
- `canvas/canvas-asset-preview.tsx` — 素材预览（导出：canvasAssetKindIcon、canvasAssetText、CanvasAssetThumbnail 等）
- `canvas/canvas-asset-tray.tsx` — 素材托盘（导出：CanvasAssetTray）
- `canvas/canvas-asset-tree.tsx` — 素材树（导出：ASSET_TREE_KIND_PREFIX、ASSET_TREE_ASSET_PREFIX、ASSET_TREE_VERSION_PREFIX 等）
- `canvas/canvas-asset-view.tsx` — 素材视图（导出：CanvasAssetView）
- `canvas/canvas-character-library-modal.tsx` — 角色库弹窗（导出：CanvasCharacterLibraryModal）
- `canvas/canvas-character-reference-modal.tsx` — 角色参考弹窗（导出：CanvasCharacterReferenceModal）
- `canvas/canvas-character-reference-node.tsx` — 角色参考节点（导出：useCharacterCoverSrc、characterCoverResourceId、characterInitial 等）
- `canvas/canvas-delete-projects-dialog.tsx` — 删除项目对话框（导出：CanvasDeleteProjectsDialog）
- `canvas/canvas-drama-adopt-modal.tsx` — 短剧结果采纳弹窗（导出：CanvasDramaAdoptModal）
- `canvas/canvas-drama-sidebar.tsx` — 短剧侧栏（导出：CanvasDramaSidebar）
- `canvas/canvas-file-drop-overlay.tsx` — 文件拖放覆盖层（导出：CanvasFileDropOverlay）
- `canvas/canvas-file-upload-content.tsx` — 文件上传内容（导出：CanvasFileUploadContent）
- `canvas/canvas-folder-card.tsx` — 文件夹卡片（导出：CanvasFolderCard）
- `canvas/canvas-folder-preview.tsx` — 文件夹预览（导出：CanvasFolderPreview）
- `canvas/canvas-history-drawer.tsx` — 历史抽屉（导出：CanvasHistoryDrawer）
- `canvas/canvas-project-asset-modal.tsx` — 项目资产弹窗（导出：projectAssetModalCopy、CanvasProjectAssetModal、toInsertPayload 等）
- `canvas/canvas-project-card.tsx` — 项目卡（导出：CanvasCreateCard、CanvasProjectCard、ProjectPreview 等）
- `canvas/canvas-share-modal.tsx` — 分享弹窗（导出：CanvasShareModal）
- `canvas/canvas-short-drama-entry.tsx` — 短剧流水线入口与进度条（导出：CanvasLinkedProjectEmptyState、CanvasDramaEmptyState、CanvasShortDramaEmptyState 等）
- `canvas/canvas-style-picker-modal.tsx` — 风格选择弹窗（导出：canvasStylePresets、resolveCanvasStylePreset、resolveProjectCanvasStyle 等）
- `canvas/canvas-transfer-dialogs.tsx` — 画布导入导出对话框（导出：CanvasTransferDialogs）
- `canvas/canvas-upload-modal.tsx` — 上传弹窗（导出：CanvasUploadModal）
- `canvas/canvas-workspace-asset-panel.tsx` — 工作区素材面板（导出：CanvasWorkspaceAssetPanel）
- `canvas/canvas-workspace-history-panel.tsx` — 工作区历史面板（导出：CanvasWorkspaceHistoryPanel）
- `canvas/canvas-workspace-node-list-panel.tsx` — 节点列表面板（导出：CanvasWorkspaceNodeListPanel）
- `canvas/canvas-workspace-overlays.tsx` — 工作区浮层集合（导出：PendingConnectionCreate、CanvasSelectionToolbar、CanvasNodePanelOverlay 等）
- `canvas/canvas-workspace-panel.tsx` — 工作区总面板（导出：CanvasWorkspacePanel）
- `canvas/canvas-workspace-personal-asset-preview.tsx` — 个人资产预览（导出：personalAssetIcon、CanvasWorkspacePersonalAssetPreview）
- `canvas/canvas-workspace-task-list-item.tsx` — 任务行（导出：TaskListItem）
- `canvas/canvas-workspace-task-panel.tsx` — 任务面板（导出：CanvasWorkspaceTaskPanel）
- `canvas/canvas-workspace-tool-panel.tsx` — 工具面板（导出：CanvasWorkspaceToolPanelProps、CanvasWorkspaceToolPanel）
- `canvas/character-outfit-bar.tsx` — characteroutfitbar（导出：CharacterStudioOutfitManager、CanvasNodeOutfitSelector）
- `canvas/storyboard-asset-picker-modal.tsx` — storyboardassetpickermodal（导出：StoryboardAssetPickerModal）
- `canvas/storyboard-assets-cell.tsx` — storyboardassetscell（导出：STORYBOARD_ASSET_ROLE_LABELS、StoryboardAssetsCell、AssetThumbnail）
- `canvas/style-asset-binding-modal.tsx` — styleassetbindingmodal（导出：StyleAssetBindingModal）
- `canvas/style-profile-editor-modal.tsx` — styleprofileeditormodal（导出：StyleProfileEditorModal）

## 菜单、选择器与浮层（16）

- `canvas/canvas-anchored-dropdown.tsx` — 锚定下拉容器（导出：CanvasAnchoredDropdown）
- `canvas/canvas-choose-effect-picker.tsx` — 效果选择器（导出：CanvasChooseEffectPicker）
- `canvas/canvas-choose-motion-picker.tsx` — 运镜选择器（导出：CanvasChooseMotionPicker）
- `canvas/canvas-context-menu.tsx` — 画布右键菜单（导出：CanvasNodeContextMenu）
- `canvas/canvas-create-menu.tsx` — 创建菜单（节点/资源/工作流）（导出：CanvasCreateCommand、CanvasCreateMenu）
- `canvas/canvas-mention-chips.tsx` — 引用胶囊（导出：TOOL_ICON_MAP、toolIconSvg、createInlineMentionChip 等）
- `canvas/canvas-mention-hover-preview.tsx` — 引用悬停预览（导出：MentionHoverTarget、useMentionHoverPreview、MentionHoverPreview）
- `canvas/canvas-mention-menu.tsx` — 引用菜单（导出：MentionMenuKeyEvent、MentionMenuKeyboard、MentionMenu 等）
- `canvas/canvas-preset-picker.tsx` — 预设选择器（导出：CanvasPresetPicker）
- `canvas/canvas-reference-picker.tsx` — 参考选择器（导出：CanvasReferencePickState、CanvasReferencePickerBar、CanvasReferenceNodeAction）
- `canvas/canvas-resource-mention-textarea.tsx` — 资源引用输入框（导出：EditableSelection、MentionTextPart、CanvasResourceMentionTextareaActions 等）
- `canvas/canvas-settings-popover.tsx` — 节点设置浮层（导出：CanvasSettingsPlacement、CanvasSettingsPopover）
- `canvas/canvas-size-picker.tsx` — 尺寸选择器（导出：CanvasSizePicker）
- `canvas/canvas-tool-menu.tsx` — 工具菜单（导出：CanvasToolMenuOption、CanvasToolMenuSurface）
- `canvas/canvas-tool-popover.tsx` — 工具浮层（导出：CanvasToolPopover）
- `canvas/canvas-toolbar.tsx` — 底部主工具条（tool-registry 驱动）（导出：CanvasToolbar）

## 其他画布组件（5）

- `canvas/canvas-active-task-panel.tsx` — 活跃任务浮层（导出：CanvasActiveTaskPanel）
- `canvas/canvas-creative-interaction.tsx` — canvascreativeinteraction（导出：CanvasCreativeDetail、canvasCreativeDetail、creativeProposalFailure 等）
- `canvas/canvas-text-editor-modal.tsx` — 文本编辑器弹窗（导出：CanvasTextEditorModal）
- `canvas/live2d-avatar.tsx` — 同页多个 Live2D 时谁先渲染；后台预览高于悬浮入口。（导出：Live2DAvatar）
- `canvas/use-canvas-text-lease.tsx` — usecanvastextlease（导出：useCanvasTextLease、CanvasTextLeaseIndicator）

## 3D 预演（previs）（21）

- `canvas/previs/canvas-previs-node-panel.tsx` — 预演节点面板（导出：CanvasPrevisNodePanel）
- `canvas/previs/canvas-previs-onboarding.tsx` — 预演引导（导出：usePrevisOnboarding、CanvasPrevisOnboarding）
- `canvas/previs/canvas-previs-workbench.tsx` — 3D 预演工作台（导出：CanvasPrevisWorkbench）
- `canvas/previs/previs-add-dialog.tsx` — 预演添加对象弹窗（导出：PrevisAddKind、PrevisAddResult、PrevisAddDialog）
- `canvas/previs/previs-camera-move-section.tsx` — 运镜段编辑（导出：PrevisCameraMoveSection、PrevisCameraMotionList）
- `canvas/previs/previs-canvas-dock.tsx` — 画布内预演 Dock（导出：PrevisCanvasDockProps、PrevisCanvasDock）
- `canvas/previs/previs-inspectors.tsx` — 预演检查器（导出：poseOptions、poseEditBones、shotSizeOptions 等）
- `canvas/previs/previs-mini-viewport.tsx` — 迷你视口（导出：PrevisMiniViewport）
- `canvas/previs/previs-path-menu.tsx` — 路径菜单（导出：PrevisPathMenu）
- `canvas/previs/previs-path-section.tsx` — 路径段编辑（导出：PrevisSketchPathList、PrevisPathSection）
- `canvas/previs/previs-point-menu.tsx` — 点位菜单（导出：PrevisPointMenu、nextPrevisMarkerLabel）
- `canvas/previs/previs-prop-library-panel.tsx` — 道具库面板（导出：PrevisPropThumb、PrevisPropLibraryPanel）
- `canvas/previs/previs-prop-view.tsx` — 道具视图（导出：PrevisPropVisual、resolvePrevisLayoutInstanceWorld、previsLayoutHeight 等）
- `canvas/previs/previs-sequencer.tsx` — 预演序列器/时间线（导出：PrevisSequencer）
- `canvas/previs/previs-travel-section.tsx` — 行进段编辑（导出：PrevisTravelSection）
- `canvas/previs/previs-view-toolbar.tsx` — 视图工具条（导出：PrevisViewToolbar）
- `canvas/previs/previs-viewport-dock.tsx` — 视口停靠（导出：PrevisViewportDock）
- `canvas/previs/previs-viewport.tsx` — 预演视口（导出：PrevisOrbitControls、PrevisViewportHandle、PrevisPathDragPoint 等）
- `canvas/previs/previs-world-panel.tsx` — 3D 世界面板（导出：PrevisWorldPanel、PrevisLayoutInspectorGroup、PrevisPropParamFields 等）
- `canvas/previs/previs-world-toolbar.tsx` — 3D 世界工具条（导出：PrevisWorldToolbarAction、PrevisWorldToolbar）
- `canvas/previs/previs-world-view.tsx` — 3D 世界视图（导出：previsFogAltitudeFactor、PrevisWorldView）

## 扩展节点（nodes）（4）

- `canvas/nodes/ai-art-critique-node.tsx` — AI 艺术点评节点（导出：ArtCritiqueNodeContent）
- `canvas/nodes/color-grade-node.tsx` — 调色节点（导出：ColorGradeNodeContent）
- `canvas/nodes/media-conversion-node.tsx` — 媒体转换节点（导出：MediaConversionNodeContent）
- `canvas/nodes/panorama-node.tsx` — 全景节点（导出：PanoramaNodeContent）

## 工具条（toolbars）（2）

- `canvas/toolbars/canvas-toolbar-more-menu.tsx` — 工具条更多菜单（导出：CanvasToolbarMoreMenu）
- `canvas/toolbars/toolbar-settings-modal.tsx` — 工具栏设置弹窗（导出：ToolbarSettingsModal）

## 艺术点评（art-critique）（2）

- `canvas/art-critique/ai-art-critique-modal.tsx` — AI 艺术点评弹窗（导出：CanvasTheme、ArtCritiquePromptStatus、AiArtCritiqueModal）
- `canvas/art-critique/ai-art-critique-report.tsx` — AI 艺术点评报告（导出：ART_CRITIQUE_STAGE_PROGRESS、ArtCritiqueProgress、ReportSummary 等）

## 逻辑模块（TS）

- `canvas/canvas-cloud-agent-attachments.ts` — Agent 附件模型与校验（导出：CloudAgentChatAttachment、agentAttachmentReferences）
- `canvas/canvas-cloud-agent-events.ts` — Agent 事件桥（SSE）（导出：applyAgentEvent）
- `canvas/canvas-composer-references.ts` — canvascomposerreferences（导出：composerReferences、insertComposerPreset）
- `canvas/canvas-drawing-editor-types.ts` — canvasdrawingeditortypes（导出：CanvasDrawingEditorHandle、CanvasDrawingEditorProps）
- `canvas/canvas-mention-editable.ts` — 引用可编辑区（导出：hasMentionTokenBoundary、splitMentionText、renderEditableParts 等）
- `canvas/canvas-node-action-context.ts` — 节点动作上下文（导出：CanvasNodeActionContextValue、CanvasNodeActionContext、useCanvasNodeActions）
- `canvas/canvas-node-generation.ts` — 图片和角色卡主图在最终 image URL 列表中的槽位顺序。（导出：CharacterGenerationReference、ResolvedCharacterVoice、NodeGenerationContext 等）
- `canvas/canvas-node-graph-context.ts` — 上游节点图上下文（导出：CanvasNodeGraphContextValue、CanvasNodeGraphContext、useUpstreamNodes）
- `canvas/canvas-node-prompt-config.ts` — canvasnodepromptconfig（导出：modeDisplayName、defaultMode、buildNodeConfig 等）
- `canvas/canvas-node-text-detection.ts` — 文字模型未声明图片输入能力（text.references.maxImages > 0，由管理员在模型能力中开启）时返回提示文案。（导出：CANVAS_TEXT_DETECTION_UNSUPPORTED、canvasTextDetectionModel、canvasTextDetectionSupportError 等）
- `canvas/canvas-presence-renderer.ts` — canvaspresencerenderer（导出：CanvasPeerIdentity、createCanvasPresenceRenderer）
- `canvas/canvas-script-editor-model.ts` — canvasscripteditormodel（导出：STORYBOARD_READING_COLUMNS、STORYBOARD_COLUMN_OPTIONS、storyboardReadingColumns 等）
- `canvas/character-outfits.ts` — characteroutfits（导出：CharacterOutfit、parseCharacterOutfits、resolveActiveCharacterOutfit 等）
- `canvas/previs/previs-monitor-window.ts` — 监视窗（导出：PrevisMonitorFrame、PrevisMonitorHandle、openPrevisMonitorWindow 等）
- `canvas/previs/previs-prop-thumbnails.ts` — previspropthumbnails（导出：usePrevisPropThumbnails）
- `canvas/previs/previs-viewport-capture.ts` — 近白远黑，固定米制范围。禁止逐帧自动归一化，否则深度视频会闪烁。（导出：PrevisCaptureOptions、PrevisCaptureSource、createPrevisDepthMaterial 等）
- `canvas/previs/previs-viewport-rig.ts` — previsviewportrig（导出：screenPixelsToWorldRadius、previsFingerGroup、normalizeModel 等）
- `canvas/previs/use-previs-actor-thumbnails.ts` — 演员缩略图 Hook（导出：usePrevisActorThumbnails）
- `canvas/previs/use-previs-save-coordinator.ts` — 保存协调 Hook（导出：PrevisSaveController、usePrevisSaveCoordinator）
- `canvas/use-agent-launcher-position.ts` — Agent 启动器定位 Hook（导出：useAgentLauncherPosition）
- `canvas/use-agent-panel-dock.ts` — Agent 面板停靠 Hook（导出：useAgentPanelDock）
- `canvas/use-agent-panel-layout.ts` — Agent 面板布局 Hook（导出：useAgentPanelLayout）
- `canvas/use-agent-reasoning-preference.ts` — Agent 推理偏好 Hook（导出：useAgentReasoningPreference）
- `canvas/use-canvas-connection-tilt.ts` — usecanvasconnectiontilt（导出：useCanvasConnectionTilt）
- `canvas/use-canvas-create-commands.ts` — usecanvascreatecommands（导出：useCanvasCreateCommands）
- `canvas/use-canvas-export.ts` — 所有画布导出入口共用加载反馈和异常处理，重复点击不再启动额外下载。（导出：useCanvasExport）
- `canvas/use-canvas-node-resize.ts` — usecanvasnoderesize（导出：useCanvasNodeResize）
- `canvas/use-image-tool-source.ts` — useimagetoolsource（导出：转发导出）
- `canvas/use-resolved-canvas-resource-references.ts` — 缩略图加载失败时调用：作废对应地址，并让正在使用它的提示词编辑器换新签名地址。（导出：reportResourcePreviewFailure、useResolvedCanvasResourceReferences）

## 样式文件

根级：`canvas-angle-scene.css`、`canvas-audio-stem.css`、`canvas-bottom-toolbar.css`、`canvas-cloud-agent-connectors.css`、`canvas-cloud-agent.css`、`canvas-collaboration-layer.css`、`canvas-collage-dialog.css`、`canvas-context-menu.css`、`canvas-file-upload.css`、`canvas-grid-split-picker.css`、`canvas-image-state.css`、`canvas-node-region-edit-dialog.css`、`canvas-pose-library-modal.css`、`canvas-script-editor-production.css`、`canvas-script-editor.css`、`canvas-short-drama-entry.css`、`canvas-tool-menu.css`、`canvas-video-preview-play.css`、`canvas-workspace-panel.css`、`canvas-zoom-controls.css`、`storyboard-assets-cell.css`
previs：`canvas-previs-node-card.css`、`canvas-previs-workbench.css`、`previs-floating.css`、`previs-world-panel.css`

---

统计：TSX 188 个，TS 29 个，CSS 25 个。
