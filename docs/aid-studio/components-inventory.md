# aid-studio components 逐组件明细

> 来源：`aid-studio-main/frontend/web/components`（Next.js 16 + React 19 + AntD 6）

> 范围：573 个 `.tsx` 组件逐条列出；249 个 `.ts` 逻辑模块按目录归组；CSS 与组件同名 colocate，不逐条列出。

> 说明：关键组件与画布目录已人工校对；其余按文件命名与导出归纳。每条含路径、用途、主要导出。

## 根级

- `ModalTitleWatermark.tsx` — 弹窗标题水印（导出：ModalTitleWatermarkProps、ModalTitleWatermark）

## account/ — 账号设置（3 个 TSX）

- `account/AccountSettingsFields.tsx` — 账号设置表单字段（导出：SectionIntro、Field、CodeField 等）
- `account/AccountSettingsHost.tsx` — 账号设置宿主容器（导出：AccountSettingsHost）
- `account/AccountSettingsSections.tsx` — 账号设置分区（资料/安全/第三方）（导出：AccountPasswordSection、AccountContactSection、AccountWechatSection 等）
- 逻辑模块（1）：`useAccountVerificationCode.ts`(Hook)

## app/ — 应用级 Provider 与启动（6 个 TSX）

- `app/AntdThemeProvider.tsx` — AntD 主题与全局弹层容器（导出：AID_ANTD_STATIC_HOLDER_CLASS、resolveAidPopupContainer、renderAidAntdStaticHolder 等）
- `app/AppBootstrap.tsx` — 应用启动引导（导出：AppBootstrap）
- `app/AppShellOverlay.tsx` — 全局壳层遮罩（loading/路由）（导出：AppShellOverlay）
- `app/HtmlShellClass.tsx` — HTML 壳层 class 同步（导出：HtmlShellClass）
- `app/RouteGuard.tsx` — 客户端路由守卫（登录/移动端）（导出：RouteGuard）
- `app/ViewportScaleEffect.tsx` — 视口紧凑缩放适配（导出：ViewportScaleEffect）

## assistant/ — Agent 助手业务 UI（21 个 TSX）

- `assistant/AssistantApprovalCard.tsx` — 运行授权/单项调用审批卡（导出：AssistantApprovalCard）
- `assistant/AssistantArtifactAdoption.tsx` — 助手产物采纳（导出：AssistantArtifactAdoption）
- `assistant/AssistantArtifactReader.tsx` — 产物阅读器（导出：AssistantArtifactReader）
- `assistant/AssistantArtifactsPanel.tsx` — 产物面板（导出：AssistantArtifactsPanel）
- `assistant/AssistantConfirmationSection.tsx` — 助手线程内确认区（导出：AssistantConfirmationSection）
- `assistant/AssistantConversationTimeline.tsx` — 会话时间线与消息渲染（导出：AssistantConversationReasoning、AssistantConversationProgressEvent、AssistantConversationContent 等）
- `assistant/AssistantEffectAction.tsx` — 助手效果动作（定位画布目标）（导出：AssistantEffectAction）
- `assistant/AssistantEntryPanel.tsx` — 助手总入口（桌面/移动抽屉）（导出：AssistantEntryPanel）
- `assistant/AssistantExecutionPanel.tsx` — 执行面板（预算/恢复/定位）（导出：AssistantExecutionPanel）
- `assistant/AssistantQuestionDeck.tsx` — Agent 追问问题卡组（导出：AssistantQuestionDeck）
- `assistant/AssistantResultCards.tsx` — 任务卡/预算卡（导出：AssistantBudgetCard、AssistantTaskCard）
- `assistant/AssistantRunActivity.tsx` — 运行活动流（导出：AssistantRunActivity）
- `assistant/AssistantRunBudgetEditor.tsx` — 运行预算编辑器（导出：AssistantRunBudgetEditor）
- `assistant/AssistantSeriesAdoptionPanel.tsx` — 系列项目采纳面板（导出：AssistantSeriesAdoptionPanel）
- `assistant/AssistantSeriesPreview.tsx` — 系列项目预览（导出：AssistantSeriesPreview）
- `assistant/AssistantSessionPanel.tsx` — 会话主面板（消息/输入/模型/预算）（导出：AssistantSessionPickerProps、AssistantConversationView、AssistantSessionPanelProps 等）
- `assistant/AssistantSourceCoverage.tsx` — 来源覆盖率（导出：AssistantSourceCoverage）
- `assistant/AssistantSourceImportPanel.tsx` — 来源导入面板（导出：AssistantSourceImportPanel）
- `assistant/AssistantSourcesPanel.tsx` — 来源列表面板（导出：AssistantSourcesPanel）
- `assistant/AssistantStepHistory.tsx` — 步骤历史（导出：AssistantStepHistory）
- `assistant/AssistantTaskEta.tsx` — 任务预计完成时间（导出：AssistantTaskEta）

## atoms/ — 原子视觉组件（3 个 TSX）

- `atoms/AidHoverLogo.tsx` — 品牌 Logo 悬停动效（导出：AidHoverLogo）
- `atoms/AppConfirmIcon.tsx` — 确认弹窗图标（导出：AppConfirmIconVariant、AppConfirmIcon）
- `atoms/SidebarNavHoverIcon.tsx` — 侧栏导航悬停图标（导出：SidebarNavHoverIcon）

## auth/ — 认证输入底层（1 个 TSX）

- `auth/AuthDarkField.tsx` — 暗色认证输入容器（导出：AuthDarkFieldSurface、AuthDarkFieldProps、AuthDarkField）

## canvas/ — 画布项目与公开页（8 个 TSX）

- `canvas/CanvasAccessPage.tsx` — 画布Access页面（导出：CanvasInviteAccessPage、CanvasShareAccessPage）
- `canvas/CanvasProjectAddDotField.tsx` — 画布项目新增Dot字段（导出：CanvasProjectAddDotField）
- `canvas/CanvasProjectCollection.tsx` — 作品库页把搜索放进顶栏。传入后列表不再自带搜索框。（导出：CanvasProjectCollection）
- `canvas/CanvasProjectPanel.tsx` — 画布项目面板（导出：CanvasProjectPanel）
- `canvas/CanvasPublicationGallery.tsx` — 画布发布画廊（导出：CanvasPublicationGallery、CanvasPublicationGalleryContent）
- `canvas/CanvasPublicationNav.tsx` — 画布发布Nav（导出：CanvasPublicationNav）
- `canvas/CanvasPublicationPage.tsx` — 画布发布页面（导出：CanvasPublicationPage）
- `canvas/CanvasReadonlySnapshot.tsx` — 画布只读Snapshot（导出：CanvasReadonlySnapshot）

## case/ — 案例详情（3 个 TSX）

- `case/CaseDetailLayout.tsx` — 案例详情的同一套页面骨架；不同内容只提供媒体、信息和服务端准许的操作。（导出：CaseDetailLayout、CaseDetailLoading）
- `case/CaseDetailMedia.tsx` — 保留手动入口（导出：CaseDetailMedia）
- `case/CaseMediaLoading.tsx` — 案例媒体加载（导出：CaseMediaLoading、CaseMediaImage）

## common/ — 通用组件库（54 个 TSX）

- `common/AppLoadingIndicator.tsx` — App 加载指示器（导出：AppLoadingIndicator）
- `common/AssetCardCancelIcon.tsx` — 素材卡取消图标（导出：AssetCardCancelIcon）
- `common/AsyncModalLoading.tsx` — 异步弹窗加载态（导出：AsyncModalLoading）
- `common/BillingQuoteConfirm.tsx` — 计费报价确认（导出：BillingQuoteConfirm）
- `common/BillingQuoteHint.tsx` — 计费报价提示（导出：BillingQuoteHint）
- `common/CreateEditorViewport.tsx` — 创作编辑器视口（导出：useCreateEditorPortalStyle、CreateEditorViewport）
- `common/DiscussionGroupPanel.tsx` — 讨论群面板（导出：默认导出）
- `common/EllipsisTooltip.tsx` — 省略号 Tooltip（导出：EllipsisTooltipProps、EllipsisTooltip）
- `common/FlowActionIcon.tsx` — 流程动作图标（导出：FlowActionIcon）
- `common/HistoryRecordWrap.tsx` — 历史记录容器（导出：HistoryRecordWrapProps、HistoryRecordWrap）
- `common/HorizontalScrollTabBar.tsx` — 横向滚动标签栏（导出：HorizontalScrollTabBarProps、HorizontalScrollTabBarHandle、HorizontalScrollTabBar）
- `common/ImagePreviewViewer.tsx` — 图片大图预览器（导出：ImagePreviewViewerProps、ImagePreviewViewerHandle、ImagePreviewViewer）
- `common/InfiniteScrollLoadFooter.tsx` — 无限滚动加载页脚（导出：InfiniteScrollLoadFooterProps、InfiniteScrollLoadFooter）
- `common/InvitePromoPanel.tsx` — 邀请推广面板（导出：InvitePromoPanel）
- `common/ModelBillingRules.tsx` — 模型计费规则（导出：ModelBillingRules）
- `common/ModelFreeBadge.tsx` — 模型免费徽标（导出：ModelFreeBadge）
- `common/NotificationBadge.tsx` — 通知徽标（导出：NotificationBadge）
- `common/OpenSourcePanel.tsx` — 开源信息面板（导出：FloatingPanelHandle）
- `common/PageLoadingOverlay.tsx` — 页面加载遮罩（导出：PageLoadingOverlay、RouteLoadingScreen）
- `common/PreviewableImageThumb.tsx` — 可预览图片缩略图（导出：PreviewableImageThumbProps、PreviewableImageThumb）
- `common/PromptAssetRefPicker.tsx` — 提示词素材引用选择器（导出：PromptAssetRefPickerProps、PromptAssetRefPicker）
- `common/PromptParamRefPicker.tsx` — 提示词参数引用选择器（导出：PromptParamRefPickerProps、PromptParamRefPicker）
- `common/PublishCasePlazaModal.tsx` — 发布到案例广场弹窗（导出：PublishCasePlazaModalProps、PublishCasePlazaModal）
- `common/RechargeModal.tsx` — 充值弹窗（导出：RechargeModalProps、RechargeModal）
- `common/RichTextEditor.tsx` — 富文本编辑器（TipTap）（导出：RichTextEditorProps、RichTextEditorHandle、RichTextEditor）
- `common/ShimmerImage.tsx` — 微光骨架图片（导出：ShimmerImageProps、ShimmerImage）
- `common/ShimmerVideo.tsx` — 微光骨架视频（导出：ShimmerVideoProps、ShimmerVideoHandle、ShimmerVideo）
- `common/StoryboardModalTabThumbnail.tsx` — 分镜弹窗页签缩略图（导出：StoryboardModalTabThumbnailProps、StoryboardModalTabThumbnail、resolveStoryboardModalTabMedia）
- `common/StyleThumbnail.tsx` — 风格缩略图（导出：StyleThumbnail）
- `common/SubmitAreaBilling.tsx` — 提交区计费信息（导出：SubmitAreaBilling）
- `common/ThemePreference.tsx` — 主题偏好（导出：ThemePreference）
- `common/UserMenuDropdown.tsx` — 用户菜单下拉（导出：默认导出）
- `common/VideoPosterImg.tsx` — 视频封面图（导出：VideoPosterImgProps、VideoPosterImg）
- `common/VideoPosterThumb.tsx` — 视频封面缩略图（导出：VideoPosterThumbProps、VideoPosterThumb）
- `common/ViewportCompactScaleToggle.tsx` — 紧凑视口缩放开关（导出：ViewportCompactScaleToggle）
- `common/richTextEditorMount.tsx` — RichTextEditor 的 Quill 异步挂载与事件接线（原 onMounted 主体，拆出以控制主文件体量）（导出：RichTextEditorMountDeps、mountRichTextEditorQuill）
- 逻辑模块（2）：`richTextEditorInternals.ts`(工具)、`richTextEditorQuillScan.ts`(工具)

### common/agent-conversation/ — 通用 Agent 会话

- `common/agent-conversation/AgentConversationPanel.tsx` — 通用 Agent 会话面板（导出：AgentConversationPanelProps、AgentConversationPanel）
- `common/agent-conversation/AgentConversationViewport.tsx` — 会话消息视口（导出：AgentConversationViewportHandle、AgentConversationViewport）
- `common/agent-conversation/AgentPausedRuntimeNotice.tsx` — 运行时暂停提示（导出：AgentPausedRuntimeNotice）
- `common/agent-conversation/AgentResponseStoppedDivider.tsx` — 回复停止分隔线（导出：AgentResponseStoppedDividerProps、AgentResponseStoppedDivider）
- `common/agent-conversation/AgentThinkingPreview.tsx` — 思考预览（导出：AgentThinkingPreviewProps、AgentThinkingPreview）
- `common/agent-conversation/AgentThinkingProcess.tsx` — 思考过程（导出：AgentThinkingProcessProps、AgentThinkingProcess）
- 逻辑模块（1）：`agentConversationReveal.ts`(工具)

### common/aspect-ratio-picker/ — 宽高比选择

- `common/aspect-ratio-picker/AspectRatioPickerPopover.tsx` — 宽高比选择浮层（导出：AspectRatioShape、AspectRatioPickerPopoverProps、AspectRatioPickerPopover）

### common/composer-send/ — 发送按钮

- `common/composer-send/ComposerSendButton.tsx` — 输入发送按钮（导出：ComposerSendGlyph、ComposerSendButtonProps、ComposerSendButton）

### common/liquid-orb/ — 液态球

- `common/liquid-orb/LiquidOrb.tsx` — 液态球视觉组件（导出：LiquidOrbProps、LiquidOrb）
- 逻辑模块（5）：`liquidOrbController.ts`(工具)、`liquidOrbDock.ts`(工具)、`liquidOrbMath.ts`(工具)、`liquidOrbShader.ts`(工具)、`liquidOrbSupport.ts`(工具)

### common/publication/ — 发布

- `common/publication/PublicationFormFeedback.tsx` — 发布表单反馈（导出：PublicationFormFeedback）
- `common/publication/PublicationHistory.tsx` — 发布历史（导出：PublicationHistoryVersion、PublicationHistory）
- `common/publication/PublicationStatus.tsx` — 发布状态（导出：PublicationReviewSummary、publicationTone、PublicationBadge 等）

### common/recharge/ — 充值

- `common/recharge/CreditConsumeHost.tsx` — 积分消费宿主（导出：openCreditConsume、CreditConsumeHost）
- `common/recharge/RechargeConsumeDrawer.tsx` — 消费明细抽屉（导出：RechargeConsumeDrawerProps、RechargeConsumeDrawer）
- `common/recharge/RechargeOrdersDrawer.tsx` — 充值订单抽屉（导出：RechargeOrderTabKey、RechargeOrdersDrawerProps、RechargeOrdersDrawer）
- `common/recharge/RechargePayModal.tsx` — 充值支付弹窗（导出：RechargePayModalProps、RechargePayModal）
- `common/recharge/RechargePresentation.tsx` — 充值展示层（导出：rechargeModalClasses、RechargeTitle、RechargeAmount）
- 逻辑模块（3）：`rechargeFormat.ts`(工具)、`rechargeModalSupport.ts`(工具)、`rechargeOverlayLifecycle.ts`(工具)

### common/skill-picker/ — 技能选择

- `common/skill-picker/SkillPickerPopover.tsx` — 技能选择浮层（导出：SkillPickerPopoverProps、SkillPickerPopover）

## create/ — 创作流程与系列项目（12 个 TSX）

- `create/CreateFlowShell.tsx` — 创作流程壳（侧栏/流程条/SSE）（导出：CreateFlowShell）
- `create/SeriesAssetDesignModal.tsx` — 系列资产设计弹窗（导出：SeriesAssetDesignModal）
- `create/SeriesProjectAssetCard.tsx` — 系列项目资产卡（导出：SeriesProjectAssetCardProps、SeriesProjectAssetCard）
- `create/SeriesScriptImport.tsx` — 系列剧本导入（导出：SeriesScriptImport）

### create/create-flow-shell/ — 创作流程壳组件

- `create/create-flow-shell/CreateFlowShellOverlays.tsx` — 流程壳浮层集合（导出：CreateFlowShellOverlays）
- `create/create-flow-shell/CreateFlowShellSkeleton.tsx` — 流程壳骨架屏（导出：CreateFlowShellSkeleton）
- `create/create-flow-shell/CreateFlowSkeleton.tsx` — 流程骨架屏（导出：CreateFlowSkeleton）
- `create/create-flow-shell/CreateFlowStepLoading.tsx` — 步骤加载态（导出：CreateFlowStepLoading）
- `create/create-flow-shell/CreateFlowStepStrip.tsx` — 步骤流程条（导出：CreateFlowStepStripProps、CreateFlowStepStrip）
- `create/create-flow-shell/CreateFlowToolbar.tsx` — 流程工具栏（导出：CreateFlowToolbarProps、CreateFlowToolbar）
- 逻辑模块（4）：`CreateFlowLazyComponents.ts`(工具)、`useCreateFlowGlobalTasks.ts`(Hook)、`useCreateFlowPublishExport.ts`(Hook)、`useCreateFlowPublishGuide.ts`(Hook)

### create/project-preview/ — 公开项目预览

- `create/project-preview/PublicProjectPreviewProvider.tsx` — 公开项目预览 Provider（导出：PublicProjectPreviewProvider）
- `create/project-preview/PublicProjectReadonlyBadge.tsx` — 公开项目只读徽标（导出：PublicProjectReadonlyBadge）

## forgot-password/ — 找回密码（6 个 TSX）

- `forgot-password/ForgotPasswordDoneStep.tsx` — 完成步骤（导出：ForgotPasswordDoneStep）
- `forgot-password/ForgotPasswordField.tsx` — 找回密码表单字段（导出：ForgotPasswordField）
- `forgot-password/ForgotPasswordPage.tsx` — 找回密码页容器（导出：ForgotPasswordPage）
- `forgot-password/ForgotPasswordResetStep.tsx` — 重置密码步骤（导出：ForgotPasswordResetStep）
- `forgot-password/ForgotPasswordStepper.tsx` — 找回密码步骤条（导出：ForgotPasswordStepper）
- `forgot-password/ForgotPasswordVerifyStep.tsx` — 验证码验证步骤（导出：ForgotPasswordVerifyStep）

## home/ — 首页与个人面板（27 个 TSX）

- `home/AboutPanel.tsx` — 关于面板（导出：AboutPanel）
- `home/AssetsLibraryPanel.tsx` — 素材库面板（导出：AssetsLibraryPanel）
- `home/BillingPanel.tsx` — 账单面板（导出：BillingPanel）
- `home/CasePlazaCard.tsx` — 案例广场卡片（导出：CasePlazaCardProps、CasePlazaCard）
- `home/CasePlazaMasonry.tsx` — 案例广场瀑布流（导出：CasePlazaMasonryProps、CasePlazaMasonry）
- `home/DiscoverySubmissionModal.tsx` — 发现投稿弹窗（导出：DiscoverySubmissionModalProps、DiscoverySubmissionModal）
- `home/DiscoverySubmissionsPanel.tsx` — 投稿记录面板（导出：DiscoverySubmissionsPanel）
- `home/FaqPanel.tsx` — FAQ 面板（导出：FaqPanel）
- `home/GallerySubmitIcon.tsx` — 画廊投稿图标（导出：GallerySubmitIcon）
- `home/HomeCanvasTour.tsx` — 首页画布导览（导出：HomeCanvasTour）
- `home/HomeRecordFooter.tsx` — 首页记录页脚（导出：HomeRecordFooter）
- `home/HomeUpdates.tsx` — 首页更新（导出：HomeUpdates）
- `home/HomeUpdatesDialog.tsx` — 更新弹窗（导出：HomeUpdatesDialog）
- `home/InvitePanel.tsx` — 邀请面板（导出：InvitePanel）
- `home/WorksCardActionIcons.tsx` — 作品卡操作图标（导出：WorksCardDeleteIcon、WorksCardEditIcon）
- `home/WorksLibraryAddCard.tsx` — 作品库新建卡（导出：WorksLibraryAddCardProps、WorksLibraryAddCard）
- `home/WorksLibraryPanel.tsx` — 作品库面板（导出：WorksLibraryPanelProps、WorksLibraryPanel）
- `home/WorksLibraryPublishedAction.tsx` — 作品发布操作（导出：WorksLibraryPublishedActionProps、WorksLibraryPublishedAction）

### home/composer/ — 首页输入编排

- `home/composer/HomeCanvasAssistantControls.tsx` — 首页画布助手控制（导出：HomeCanvasAssistantControlsProps、HomeCanvasAssistantControls、HomeCanvasAssistantSelections）
- `home/composer/HomeComposer.tsx` — 首页输入编排器（导出：HomeComposerProps、HomeComposer）
- `home/composer/HomeComposerBox.tsx` — 首页输入盒子（导出：HomeComposerRatio、HomeComposerBoxProps、HomeComposerBox 等）
- `home/composer/HomeComposerOrbit.tsx` — 首页输入轨道视觉（导出：HomeComposerOrbit）
- `home/composer/HomeComposerStyleField.tsx` — 首页风格字段（导出：HomeComposerStyleField）

### home/theme/ — 首页主题

- `home/theme/HomeCanvasNodeThumb.tsx` — 首页画布节点缩略（导出：HomeCanvasNodeThumb）
- `home/theme/HomeHeroField.tsx` — 首页头图点阵（导出：HomeHeroField）
- `home/theme/HomeSegmented.tsx` — 首页分段控件（导出：HomeSegmentOption、HomeSegmented）
- `home/theme/HomeThemeProvider.tsx` — 首页主题 Provider（导出：HomeThemeProvider、useHomeTheme）
- 逻辑模块（5）：`homeHeroDotField.ts`(工具)、`homeHeroSweepClock.ts`(工具)、`homeTheme.ts`(工具)、`useHomePointerChrome.ts`(Hook)、`watchHomeMotion.ts`(工具)

## layout/ — 首页壳与侧栏（5 个 TSX）

- `layout/AppSidebar.tsx` — 应用侧栏（导出：AppSidebar）
- `layout/HomeLegacyShell.tsx` — 旧版首页壳（导出：HomeLegacyShell）
- `layout/HomeNewShell.tsx` — 新版首页壳（导出：HomeNewShell）
- `layout/HomeNewSidebar.tsx` — 新版首页侧栏（导出：HomeNewSidebarHandle）

### layout/legacy/ — 旧版壳层

- `layout/legacy/UserMenuDropdown.tsx` — fixed 定位，由父级根据触发按钮计算（导出：UserMenuDropdownProps、UserMenuDropdownHandle、UserMenuDropdown）

## login/ — 登录（8 个 TSX）

- `login/LoginAgreementHint.tsx` — 登录协议提示（导出：LoginAgreementHint）
- `login/LoginAltMethods.tsx` — 其他登录方式（导出：LoginAltMethods）
- `login/LoginCodePanel.tsx` — 验证码登录面板（导出：LoginCodePanel）
- `login/LoginModal.tsx` — 登录弹窗（导出：LoginModal）
- `login/LoginModalField.tsx` — 登录表单字段（导出：LoginModalField）
- `login/LoginModalHost.tsx` — 登录弹窗宿主（导出：LoginModalHost）
- `login/LoginPasswordPanel.tsx` — 密码登录面板（导出：LoginPasswordPanel）
- `login/LoginWechatPanel.tsx` — 微信登录面板（导出：LoginWechatPanel）
- 逻辑模块（2）：`usePersistedCountdown.ts`(Hook)、`useWechatLogin.ts`(Hook)

## onboarding/ — 新手引导（2 个 TSX）

- `onboarding/OnboardingProvider.tsx` — 新手引导 Provider（导出：OnboardingProvider）
- `onboarding/SpotlightTour.tsx` — 聚光灯分步引导（导出：SpotlightTour）

## previz/ — 3D 预演（21 个 TSX）

- `previz/PrevizAdoptionScopeDialog.tsx` — 预演采纳范围对话框（导出：PrevizAdoptionScopeDialog）
- `previz/PrevizAgentDock.tsx` — 预演 Agent 操作坞（导出：PrevizAgentDock）
- `previz/PrevizAgentVisuals.tsx` — 预演 Agent 视觉（导出：PrevizAssistantMark、PrevizModelingMark、PrevizAgentActionGlyph）
- `previz/PrevizAssistantDock.tsx` — 预演助手操作坞（导出：PrevizAssistantDock）
- `previz/PrevizBuildFiles.tsx` — 预演构建文件（导出：PrevizBuildFiles）
- `previz/PrevizBuildResult.tsx` — 预演构建结果（导出：PrevizBuildResult）
- `previz/PrevizComposerAttachments.tsx` — 预演输入附件（导出：PrevizComposerAttachments）
- `previz/PrevizComposerSurface.tsx` — 预演输入面（导出：PrevizComposerSurface、PrevizModelingHint）
- `previz/PrevizControls.tsx` — 预演控制（导出：BoxMark、Tool、Choice 等）
- `previz/PrevizEditor.tsx` — 预演编辑器（导出：PrevizEditorSession、PrevizAuthoringTools、PrevizAuthoring）
- `previz/PrevizFollowCamera.tsx` — 跟随相机（导出：PrevizFollowCamera）
- `previz/PrevizGlbObjectInspector.tsx` — GLB 对象检查器（导出：PrevizGlbObjectInspector）
- `previz/PrevizInspector.tsx` — 预演检查器（导出：PrevizInspector）
- `previz/PrevizKeyframeAction.tsx` — 关键帧动作（导出：PrevizKeyframeAction）
- `previz/PrevizModalProvider.tsx` — 预演弹窗 Provider（导出：PrevizModalProvider）
- `previz/PrevizObjectList.tsx` — 对象列表（导出：PrevizObjectList）
- `previz/PrevizPreviewResult.tsx` — 预览结果（导出：PrevizPreviewResult）
- `previz/PrevizProjectDialog.tsx` — 预演项目对话框（导出：PrevizProjectDialog）
- `previz/PrevizServerProjects.tsx` — 服务端预演项目（导出：PrevizServerProjects）
- `previz/PrevizShotClip.tsx` — 预演镜头片段（导出：PrevizShotClip）
- `previz/PrevizTimeline.tsx` — 预演时间线（导出：PrevizTimelineRows）
- 逻辑模块（3）：`usePrevizAssistantIdentity.ts`(Hook)、`usePrevizCloudSave.ts`(Hook)、`usePrevizSession.ts`(Hook)

## steps/ — 短剧制作步骤（97 个 TSX）

- `steps/AgentDropdown.tsx` — Agent 选择下拉（导出：AgentDropdown）
- `steps/AgentPickerModal.tsx` — Agent 选择弹窗（含模型卡）（导出：AgentPickerModal）
- `steps/AudioPickerModal.tsx` — 音频选择弹窗（导出：AudioPickerModal）
- `steps/BatchGenerateAssetModal.tsx` — 批量生成资产弹窗（导出：BatchAssetType、BatchAssetMode、BatchAssetItem 等）
- `steps/BatchGenerateStoryboardModal.tsx` — 批量生成分镜弹窗（导出：BatchGenerateStoryboardModal）
- `steps/BatchRegenerateDubbingModal.tsx` — 批量重配配音弹窗（导出：BatchRegenerateDubbingModalProps、BatchRegenerateDubbingModal）
- `steps/CaptureVideoFrameModal.tsx` — 视频截帧弹窗（导出：CaptureVideoFrameModalProps、CaptureVideoFrameModal）
- `steps/CreateFirstStepFormBody.tsx` — 创建项目首步表单（导出：CreateFirstStepFormBodyProps、CreateFirstStepFormBody）
- `steps/CreateFirstStepModal.tsx` — 创建项目首步弹窗（导出：CreateFirstStepModalProps、CreateFirstStepModal）
- `steps/DialogueDrawPanel.tsx` — 对白绘制面板（导出：DialogueDrawPanelProps、DialogueDrawPanel）
- `steps/Dubbing.tsx` — 配音步骤主组件（导出：DubbingProps、Dubbing）
- `steps/DubbingEditLeftPanel.tsx` — 配音编辑左栏（导出：DubbingEditLeftPanelProps、DubbingEditLeftPanelHandle、DubbingEditLeftPanel）
- `steps/EditSceneImageModal.tsx` — 场景图编辑弹窗（导出：EditSceneImageModal）
- `steps/EditStoryboardDubbingModal.tsx` — 分镜配音编辑弹窗（导出：EditStoryboardDubbingModalProps、EditStoryboardDubbingModal）
- `steps/EditStoryboardImageModal.tsx` — 入口转发：实现位于 `edit-storyboard-image/` 子目录（导出：转发导出）
- `steps/EditStoryboardVideoModal.tsx` — 分镜视频编辑弹窗（导出：EditStoryboardVideoModal）
- `steps/EnhanceImageModePopover.tsx` — 图片增强模式浮层（导出：EnhanceImageModePopover）
- `steps/ExtractAgentModal.tsx` — 提取 Agent 弹窗（导出：ExtractModalScope、ExtractAgentStartPayload、ExtractAgentModal）
- `steps/GenerateModelConfigBlock.tsx` — 生成模型配置块（导出：GenerateModelConfigBlockProps、GenerateModelConfigBlock）
- `steps/GenerateSourceImagesStrip.tsx` — 生成源图横条（导出：GenerateSourceStripImage、GenerateSourceImagesStripProps、GenerateSourceImagesStrip）
- `steps/GlobalGenerateTaskPopover.tsx` — 全局生成任务浮层（导出：GlobalGenerateTaskPopoverProps、GlobalGenerateTaskPopover）
- `steps/GlobalSetting.tsx` — 全局设置步骤（导出：GlobalSettingProps、GlobalSetting）
- `steps/GlobalSettingPagePanel.tsx` — 全局设置页面板（导出：GlobalSettingPagePanelProps、GlobalSettingPagePanel）
- `steps/ImportAssetList.tsx` — 导入素材列表（导出：ImportAssetListProps、ImportAssetList）
- `steps/ImportAssetVideoThumb.tsx` — 导入素材视频缩略图（导出：ImportAssetVideoThumbProps、ImportAssetVideoThumb）
- `steps/ImportReferenceImageModal.tsx` — 导入参考图弹窗（导出：ImportReferenceImageModalProps、ImportReferenceImageModal）
- `steps/ImportSceneImageModal.tsx` — 导入场景图弹窗（导出：ImportSceneImageModalProps、ImportSceneImageModal）
- `steps/ImportScriptModal.tsx` — 导入剧本弹窗（导出：ImportScriptModal）
- `steps/ModelSelectDropdown.tsx` — 模型选择下拉（导出：ModelSelectDropdown）
- `steps/MultiAngleCameraModal.tsx` — 多机位相机弹窗（导出：MultiAngleCameraModal）
- `steps/MusicPickerModal.tsx` — 音乐选择弹窗（导出：MusicLibraryItem、MusicPickerConfirmPayload、MusicPickerModalProps 等）
- `steps/NineGridGeneratePanel.tsx` — 九宫格生成面板（导出：NineGridGeneratePanelProps、NineGridGeneratePanel）
- `steps/PersonalVoiceLibrary.tsx` — 个人音色库（导出：PersonalVoiceLibrary）
- `steps/ProjectGenConfigModal.tsx` — 项目生成配置弹窗（导出：ProjectGenConfigModalProps、ProjectGenConfigModal）
- `steps/PromptReferenceImage.tsx` — 提示词参考图（导出：PromptReferenceImage）
- `steps/PromptScriptFileHeader.tsx` — 提示词剧本文件头（导出：PromptScriptFileHeaderProps、PromptScriptFileHeader）
- `steps/SceneCharacterProp.tsx` — 角色/场景/道具步骤主组件（导出：SceneCharacterProp）
- `steps/SceneSettingModal.tsx` — 场景设置弹窗（导出：SceneSettingModal）
- `steps/SelectAssetImageModal.tsx` — 入口转发：实现位于 `select-asset-image/` 子目录（导出：转发导出）
- `steps/SelectAssetVideoFrameTab.tsx` — 素材视频帧选择页签（导出：VideoFrameAssetItem、SelectAssetVideoFrameTabProps、SelectAssetVideoFrameTab）
- `steps/SelectAssetVoiceTab.tsx` — 素材音频选择页签（导出：OfficialVoicePick、SelectAssetVoiceTabProps、SelectAssetVoiceTab）
- `steps/SelectSceneImageModal.tsx` — 场景图选择弹窗（导出：SelectSceneImageModalProps、SelectSceneImageModal）
- `steps/SettingCardImagePopover.tsx` — 设定卡图片浮层（导出：SettingCardImagePopover）
- `steps/SettingSelectField.tsx` — 设定下拉字段（导出：SettingSelectField）
- `steps/SpeakerRolePickerModal.tsx` — 说话角色选择弹窗（导出：SpeakerRolePickerModalProps、SpeakerRolePickerModal）
- `steps/StoryScript.tsx` — 剧本创作步骤主组件（导出：StoryScriptHandle、StoryScript）
- `steps/StoryboardGenerateModal.tsx` — 分镜生成弹窗（导出：ShotDensity、VideoModelId、AspectRatioOption 等）
- `steps/StoryboardGeneratePanel.tsx` — 分镜生成面板（导出：StoryboardGeneratePanel）
- `steps/StoryboardLeftPanel.tsx` — 分镜左栏（导出：StoryboardLeftPanel）
- `steps/StoryboardParamSettingsModal.tsx` — 分镜参数设置弹窗（导出：StoryboardParamSettingsModalHandle、StoryboardParamSettingsModal）
- `steps/StoryboardScript.tsx` — 分镜脚本步骤（导出：StoryboardScriptProps、StoryboardScript）
- `steps/StoryboardScriptModal.tsx` — 分镜脚本弹窗（导出：StoryboardScriptModal）
- `steps/StoryboardToolbarOpsDropdown.tsx` — 分镜工具栏操作下拉（导出：StoryboardOpsMenuItem、StoryboardToolbarOpsDropdownProps、StoryboardToolbarOpsDropdown）
- `steps/StoryboardVideo.tsx` — 分镜视频步骤（导出：StoryboardVideoProps、StoryboardVideo）
- `steps/TouchEditModal.tsx` — 触摸编辑弹窗（导出：TouchEditModal）
- `steps/UpscaleModelPopover.tsx` — 放大模型浮层（导出：UpscaleModelOption、UpscaleBillingTarget、UpscaleModelPopover）
- `steps/VideoPreview.tsx` — 成品预览/时间线步骤（导出：VideoPreview）
- `steps/VoiceTimbrePickerModal.tsx` — 音色选择弹窗（导出：VoiceTimbreItem、VoiceTimbreConfirmPayload、VoiceTimbrePickerModalProps 等）
- 逻辑模块（1）：`heavyEditorModalLoaders.ts`(工具)

### steps/batch-generate-storyboard/ — 批量分镜生成

- 逻辑模块（1）：`useBatchStoryboardModels.ts`(Hook)

### steps/dubbing/ — 配音

- `steps/dubbing/DubbingCardView.tsx` — 配音卡片视图（导出：DubbingCardViewProps、DubbingCardView）
- `steps/dubbing/DubbingListView.tsx` — 配音列表视图（导出：DubbingListViewProps、DubbingListView）
- `steps/dubbing/DubbingVideoRequiredOverlay.tsx` — 需先有视频的提示遮罩（导出：DubbingVideoRequiredOverlay）
- 逻辑模块（3）：`dubbingViewShared.ts`(工具)、`useDubbingPanelOps.ts`(Hook)、`useDubbingStepRestore.ts`(Hook)

### steps/edit-scene-image/ — 场景图编辑

- 逻辑模块（23）：`sceneModalCanvasGenerateActions.ts`(工具)、`sceneModalExternalStatus.ts`(工具)、`sceneModalFallbackResolve.ts`(工具)、`sceneModalGenerateRequest.ts`(工具)、`sceneModalImageInteractionOps.ts`(业务操作)、`sceneModalImagePersistenceOps.ts`(业务操作)、`sceneModalImportImages.ts`(工具)、`sceneModalInteractionHandlers.ts`(工具)、`sceneModalScopeHelpers.ts`(工具)、`sceneModalTaskParsers.ts`(工具)、`sceneModalTaskResultOps.ts`(业务操作)、`settingEditPermission.ts`(工具)、`types.ts`(类型)、`useEditSceneImageModalController.ts`(Hook)、`useEditSceneImageModalEffects.ts`(Hook)、`useMirrored.ts`(Hook)、`useSceneModalGenerate.ts`(Hook)、`useSceneModalImageActions.ts`(Hook)、`useSceneModalImageList.ts`(Hook)、`useSceneModalModels.ts`(Hook)、`useSceneModalTaskRestore.ts`(Hook)、`useSceneModalTaskState.ts`(Hook)、`useSceneModalTaskStateCore.ts`(Hook)

### steps/edit-storyboard-dubbing/ — 分镜配音编辑

- `steps/edit-storyboard-dubbing/DubbingHistoryPanel.tsx` — 配音历史面板（导出：DubbingHistoryPanelProps、DubbingHistoryPanel）
- `steps/edit-storyboard-dubbing/DubbingModalSkeleton.tsx` — 配音弹窗骨架屏（导出：DubbingModalSkeleton）
- `steps/edit-storyboard-dubbing/DubbingSceneTabs.tsx` — 场景分页签（导出：DubbingSceneTabItem、DubbingSceneTabsProps、DubbingSceneTabs）
- 逻辑模块（13）：`derived.ts`(工具)、`draftOps.ts`(业务操作)、`generateOps.ts`(业务操作)、`helpers.ts`(工具)、`lipSyncCancelOps.ts`(业务操作)、`lipSyncOps.ts`(业务操作)、`lipSyncPrimaryOps.ts`(业务操作)、`recordsOps.ts`(业务操作)、`types.ts`(类型)、`useDubbingHeroVideo.ts`(Hook)、`useDubbingModalState.ts`(Hook)、`useDubbingTtsPreview.ts`(Hook)、`useMirrored.ts`(Hook)

### steps/edit-storyboard-image/ — 分镜图编辑

- `steps/edit-storyboard-image/EditStoryboardImageModal.tsx` — 分镜图编辑弹窗（导出：EditStoryboardImageModal）
- `steps/edit-storyboard-image/StoryboardModalSkeleton.tsx` — 分镜弹窗骨架屏（导出：StoryboardModalSkeleton）
- 逻辑模块（21）：`sessionPlaceholders.ts`(工具)、`storyboardFormImageId.ts`(工具)、`storyboardModalCanvasActions.ts`(工具)、`storyboardModalGenerateCore.ts`(工具)、`storyboardModalGenerateRequest.ts`(工具)、`storyboardModalImportOps.ts`(业务操作)、`storyboardModalSessionCore.ts`(工具)、`storyboardReferenceImages.ts`(工具)、`types.ts`(类型)、`useEditStoryboardImageModalController.ts`(Hook)、`useMirrored.ts`(Hook)、`useStoryboardModalCanvasOverlay.ts`(Hook)、`useStoryboardModalDialogue.ts`(Hook)、`useStoryboardModalGenerate.ts`(Hook)、`useStoryboardModalImageActions.ts`(Hook)、`useStoryboardModalModels.ts`(Hook)、`useStoryboardModalPrompt.ts`(Hook)、`useStoryboardModalPromptCore.ts`(Hook)、`useStoryboardModalRecords.ts`(Hook)、`useStoryboardModalSessionState.ts`(Hook)、`useStoryboardReferenceImport.ts`(Hook)

### steps/edit-storyboard-video/ — 分镜视频编辑

- `steps/edit-storyboard-video/VideoConfigPanel.tsx` — 视频配置面板（导出：buildVideoQuoteRequest、VideoConfigPanel）
- `steps/edit-storyboard-video/VideoModalSubModals.tsx` — 视频子弹窗集合（导出：VideoModalSubModals）
- `steps/edit-storyboard-video/VideoStagePanels.tsx` — 视频舞台面板（导出：VideoHistoryPanel、VideoStageSkeleton、VideoCanvasSection）
- 逻辑模块（18）：`types.ts`(类型)、`useMirrored.ts`(Hook)、`useVideoModalEffects.ts`(Hook)、`useVideoModalGenerate.ts`(Hook)、`useVideoModalGenerateActions.ts`(Hook)、`useVideoModalModelCore.ts`(Hook)、`useVideoModalModels.ts`(Hook)、`useVideoModalPrompt.ts`(Hook)、`useVideoModalPromptEditorOps.ts`(Hook)、`useVideoModalPromptFlows.ts`(Hook)、`useVideoModalRecordRefreshOps.ts`(Hook)、`useVideoModalRecords.ts`(Hook)、`useVideoModalReferences.ts`(Hook)、`useVideoModalSession.ts`(Hook)、`useVideoPreviewPlayback.ts`(Hook)、`videoModalLifecycle.ts`(工具)、`videoModalReferenceCore.ts`(工具)、`videoModalSessionScopeOps.ts`(业务操作)

### steps/global-setting/ — 全局设置

- `steps/global-setting/GlobalSettingStyleDialog.tsx` — 风格选择对话框（导出：GlobalSettingStyleDialog）
- `steps/global-setting/GlobalSettingStyleFormModal.tsx` — 风格表单弹窗（导出：GlobalSettingStyleFormModalHandle、GlobalSettingStyleFormModalProps、GlobalSettingStyleFormModal）
- `steps/global-setting/StyleLibraryMorePanel.tsx` — 风格库更多面板（导出：StyleLibraryMorePanelProps、StyleLibraryMorePanel）
- 逻辑模块（1）：`useGlobalSettingStyleLibrary.ts`(Hook)

### steps/import-script/ — 剧本导入

- `steps/import-script/ImportScriptSidebarTree.tsx` — 剧本导入侧栏文件树（导出：ImportScriptTab、MaterialCategory、MATERIAL_CATEGORIES 等）
- 逻辑模块（3）：`importScriptFileSelect.ts`(工具)、`importScriptModalState.ts`(工具)、`importScriptModalTypes.ts`(类型)

### steps/multi-angle-camera/ — 多机位相机

- `steps/multi-angle-camera/MultiAngleCameraPreview.tsx` — 多角度相机预览（导出：CameraPose、normalizeCameraYaw、MultiAngleCameraPreview）

### steps/scene-character-prop/ — 角色/场景/道具设定

- `steps/scene-character-prop/ScpCharacterListView.tsx` — 角色列表视图（导出：ScpCharacterListView）
- `steps/scene-character-prop/ScpModalsView.tsx` — 设定弹窗集合（导出：ScpModalsView）
- `steps/scene-character-prop/ScpPendingFormStrip.tsx` — 待确认表单条（导出：ScpPendingFormStrip）
- `steps/scene-character-prop/ScpPropListView.tsx` — 道具列表视图（导出：ScpPropListView）
- `steps/scene-character-prop/ScpSceneListView.tsx` — 场景列表视图（导出：ScpSceneListView）
- `steps/scene-character-prop/ScpTopbarView.tsx` — 设定顶栏（导出：ScpTopbarView）
- 逻辑模块（50）：`editSceneImageModalLoader.ts`(懒加载)、`mirrored.ts`(工具)、`scpAssetTabLoader.ts`(懒加载)、`scpBillingQuote.ts`(工具)、`scpCharacterAssetCrudOps.ts`(业务操作)、`scpCharacterImagesTypes.ts`(类型)、`scpCharacterPrimaryImageOps.ts`(业务操作)、`scpDerivedActionOps.ts`(业务操作)、`scpDerivedViewOps.ts`(业务操作)、`scpFinalizerBaseOps.ts`(业务操作)、`scpFinalizerRecoveryOps.ts`(业务操作)、`scpFormFinalizerOps.ts`(业务操作)、`scpFormGenerateOps.ts`(业务操作)、`scpGenerationStatusActions.ts`(工具)、`scpGenerationStatusCore.ts`(工具)、`scpIcons.ts`(工具)、`scpPropAssetCrudOps.ts`(业务操作)、`scpPropPrimaryImageOps.ts`(业务操作)、`scpRowAssetUtils.ts`(工具)、`scpRowPresentationUtils.ts`(工具)、`scpRowUtils.ts`(工具)、`scpSceneImageCrudOps.ts`(业务操作)、`scpSceneNameOps.ts`(业务操作)、`scpSettingPromptUtils.ts`(工具)、`scpTaskFollowOutcome.ts`(工具)、`scpTaskListOps.ts`(业务操作)、`scpTaskTerminalOps.ts`(业务操作)、`scpTaskUtils.ts`(工具)、`types.ts`(类型)、`useScpAssetLoad.ts`(Hook)、`useScpBootstrap.ts`(Hook)、`useScpCharacterCrud.ts`(Hook)、`useScpCharacterImages.ts`(Hook)、`useScpDerived.ts`(Hook)、`useScpFinalizers.ts`(Hook)、`useScpGenStatus.ts`(Hook)、`useScpGenStatusSync.ts`(Hook)、`useScpGenerateActions.ts`(Hook)、`useScpModalSseSync.ts`(Hook)、`useScpPropCrud.ts`(Hook)、`useScpPropImages.ts`(Hook)、`useScpRpsOps.ts`(Hook)、`useScpSceneCrud.ts`(Hook)、`useScpSettingCard.ts`(Hook)、`useScpState.ts`(Hook)、`useScpSubmitFields.ts`(Hook)、`useScpTaskFollow.ts`(Hook)、`useScpTaskHydrate.ts`(Hook)、`useScpTaskProgress.ts`(Hook)、`useScpTaskRestore.ts`(Hook)

### steps/select-asset-image/ — 素材选择

- `steps/select-asset-image/PendingImportList.tsx` — 待导入列表（导出：PendingImportListProps、PendingImportList）
- `steps/select-asset-image/SelectAssetImageModal.tsx` — 素材图片选择弹窗（导出：SelectAssetImageModalProps、SelectAssetImageModal）
- 逻辑模块（3）：`assetGroups.ts`(工具)、`referenceAudioUpload.ts`(工具)、`referenceVideoImport.ts`(工具)

### steps/story-script-agent/ — 剧本 Agent

- `steps/story-script-agent/StoryScriptAgentInputRequestCard.tsx` — Agent 输入请求卡（导出：USER_SKILL_AI_DECIDE_VALUE、StoryScriptAgentInputRequestCard）
- `steps/story-script-agent/StoryScriptAgentModelPicker.tsx` — 剧本 Agent 模型选择（导出：StoryScriptAgentModelPicker）
- `steps/story-script-agent/StoryScriptAgentPanel.tsx` — 剧本 Agent 面板（导出：StoryScriptAgentPanel）
- `steps/story-script-agent/StoryScriptAgentSkillPicker.tsx` — 剧本 Agent 技能选择（导出：StoryScriptAgentSkillPicker）
- `steps/story-script-agent/StoryScriptEditConversation.tsx` — 剧本编辑对话（导出：StoryScriptEditConversation）

### steps/storyboard-generate-modal/ — 分镜生成弹窗逻辑

- 逻辑模块（1）：`useStoryboardGenerateAgents.ts`(Hook)

### steps/storyboard-generate-panel/ — 分镜生成面板

- `steps/storyboard-generate-panel/StoryboardPanelAssetRows.tsx` — 分镜面板资产行（导出：StoryboardPanelAssetRows）
- 逻辑模块（5）：`types.ts`(类型)、`usePromptSelectionMigration.ts`(Hook)、`useStoryboardGeneratePanelLayout.ts`(Hook)、`useStoryboardPanelPromptSync.ts`(Hook)、`useStoryboardPromptAssetSync.ts`(Hook)

### steps/storyboard-param-settings/ — 分镜参数设置

- `steps/storyboard-param-settings/ParamSettingsRightPanel.tsx` — 右侧参数选择区：分镜视频只读 / 多参生视频 / 生成分镜图 三种形态（导出：ParamSettingsRightPanel）
- 逻辑模块（1）：`paramSettingsDraft.ts`(工具)

### steps/storyboard-script/ — 分镜脚本

- `steps/storyboard-script/StoryboardScriptCardView.tsx` — 分镜脚本卡片视图（导出：StoryboardScriptCardViewProps、StoryboardScriptCardView）
- `steps/storyboard-script/StoryboardScriptListView.tsx` — 分镜脚本列表视图（导出：StoryboardScriptListViewProps、StoryboardScriptListView）
- 逻辑模块（11）：`storyboardScriptImageModalBridge.ts`(工具)、`storyboardScriptImageModalLoader.ts`(懒加载)、`storyboardScriptReorderOps.ts`(业务操作)、`storyboardScriptScrollOps.ts`(业务操作)、`storyboardScriptShared.ts`(工具)、`storyboardScriptTaskCommands.ts`(工具)、`useStoryboardScriptGeneration.ts`(Hook)、`useStoryboardScriptGenerationActions.ts`(Hook)、`useStoryboardScriptImageBatchRestore.ts`(Hook)、`useStoryboardScriptPanelOps.ts`(Hook)、`useStoryboardScriptPanelUiState.ts`(Hook)

### steps/storyboard-video/ — 分镜视频

- `steps/storyboard-video/StoryboardSoundtrackModal.tsx` — 分镜配乐弹窗（导出：StoryboardSoundtrackSource、StoryboardSoundtrackModal）
- `steps/storyboard-video/StoryboardVideoBlock.tsx` — 分镜视频卡片体（导出：StoryboardVideoBlockProps、StoryboardVideoBlock）
- `steps/storyboard-video/StoryboardVideoCardView.tsx` — 分镜视频卡片视图（导出：StoryboardVideoCardView）
- `steps/storyboard-video/StoryboardVideoListView.tsx` — 分镜视频列表视图（导出：StoryboardVideoListViewProps、StoryboardVideoListView）
- 逻辑模块（9）：`storyboardVideoPanelMediaOps.ts`(业务操作)、`storyboardVideoPanelReorderOps.ts`(业务操作)、`storyboardVideoPanelStateOps.ts`(业务操作)、`storyboardVideoStepRestoreTypes.ts`(类型)、`storyboardVideoViewShared.ts`(工具)、`useStoryboardVideoBatchActions.ts`(Hook)、`useStoryboardVideoPanelOps.ts`(Hook)、`useStoryboardVideoPlayback.ts`(Hook)、`useStoryboardVideoStepRestore.ts`(Hook)

### steps/video-preview/ — 视频预览与时间线

- `steps/video-preview/TimelineTracks.tsx` — 时间线五轨渲染（导出：TimelineTracks）
- `steps/video-preview/exportOps.tsx` — 成片导出操作（导出：exportApiErr、showEpisodeExportProgress、refreshExportStatusFromServer 等）
- 逻辑模块（16）：`canvasOps.ts`(业务操作)、`interactionEditOps.ts`(业务操作)、`interactionLinkedOps.ts`(业务操作)、`interactionOps.ts`(业务操作)、`interactionPointerOps.ts`(业务操作)、`layoutOps.ts`(业务操作)、`modalOps.ts`(业务操作)、`playbackLoopOps.ts`(业务操作)、`playbackMediaOps.ts`(业务操作)、`playbackOps.ts`(业务操作)、`timelineDataOps.ts`(业务操作)、`timelineHydrationOps.ts`(业务操作)、`timelineOps.ts`(业务操作)、`types.ts`(类型)、`useMirrored.ts`(Hook)、`useVideoPreviewState.ts`(Hook)

## studio/ — Studio 工作区（295 个 TSX）

- `studio/StudioFirstVisitGuide.tsx` — 首次访问引导（导出：StudioFirstVisitGuide）
- `studio/StudioModeGate.tsx` — 模式门禁（free/flow）（导出：StudioModeGate）
- `studio/StudioStoryScriptAgentProvider.tsx` — 剧本 Agent Provider（导出：StudioStoryScriptAgentController、StudioStoryScriptAgentContextValue、StudioStoryScriptAgentProvider 等）
- `studio/StudioWorkspace.tsx` — Studio 工作区根组件（导出：StudioWorkspace、shouldApplyStudioWorkspaceDisplayTitle）

### studio/canvas/ — 自由画布

- `studio/canvas/NodeGeneratorControls.tsx` — 节点生成控制（模型/参数入口）（导出：NodeGeneratorControls）
- `studio/canvas/StudioAddNodeMenuLabel.tsx` — 「新增节点」菜单项标签（导出：StudioAddNodeMenuLabel）
- `studio/canvas/StudioAudioNodePreview.tsx` — 音频节点预览与播放（导出：StudioAudioNodePreview）
- `studio/canvas/StudioCanvas.tsx` — 画布主组件：React Flow 实例、节点/边注册、选择与框选、拖拽导入、快捷键、缩放、LOD、右键菜单、Agent Dock/编辑 Dock 编排（2000+ 行）（导出：StudioCanvas、prepareStudioVisibleEdges）
- `studio/canvas/StudioCanvasCollapse.tsx` — 画布折叠/展开过渡容器，双向过渡期间保留内容（导出：StudioCanvasCollapse）
- `studio/canvas/StudioCanvasControls.tsx` — 缩放档位、适配视图、小地图、吸附、主题切换等控制（导出：StudioCanvasControls）
- `studio/canvas/StudioCanvasDropdownMenu.tsx` — 画布统一下拉/浮层菜单（导出：StudioCanvasDropdownItem、StudioCanvasDropdownMenu、STUDIO_CANVAS_DROPDOWN_POPOVER_CLASS 等）
- `studio/canvas/StudioCanvasEmptyGuide.tsx` — 空画布引导：模板、快捷动作（导出：StudioCanvasEmptyGuideMenuMode、StudioCanvasEmptyGuideMenuHandler、StudioCanvasEmptyGuideProps 等）
- `studio/canvas/StudioCanvasLiquidOrb.tsx` — 画布空态液态球（助手入口视觉）（导出：StudioCanvasLiquidOrb）
- `studio/canvas/StudioCanvasLodLayer.tsx` — 视口 LOD 降级层，按缩放级别重算节点渲染精度（导出：StudioCanvasLodLayerHandle、StudioCanvasLodLayer）
- `studio/canvas/StudioCanvasPopover.tsx` — 画布统一浮层：定位、边界翻转、展开动效（导出：STUDIO_CANVAS_POPOVER_MOTION、StudioCanvasPopover）
- `studio/canvas/StudioCanvasScriptAgentPanel.tsx` — 画布内的剧本 Agent 会话面板（复用 Assistant 运行时）（导出：StudioCanvasScriptAgentPanel）
- `studio/canvas/StudioCanvasShortcutSheet.tsx` — 快捷键说明面板（导出：StudioCanvasShortcutSheet）
- `studio/canvas/StudioCanvasToolbar.tsx` — 顶部主工具条：新增节点、模板、布局、过滤、撤销重做、素材库、免责声明（导出：StudioCanvasToolbar、studioToolbarControlOrder）
- `studio/canvas/StudioCanvasToolbarButton.tsx` — 工具条按钮（图标 + 可选文字，统一灰态）（导出：StudioCanvasToolbarButtonProps、StudioCanvasToolbarButton）
- `studio/canvas/StudioCanvasTooltip.tsx` — 画布统一 Tooltip（可相对交互子元素定位）（导出：StudioCanvasTooltipProps、StudioCanvasTooltip）
- `studio/canvas/StudioConnectionHandleGlyph.tsx` — 连接点图形（导出：StudioConnectionHandleGlyph）
- `studio/canvas/StudioEdgeAnimationLayer.tsx` — 边动画节流与视口感知（导出：StudioEdgeAnimationProvider、useStudioEdgeAnimationViewport、useStudioEdgeAnimation）
- `studio/canvas/StudioEditorSourceGuard.tsx` — 编辑器来源守卫：草稿保持挂载但禁止把旧坐标静默应用到新数据（导出：StudioEditorSourceGuard）
- `studio/canvas/StudioEnergyEdge.tsx` — 自定义能量流边（贝塞尔路径、着色、流光、悬停剪断）与连接线（导出：StudioEnergyEdge、StudioEnergyConnectionLine）
- `studio/canvas/StudioFlowAssetGallery.tsx` — Flow 素材画廊（服务端素材 URL 只读展示）（导出：StudioFlowAssetGallery）
- `studio/canvas/StudioFrameBreakdownNode.tsx` — 逐帧拉片节点（导出：StudioFrameBreakdownNode）
- `studio/canvas/StudioFreeDotGrid.tsx` — 自由画布点阵背景：点阵生成、点亮/呼吸动效（导出：StudioFreeDotBirth、StudioFreeDotFrame、StudioFreeDotLattice 等）
- `studio/canvas/StudioGridSplitMenu.tsx` — 九宫格拆分菜单（导出：StudioGridSplitMenu）
- `studio/canvas/StudioGridStoryboardNodePreview.tsx` — 九宫格分镜组节点预览（导出：StudioGridStoryboardNodePreview）
- `studio/canvas/StudioGridStoryboardToolbar.tsx` — Studio网格分镜工具栏（导出：StudioGridStoryboardToolbarHandle、StudioGridStoryboardToolbar）
- `studio/canvas/StudioGroupCard.tsx` — 分组卡片：标题、颜色、子节点数量、选中态（导出：StudioGroupCard）
- `studio/canvas/StudioGroupColorPicker.tsx` — 分组颜色选择（导出：StudioGroupColorPicker）
- `studio/canvas/StudioGroupExecutionDialog.tsx` — 分组批量执行对话框（导出：StudioGroupExecutionDialog）
- `studio/canvas/StudioGroupResizeHandles.tsx` — 分组角点缩放（自管 pointer 捕获，不依赖 RF `NodeResizeControl`）（导出：StudioGroupResizeHandles）
- `studio/canvas/StudioGroupToolbar.tsx` — 分组悬浮工具条（取消分组、执行等）（导出：StudioGroupToolbarHandle、StudioGroupToolbar）
- `studio/canvas/StudioImageCropOverlay.tsx` — 裁剪交互层与工具条（导出：StudioImageCropOverlay、StudioImageCropToolbar）
- `studio/canvas/StudioImageEditDock.tsx` — 图片编辑总 Dock（模式切换、提交/取消）（导出：StudioImageEditDockHandle、StudioImageEditDock）
- `studio/canvas/StudioImageExpandOverlay.tsx` — 扩图交互层与工具条（导出：StudioImageExpandOverlay、StudioImageExpandToolbar）
- `studio/canvas/StudioImageExpandParamSelect.tsx` — 扩图参数选择（比例/方向）（导出：StudioImageExpandParamSelect）
- `studio/canvas/StudioImageGridChrome.tsx` — 九宫格底部工具条（导出：StudioImageGridBottomToolbar）
- `studio/canvas/StudioImageGridOverlay.tsx` — 九宫格切割交互层（导出：StudioImageGridOverlay）
- `studio/canvas/StudioImageMaskChrome.tsx` — 蒙版上/下工具条（导出：StudioImageMaskTopToolbar、StudioImageMaskBottomToolbar）
- `studio/canvas/StudioImageMaskOverlay.tsx` — 蒙版绘制交互层（导出：StudioImageMaskOverlayHandle、StudioImageMaskOverlay）
- `studio/canvas/StudioImageMattingSparkle.tsx` — 抠图进行中的星光流光动效（导出：StudioImageMattingSparkle）
- `studio/canvas/StudioImageNodePreview.tsx` — 图片节点预览（导出：StudioImageNodePreview）
- `studio/canvas/StudioImageResultGallery.tsx` — 图片结果多图画廊（导出：StudioImageResultGallery）
- `studio/canvas/StudioImageToolParamPopover.tsx` — 图片工具单项参数浮层（比例/清晰度/张数/精细度）（导出：StudioImageToolParamPopover）
- `studio/canvas/StudioInlineNodeTitle.tsx` — 节点内联可编辑标题（导出：StudioInlineNodeTitle）
- `studio/canvas/StudioMaterialLibraryModal.tsx` — 素材库弹窗与选中结果类型（导出：StudioMaterialPick、StudioMaterialLibraryModal）
- `studio/canvas/StudioMediaPreview.tsx` — 通用媒体预览（图片/视频/音频），运行时 OSS URL（导出：StudioMediaPreviewProps、StudioMediaPreview、isImagePreviewUrl）
- `studio/canvas/StudioNodeAgentDock.tsx` — 节点下方 Agent/生成 Dock：挂载 Node Composer、HD/深度/音频面板、表情/打光/多角度 Dock，负责停靠位置与展开（导出：StudioNodeAgentDockHandle、StudioNodeAgentDock）
- `studio/canvas/StudioNodeCard.tsx` — 通用节点卡：Handle、`NodeResizeControl`、媒体预览、状态、空态、连接校验、双击打开编辑（导出：StudioNodeCard）
- `studio/canvas/StudioNodeContentHeader.tsx` — 节点内容头部（标题、状态、操作位）（导出：StudioNodeContentHeaderProps、StudioNodeContentHeader）
- `studio/canvas/StudioNodeContextMenu.tsx` — 节点右键菜单（导出：StudioNodeContextMenu）
- `studio/canvas/StudioNodeEmptyNextSteps.tsx` — 空节点「下一步」指引（不拦截标题点击）（导出：StudioNodeEmptyNextStepsHandle、StudioNodeEmptyNextSteps）
- `studio/canvas/StudioNodeEmptyPreview.tsx` — 空节点预览（导出：StudioNodeEmptyPreview）
- `studio/canvas/StudioNodeExternalTitle.tsx` — 节点外部标题 + 图片待生成预览（导出：StudioNodeExternalTitle、StudioImagePendingPreview）
- `studio/canvas/StudioNodeGeneratingPreview.tsx` — 生成中动效：进度、阶段、降级动效（导出：studioGeneratingProgress、studioGeneratingStage、useStudioGeneratingReducedMotion 等）
- `studio/canvas/StudioNodeGenerationSurface.tsx` — 生成画布：成功且媒体就绪前保持显影层（导出：StudioNodeGenerationSurface）
- `studio/canvas/StudioNodeIcon.tsx` — 节点类型图标（含音频音符描边）（导出：StudioNodeIcon）
- `studio/canvas/StudioNodeLabels.tsx` — 节点标签体系：选取器、装饰、画布标签层（导出：StudioNodeLabelPicker、StudioNodeLabelDecoration、StudioCanvasLabels）
- `studio/canvas/StudioNodeMediaAudioTools.tsx` — 音频类工具按钮组（导出：StudioNodeMediaAudioTools）
- `studio/canvas/StudioNodeMediaImageTools.tsx` — 图片类工具按钮组（导出：StudioNodeMediaImageTools）
- `studio/canvas/StudioNodeMediaPlaceholder.tsx` — 媒体占位图（导出：StudioNodeMediaPlaceholder）
- `studio/canvas/StudioNodeMediaToolbar.tsx` — 节点悬浮媒体工具条：下载、复制、删除、预览、编辑入口（导出：StudioNodeMediaToolbarHandle、StudioNodeMediaToolbar）
- `studio/canvas/StudioNodeMediaVideoTools.tsx` — 视频类工具按钮组（导出：StudioNodeMediaVideoTools）
- `studio/canvas/StudioPaneContextMenu.tsx` — 空白画布右键菜单（新增/粘贴/视图）（导出：StudioPaneContextMenuProps、StudioPaneContextMenu）
- `studio/canvas/StudioPendingConnectionLine.tsx` — 拖拽中的待定连线（导出：StudioPendingConnectionLine）
- `studio/canvas/StudioReadOnlyNodeCard.tsx` — 只读分享态节点（不挂编辑器 hooks）（导出：StudioReadOnlyNodeCard）
- `studio/canvas/StudioScriptNodePreview.tsx` — 分镜脚本节点预览与复制（导出：StudioScriptNodePreview、copyStudioScriptText）
- `studio/canvas/StudioScriptNodeWorkspaceModal.tsx` — 脚本节点全屏工作区弹窗（导出：StudioScriptNodeWorkspaceModal）
- `studio/canvas/StudioSelectionConnection.tsx` — 框选后批量连线（导出：StudioSelectionConnectionHandle、StudioSelectionConnection）
- `studio/canvas/StudioSelectionToolbar.tsx` — 多选工具条：复制、分组、保存素材、Flow 批量意图、合并九宫格（导出：StudioSelectionToolbarHandle、StudioSelectionToolbar）
- `studio/canvas/StudioSmartEditEditor.tsx` — 编辑器宿主（轨道 + 预览 + 时间线）（导出：StudioSmartEditEditorHost）
- `studio/canvas/StudioSmartEditInspector.tsx` — 属性检查器（导出：StudioSmartEditInspector）
- `studio/canvas/StudioSmartEditNode.tsx` — 「剪辑成片」节点渲染（导出：StudioSmartEditNode）
- `studio/canvas/StudioSmartEditPreview.tsx` — 成片预览 / 源素材预览（导出：StudioSmartEditSourcePreview、StudioSmartEditPreview）
- `studio/canvas/StudioSmartEditShell.tsx` — 智能剪辑外壳：原生 dialog 管理顶层、焦点与弹层容器（导出：smartEditDockBounds、StudioSmartEditShell）
- `studio/canvas/StudioSmartEditTracks.tsx` — 轨道渲染与拖拽（导出：StudioSmartEditTracks）
- `studio/canvas/StudioStatusBadge.tsx` — 节点状态徽标（empty/queued/generating/success/failed）（导出：StudioStatusBadge）
- `studio/canvas/StudioStoryboardCompositionMenu.tsx` — 图片头栏「分镜构图」：派生下游节点并写入构图模式（导出：StudioStoryboardCompositionMenu）
- `studio/canvas/StudioStyleLibraryNodePreview.tsx` — 风格库节点预览（导出：StudioStyleLibraryNodePreview）
- `studio/canvas/StudioTextEditingToolbar.tsx` — 文本编辑悬浮工具条（导出：StudioTextEditingToolbarHandle、StudioTextEditingToolbar）
- `studio/canvas/StudioTextNodeEditor.tsx` — 文本节点内编辑器（导出：StudioTextNodeEditor）
- `studio/canvas/StudioVerticalResizeHandles.tsx` — 业务节点（如分镜组）的竖直缩放柄（导出：StudioVerticalResizeHandles）
- `studio/canvas/StudioVideoClipDock.tsx` — 视频片段裁剪 Dock（导出：StudioVideoClipDockHandle、StudioVideoClipDock）
- `studio/canvas/StudioVideoDepthIntro.tsx` — 深度视频引导弹层（导出：StudioVideoDepthIntro）
- `studio/canvas/StudioVideoEditDock.tsx` — 视频编辑总 Dock（重拍/续写/裁剪/去字幕等入口）（导出：StudioVideoEditDockHandle、StudioVideoEditDock）
- `studio/canvas/StudioVideoNodePreview.tsx` — 视频节点预览（导出：StudioVideoNodePreview）
- `studio/canvas/StudioVideoSubjectEditor.tsx` — 视频主体编辑（分割/替换主体）（导出：StudioVideoSubjectEditor）
- `studio/canvas/StudioVideoTransformDock.tsx` — 视频变换（缩放/平移）Dock（导出：StudioVideoTransformDock）
- `studio/canvas/StudioZoneNode.tsx` — 分区（Zone）节点（导出：StudioZoneNode）
- `studio/canvas/studioAssistantHistoryMenu.tsx` — 助手历史菜单构建（会话与节点壳共用）（导出：ASSISTANT_HISTORY_MORE_KEY、studioAssistantHistoryItems）
- 逻辑模块（2）：`StudioCanvasPopoverContext.ts`(工具)、`studioCanvasChromeMotion.ts`(工具)

### studio/canvas/emotion/ — 表情叠加

- `studio/canvas/emotion/StudioEmotionFaceOverlay.tsx` — 节点内人脸/表情定位叠加层（导出：StudioEmotionFaceOverlay）

### studio/canvas/layer-split/ — 图层拆分/合成

- `studio/canvas/layer-split/StudioCanvasLayerSplitDock.tsx` — Studio画布图层拆分操作坞（导出：StudioCanvasLayerSplitDock）
- `studio/canvas/layer-split/StudioCanvasLayerSplitRecovery.tsx` — Studio画布图层拆分Recovery（导出：StudioCanvasLayerSplitRecovery）
- `studio/canvas/layer-split/StudioLayerComposeChrome.tsx` — Studio图层合成Chrome（导出：StudioLayerComposeChromeHandle、StudioLayerComposeChrome）
- `studio/canvas/layer-split/StudioLayerComposeDock.tsx` — Studio图层合成操作坞（导出：StudioLayerComposeDock）
- `studio/canvas/layer-split/StudioLayerComposeOverlay.tsx` — 拖出判定：出画布边缘外扩区（像素）（导出：StudioLayerComposeOverlay）
- `studio/canvas/layer-split/StudioLayerComposeTopToolbar.tsx` — Studio图层合成顶部工具栏（导出：StudioLayerComposeTopToolbar）
- `studio/canvas/layer-split/StudioLayerSplitChrome.tsx` — Studio图层拆分Chrome（导出：StudioLayerSplitChromeHandle、StudioLayerSplitChrome）
- `studio/canvas/layer-split/StudioLayerSplitDock.tsx` — Studio图层拆分操作坞（导出：StudioLayerSplitDock）
- `studio/canvas/layer-split/StudioLayerSplitOverlay.tsx` — Studio图层拆分覆盖层（导出：StudioLayerSplitOverlay）
- `studio/canvas/layer-split/StudioLayerSplitTopToolbar.tsx` — Studio图层拆分顶部工具栏（导出：StudioLayerSplitTopToolbar）

### studio/canvas/touch-edit/ — 触摸编辑

- `studio/canvas/touch-edit/StudioTouchEditContentDock.tsx` — Studio触摸编辑内容操作坞（导出：StudioTouchEditContentDock）
- `studio/canvas/touch-edit/StudioTouchEditDock.tsx` — Studio触摸编辑操作坞（导出：StudioTouchEditDockHandle、StudioTouchEditDock）
- `studio/canvas/touch-edit/StudioTouchEditOverlay.tsx` — Studio触摸编辑覆盖层（导出：StudioTouchEditOverlay）
- `studio/canvas/touch-edit/StudioTouchEditRegionMenu.tsx` — Studio触摸编辑Region菜单（导出：StudioTouchEditRegionMenu）
- `studio/canvas/touch-edit/StudioTouchEditTopToolbar.tsx` — Studio触摸编辑顶部工具栏（导出：StudioTouchEditTopToolbar）

### studio/composer/ — 输入编排与生成面板

- `studio/composer/StudioAssetLibraryModal.tsx` — 资产库弹窗（导出：StudioAssetLibraryModal）
- `studio/composer/StudioAudioAttachmentButton.tsx` — 音频附件按钮（导出：StudioAudioAttachmentButton）
- `studio/composer/StudioAudioCapabilityPanel.tsx` — 音频能力面板（导出：StudioAudioCapabilityFields）
- `studio/composer/StudioAudioComposer.tsx` — Studio音频输入编排器（导出：StudioAudioComposer）
- `studio/composer/StudioAudioEditPanel.tsx` — 音频编辑面板（导出：StudioAudioEditPanel）
- `studio/composer/StudioAudioParamsPopover.tsx` — Studio音频参数浮层（导出：StudioAudioParamsPopover）
- `studio/composer/StudioBenchPanel.tsx` — Studio工作台面板（导出：StudioBenchPanel）
- `studio/composer/StudioCameraMarkNodeView.tsx` — 相机标记节点视图（导出：StudioCameraMarkNodeView）
- `studio/composer/StudioCameraMovePanel.tsx` — 运镜面板（导出：StudioCameraMovePanel）
- `studio/composer/StudioComposerAdvancedSettings.tsx` — 输入高级设置（导出：StudioComposerAdvancedSettings）
- `studio/composer/StudioComposerAttachmentStrip.tsx` — 附件条（导出：StudioComposerAttachmentStrip）
- `studio/composer/StudioComposerChip.tsx` — 输入编排器胶囊（导出：StudioComposerChipProps、StudioComposerChip）
- `studio/composer/StudioComposerFrame.tsx` — 输入编排器框架（导出：StudioComposerFrame）
- `studio/composer/StudioComposerMentionNodeView.tsx` — Studio输入编排器引用节点视图（导出：StudioComposerMentionNodeView）
- `studio/composer/StudioComposerPromptEditor.tsx` — Studio输入编排器提示词编辑器（导出：StudioComposerPromptEditorHandle、StudioComposerPromptEditor）
- `studio/composer/StudioComposerRefThumbStrip.tsx` — 参考缩略图条（导出：StudioComposerThumbItem、StudioComposerThumb、StudioComposerRefThumbStrip）
- `studio/composer/StudioComposerReferenceCards.tsx` — 参考卡组（导出：StudioComposerReferenceCard、listStudioComposerReferenceCards、StudioComposerReferenceCards）
- `studio/composer/StudioComposerReferenceMentionButton.tsx` — 参考引用按钮（导出：StudioComposerReferenceMentionButton）
- `studio/composer/StudioComposerUploadButton.tsx` — 上传按钮（导出：StudioComposerUploadButton）
- `studio/composer/StudioComposerVoiceInput.tsx` — 语音输入（导出：StudioComposerVoiceInput）
- `studio/composer/StudioCreatorPanel.tsx` — 创作者面板（导出：StudioCreatorPanel）
- `studio/composer/StudioCreditSendButton.tsx` — 积分发送按钮（导出：StudioCreditMark、StudioCreditAmount、StudioCreditSendButton）
- `studio/composer/StudioDictionaryPreview.tsx` — 词典预览（导出：StudioDictionaryPreview）
- `studio/composer/StudioDirectorComposer.tsx` — Studio导演台输入编排器（导出：StudioDirectorComposer）
- `studio/composer/StudioDisclaimerModal.tsx` — 免责声明弹窗（导出：StudioDisclaimerModal）
- `studio/composer/StudioFlowNodeComposer.tsx` — 流程节点仅投影七步流程参数，不显示自由画布新增的 Composer 功能。（导出：StudioFlowNodeComposer）
- `studio/composer/StudioImageActionPanel.tsx` — 图片动作面板（导出：StudioImageActionPanel、buildStudioSettingPrompt）
- `studio/composer/StudioImageComposer.tsx` — Studio图片输入编排器（导出：StudioImageComposer）
- `studio/composer/StudioImageHdPanel.tsx` — 图片高清面板（导出：StudioImageHdPanel）
- `studio/composer/StudioImageLightingPanel.tsx` — 图片打光面板（导出：StudioLightingValues、DEFAULT_LIGHTING、StudioImageLightingPanel 等）
- `studio/composer/StudioImageMultiAnglePanel.tsx` — 图片多角度面板（导出：StudioImageMultiAnglePanel）
- `studio/composer/StudioLibraryComposer.tsx` — Studio库输入编排器（导出：StudioLibraryComposer）
- `studio/composer/StudioMentionPanel.tsx` — 引用（@）面板（导出：StudioMentionPanel）
- `studio/composer/StudioModelMenuOption.tsx` — Studio模型菜单Option（导出：StudioModelMenuOption）
- `studio/composer/StudioModelMenuState.tsx` — Studio模型菜单State（导出：StudioModelMenuState）
- `studio/composer/StudioModelPicker.tsx` — 模型选择器（导出：StudioModelPicker）
- `studio/composer/StudioModelProviderIcon.tsx` — Studio模型Provider图标（导出：StudioModelProviderIcon）
- `studio/composer/StudioModelTypeTabs.tsx` — 模型目录共用等宽分段页签；键盘选择与点击使用同一回调。（导出：StudioModelTypeTabs）
- `studio/composer/StudioNodeComposer.tsx` — 节点输入编排器（导出：StudioNodeComposer）
- `studio/composer/StudioNodeImageEmotionDock.tsx` — 节点图片表情操作坞（导出：StudioNodeImageEmotionDock）
- `studio/composer/StudioNodeImageLightingDock.tsx` — 节点图片打光操作坞（导出：StudioNodeImageLightingDock）
- `studio/composer/StudioNodeImageMultiAngleDock.tsx` — 节点图片多角度操作坞（导出：StudioNodeImageMultiAngleDock）
- `studio/composer/StudioPanelSelectTrigger.tsx` — 画布节点参数面板的统一选择器触发器，必须能承接 Popover 注入的 ref / onClick。（导出：StudioPanelSelectSize、StudioPanelSelectTrigger）
- `studio/composer/StudioParamsPopover.tsx` — 参数浮层（导出：StudioParamsPopover）
- `studio/composer/StudioPromptAssistant.tsx` — 提示词助手（导出：StudioPromptAssistant）
- `studio/composer/StudioRuntimePanel.tsx` — 运行时面板（导出：StudioRuntimePanel）
- `studio/composer/StudioScriptComposer.tsx` — Studio脚本输入编排器（导出：StudioScriptComposer）
- `studio/composer/StudioSegmentedTabs.tsx` — 分段标签（导出：StudioSegmentedTabs）
- `studio/composer/StudioSimpleComposer.tsx` — 简易输入编排器（导出：StudioSimpleComposer）
- `studio/composer/StudioSmartEditComposer.tsx` — Studio智能编辑输入编排器（导出：StudioSmartEditComposer）
- `studio/composer/StudioStoryboardCompositionPanel.tsx` — 分镜构图面板（导出：StudioStoryboardCompositionPanel、StudioStoryboardCompositionClearIcon）
- `studio/composer/StudioStoryboardCompositionTag.tsx` — Composer 输入区前的分镜构图功能 Tag：点开双栏面板，悬停可关闭。（导出：StudioStoryboardCompositionTag）
- `studio/composer/StudioStoryboardScriptEditors.tsx` — Studio分镜脚本Editors（导出：StudioStoryboardTextModal、StudioStoryboardDialogueModal、StudioStoryboardMovementModal 等）
- `studio/composer/StudioStoryboardScriptEntrances.tsx` — chips：嵌在 Composer top 行，与放大按钮水平对齐；legacy 仅测试兼容（导出：StudioStoryboardScriptEntrances）
- `studio/composer/StudioStoryboardScriptTableModal.tsx` — 分镜脚本表弹窗（导出：StudioStoryboardScriptTableModal、storyboardRowsToPrompt）
- `studio/composer/StudioStoryboardScriptWorkflowModal.tsx` — 分镜脚本工作流弹窗（导出：StudioStoryboardWorkflowDraft、StudioStoryboardScriptWorkflowModal）
- `studio/composer/StudioStyleCard.tsx` — 风格卡（导出：StudioStyleCard）
- `studio/composer/StudioStylePicker.tsx` — 风格选择器（导出：StudioStylePicker、StudioStyleLibraryDialog）
- `studio/composer/StudioTextTools.tsx` — 文本工具（导出：StudioTextTools）
- `studio/composer/StudioVideoClipTimeline.tsx` — 视频片段时间线（导出：StudioVideoClipTimeline）
- `studio/composer/StudioVideoComposer.tsx` — 资料库关闭时返回稳定空数组，避免视频 Composer 跟整表 nodes 抖动。（导出：StudioVideoComposer）
- `studio/composer/StudioVideoDepthPanel.tsx` — 视频深度面板（导出：StudioVideoDepthPanel）
- `studio/composer/StudioVideoFilmstrip.tsx` — 视频胶片条（导出：StudioVideoFilmstrip）
- `studio/composer/StudioVideoHdPanel.tsx` — 视频高清面板（导出：STUDIO_VIDEO_FRAME_RATES、STUDIO_VIDEO_RESOLUTIONS、STUDIO_VIDEO_SLOW_MOTION_FACTORS 等）
- `studio/composer/StudioVideoReferenceErrors.test.tsx` — 视频参考错误展示的组件测试（测试文件，无组件导出）
- `studio/composer/StudioVideoReferenceErrors.tsx` — Studio视频参考Errors（导出：VideoReferenceIssueGroup、StudioVideoReferenceErrors）
- `studio/composer/StudioVideoSubjectComposer.tsx` — Studio视频主体输入编排器（导出：StudioVideoSubjectComposer）
- `studio/composer/studioCameraLibraryContext.tsx` — studio相机库上下文（导出：StudioCameraLibraryRequest、StudioCameraLibraryController、StudioCameraLibraryProvider 等）
- `studio/composer/studioComposerPresentationContext.tsx` — studio输入编排器Presentation上下文（导出：StudioComposerPresentation、StudioComposerPresentationContext、useStudioComposerPresentation）
- 逻辑模块（3）：`studioCameraMarkExtension.ts`(工具)、`studioComposerMentionExtension.ts`(工具)、`studioComposerPastedMentions.ts`(工具)

### studio/composer/emotion/ — 表情控制

- `studio/composer/emotion/StudioEmotionControls.tsx` — 表情控制（导出：StudioEmotionControls）
- `studio/composer/emotion/StudioEmotionGrid.tsx` — 表情网格（导出：StudioEmotionGrid）
- `studio/composer/emotion/StudioEmotionHeadScene.tsx` — 表情头部 3D 场景（导出：StudioEmotionHeadScene）

### studio/composer/lighting/ — 打光

- `studio/composer/lighting/StudioLightingPointerControls.tsx` — 打光指针控制（导出：LightingPose、LightingDragPreview、StudioLightingPointerControls）
- `studio/composer/lighting/StudioLightingR3FScene.tsx` — 打光 R3F 场景（导出：LightingViewMode、LightingSceneProps、StudioLightingR3FScene）
- 逻辑模块（1）：`lightingSceneMath.ts`(工具)

### studio/composer/multi-angle/ — 多角度相机

- `studio/composer/multi-angle/StudioMultiAngleCubeScene.tsx` — 多角度立方体场景（导出：MultiAngleCubeSceneProps、StudioMultiAngleCubeScene）
- 逻辑模块（1）：`multiAngleSceneMath.ts`(工具)

### studio/director/ — 3D 导演台

- `studio/director/DirectorActionLibraryDialog.tsx` — 动作库对话框（导出：DirectorActionLibraryDialog）
- `studio/director/DirectorActionPreview.tsx` — 导演台动作预览（导出：DirectorActionPreview）
- `studio/director/DirectorActionTimelineClip.tsx` — 导演台动作时间线片段（导出：DirectorActionTimelineClip）
- `studio/director/DirectorActionsIcon.tsx` — 导演台动作图标（导出：DirectorActionsIcon）
- `studio/director/DirectorActorActionsPanel.tsx` — 演员动作面板（导出：DirectorActorActionsPanel、DirectorActorActionDialog）
- `studio/director/DirectorAssetLibraryPanel.tsx` — 资产库面板（导出：DirectorAssetLibraryPanel）
- `studio/director/DirectorBottomBar.tsx` — 导演台底部栏（导出：DirectorTransformMode、DirectorBottomBar）
- `studio/director/DirectorBuiltinModelLibrary.tsx` — 导演台内置模型库（导出：DirectorBuiltinModelLibrary）
- `studio/director/DirectorCameraConfiguration.tsx` — 相机配置（导出：DirectorCameraConfigurationValue、DirectorCameraConfiguration）
- `studio/director/DirectorCameraSetupModal.tsx` — 相机设置弹窗（导出：DirectorCameraSetupRequest、DirectorCameraSetupResult、DirectorCameraSetupModal）
- `studio/director/DirectorCameraViewportHud.tsx` — 相机视口 HUD（导出：DirectorCameraViewportHud）
- `studio/director/DirectorDocumentLoader.tsx` — 导演台文档加载器（导出：DirectorLoadedDocument、DirectorDocumentLoader）
- `studio/director/DirectorInspector.tsx` — 导演台检查器（导出：DirectorInspector）
- `studio/director/DirectorModelBundleImport.tsx` — 导演台模型包导入（导出：DirectorModelBundleImport）
- `studio/director/DirectorModelingPanel.tsx` — 导演台建模面板（导出：DirectorModelingTools）
- `studio/director/DirectorModelingRuntime.tsx` — 导演台建模运行时（导出：DirectorModelingRuntime）
- `studio/director/DirectorMonitorPip.tsx` — 监看画中画（导出：DirectorMonitorPip）
- `studio/director/DirectorNameplates.tsx` — 名牌渲染（导出：DirectorNameplates）
- `studio/director/DirectorNodeEntry.tsx` — 导演台节点入口（导出：DirectorNodeEntry）
- `studio/director/DirectorPanelDescription.tsx` — 工具说明面板（导出：DirectorPanelDescription）
- `studio/director/DirectorPathEditor.tsx` — 路径编辑器（导出：insertDirectorWaypoint、DirectorPathDrawOverlay、DirectorPathClipEditor）
- `studio/director/DirectorPathTransformFields.tsx` — 导演台路径变换字段（导出：DirectorPathTransformFields）
- `studio/director/DirectorPrevizInspector.tsx` — 预演检查器（导出：DirectorPrevizInspector）
- `studio/director/DirectorPrevizToolbar.tsx` — 导演台预演工具栏（导出：DirectorPrevizToolbar）
- `studio/director/DirectorRecordingDialogs.tsx` — 录制对话框（导出：DirectorRecordingDialogs）
- `studio/director/DirectorSceneryRuntime.tsx` — 导演台布景运行时（导出：DirectorSceneryRuntime）
- `studio/director/DirectorSidebar.tsx` — 导演台侧栏（导出：DirectorSidebarTool、DirectorSidebar）
- `studio/director/DirectorStage.tsx` — 导演台舞台（导出：DirectorStage）
- `studio/director/DirectorStageTransition.tsx` — 导演台舞台Transition（导出：DirectorStageLoading、DirectorStageRuntimeError、DirectorStageBoundary）
- `studio/director/DirectorTimelineClip.tsx` — 导演台时间线片段（导出：DirectorTimelineClip）
- `studio/director/DirectorTimelineToolbar.tsx` — 导演台时间线工具栏（导出：TimelineToolbarAction、DirectorTimelineToolbar）
- `studio/director/DirectorViewport.tsx` — 导演台视口（导出：DirectorViewportHandle、DirectorViewportSelectOptions、DirectorRuntime 等）
- `studio/director/DirectorVirtualCameraPanel.tsx` — 导演台虚拟相机面板（导出：DirectorVirtualCameraPanel）
- `studio/director/DirectorWeatherControls.tsx` — 天气控制（导出：DirectorWeatherControls）
- `studio/director/VirtualCameraGuestControls.tsx` — 虚拟相机访客控制（导出：VirtualCameraStick、VirtualCameraLift）
- `studio/director/VirtualCameraGuestRoute.tsx` — 虚拟相机访客路由（导出：VirtualCameraGuestRoute）
- `studio/director/VirtualCameraGuestShell.tsx` — 虚拟相机访客外壳（导出：VirtualCameraGuestShell）
- 逻辑模块（35）：`directorAtmosphereShaders.ts`(工具)、`directorBatchShots.ts`(工具)、`directorCameraFocus.ts`(工具)、`directorCameraGeometry.ts`(工具)、`directorCameraModel.ts`(工具)、`directorCameraPreviewStore.ts`(工具)、`directorCameraRuntime.ts`(工具)、`directorCameraState.ts`(工具)、`directorCameraVisual.ts`(工具)、`directorCrowdGroup.ts`(工具)、`directorEnvironmentRuntime.ts`(工具)、`directorFixedCameraControls.ts`(工具)、`directorHandPose.ts`(工具)、`directorInspectorState.ts`(工具)、`directorManagedResourceRefresh.ts`(工具)、`directorMannequinRuntime.ts`(工具)、`directorModelLoader.ts`(懒加载)、`directorMotionPanelState.ts`(工具)、`directorPanorama.ts`(工具)、`directorPanoramaRuntime.ts`(工具)、`directorPlaybackStore.ts`(工具)、`directorPoseGizmo.ts`(工具)、`directorPosePresets.ts`(工具)、`directorPoseRotateGizmo.ts`(工具)、`directorPrevizRenderer.ts`(工具)、`directorPrimitiveRuntime.ts`(工具)、`directorProjectIo.ts`(工具)、`directorRuntimeResources.ts`(工具)、`directorScenePackageLoader.ts`(懒加载)、`directorTimelineLanes.ts`(工具)、`directorVideoExport.ts`(工具)、`directorViewportPick.ts`(工具)、`directorViewportTheme.ts`(工具)、`useDirectorManagedResourceRefresh.ts`(Hook)、`virtualCameraGuestState.ts`(工具)

### studio/flow/ — 流程编排

- `studio/flow/StudioFlowDeliveryMenu.tsx` — 流程交付菜单（导出：StudioFlowDeliveryMenu）
- `studio/flow/StudioFlowEditorDrawer.tsx` — 流程编辑抽屉（嵌入创作步骤页）（导出：StudioFlowEditorDrawer）
- `studio/flow/StudioFlowPublishExportProvider.tsx` — 发布导出 Provider（导出：StudioFlowPublishExportValue、useStudioFlowPublishExportContext、StudioFlowPublishExportProvider）
- `studio/flow/StudioFlowRuntimeProvider.tsx` — 流程运行时 Provider（加载/对账/SSE）（导出：StudioFlowRuntimeValue、useStudioFlowRuntime、StudioFlowRuntimeProvider）
- `studio/flow/StudioFlowRuntimeScopeBoundary.tsx` — 流程运行时作用域边界（导出：StudioFlowRuntimePhase、isStudioFlowRuntimeScopeReady、StudioFlowRuntimeScopeBoundary）

### studio/flow/agent/ — 流程 Agent/管线

- `studio/flow/agent/StudioFlowAgentContextCard.tsx` — 流程 Agent 上下文卡（导出：StudioFlowAgentContextCard）
- `studio/flow/agent/StudioFlowAutoPipelineBanner.tsx` — 自动管线横幅（导出：StudioFlowAutoPipelineBanner）
- `studio/flow/agent/StudioFlowDeliveryPanel.tsx` — 流程交付摘要面板（导出：StudioFlowDeliveryPanel）
- `studio/flow/agent/StudioFlowPipelinePanel.tsx` — 流程管线阶段面板（导出：StudioFlowPipelinePanel）
- `studio/flow/agent/StudioFlowSeriesSplitWizard.tsx` — 系列分集向导（导出：StudioFlowSeriesSplitWizard）
- `studio/flow/agent/StudioFlowSetupSummary.tsx` — 流程配置摘要（导出：StudioFlowSetupSummary）
- `studio/flow/agent/StudioFlowStoryScriptAgentShell.tsx` — 流程剧本 Agent 外壳（导出：StudioFlowStoryScriptAgentShell）

### studio/flow/composer/ — 流程步骤编排器

- `studio/flow/composer/StudioFlowComposerRouter.tsx` — 流程编排器路由（导出：StudioFlowComposerRouter）
- `studio/flow/composer/StudioFlowComposerShared.tsx` — 流程编排器公共件（导出：StudioFlowComposerHeader）
- `studio/flow/composer/StudioFlowDubbingComposer.tsx` — 配音步骤编排器（导出：StudioFlowDubbingComposer）
- `studio/flow/composer/StudioFlowGlobalSettingComposer.tsx` — 全局设置步骤编排器（导出：StudioFlowGlobalSettingComposer）
- `studio/flow/composer/StudioFlowModalHost.tsx` — 流程弹窗宿主（导出：StudioFlowModalHost、openStudioFlowModalForBinding）
- `studio/flow/composer/StudioFlowPreviewComposer.tsx` — 成品预览编排器（导出：StudioFlowPreviewComposer）
- `studio/flow/composer/StudioFlowRpsAssetComposer.tsx` — RPS 资产编排器（导出：StudioFlowRpsAssetComposer）
- `studio/flow/composer/StudioFlowStepComposer.tsx` — 步骤通用编排器（导出：StudioFlowStepComposer）
- `studio/flow/composer/StudioFlowStoryScriptComposer.tsx` — 剧本步骤编排器（导出：StudioFlowStoryScriptComposer）
- `studio/flow/composer/StudioFlowStoryboardComposer.tsx` — 分镜步骤编排器（导出：StudioFlowStoryboardComposer）
- `studio/flow/composer/StudioFlowStoryboardVideoComposer.tsx` — 分镜视频编排器（导出：StudioFlowStoryboardVideoComposer）

### studio/free/ — 自由画布运行时

- `studio/free/CanvasProjectRuntimeContext.tsx` — 自由画布项目运行时上下文（导出：CanvasProjectRuntimeProvider、useCanvasProjectRuntime）
- `studio/free/CanvasSignedOutView.tsx` — 未登录视图（导出：CanvasSignedOutView）

### studio/shell/ — 工作区外壳与画布助手

- `studio/shell/StudioCanvasAssistantAttachmentPicker.tsx` — Studio画布助手附件选择器（导出：StudioCanvasAssistantAttachmentPickerHandle、StudioCanvasAssistantAttachmentPicker）
- `studio/shell/StudioCanvasAssistantAttachments.tsx` — Studio画布助手附件（导出：StudioCanvasAssistantAttachmentHandle、StudioCanvasAssistantAttachments）
- `studio/shell/StudioCanvasAssistantBudget.tsx` — Studio画布助手预算（导出：StudioCanvasAssistantBudget）
- `studio/shell/StudioCanvasAssistantComposerSurface.tsx` — Studio画布助手输入编排器画布层（导出：useCanvasAssistantComposerMotion、StudioCanvasAssistantComposerSurface）
- `studio/shell/StudioCanvasAssistantComposerTools.tsx` — 画布助手输入工具（导出：StudioCanvasAssistantComposerTools）
- `studio/shell/StudioCanvasAssistantConnectionStatus.tsx` — 协作恢复由工作区完成。这里只说明状态，不提供手动重连。（导出：canvasAssistantConnectionReason、StudioCanvasAssistantConnectionStatus）
- `studio/shell/StudioCanvasAssistantConversation.tsx` — 保留历史分支呈现；当前画布使用 AssistantConversationTimeline，不同时挂载此入口。（导出：StudioCanvasAssistantConversation）
- `studio/shell/StudioCanvasAssistantDecision.tsx` — Studio画布助手决策（导出：StudioCanvasAssistantDecision）
- `studio/shell/StudioCanvasAssistantLatest.tsx` — Studio画布助手最新（导出：StudioCanvasAssistantLatest）
- `studio/shell/StudioCanvasAssistantMessageEditor.tsx` — Studio画布助手Message编辑器（导出：CanvasAssistantSkillCommands、StudioCanvasAssistantMessageEditor）
- `studio/shell/StudioCanvasAssistantMessages.tsx` — 计时只表示本页面观察到的处理时长，刷新不伪造历史思考耗时。（导出：StudioCanvasAssistantMessages）
- `studio/shell/StudioCanvasAssistantModels.tsx` — 画布助手模型与选项（导出：StudioCanvasAssistantModels、StudioCanvasAssistantChoices）
- `studio/shell/StudioCanvasAssistantPanel.tsx` — 画布助手面板（导出：StudioCanvasAssistantPanel）
- `studio/shell/StudioCanvasAssistantQuestion.tsx` — 对话只呈现当前问题；草稿、冲突、暂停和完整提交仍由统一会话控制器负责。（导出：StudioCanvasAssistantQuestion）
- `studio/shell/StudioCanvasAssistantReferences.tsx` — Studio画布助手参考（导出：StudioCanvasAssistantReferences）
- `studio/shell/StudioCanvasAssistantSelect.tsx` — Studio画布助手选择（导出：StudioCanvasAssistantSelect）
- `studio/shell/StudioCanvasAssistantSessionStatus.tsx` — Studio画布助手会话状态（导出：canvasAssistantCreationNotice、canvasAssistantSessionFeedback、StudioCanvasAssistantSessionStatus）
- `studio/shell/StudioCanvasAssistantSettings.tsx` — 画布助手设置（导出：StudioCanvasAssistantSettingsDialog、StudioCanvasBudgetDefaults、StudioCanvasAssistantSettings）
- `studio/shell/StudioCanvasAssistantStart.tsx` — 画布助手开始页（导出：StudioCanvasAssistantStart）
- `studio/shell/StudioCanvasAssistantTurn.tsx` — Studio画布助手轮次（导出：StudioCanvasAssistantTurn、StudioCanvasAssistantAction）
- `studio/shell/StudioCanvasConversationPanel.tsx` — 画布会话面板（导出：StudioCanvasConversationPanel）
- `studio/shell/StudioCanvasEmptyOrb.tsx` — 画布空态球（导出：StudioCanvasEmptyOrbAnchor、StudioCanvasEmptyOrb）
- `studio/shell/StudioCanvasPublicationMediaPicker.tsx` — Studio画布发布媒体选择器（导出：CanvasPublicationMediaSelection、StudioCanvasPublicationMediaPicker）
- `studio/shell/StudioCanvasPublicationModal.tsx` — 画布发布弹窗（导出：StudioCanvasPublicationModal）
- `studio/shell/StudioCanvasPublishShare.tsx` — 发布分享（导出：StudioCanvasPublishShare）
- `studio/shell/StudioCanvasSkillGallery.tsx` — 技能画廊（导出：StudioCanvasSkillGallery）
- `studio/shell/StudioCanvasSkillPicker.tsx` — 画布技能选择器（导出：StudioCanvasSkillGlyph、StudioCanvasSkillPicker）
- `studio/shell/StudioCanvasSkillSlashMenu.tsx` — 技能斜杠菜单（导出：StudioCanvasSkillSlashMenu）
- `studio/shell/StudioChromeSlot.tsx` — 画布 Chrome 挂载槽（导出：StudioChromeProvider、StudioChromeSlot、useStudioChromeTarget）
- `studio/shell/StudioFreeAgentPanel.tsx` — 自由画布 Agent 面板外壳（导出：StudioFreeAgentPanelRenderProps、StudioFreeAgentPanel）
- `studio/shell/StudioLeftPanel.tsx` — 工作区左面板（导出：StudioLeftPanel）
- `studio/shell/StudioNotificationModal.tsx` — 通知弹窗（导出：StudioNotificationModal）
- `studio/shell/StudioPublicationHistory.tsx` — 发布历史（导出：StudioPublicationHistory）
- `studio/shell/StudioPublicationStatus.tsx` — 发布状态（导出：PublicationSummary）
- `studio/shell/StudioReadOnlyTopbar.tsx` — 只读顶栏（导出：StudioReadOnlyTopbar）
- `studio/shell/StudioRechargeHost.tsx` — 充值宿主（导出：StudioRechargeHost）
- `studio/shell/StudioRightPanel.tsx` — 工作区右面板（导出：StudioRightPanel）
- `studio/shell/StudioTaskList.tsx` — 任务列表（导出：StudioTaskList）
- `studio/shell/StudioTopbar.tsx` — 工作区顶栏（导出：StudioTopbar）
- `studio/shell/StudioUserMenu.tsx` — 用户菜单（导出：StudioUserMenu）
- `studio/shell/StudioWorkspaceModalProvider.tsx` — 工作区弹窗 Provider（导出：StudioWorkspaceModalProvider）
- 逻辑模块（1）：`useCanvasAgentTypewriter.ts`(Hook)

### studio/skills/ — 技能工作区

- `studio/skills/StudioPersonalSkillManager.tsx` — 个人技能管理（导出：StudioPersonalSkillManager）
- `studio/skills/StudioSkillAuthoringBridge.tsx` — 技能创作桥接（导出：StudioSkillAuthoringBridge）
- `studio/skills/StudioSkillDraftEditor.tsx` — 技能草稿编辑器（导出：StudioSkillDraftEditor）
- `studio/skills/StudioSkillWorkspaceProvider.tsx` — 技能工作区 Provider（导出：SkillAuthoringRequest、useStudioSkillWorkspace、StudioSkillWorkspaceProvider）

### studio/theme/ — 画布主题

- `studio/theme/StudioChromeIcon.tsx` — 画布 Chrome 图标（导出：StudioChromeIconName、StudioChromeIcon）
- `studio/theme/StudioFreeThemeProvider.tsx` — 自由画布主题 Provider（导出：StudioFreeThemeProvider、StudioFreeThemeScope、useStudioFreeTheme）
- `studio/theme/StudioFreeThemeSwitch.tsx` — 自由画布主题开关（导出：StudioFreeThemeSwitch）
- `studio/theme/StudioIconGlyph.tsx` — Studio 图标字形（导出：StudioIconName、StudioIconGlyph）

---

统计：TSX 573 个，TS 249 个。
