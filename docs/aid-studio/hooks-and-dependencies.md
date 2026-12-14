# aid-studio：组件依赖的 Hooks 与支撑模块

> 来源：`aid-studio-main/frontend/web`（Next.js 16 + React 19 + Zustand）

> 规模：185 个 hook/逻辑文件、22 个 store 文件；业务 API 在 `utils/business`（27 个域模块）与 `utils/studio`（245 个画布逻辑模块）。

> 用途：说明组件（`components/*`）背后的 hook、store、utils 与 API 层；组件本身见同目录其他文档。

## assistant/ — 助手运行时 hooks（8）

- `hooks/assistant/useAssistantApprovalState.ts` — 助手审批状态
- `hooks/assistant/useAssistantAutomaticPlanning.ts` — 自动规划与发送授权
- `hooks/assistant/useAssistantBudgetExpiryRefresh.ts` — 预算过期刷新
- `hooks/assistant/useAssistantBudgetRenewal.ts` — 预算续期
- `hooks/assistant/useAssistantComposerDraft.ts` — 助手输入草稿
- `hooks/assistant/useAssistantExecution.ts` — 助手执行状态
- `hooks/assistant/useAssistantQuestionDrafts.ts` — 问题草稿
- `hooks/assistant/useAssistantSession.ts` — 助手会话

## studio/ — 画布与 Studio hooks（最大）（63）

- `hooks/studio/executeStudioGroupImages.ts` — 旧流程项目仍沿用原分镜生成入口。
- `hooks/studio/quoteCanvasVideoToolSelection.ts` — 画布视频工具选择报价
- `hooks/studio/runCanvasVideoAudioSeparation.ts` — 免费的确定性拆轨：只处理含音轨的 MP4，两个上传结果一起写入画布。
- `hooks/studio/runCanvasVideoTool.ts` — 预览、确认与提交均从同一字段构造请求，避免报价使用服务端默认规格。
- `hooks/studio/studioImageNodeSubmit.ts` — 失败只走 toast / 任务中心；节点本体不挂错误文案。
- `hooks/studio/studioVideoSubjectApi.ts` — 视频主体检测 API
- `hooks/studio/useAssistantSkillDirectory.ts` — 助手技能目录
- `hooks/studio/useCanvasAgentCollaborationDemand.ts` — 画布 Agent 协作需求
- `hooks/studio/useCanvasAssistantComposerDraft.ts` — 画布助手输入草稿
- `hooks/studio/useCanvasAssistantContextSync.ts` — 画布助手上下文同步
- `hooks/studio/useCanvasAssistantIdentity.ts` — 画布助手身份
- `hooks/studio/useCanvasAssistantModels.ts` — 画布助手模型目录
- `hooks/studio/useCanvasBillingQuote.ts` — 画布计费报价
- `hooks/studio/useCanvasComposerModel.ts` — Composer 模型选择
- `hooks/studio/useCanvasGatewayIdentity.ts` — 画布网关身份
- `hooks/studio/useCanvasGenerationQuote.ts` — 画布生成报价
- `hooks/studio/useCanvasImageEdit.ts` — 画布图片编辑
- `hooks/studio/useCanvasImageGallery.ts` — 画布图片历史
- `hooks/studio/useCanvasImageQuote.ts` — 画布图片报价
- `hooks/studio/useCanvasProjectWorkspace.ts` — 画布项目工作区
- `hooks/studio/useCanvasPublicationWorkspace.ts` — 画布发布工作区
- `hooks/studio/useCanvasQuote.ts` — 画布报价
- `hooks/studio/useCanvasQuoteReferencePreparation.ts` — 报价参考素材准备
- `hooks/studio/useCanvasSkillCatalog.ts` — 画布技能目录
- `hooks/studio/useCanvasVideoToolQuote.ts` — 画布视频工具报价
- `hooks/studio/useSmartEditExport.ts` — 智能剪辑导出
- `hooks/studio/useSmartEditGeneration.ts` — 智能剪辑生成
- `hooks/studio/useSmartEditLock.ts` — 智能剪辑锁
- `hooks/studio/useSmartEditSourceTimeline.ts` — 智能剪辑源时间线
- `hooks/studio/useStudioAudioOperation.ts` — 音频操作
- `hooks/studio/useStudioAudioPeaks.ts` — 音频峰值
- `hooks/studio/useStudioCanvasWheelZoom.ts` — 画布滚轮缩放
- `hooks/studio/useStudioCatalog.ts` — 模型目录预热
- `hooks/studio/useStudioCommands.ts` — 工作区命令
- `hooks/studio/useStudioComposerPopupLayout.ts` — Composer 浮层布局
- `hooks/studio/useStudioContextMenuPlacement.ts` — 右键菜单定位
- `hooks/studio/useStudioEscapeLayer.ts` — Esc 层级管理
- `hooks/studio/useStudioFlowApplyScript.ts` — 流程应用剧本
- `hooks/studio/useStudioFlowAutoPipeline.ts` — 流程自动管线
- `hooks/studio/useStudioFlowBatchActions.ts` — 流程批量动作
- `hooks/studio/useStudioFlowNodeTask.ts` — 流程节点任务
- `hooks/studio/useStudioFlowPublishExport.ts` — 流程发布导出
- `hooks/studio/useStudioFlowRpsAssetActions.ts` — 流程 RPS 素材动作
- `hooks/studio/useStudioFlowStoryboardImageActions.ts` — 流程图生动作
- `hooks/studio/useStudioFlowStoryboardVideoActions.ts` — 流程图视频动作
- `hooks/studio/useStudioImageActions.ts` — 画布图片动作
- `hooks/studio/useStudioLayerSplitActions.ts` — 图层拆分动作
- `hooks/studio/useStudioMediaInView.ts` — 媒体可见性调度
- `hooks/studio/useStudioNotifications.ts` — 工作区通知
- `hooks/studio/useStudioPanelPresence.ts` — 面板在场状态
- `hooks/studio/useStudioPreferredModelCode.ts` — 首选模型编码
- `hooks/studio/useStudioRemoteTaskRecovery.ts` — 远程任务恢复
- `hooks/studio/useStudioScriptNodeSave.ts` — 脚本节点保存
- `hooks/studio/useStudioSpeechInput.ts` — 语音输入
- `hooks/studio/useStudioStoryboardRecommendedDuration.ts` — 分镜推荐时长
- `hooks/studio/useStudioTouchEditActions.ts` — 触摸编辑动作
- `hooks/studio/useStudioVideoAudioOperation.ts` — 视频音频操作
- `hooks/studio/useStudioVideoOperation.ts` — 视频操作
- `hooks/studio/useStudioVideoTransform.ts` — 视频变换
- `hooks/studio/useStudioWorkspace.ts` — Studio 工作区
- `hooks/studio/useThreePrevizSession.ts` — 3D 预演会话
- `hooks/studio/useVirtualCameraGuest.ts` — 虚拟相机访客
- `hooks/studio/useVirtualCameraHost.ts` — 虚拟相机宿主

## createFlowExtractAgents/ — 创作提取执行器（3）

- `hooks/createFlowExtractAgents/extractRun.ts` — 提取执行：运行
- `hooks/createFlowExtractAgents/extractRuntime.ts` — 提取执行：运行时
- `hooks/createFlowExtractAgents/extractStart.ts` — 提取执行：启动

## createFlowRouteSteps/ — 创作路由与步骤（9）

- `hooks/createFlowRouteSteps/navigationActions.ts` — 导航动作
- `hooks/createFlowRouteSteps/stepClick.ts` — 步骤点击
- `hooks/createFlowRouteSteps/stepData.ts` — 剧本 / 分镜列表拉取与剧本保存（原 useCreateFlowRouteAndSteps 的数据侧拆分）。
- `hooks/createFlowRouteSteps/stepStatus.ts` — 步骤状态
- `hooks/createFlowRouteSteps/stepSubmit.ts` — 步骤提交
- `hooks/createFlowRouteSteps/types.ts` — 类型定义
- `hooks/createFlowRouteSteps/useCreateFlowRouteEffects.ts` — 路由与项目 scope 变化产生的数据加载/状态失效副作用。
- `hooks/createFlowRouteSteps/useCreateFlowRouteStepEffects.ts` — 创作流程步骤副作用
- `hooks/createFlowRouteSteps/viewState.ts` — 视图状态

## previz/ — 预演（1）

- `hooks/previz/usePrevizAgentResize.ts` — 预演 Agent Dock 缩放

## 根级 hooks（101）

- `hooks/creationStoreHydrationScore.ts` — 创作 store 水合评分
- `hooks/creationStoreStep3Hydration.ts` — 创作 store 第 3 步水合
- `hooks/creationStoreStep4Hydration.ts` — 创作 store 第 4 步实时生成状态水合
- `hooks/episodeVideoDownload.ts` — 剧集成片下载
- `hooks/promptDictionaryVocabulary.ts` — 提示词词典词表
- `hooks/storyboardDubbingComposeStatus.ts` — 分镜配音合成状态
- `hooks/storyboardImageGenerateTaskCore.ts` — 判断分镜图任务是否仍在进行中（刷新恢复用；走 3s 缓存，避免弹窗重进时 force detail 风暴）
- `hooks/storyboardImageGenerateTaskFollow.ts` — 分镜图生成任务跟随
- `hooks/storyboardImageGenerateTaskRun.ts` — 分镜图生成任务执行
- `hooks/storyboardScriptGenerationRestore.ts` — 剧集隔离：禁止把其它集的分镜脚本任务恢复到本集
- `hooks/storyboardScriptTaskControls.ts` — 分镜脚本任务控制
- `hooks/useAccountOnboardingOnce.ts` — 账号引导一次性
- `hooks/useAgentThinkingElapsed.ts` — Agent 思考计时
- `hooks/useAuthPublicConfig.ts` — 认证公开配置
- `hooks/useAuthSendCode.ts` — 验证码发送
- `hooks/useBehaviorCaptcha.ts` — 行为验证码
- `hooks/useBillingQuote.ts` — 防抖权威报价
- `hooks/useCanvasPublicationChannel.ts` — 画布发布渠道
- `hooks/useCanvasPublicationCopy.ts` — 画布发布文案
- `hooks/useCanvasPublicationFeed.ts` — 画布发布列表
- `hooks/useCasePlazaFeed.ts` — 案例广场列表
- `hooks/useCasePlazaPreviewLock.ts` — 案例广场预览锁
- `hooks/useCreateDefaultCanvasProject.ts` — 默认画布项目创建
- `hooks/useCreateFlowExtractAgents.ts` — 创作提取 Agent 弹窗
- `hooks/useCreateFlowGlobalSettingModal.ts` — 创作全局设置弹窗
- `hooks/useCreateFlowLiveGenResume.ts` — 创作实时生成恢复
- `hooks/useCreateFlowRouteAndSteps.ts` — 创作路由与步骤
- `hooks/useCreateFlowShell.ts` — 创作流程壳
- `hooks/useCreateFlowShellLiveGenBootstrap.ts` — 创作壳实时生成启动
- `hooks/useCreateFlowStepModalIntent.ts` — 跨步骤弹窗意图
- `hooks/useCreateFlowStepNavigationFeedback.ts` — 步骤导航反馈
- `hooks/useCreateFlowStepPreload.ts` — 步骤预加载
- `hooks/useCreateFlowStoryboardSync.ts` — 创作分镜同步
- `hooks/useCreateFlowTaskSseBoundary.ts` — 创作任务 SSE 边界
- `hooks/useCreateFlowTitleMeasure.ts` — 作品标题宽度测量
- `hooks/useCreationLiveGenScopeGuard.ts` — 实时生成作用域守卫
- `hooks/useCreationStoreHydration.ts` — 创作 store 水合
- `hooks/useEditImageTask.ts` — 编辑图任务
- `hooks/useEnterCreateFlowOverlay.ts` — 进入创作流程遮罩
- `hooks/useEpisodeTimeline.ts` — 剧集时间轴
- `hooks/useEpisodeVideoExport.ts` — 剧集成片导出
- `hooks/useForgotPasswordFlow.ts` — 找回密码流程
- `hooks/useFormImageGenerateCardTask.ts` — 表单图片生成任务
- `hooks/useFormImageUpscaleTask.ts` — 表单图片放大任务
- `hooks/useGSAP.ts` — GSAP 动态加载
- `hooks/useGlobalSettingProjectHydrate.ts` — 全局设置项目回显
- `hooks/useHomeAnnouncementBanners.ts` — 首页公告横幅
- `hooks/useHomeGuestAccess.ts` — 首页游客入口
- `hooks/useHomeHeroContentReady.ts` — 首页 Hero 就绪
- `hooks/useHomeShellCreateModal.ts` — 首页创作弹窗
- `hooks/useHomeSidebarExtraNav.ts` — 首页侧栏扩展导航
- `hooks/useHorizontalScrollTabs.ts` — 横向滚动标签
- `hooks/useInfiniteScrollPagination.ts` — 无限滚动分页
- `hooks/useLoginModalFitScale.ts` — 登录弹窗适配缩放
- `hooks/useLoginModalSession.ts` — 登录弹窗会话
- `hooks/useMirroredState.ts` — 状态镜像
- `hooks/useModalTaskScope.ts` — 弹窗任务作用域
- `hooks/useModelGenerateSettings.ts` — 模型生成设置
- `hooks/useModelList.ts` — 模型列表
- `hooks/useMotion.ts` — GSAP 生命周期
- `hooks/useMultiViewImageTask.ts` — 多机位图片任务
- `hooks/useOnboardingEngine.ts` — 新手引导引擎
- `hooks/useOnboardingModalPause.ts` — 引导暂停
- `hooks/useOnboardingProgress.ts` — 引导进度
- `hooks/usePreviewPlayerReadyOverlay.ts` — 预览播放就绪遮罩
- `hooks/usePreviewPublicationState.ts` — 预览发布状态
- `hooks/usePromptDictionary.ts` — 提示词词典
- `hooks/usePublicSiteHead.ts` — 站点 meta 管理
- `hooks/useReferenceAudioPreview.ts` — 参考音频试听
- `hooks/useRouteLike.ts` — 内嵌路由模拟
- `hooks/useRouteNavigation.ts` — 路由导航反馈
- `hooks/useScriptChangeExtractGate.ts` — 剧本变更提取闸门
- `hooks/useScriptLimits.ts` — 剧本字数限制
- `hooks/useStackedModalZIndex.ts` — 层叠弹窗 z-index
- `hooks/useStep4PlusMockGen.ts` — 第四步后本地模拟
- `hooks/useStoryScriptAgent.ts` — 剧本 Agent
- `hooks/useStoryScriptAutoSave.ts` — 剧本自动保存
- `hooks/useStoryboardAudioBatchGenerate.ts` — 事件回调 / 异步流程一律取最新 store 状态（原 Pinia 实例为响应式，Zustand 需调用时取）
- `hooks/useStoryboardDubbingBackgroundRestore.ts` — 分镜配音后台恢复
- `hooks/useStoryboardDubbingGenFollowLock.ts` — 分镜配音 SSE 锁
- `hooks/useStoryboardDubbingGenerate.ts` — 分镜配音生成
- `hooks/useStoryboardDubbingGenerateLegacy.ts` — 分镜配音生成（旧版）
- `hooks/useStoryboardEditImageTask.ts` — 分镜编辑图任务
- `hooks/useStoryboardImageBatchGenerate.ts` — 分镜图批量生成
- `hooks/useStoryboardImageGenerateTask.ts` — 分镜图生成任务
- `hooks/useStoryboardImageUpscaleTask.ts` — 分镜图放大任务
- `hooks/useStoryboardLipSyncTask.ts` — 分镜唇形同步任务
- `hooks/useStoryboardModalHeaderTabs.ts` — 分镜弹窗页签
- `hooks/useStoryboardMultiViewGridImageTask.ts` — 分镜多机位格子图任务
- `hooks/useStoryboardScriptBatchGenerate.ts` — 分镜脚本批量生成
- `hooks/useStoryboardVideoBatchGenerate.ts` — 分镜视频批量生成
- `hooks/useStoryboardVideoGenerateTask.ts` — 分镜视频生成任务
- `hooks/useStoryboardWorkbenchMutations.ts` — 分镜工作台变更
- `hooks/useStyleLibraryMergedPagination.ts` — 风格库合并分页
- `hooks/useTaskOngoing.ts` — 任务进行中判定
- `hooks/useTaskSseFollow.ts` — 任务 SSE 跟随
- `hooks/useTaskStream.ts` — 任务流（SSE）
- `hooks/useVideoModelGenerateSettings.ts` — 视频模型生成设置
- `hooks/useVideoPlaybackSpaceShortcut.ts` — 视频空格播放快捷键
- `hooks/useWechatNotifyPreference.ts` — 微信任务推送偏好
- `hooks/useWindowedList.ts` — 窗口化长列表

## stores/ — Zustand 状态层（22）

| 文件 | 作用 |
| --- | --- |
| `stores/app.ts` | 应用级 UI 状态 |
| `stores/user.ts` | 用户、登录态、功能开关 |
| `stores/accountSettings.ts` | 账号设置 |
| `stores/loginModal.ts` | 登录弹窗 |
| `stores/onboarding.ts` | 新手引导 |
| `stores/creation.ts` | 创作流程主 store（re-export） |
| `stores/creation/state.ts` | 创作初始状态 |
| `stores/creation/types.ts` | 创作 store 类型 |
| `stores/creation/helpers.ts` | 创作 store 工具 |
| `stores/creation/contextSlice.ts` | 项目/分集上下文 slice |
| `stores/creation/step3Slice.ts` | 素材准备（第 3 步）slice |
| `stores/creation/step4Slice.ts` | 分镜（第 4 步）slice |
| `stores/creation/videoBatchSlice.ts` | 视频批量 slice |
| `stores/creation/extractSlice.ts` | 智能提取 slice |
| `stores/creation/modalTaskSlice.ts` | 弹窗任务 slice |
| `stores/creation/liveGenMigrate.ts` | 实时生成状态迁移 |
| `stores/studioUi.ts` | Studio 画布中枢：节点/边/分组/视口/历史/编辑会话 |
| `stores/studioSmartEdit.ts` | 智能剪辑状态 |
| `stores/studioGridStoryboardDrag.ts` | 九宫格分镜拖拽 |
| `stores/studioAudioEditor.ts` | 音频编辑器状态 |
| `stores/studioLabels.ts` | 节点标签 |
| `stores/studioQuoteReferenceIssues.ts` | 报价参考素材问题 |

## utils/ — 组件背后的业务与领域逻辑

| 目录 | 文件数 | 作用 |
| --- | --- | --- |
| `utils/studio/` | 245 | Studio 画布的全部纯逻辑：Agent 采纳/效果定位、流程投影、计费报价、媒体提交、节点操作、布局定位 |
| `utils/assistant/` | 53 | Assistant 运行时适配：请求协调、预算、上下文、产物采纳、效果协议 |
| `utils/canvas/` | 52 | 自由画布领域逻辑（节点/连线/导出/引用） |
| `utils/previz/` | 36 | 3D 预演逻辑 |
| `utils/business/` | 27 | 业务 API 封装，见下表 |
| `utils/quill/` | 7 | Quill 编辑器适配 |

### utils/business/（27）

`asset.ts` 素材、`assistant.ts` 助手、`auth.ts` 认证、`billing.ts` 计费、`canvas.ts` 画布、`canvasConversation.ts` 画布会话、`canvasPersonalSkill.ts` 个人技能、`canvasRuntime.ts` 画布运行时、`compose.ts` 合成、`discovery.ts` 发现、`extract.ts` 智能提取、`generation.ts` 生成、`media.ts` 媒体、`misc.ts` 杂项、`model.ts` 模型、`notification.ts` 通知、`personalVoice.ts` 个人音色、`project.ts` 项目、`recharge.ts` 充值、`rps.ts` RPS 素材、`script.ts` 剧本、`shared.ts` 共享、`skill.ts` 技能、`storyboard.ts` 分镜、`styleAnalysis.ts` 风格分析、`task.ts` 任务、`voice.ts` 语音。

### 根级 utils（节选）

- **API/请求**：`api.ts`、`apiError.ts`、`apiCrypto.ts`、`businessApi.ts`、`clientId.ts`
- **认证**：`authLoginChannel.ts`、`authLoginMethods.ts`、`authPasswordPolicy.ts`、`authRequiredPath.ts`、`captchaToken.ts`
- **创作流程**：`createFlowInjection.ts`、`createFlowRoutes.ts`、`createFlowNavSerialize.ts`、`createFlowProjectContext.ts`、`createFlowLiveGenEvents.ts`、`createFirstStepDefaults.ts`
- **分镜/视频**：`collectProjectStoryboardVideos.ts`、`storyboardPanelMap.ts`、`buildProjectVideoStyleFields.ts`
- **计费**：`billingDisplay.ts`、`billingQuoteDisplay.ts`、`billingModelFilter.ts`
- **案例广场**：`casePlazaFeedState.ts`、`casePlazaMasonryLayout.ts`、`casePlazaSearchCriteria.ts`
- **UI**：`antdPageTheme.ts`、`appConfirm.tsx`、`clipboard.ts`、`assetUrl.ts`、`relative-time.ts`

## 组件内嵌的 Provider / Context

| 组件文件 | 提供内容 | 被谁消费 |
| --- | --- | --- |
| `components/studio/StudioStoryScriptAgentProvider.tsx` | 剧本 Agent 控制器（projectId/episodeId/agent） | 画布、Flow、剧本步骤 |
| `components/studio/free/CanvasProjectRuntimeContext.tsx` | 自由画布项目运行时（保存/加载/协作） | `StudioCanvas`、面板 |
| `components/studio/composer/studioComposerPresentationContext.tsx` | Composer 展示上下文 | 节点 Composer、Agent Dock |
| `components/studio/composer/studioCameraLibraryContext.tsx` | 相机库 | 运镜面板 |
| `components/studio/canvas/StudioCanvasPopoverContext.ts` | 浮层关闭上下文 | 画布菜单/浮层 |
| `components/create/CreateFlowShell.tsx` 内 `createFlowShellContext` | 流程壳上下文（步骤、发布、全局设置） | 七个步骤页与 Studio 抽屉 |
| `components/layout/app-providers.tsx` | 全局 Provider 装配 | 全站 |

## 依赖关系

```text
components/*（视图）
   ├─ hooks/*（行为编排）─── stores/*（Zustand 状态）
   │                         └─ services? 无独立目录，走 utils/business*
   ├─ utils/studio、utils/canvas、utils/assistant（纯逻辑）
   └─ utils/business/*、utils/api.ts（HTTP/SSE）
```

## 迁移与使用注意

1. **hooks 是原 Vue composables 的平移**：注释里大量出现「原 composables/xxx」，拆分粒度细，迁移时按目录整体搬。
2. **SSE 与任务恢复集中在 hooks**：`useTaskSseFollow`、`useTaskStream`、`useCreateFlowTaskSseBoundary`、各 `*GenerateTask` hook；脱离后端时这些 hook 是第一批需要 mock 的边界。
3. **studio store 是画布中枢**：`stores/studioUi` 承载节点/边/视口/历史/编辑会话，hooks 基本都是它的读写包装。
4. **报价链路**：`useBillingQuote` / `useCanvas*Quote` 系列统一走「防抖 + 权威报价 + 单飞」，提交前会复核。
5. **Next App Router + 根级别名**：`@/*` 指向项目根目录（不是 `src/`），迁移到其他工程需同步修改 tsconfig paths。
6. **逻辑与视图分离度高**：245 个 `utils/studio` 文件说明大部分业务逻辑可脱离 React 复用；迁移时优先搬 utils + stores + hooks，最后接组件。
