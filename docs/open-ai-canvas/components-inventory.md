# open-ai-canvas components 逐组件明细

> 来源：`open-ai-canvas-main/web/src/components`（Vite + React 19 + AntD 6）

> 范围：338 个 `.tsx` 组件逐条列出；45 个 `.ts` 逻辑模块按目录归组；CSS 不逐条列出。

> 说明：关键组件人工校对；其余按文件命名、导出与中文注释归纳。画布目录的完整分组见 `canvas-files.md`。

## 根级 — 跨域通用组件（32 个 TSX）

- `asset-media-preview.tsx` — 素材媒体预览（导出：AssetMediaPreview）
- `audio-settings-panel.tsx` — 音频设置面板（导出：AudioSettingsPanel）
- `cached-resource-image.tsx` — 缓存资源图片（导出：CachedResourceImage）
- `channel-headers-editor.tsx` — 渠道请求头编辑器（导出：ChannelHeadersEditor、validateChannelHeaders）
- `choice-browser.tsx` — 选项浏览器（导出：BrowserChoice、ChoiceBrowser）
- `image-crop-dialog.tsx` — 图片裁剪对话框（导出：ImageCropDialogProps、ImageCropDialog）
- `image-generation-pending.tsx` — 图片生成中占位（导出：ImageGenerationPending）
- `image-parameter-fields.tsx` — 图片参数字段（导出：ImageParameterInput、ImageParameterFields、ImageParameterChoices 等）
- `image-settings-panel.tsx` — 图片设置面板（导出：ImageSettingsPanel、ImageProfileControls、applyImageSizeSelection 等）
- `image-size-picker.tsx` — 图片尺寸选择器（导出：ImageSizePicker）
- `image-size-presets-editor.tsx` — 图片尺寸预设编辑器（导出：ImageSizePresetsEditor）
- `media-preview.tsx` — 媒体预览（导出：MediaPreview）
- `media-settings-notice.tsx` — 媒体设置提示（导出：MediaSettingsNotice）
- `model-capability-editor.tsx` — 模型能力编辑器（导出：ModelCapabilityEditor）
- `model-capability-preview.tsx` — 模型能力预览（导出：ModelCapabilityPreview）
- `model-editor-modal.tsx` — 模型编辑器弹窗（导出：ModelEditorModal）
- `model-logo.tsx` — 模型 Logo（导出：ModelLogo、ModelIconPicker）
- `model-picker.tsx` — 模型选择器（导出：ModelPicker、ModelLabel、ModelRecentHealthTrack 等）
- `model-protocol-browser.tsx` — 模型协议浏览器（导出：ModelProtocolBrowser）
- `model-protocol-picker.tsx` — 模型协议选择器（导出：ModelCapabilityChoice、CapabilityCardPicker、ProtocolCardPicker 等）
- `model-tags.tsx` — 模型标签（导出：ModelTags）
- `payment-brand-icons.tsx` — 支付品牌图标（导出：ZHIFUFM_LOGO_SRC、PaymentBrandIcon）
- `payment-checkout-code.tsx` — 支付结账代码（导出：PaymentCheckoutCode）
- `protocol-upstream-tag.tsx` — 协议上游标签（导出：ProtocolUpstreamTag）
- `rolling-credit-text.tsx` — 滚动积分文本（导出：RollingCreditText、RollingCreditAmount）
- `thinking-level-slider.tsx` — 思考等级滑块（导出：ThinkingLevelSlider）
- `video-capability-options.tsx` — 视频能力选项（导出：VideoOperationOptions、VideoDurationOptions、VideoCapabilityOptions 等）
- `video-player.tsx` — 视频播放器（导出：VideoPlayer）
- `video-settings-panel.tsx` — 视频设置面板（导出：VideoSettingsPanel、VideoProfileControls、videoResolutionLabel 等）
- `workflow-field-mapping-editor.tsx` — 工作流字段映射编辑器（导出：WorkflowFieldMappingEditor）
- `workflow-graph-editor.tsx` — 工作流图编辑器（导出：WorkflowGraphEditor）
- `workflow-test-workbench.tsx` — 工作流测试工作台（导出：WorkflowTestWorkbench）

## ai/ — Agent 消息渲染（6 个 TSX）

- `ai/ai-message-code-block.tsx` — 代码块渲染（导出：AiMessageCodeBlock）
- `ai/ai-message-markdown.tsx` — Markdown 消息渲染（导出：AIMessageMarkdown）
- `ai/generation-phase-steps.tsx` — 生成阶段步骤（导出：GenerationPhaseSteps）
- `ai/generation-tool-card.tsx` — 生成工具卡（导出：GenerationToolStatus、GenerationToolCard）
- `ai/message-reasoning.tsx` — 推理过程渲染（导出：MessageReasoning）
- `ai/working-indicator.tsx` — 运行指示器（导出：WorkingDots、WorkingGlow）

## assets/ — 素材库（4 个 TSX）

- `assets/asset-library-card.tsx` — 素材库卡片（导出：AssetLibraryCard、AssetLibraryCardMedia）
- `assets/asset-library-picker-modal.tsx` — 素材库选择弹窗（导出：AssetPickerMediaKind、ASSET_PICKER_MEDIA_KIND_LABELS、officialAssetMediaKind 等）
- `assets/asset-rich-cover.tsx` — 素材封面（导出：CharacterAssetCover、characterAssetSummary、AudioWaveArt 等）
- `assets/team-asset-share-modal.tsx` — 团队素材分享弹窗（导出：TeamAssetShareModal）

## auth/ — 认证与权限守卫（16 个 TSX）

- `auth/auth-dialog-host.tsx` — 认证弹窗宿主（导出：AuthDialogHost）
- `auth/auth-dialog.tsx` — 认证弹窗（导出：AuthDialog）
- `auth/auth-form-parts.tsx` — 认证表单组件（导出：LinuxDOIcon、AuthNotice、AuthTabs 等）
- `auth/auth-login-form.tsx` — 登录表单（导出：AuthFormProps、AuthLoginForm）
- `auth/auth-login-link.tsx` — 登录链接（导出：AuthLoginLink）
- `auth/auth-panel.tsx` — 认证面板（导出：AuthPanelProps、AuthPanel）
- `auth/auth-recovery-form.tsx` — 找回密码表单（导出：AuthRecoveryForm）
- `auth/auth-session-hydrator.tsx` — 会话水合（导出：AuthSessionHydrator）
- `auth/geetest-widget.tsx` — 极验验证码组件（导出：CaptchaCancelledError、GeetestHandle、GeetestWidget）
- `auth/require-auth.tsx` — 登录守卫（导出：RequireAuth）
- `auth/require-feature.tsx` — 功能开关守卫（导出：RequireFeature）
- `auth/require-skill-admin.tsx` — 技能管理员守卫（导出：RequireSkillAdmin）
- `auth/turnstile-widget.tsx` — Turnstile 验证码（导出：TurnstileWidget）
- `auth/use-auth-captcha.tsx` — 人机验证 Hook（导出：AuthCaptchaController、useAuthCaptcha）
- `auth/verification-fields.tsx` — 验证码字段（导出：VerificationFields）
- `auth/wechat-registration-form.tsx` — 微信注册表单（导出：WechatRegistrationForm）

## brand/ — 品牌（1 个 TSX）

- `brand/brand-logo.tsx` — brandlogo（导出：BrandLogo、BrandLogoFrame）

## canvas/ — 画布核心（188 个 TSX）

- `canvas/agent-activity-icons.tsx` — Agent 活动状态图标（导出：AgentThinkGlyph、AgentInventoryGlyph、AgentDocumentGlyph 等）
- `canvas/agent-avatar-video.tsx` — Live2D 头像视频（Pixi）（导出：AgentAvatarVideo）
- `canvas/agent-page-trail.tsx` — Agent 页面轨迹（导出：AgentStatusCardData、parseAgentStatusCard、AgentStatusCard 等）
- `canvas/asset-picker-modal.tsx` — 选择结果转画布插入：角色卡需要读一次当前版本（形象、声音、设定），其它素材同步转换。（导出：InsertAssetPayload、AssetPickerModal、assetPickerSelectionToInsertPayloads 等）
- `canvas/batch-generation-settings-dialog.tsx` — batchgenerationsettingsdialog（导出：BatchGenerationSettings、BatchGenerationSettingsDialog）
- `canvas/canvas-active-task-panel.tsx` — 活跃任务浮层（导出：CanvasActiveTaskPanel）
- `canvas/canvas-agent-history.tsx` — Agent 历史会话（导出：AgentHistory）
- `canvas/canvas-agent-image-approval-settings.tsx` — 图片生成审批设置（导出：CanvasAgentImageApprovalSettings）
- `canvas/canvas-agent-reply-options.tsx` — Agent 回复选项（导出：AgentReplyOptionCards）
- `canvas/canvas-agent-skill-library-modal.tsx` — Agent 技能库弹窗（导出：CanvasAgentSkillLibraryModal）
- `canvas/canvas-agent-video-approval-settings.tsx` — 视频生成审批设置（导出：CanvasAgentVideoApprovalSettings）
- `canvas/canvas-agent-welcome.tsx` — Agent 欢迎页（导出：AgentWelcome）
- `canvas/canvas-anchored-dropdown.tsx` — 锚定下拉容器（导出：CanvasAnchoredDropdown）
- `canvas/canvas-angle-scene.tsx` — 角度场景（导出：CanvasAngleScene）
- `canvas/canvas-appearance-controls.tsx` — 画布外观（背景/网格/主题）（导出：CanvasAppearanceControls）
- `canvas/canvas-asset-preview.tsx` — 素材预览（导出：canvasAssetKindIcon、canvasAssetText、CanvasAssetThumbnail 等）
- `canvas/canvas-asset-tray.tsx` — 素材托盘（导出：CanvasAssetTray）
- `canvas/canvas-asset-tree.tsx` — 素材树（导出：ASSET_TREE_KIND_PREFIX、ASSET_TREE_ASSET_PREFIX、ASSET_TREE_VERSION_PREFIX 等）
- `canvas/canvas-asset-view.tsx` — 素材视图（导出：CanvasAssetView）
- `canvas/canvas-audio-player.tsx` — 音频播放器（导出：CanvasAudioPlayer）
- `canvas/canvas-audio-settings-popover.tsx` — 音频设置浮层（导出：CanvasAudioSettingKey、CanvasAudioSettingsPopover）
- `canvas/canvas-audio-stem-dialog.tsx` — 音频分轨弹窗（导出：CanvasAudioStemDialog）
- `canvas/canvas-audio-stem-task.tsx` — 音频分轨任务（导出：CanvasAudioStemTask）
- `canvas/canvas-batch-table-node.tsx` — 批量创作表节点（导出：CanvasBatchTableNodeContent）
- `canvas/canvas-camera-control-popover.tsx` — 相机控制浮层（导出：CanvasCameraControlPopover）
- `canvas/canvas-character-library-modal.tsx` — 角色库弹窗（导出：CanvasCharacterLibraryModal）
- `canvas/canvas-character-reference-modal.tsx` — 角色参考弹窗（导出：CanvasCharacterReferenceModal）
- `canvas/canvas-character-reference-node.tsx` — 角色参考节点（导出：useCharacterCoverSrc、characterCoverResourceId、characterInitial 等）
- `canvas/canvas-choose-effect-picker.tsx` — 效果选择器（导出：CanvasChooseEffectPicker）
- `canvas/canvas-choose-image-style-picker.tsx` — 图片风格选择器（导出：CanvasChooseImageStylePicker）
- `canvas/canvas-choose-motion-picker.tsx` — 运镜选择器（导出：CanvasChooseMotionPicker）
- `canvas/canvas-cloud-agent-chat-ui.tsx` — Agent 聊天渲染与计划清单（导出：CloudAgentPlanItem、CloudAgentFormOption、CloudAgentFormField 等）
- `canvas/canvas-cloud-agent-composer.tsx` — Agent 输入区（附件/@引用//技能/发送队列）（导出：MIN_AGENT_PROMPT_HEIGHT、MAX_AGENT_PROMPT_HEIGHT、clampAgentPromptHeight 等）
- `canvas/canvas-cloud-agent-connectors.tsx` — Agent 连接器（MCP 等）（导出：AgentMCPDestination、AgentConnectorsBar）
- `canvas/canvas-cloud-agent-media-batch-bar.tsx` — Agent 媒体批量操作条（导出：AgentMediaBatchBar）
- `canvas/canvas-cloud-agent-memory-cards.tsx` — Agent 长期记忆卡（导出：AgentMemoryUpdateCard、AgentSkillSuggestionCard）
- `canvas/canvas-cloud-agent-outbox.tsx` — 不能执行时的原因；null 表示可以执行。（导出：AgentOutboxPrimaryAction、AgentOutboxTray）
- `canvas/canvas-cloud-agent-panel-parts.tsx` — Agent 面板子组件（导出：AgentLauncher、AgentHeader、CONTEXT_PHASE_LABEL 等）
- `canvas/canvas-cloud-agent-panel.tsx` — 云端 Agent 主面板（导出：CanvasCloudAgentPanel）
- `canvas/canvas-cloud-agent-settings.tsx` — Agent 设置（导出：AGENT_PINNED_SKILL_LIMIT、AgentContextKey、SettingsSection 等）
- `canvas/canvas-collaboration-layer.tsx` — 多人协作光标/选区层（导出：CanvasCollaborationLayer）
- `canvas/canvas-collage-dialog.tsx` — 拼图对话框（导出：CanvasCollageDialog）
- `canvas/canvas-config-composer.tsx` — 生成配置输入（导出：CanvasConfigComposer）
- `canvas/canvas-config-node-panel.tsx` — 生成配置节点面板（导出：CanvasConfigNodePanel、WorkflowParameterControls、firstWorkflowParameterError）
- `canvas/canvas-connection-drafts.tsx` — 连线草稿（拖拽中的临时边）（导出：CanvasConnectionDrafts）
- `canvas/canvas-connections.tsx` — 节点连线渲染与命中（导出：ConnectionPath、CanvasConnectionBeam、canvasConnectionPath 等）
- `canvas/canvas-context-menu.tsx` — 画布右键菜单（导出：CanvasNodeContextMenu）
- `canvas/canvas-create-menu.tsx` — 创建菜单（节点/资源/工作流）（导出：CanvasCreateCommand、CanvasCreateMenu）
- `canvas/canvas-creative-interaction.tsx` — canvascreativeinteraction（导出：CanvasCreativeDetail、canvasCreativeDetail、creativeProposalFailure 等）
- `canvas/canvas-delete-projects-dialog.tsx` — 删除项目对话框（导出：CanvasDeleteProjectsDialog）
- `canvas/canvas-drama-adopt-modal.tsx` — 短剧结果采纳弹窗（导出：CanvasDramaAdoptModal）
- `canvas/canvas-drama-sidebar.tsx` — 短剧侧栏（导出：CanvasDramaSidebar）
- `canvas/canvas-drawing-editor-modal.tsx` — 绘图编辑器弹窗（导出：CanvasDrawingEditorModal）
- `canvas/canvas-drawing-excalidraw-editor.tsx` — Excalidraw 绘图编辑器（导出：CanvasDrawingExcalidrawEditor）
- `canvas/canvas-drawing-tldraw-editor.tsx` — tldraw 绘图编辑器（导出：CanvasDrawingTldrawEditor）
- `canvas/canvas-emotion-workspace.tsx` — 表情工作区（导出：CanvasEmotionWorkspace）
- `canvas/canvas-file-drop-overlay.tsx` — 文件拖放覆盖层（导出：CanvasFileDropOverlay）
- `canvas/canvas-file-upload-content.tsx` — 文件上传内容（导出：CanvasFileUploadContent）
- `canvas/canvas-focus-mode-bar.tsx` — 专注模式栏（导出：CanvasFocusModeBar）
- `canvas/canvas-folder-card.tsx` — 文件夹卡片（导出：CanvasFolderCard）
- `canvas/canvas-folder-preview.tsx` — 文件夹预览（导出：CanvasFolderPreview）
- `canvas/canvas-frame-node.tsx` — 画框节点（导出：CanvasFrameNode）
- `canvas/canvas-grid-split-picker.tsx` — 网格切分选择器（导出：CanvasGridSplitPicker）
- `canvas/canvas-history-drawer.tsx` — 历史抽屉（导出：CanvasHistoryDrawer）
- `canvas/canvas-image-compare-modal.tsx` — 图片对比弹窗（导出：CanvasImageCompareModal）
- `canvas/canvas-image-comparison.tsx` — 图片对比（导出：CanvasImageComparison）
- `canvas/canvas-image-layer-controls.tsx` — 图片图层控制（导出：CanvasImageLayerControls）
- `canvas/canvas-image-preview.tsx` — 图片预览（导出：CanvasImagePreview）
- `canvas/canvas-image-settings-popover.tsx` — 图片设置浮层（导出：CanvasImageSettingsPopover）
- `canvas/canvas-image-toolbar-tools.tsx` — 图片工具栏工具组（导出：buildImageToolbarTools、NineGridMenuItem、getNineGridMenuItems）
- `canvas/canvas-leafer-graphics-layer.tsx` — LeaferJS 图形层：连线/选择框/参考线/拖拽预览（导出：CanvasLeaferGraphicsLayer）
- `canvas/canvas-markdown-text-preview.tsx` — Markdown 文本预览（导出：MarkdownTextPreview）
- `canvas/canvas-media-version-modal.tsx` — 媒体版本弹窗（导出：CanvasMediaVersionModal）
- `canvas/canvas-mention-chips.tsx` — 引用胶囊（导出：TOOL_ICON_MAP、toolIconSvg、createInlineMentionChip 等）
- `canvas/canvas-mention-hover-preview.tsx` — 引用悬停预览（导出：MentionHoverTarget、useMentionHoverPreview、MentionHoverPreview）
- `canvas/canvas-mention-menu.tsx` — 引用菜单（导出：MentionMenuKeyEvent、MentionMenuKeyboard、MentionMenu 等）
- `canvas/canvas-mini-map.tsx` — 小地图（导出：Minimap）
- `canvas/canvas-nine-grid-picker.tsx` — 九宫格选择器（导出：CanvasNineGridPicker）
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
- `canvas/canvas-overlay-layer.tsx` — 画布浮层 Portal 层（导出：CanvasOverlayLayerProvider、useCanvasOverlayLayer、CanvasOverlayLayerContainer）
- `canvas/canvas-panorama-config-modal.tsx` — 全景配置弹窗（导出：PanoramaProjection、PanoramaSourceMode、PanoramaReferenceImage 等）
- `canvas/canvas-portrait-texture-popover.tsx` — 人像纹理浮层（导出：CanvasPortraitTexturePopover）
- `canvas/canvas-pose-library-modal.tsx` — 姿势库弹窗（导出：CanvasPoseLibraryModal）
- `canvas/canvas-preset-picker.tsx` — 预设选择器（导出：CanvasPresetPicker）
- `canvas/canvas-project-asset-modal.tsx` — 项目资产弹窗（导出：projectAssetModalCopy、CanvasProjectAssetModal、toInsertPayload 等）
- `canvas/canvas-project-card.tsx` — 项目卡（导出：CanvasCreateCard、CanvasProjectCard、ProjectPreview 等）
- `canvas/canvas-prompt-font-size-control.tsx` — 提示词字号控制（导出：CanvasPromptFontSizeControl）
- `canvas/canvas-prompt-optimizer-drawer.tsx` — 提示词优化抽屉（导出：CanvasPromptOptimizerDrawer）
- `canvas/canvas-reference-audio-preview.tsx` — 参考音频预览（导出：CanvasReferenceAudioPreview）
- `canvas/canvas-reference-picker.tsx` — 参考选择器（导出：CanvasReferencePickState、CanvasReferencePickerBar、CanvasReferenceNodeAction）
- `canvas/canvas-resource-mention-textarea.tsx` — 资源引用输入框（导出：EditableSelection、MentionTextPart、CanvasResourceMentionTextareaActions 等）
- `canvas/canvas-script-editor-production.tsx` — 剧本编辑器（成片制作）（导出：StoryboardShotProduction）
- `canvas/canvas-script-editor.tsx` — 剧本编辑器（导出：CanvasScriptEditor）
- `canvas/canvas-script-node-parts.tsx` — 剧本节点局部组件（导出：storyboardStepState、StoryboardMiniPipeline、GenerationBatchDetails 等）
- `canvas/canvas-script-node.tsx` — 剧本节点（导出：CanvasScriptNodeContent）
- `canvas/canvas-settings-popover.tsx` — 节点设置浮层（导出：CanvasSettingsPlacement、CanvasSettingsPopover）
- `canvas/canvas-share-modal.tsx` — 分享弹窗（导出：CanvasShareModal）
- `canvas/canvas-short-drama-entry.tsx` — 短剧流水线入口与进度条（导出：CanvasLinkedProjectEmptyState、CanvasDramaEmptyState、CanvasShortDramaEmptyState 等）
- `canvas/canvas-size-picker.tsx` — 尺寸选择器（导出：CanvasSizePicker）
- `canvas/canvas-style-picker-modal.tsx` — 风格选择弹窗（导出：canvasStylePresets、resolveCanvasStylePreset、resolveProjectCanvasStyle 等）
- `canvas/canvas-subtitle-overlay.tsx` — 字幕叠加层（导出：CanvasSubtitleOverlay）
- `canvas/canvas-subtitle-text.tsx` — 字幕文本（导出：SubtitleHighlightedText）
- `canvas/canvas-text-editor-modal.tsx` — 文本编辑器弹窗（导出：CanvasTextEditorModal）
- `canvas/canvas-tool-menu.tsx` — 工具菜单（导出：CanvasToolMenuOption、CanvasToolMenuSurface）
- `canvas/canvas-tool-popover.tsx` — 工具浮层（导出：CanvasToolPopover）
- `canvas/canvas-toolbar.tsx` — 底部主工具条（tool-registry 驱动）（导出：CanvasToolbar）
- `canvas/canvas-transfer-dialogs.tsx` — 画布导入导出对话框（导出：CanvasTransferDialogs）
- `canvas/canvas-upload-modal.tsx` — 上传弹窗（导出：CanvasUploadModal）
- `canvas/canvas-video-depth-dialog.tsx` — 视频深度弹窗（导出：CanvasVideoDepthDialog）
- `canvas/canvas-video-draft-actions.tsx` — 视频草稿操作（导出：CanvasVideoDraftActions）
- `canvas/canvas-video-enhance-dialog.tsx` — 视频增强弹窗（导出：CanvasVideoEnhanceDialog）
- `canvas/canvas-video-frame-dialog.tsx` — 视频截帧弹窗（导出：CanvasVideoFrameParams、CanvasVideoFrameDialog）
- `canvas/canvas-video-preview-image.tsx` — 视频预览图（导出：CanvasVideoPreviewImage）
- `canvas/canvas-video-prompt-tools.tsx` — 视频提示词工具（导出：CanvasVideoPromptTools）
- `canvas/canvas-video-segment-dialog.tsx` — 视频片段弹窗（导出：CanvasVideoSegmentItem、CanvasVideoSegmentParams、CanvasVideoSegmentDialog）
- `canvas/canvas-video-settings-popover.tsx` — 视频设置浮层（导出：CanvasVideoSettingsPopover）
- `canvas/canvas-viewport.tsx` — 视口交互：滚轮/触控板/双指缩放、平移、框选、拖放（导出：CanvasViewport、CanvasGrid）
- `canvas/canvas-workspace-asset-panel.tsx` — 工作区素材面板（导出：CanvasWorkspaceAssetPanel）
- `canvas/canvas-workspace-history-panel.tsx` — 工作区历史面板（导出：CanvasWorkspaceHistoryPanel）
- `canvas/canvas-workspace-node-list-panel.tsx` — 节点列表面板（导出：CanvasWorkspaceNodeListPanel）
- `canvas/canvas-workspace-overlays.tsx` — 工作区浮层集合（导出：PendingConnectionCreate、CanvasSelectionToolbar、CanvasNodePanelOverlay 等）
- `canvas/canvas-workspace-panel.tsx` — 工作区总面板（导出：CanvasWorkspacePanel）
- `canvas/canvas-workspace-personal-asset-preview.tsx` — 个人资产预览（导出：personalAssetIcon、CanvasWorkspacePersonalAssetPreview）
- `canvas/canvas-workspace-task-list-item.tsx` — 任务行（导出：TaskListItem）
- `canvas/canvas-workspace-task-panel.tsx` — 任务面板（导出：CanvasWorkspaceTaskPanel）
- `canvas/canvas-workspace-tool-panel.tsx` — 工具面板（导出：CanvasWorkspaceToolPanelProps、CanvasWorkspaceToolPanel）
- `canvas/canvas-workspace-video-thumbnail.tsx` — 视频缩略图（导出：CanvasWorkspaceVideoThumbnail）
- `canvas/canvas-zoom-controls.tsx` — 缩放控制（导出：CanvasZoomControls）
- `canvas/canvas-zoom-readout.tsx` — 缩放读数（导出：useCanvasZoomPercent、CanvasZoomReadout）
- `canvas/character-media-library.tsx` — 素材库分页查询：只保留已同步到云端、可被角色卡绑定的素材，滚到底部自动加载下一页。（导出：CanvasMediaTitles、CharacterImageLibrary、CharacterVoiceLibrary）
- `canvas/character-outfit-bar.tsx` — characteroutfitbar（导出：CharacterStudioOutfitManager、CanvasNodeOutfitSelector）
- `canvas/live2d-avatar.tsx` — 同页多个 Live2D 时谁先渲染；后台预览高于悬浮入口。（导出：Live2DAvatar）
- `canvas/read-only-canvas-stage.tsx` — 只读分享画布舞台（导出：ReadOnlyCanvasStageProps、ReadOnlyCanvasStage）
- `canvas/storyboard-asset-picker-modal.tsx` — storyboardassetpickermodal（导出：StoryboardAssetPickerModal）
- `canvas/storyboard-assets-cell.tsx` — storyboardassetscell（导出：STORYBOARD_ASSET_ROLE_LABELS、StoryboardAssetsCell、AssetThumbnail）
- `canvas/style-asset-binding-modal.tsx` — styleassetbindingmodal（导出：StyleAssetBindingModal）
- `canvas/style-profile-editor-modal.tsx` — styleprofileeditormodal（导出：StyleProfileEditorModal）
- `canvas/use-canvas-text-lease.tsx` — usecanvastextlease（导出：useCanvasTextLease、CanvasTextLeaseIndicator）
- 逻辑模块（23）：`canvas-cloud-agent-attachments.ts`(工具)、`canvas-cloud-agent-events.ts`(工具)、`canvas-composer-references.ts`(工具)、`canvas-drawing-editor-types.ts`(工具)、`canvas-mention-editable.ts`(工具)、`canvas-node-action-context.ts`(工具)、`canvas-node-generation.ts`(工具)、`canvas-node-graph-context.ts`(工具)、`canvas-node-prompt-config.ts`(工具)、`canvas-node-text-detection.ts`(工具)、`canvas-presence-renderer.ts`(工具)、`canvas-script-editor-model.ts`(工具)、`character-outfits.ts`(工具)、`use-agent-launcher-position.ts`(Hook)、`use-agent-panel-dock.ts`(Hook)、`use-agent-panel-layout.ts`(Hook)、`use-agent-reasoning-preference.ts`(Hook)、`use-canvas-connection-tilt.ts`(Hook)、`use-canvas-create-commands.ts`(Hook)、`use-canvas-export.ts`(Hook)、`use-canvas-node-resize.ts`(Hook)、`use-image-tool-source.ts`(Hook)、`use-resolved-canvas-resource-references.ts`(Hook)

### canvas/art-critique/ — 艺术点评

- `canvas/art-critique/ai-art-critique-modal.tsx` — AI 艺术点评弹窗（导出：CanvasTheme、ArtCritiquePromptStatus、AiArtCritiqueModal）
- `canvas/art-critique/ai-art-critique-report.tsx` — AI 艺术点评报告（导出：ART_CRITIQUE_STAGE_PROGRESS、ArtCritiqueProgress、ReportSummary 等）

### canvas/nodes/ — 扩展节点

- `canvas/nodes/ai-art-critique-node.tsx` — AI 艺术点评节点（导出：ArtCritiqueNodeContent）
- `canvas/nodes/color-grade-node.tsx` — 调色节点（导出：ColorGradeNodeContent）
- `canvas/nodes/media-conversion-node.tsx` — 媒体转换节点（导出：MediaConversionNodeContent）
- `canvas/nodes/panorama-node.tsx` — 全景节点（导出：PanoramaNodeContent）

### canvas/previs/ — 3D 预演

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
- 逻辑模块（6）：`previs-monitor-window.ts`(工具)、`previs-prop-thumbnails.ts`(工具)、`previs-viewport-capture.ts`(工具)、`previs-viewport-rig.ts`(工具)、`use-previs-actor-thumbnails.ts`(Hook)、`use-previs-save-coordinator.ts`(Hook)

### canvas/toolbars/ — 工具条

- `canvas/toolbars/canvas-toolbar-more-menu.tsx` — 工具条更多菜单（导出：CanvasToolbarMoreMenu）
- `canvas/toolbars/toolbar-settings-modal.tsx` — 工具栏设置弹窗（导出：ToolbarSettingsModal）

## conversation/ — 语音与波形（3 个 TSX）

- `conversation/audio-waveform.tsx` — 音频波形（导出：AudioWaveform）
- `conversation/voice-recording-button.tsx` — 录音按钮（导出：VoiceRecordingButton）
- `conversation/voice-recording-inline.tsx` — 内联录音（导出：VoiceRecordingInline）
- 逻辑模块（1）：`index.ts`(工具)

## creation/ — 创作 Agent（1 个 TSX）

- `creation/creative-agent-cards.tsx` — 创作 Agent 卡片（导出：CreativeQuestionCardProps、CreativeQuestionCard、CreativeProposalCardProps 等）

## feedback/ — 反馈（2 个 TSX）

- `feedback/feedback-modal.tsx` — 选中类型后展示的「写清楚这几点」清单和一键套用的模板。（导出：FeedbackModal）
- `feedback/topbar-feedback-button.tsx` — topbarfeedbackbutton（导出：TopbarFeedbackButton）

## layout/ — 应用外壳与工作区（41 个 TSX）

- `layout/agent-page-activity.tsx` — Agent 页面活动（导出：AgentPageActivity）
- `layout/app-changelog-dialog.tsx` — 更新日志对话框（导出：AppChangelogDialog）
- `layout/app-changelog-modal.tsx` — 更新日志弹窗（导出：APP_VERSION、AppChangelogButton）
- `layout/app-feedback.tsx` — 应用反馈（导出：APP_MESSAGE_CONFIG、APP_NOTIFICATION_CONFIG、AppFeedbackProvider）
- `layout/app-providers.tsx` — 应用全局 Provider 装配（导出：AppProviders）
- `layout/app-top-nav.tsx` — 顶部导航（导出：AppWorkspaceShell）
- `layout/banner-announcement-content.tsx` — bannerannouncementcontent（导出：bannerAnnouncementBarStyle、BannerAnnouncementLinkHint、BannerAnnouncementTitle）
- `layout/banner-announcements-slider.tsx` — 横幅公告轮播（导出：BannerAnnouncementsSlider）
- `layout/client-root-init.tsx` — clientrootinit（导出：ClientRootInit）
- `layout/collection-toolbar.tsx` — 内容库的浏览控件，不复用后台表格的筛选外框。（导出：CollectionToolbar）
- `layout/generation-success-notifier.tsx` — 生成成功通知（导出：GenerationSuccessNotifier）
- `layout/identity-provider-badge.tsx` — identityproviderbadge（导出：isLinuxDOIdentity、IdentityProviderBadge）
- `layout/language-menu.tsx` — 界面语言入口。顶栏用图标，登录页显示当前语言。 选项显示各语言自称 + 英文名，切换后整页刷新（见 switchLocale）。（导出：LanguageMenu、LanguageOptionGrid）
- `layout/model-setup-guide.tsx` — 模型配置引导（导出：ModelSetupGuide）
- `layout/page-resource-error-state.tsx` — pageresourceerrorstate（导出：PageResourceErrorState、PageResourceBoundary）
- `layout/site-compliance-footer.tsx` — 站点合规页脚（导出：SiteComplianceFooter）
- `layout/system-announcement-center.tsx` — 系统公告中心（导出：SystemAnnouncementCenter）
- `layout/team-invitation-center.tsx` — 团队邀请中心（导出：openTeamInvitations、TeamInvitationTrigger、TeamInvitationCenter）
- `layout/team-space-directory.tsx` — 团队空间目录（导出：openSpaceDirectory、TeamSpaceDirectoryHost、PersonalSpaceCreditOverview）
- `layout/team-space-switcher.tsx` — 团队空间切换（导出：TeamSpaceSwitcher）
- `layout/update-announcement-content.tsx` — updateannouncementcontent（导出：UpdateAnnouncementContent）
- `layout/user-avatar.tsx` — 用户头像（导出：UserAvatar）
- `layout/user-group-badge.tsx` — 分组徽章：vip 金色、svip 紫粉渐变带流光；none 或未分组时不渲染。（导出：UserGroupBadge、UserGroupAvatarRing）
- `layout/user-oss-settings-form.tsx` — userosssettingsform（导出：UserOSSSettingsForm）
- `layout/workspace-account-card.tsx` — 账号卡（导出：WorkspaceAccountCard）
- `layout/workspace-account-menu.tsx` — 账号菜单（导出：WorkspaceAccountMenu）
- `layout/workspace-command-palette.tsx` — 命令面板（导出：WorkspaceCommandPalette）
- `layout/workspace-credit-gift-mark.tsx` — workspacecreditgiftmark（导出：WorkspaceCreditGiftMark）
- `layout/workspace-page.tsx` — 工作区页面壳（导出：WorkspacePage、PageHeader、ListToolbar 等）
- `layout/workspace-sidebar-checkin.tsx` — workspacesidebarcheckin（导出：WorkspaceSidebarCheckin）
- `layout/workspace-sidebar-footer.tsx` — workspacesidebarfooter（导出：WorkspaceSidebarFooter）
- `layout/workspace-sidebar-history.tsx` — workspacesidebarhistory（导出：WorkspaceSidebarHistory）
- `layout/workspace-sidebar-nav.tsx` — 侧栏导航（导出：WorkspaceNavItem、workspaceNavActiveId、WorkspaceSidebarNav）
- `layout/workspace-sidebar-storage-meter.tsx` — workspacesidebarstoragemeter（导出：WorkspaceSidebarStorageMeter）
- `layout/workspace-state.tsx` — workspacestate（导出：WorkspaceStateKind、WorkspaceState、WorkspaceNoResultsState 等）
- `layout/workspace-storage-limit-notice.tsx` — 任一业务请求因容量不足或只读被拒时，刷新用量并给出“清理素材 / 购买空间”入口。 只补充提醒，调用方原有的错误处理和提示保持不变。（导出：WorkspaceStorageLimitNotice）
- `layout/workspace-top-bar-extension.tsx` — 顶栏扩展位（导出：WorkspaceTopBarExtensionProvider、WorkspaceTopBarExtensionSlot、useWorkspaceTopBarMount）
- `layout/workspace-top-bar.tsx` — 工作区顶栏（导出：WorkspaceTopBar）
- `layout/workspace-wallet-history-row.tsx` — 钱包流水行（导出：WalletHistoryRow）
- `layout/workspace-wallet-modal.tsx` — 钱包弹窗（导出：WorkspaceWalletHost、WorkspaceWalletModal）
- `layout/workspace-wallet-topup.tsx` — 钱包充值（导出：TopupCategory、topupProductValue、WalletTopupPanel）
- 逻辑模块（1）：`workspace-sidebar-state.ts`(工具)

## mcp/ — MCP 管理（3 个 TSX）

- `mcp/mcp-connection-editor.tsx` — MCP 连接编辑器（导出：MCPConnectionEditor）
- `mcp/mcp-manager.tsx` — MCP 服务管理（导出：MCPManager）
- `mcp/mcp-template-editor.tsx` — MCP 模板编辑器（导出：MCPTemplateEditor）
- 逻辑模块（1）：`mcp-form.ts`(工具)

## payment/ — 支付（3 个 TSX）

- `payment/membership.tsx` — membership（导出：refreshMembershipAccess、membershipQueryKey、useMembershipBoundary 等）
- `payment/payment-orders-panel.tsx` — paymentorderspanel（导出：paymentOrdersQueryKey、PaymentOrdersPanel）
- `payment/use-payment-order-flow.tsx` — 在线支付下单、扫码、轮询、关单与重建收银台的共用流程。 onGranted 对每个订单只触发一次，调用方在其中刷新余额或容量。（导出：usePaymentOrderFlow）

## prompt/ — 提示词编辑器（1 个 TSX）

- `prompt/prompt-code-editor.tsx` — 提示词代码编辑器（导出：PromptCodeEditorHandle、PromptCodeEditor）

## skills/ — 技能浏览与运行时（4 个 TSX）

- `skills/github-skill-source.tsx` — GitHub 技能源（导出：GitHubSkillSource）
- `skills/skill-curation-browser.tsx` — 技能策展浏览（导出：curationIconKeys、curationIconLabels、curationIcon 等）
- `skills/skill-recommendations-modal.tsx` — 技能推荐弹窗（导出：SkillRecommendationsModal）
- `skills/skill-runtime-picker.tsx` — 技能运行时选择（导出：useSkillRuntimeCatalog、SkillRuntimePicker）

## ui/ — 基础 UI 体系（33 个 TSX）

- `ui/agent-orb.tsx` — Agent 球体视觉（导出：AgentOrbState、agentOrbStateForAvatar、AgentOrb）
- `ui/animated-theme-toggler.tsx` — 主题切换器（导出：TransitionVariant、AnimatedThemeToggler）
- `ui/announcement-content.tsx` — 公告内容渲染（导出：AnnouncementContent）
- `ui/credit-star.tsx` — 积分星标（导出：CreditStar）
- `ui/ecommerce-icons.tsx` — ecommerceicons（导出：EcommerceIconProps、ExportIcon、GlobeIcon 等）
- `ui/fluid-orb.tsx` — 流体球视觉（导出：FluidOrb）

### ui/aceternity/ — Aceternity 动效

- `ui/aceternity/announcement-timeline-modal.tsx` — 公告时间线弹窗（导出：AnnouncementTimelineModal）
- `ui/aceternity/comet-card.tsx` — 彗星卡片（导出：CometCard）
- `ui/aceternity/floating-dock.tsx` — Aceternity 浮动 Dock（导出：FloatingDockCommand、FloatingDockSwitchOption、FloatingDockSwitch 等）
- `ui/aceternity/full-screen-loader.tsx` — 全屏加载器（导出：FullScreenLoader、WorkspaceRouteLoader）
- `ui/aceternity/hover-border-gradient.tsx` — 悬停渐变边框（导出：HoverBorderGradient）
- `ui/aceternity/spotlight-surface.tsx` — 聚光灯表面（导出：SpotlightSurface）
- `ui/aceternity/workspace-signal-icon.tsx` — 工作区信号图标（导出：WorkspaceSignalIconVariant、WorkspaceSignalIcon）

### ui/base/ — 基础原子组件

- `ui/base/list-search-input.tsx` — 列表搜索输入（导出：ListSearchInput）

### ui/base/badges/ — badges

- `ui/base/badges/status-badge.tsx` — 状态徽标（导出：statusBadgeTone、statusBadgeVariants、StatusBadgeProps 等）
- 逻辑模块（1）：`index.ts`(工具)

### ui/base/buttons/ — buttons

- `ui/base/buttons/delete-button.tsx` — 删除按钮（导出：DeleteButton）
- `ui/base/buttons/icon-button.tsx` — 图标按钮（导出：iconButtonVariants、IconButtonProps、IconButton）
- `ui/base/buttons/tool-button.tsx` — 工具按钮（导出：toolButtonVariants、ToolButtonProps、ToolButton）
- 逻辑模块（1）：`index.ts`(工具)

### ui/base/checkbox/ — checkbox

- `ui/base/checkbox/checkbox-group.tsx` — 复选框组（导出：CheckboxGroupOption、CheckboxGroupProps、CheckboxGroup）
- `ui/base/checkbox/checkbox.tsx` — 复选框（导出：CheckboxProps、Checkbox）
- 逻辑模块（1）：`index.ts`(工具)

### ui/base/kbd/ — kbd

- `ui/base/kbd/kbd.tsx` — 快捷键键帽（导出：KbdProps、Kbd）
- 逻辑模块（1）：`index.ts`(工具)

### ui/base/segmented-control/ — segmented-control

- `ui/base/segmented-control/segmented-control.tsx` — 分段控制（导出：SegmentedSize、SegmentedOption、SegmentedControlProps 等）
- 逻辑模块（1）：`index.ts`(工具)

### ui/base/select/ — select

- `ui/base/select/select.tsx` — Select 基础件（导出：SelectSize、SelectAppearance、SelectOption 等）
- 逻辑模块（1）：`index.ts`(工具)

### ui/base/switch/ — switch

- `ui/base/switch/switch.tsx` — Switch 基础件（导出：SwitchProps、Switch）
- 逻辑模块（1）：`index.ts`(工具)

### ui/base/tooltip/ — tooltip

- `ui/base/tooltip/ant-tooltip.tsx` — AntD Tooltip 封装（导出：TOOLTIP_ENTER_DELAY_SECONDS、AntTooltip）
- `ui/base/tooltip/tooltip.tsx` — Tooltip 基础件（导出：TooltipPlacement、TooltipProps、Tooltip）
- 逻辑模块（1）：`index.ts`(工具)

### ui/product/ — 产品级组件

- `ui/product/media-placeholder.tsx` — 媒体占位（导出：MediaPlaceholder）
- `ui/product/relative-time.tsx` — 相对时间（导出：RelativeTime）

### ui/product/app-drawer/ — app-drawer

- `ui/product/app-drawer/app-drawer.tsx` — 产品级抽屉（导出：AppDrawerProps、AppDrawer）
- 逻辑模块（1）：`index.ts`(工具)

### ui/product/app-modal/ — app-modal

- `ui/product/app-modal/app-modal.tsx` — 产品级弹窗（导出：AppModalProps、AppModal）
- 逻辑模块（1）：`index.ts`(工具)

### ui/product/callout/ — callout

- `ui/product/callout/callout.tsx` — 提示条（导出：CalloutTone、CalloutProps、Callout）
- 逻辑模块（1）：`index.ts`(工具)

### ui/product/empty-state/ — empty-state

- `ui/product/empty-state/empty-state.tsx` — 空状态（导出：emptyStateVariants、EmptyStateProps、EmptyState）
- 逻辑模块（1）：`index.ts`(工具)

### ui/product/settings-row/ — settings-row

- `ui/product/settings-row/settings-row.tsx` — 设置行（导出：SettingsRowProps、SettingsRow）
- 逻辑模块（1）：`index.ts`(工具)

---

统计：TSX 338 个，TS 45 个。
