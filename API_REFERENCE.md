# Right-Hand API 接口清单

本文根据 Right-Hand 的 OpenAPI 3.0.1 契约生成，按 `tags` 分组列出全部接口。完整请求参数、请求体、响应状态码和 Schema 定义请查看 [OpenAPI 契约](api-docs/openapi/v3_0/apis_api_0.1.0-beta.1.json)。

## 基本信息

| 项目 | 值 |
| --- | --- |
| 应用版本 | `0.1.0-beta.1` |
| API 前缀 | `/apis/right-hand.tolim.cn/v1` |
| OpenAPI 版本 | `3.0.1` |
| 路径数 | 987 |
| 操作数 | 1053 |
| 标签数 | 169 |

### 约定

- 所有路径都位于固定前缀 `/apis/right-hand.tolim.cn/v1` 之下；其中 `SysIndexController` 的根映射对应该前缀本身。
- 路径为服务根路径，可直接与部署域名拼接；`servers.url` 为 `/`。
- 契约声明了全局安全方案 `apikey`：在 `Authorization` 请求头中携带 JWT Bearer token。使用 `@Anonymous` 标记的接口按安全配置豁免，具体以 `SecurityConfig` 为准。
- 表中“摘要”和“补充说明”来自 OpenAPI 的 `summary` 和 `description` 字段，保留英文原文。

## 接口目录

下表按标签名称排序，链接指向对应接口明细。

| 序号 | 标签 | 接口数 |
| ---: | --- | ---: |
| 1 | [Admin official asset management](#tag-1) | 7 |
| 2 | [AdminBrandConfigController](#tag-2) | 1 |
| 3 | [AdminEntryController](#tag-3) | 2 |
| 4 | [AgentClientController](#tag-4) | 2 |
| 5 | [AiModelController](#tag-5) | 2 |
| 6 | [API encryption](#tag-6) | 1 |
| 7 | [AssetCenterController](#tag-7) | 3 |
| 8 | [AssetExtractController](#tag-8) | 7 |
| 9 | [AssistantAdminController](#tag-9) | 7 |
| 10 | [AssistantArtifactController](#tag-10) | 11 |
| 11 | [AssistantCommandRecoveryController](#tag-11) | 2 |
| 12 | [AssistantController](#tag-12) | 27 |
| 13 | [AssistantSeriesAdoptionController](#tag-13) | 2 |
| 14 | [AssistantSessionDeletionController](#tag-14) | 1 |
| 15 | [AssistantSkillDirectoryController](#tag-15) | 1 |
| 16 | [AssistantSourceImportController](#tag-16) | 7 |
| 17 | [AudioAssetController](#tag-17) | 6 |
| 18 | [BillingController](#tag-18) | 3 |
| 19 | [BillingDetailController](#tag-19) | 1 |
| 20 | [BillingQuoteController](#tag-20) | 1 |
| 21 | [BrainID sign-in](#tag-21) | 3 |
| 22 | [BusinessEntrypointController](#tag-22) | 5 |
| 23 | [BusinessGroupAdminController](#tag-23) | 6 |
| 24 | [BusinessSceneController](#tag-24) | 2 |
| 25 | [BusinessSceneStorageController](#tag-25) | 2 |
| 26 | [CacheController](#tag-26) | 7 |
| 27 | [CallbackController](#tag-27) | 1 |
| 28 | [CanvasAdminController](#tag-28) | 13 |
| 29 | [CanvasConversationController](#tag-29) | 13 |
| 30 | [CanvasModelLibraryAdminController](#tag-30) | 8 |
| 31 | [CanvasModelLibraryUserController](#tag-31) | 5 |
| 32 | [CanvasPublicationAdminController](#tag-32) | 5 |
| 33 | [CanvasPublicationBundleController](#tag-33) | 2 |
| 34 | [CanvasPublicationController](#tag-34) | 14 |
| 35 | [CanvasPublicationPublicController](#tag-35) | 4 |
| 36 | [CanvasUserController](#tag-36) | 59 |
| 37 | [CommonController](#tag-37) | 4 |
| 38 | [ComposeController](#tag-38) | 3 |
| 39 | [ComputeNodeController](#tag-39) | 8 |
| 40 | [ConfigConnectivityTestController](#tag-40) | 1 |
| 41 | [Consumer-facing official assets](#tag-41) | 2 |
| 42 | [CreationStepController](#tag-42) | 2 |
| 43 | [CreditConsumeController](#tag-43) | 1 |
| 44 | [DiagnosticAdminController](#tag-44) | 12 |
| 45 | [DiagnosticClientController](#tag-45) | 2 |
| 46 | [DirectorController](#tag-46) | 19 |
| 47 | [DirectorGuestController](#tag-47) | 4 |
| 48 | [Discover content management](#tag-48) | 6 |
| 49 | [End-user discovery submissions](#tag-49) | 5 |
| 50 | [End-user personal reference assets](#tag-50) | 7 |
| 51 | [EnumDictController](#tag-51) | 1 |
| 52 | [EpisodeExportController](#tag-52) | 6 |
| 53 | [EpisodeTimelineController](#tag-53) | 2 |
| 54 | [FaqController](#tag-54) | 2 |
| 55 | [General generation](#tag-55) | 10 |
| 56 | [GenericRuntimeController](#tag-56) | 9 |
| 57 | [GenRecordController](#tag-57) | 4 |
| 58 | [HomeBannerController](#tag-58) | 1 |
| 59 | [ImageDetectionConfigController](#tag-59) | 3 |
| 60 | [ImageModerationConfigController](#tag-60) | 2 |
| 61 | [ImageModerationTestController](#tag-61) | 1 |
| 62 | [ImsCallbackController](#tag-62) | 1 |
| 63 | [Kling task callback](#tag-63) | 1 |
| 64 | [LegacyRuntimeAgentAdminController](#tag-64) | 19 |
| 65 | [LocalStorageRootController](#tag-65) | 2 |
| 66 | [MediaTaskAnomalyController](#tag-66) | 9 |
| 67 | [MinimaxH3CallbackController](#tag-67) | 1 |
| 68 | [MinimaxMusicController](#tag-68) | 1 |
| 69 | [ModelQueueMonitorController](#tag-69) | 2 |
| 70 | [ModelRequestLogController](#tag-70) | 4 |
| 71 | [MpsCallbackController](#tag-71) | 1 |
| 72 | [MpsConfigController](#tag-72) | 2 |
| 73 | [NewApiController](#tag-73) | 5 |
| 74 | [NginxManagementController](#tag-74) | 4 |
| 75 | [NoticeController](#tag-75) | 2 |
| 76 | [NotificationAdminController](#tag-76) | 7 |
| 77 | [OfficialAudioAdminController](#tag-77) | 4 |
| 78 | [OfficialAudioController](#tag-78) | 5 |
| 79 | [OfficialPromptController](#tag-79) | 3 |
| 80 | [OfficialRelayController](#tag-80) | 7 |
| 81 | [OssUploadController](#tag-81) | 1 |
| 82 | [PrevizDocumentController](#tag-82) | 5 |
| 83 | [PrevizMembershipController](#tag-83) | 5 |
| 84 | [PrevizProjectAssetController](#tag-84) | 5 |
| 85 | [PrevizSceneEditController](#tag-85) | 1 |
| 86 | [Project copy management](#tag-86) | 2 |
| 87 | [Project publishing workflow](#tag-87) | 2 |
| 88 | [ProjectGenConfigController](#tag-88) | 2 |
| 89 | [Provider balance monitoring](#tag-89) | 21 |
| 90 | [Provider upstream operations](#tag-90) | 3 |
| 91 | [Public Discover content](#tag-91) | 2 |
| 92 | [PublicProjectController](#tag-92) | 2 |
| 93 | [ReferenceAudioController](#tag-93) | 5 |
| 94 | [RightHandAgentController](#tag-94) | 6 |
| 95 | [RightHandAiModelController](#tag-95) | 17 |
| 96 | [RightHandAiModelFuncConfigController](#tag-96) | 6 |
| 97 | [RightHandAiOrchestrationController](#tag-97) | 4 |
| 98 | [RightHandAiProviderController](#tag-98) | 8 |
| 99 | [RightHandAiVoiceLibraryController](#tag-99) | 6 |
| 100 | [RightHandAiVoiceTagController](#tag-100) | 5 |
| 101 | [RightHandAudioAssetController](#tag-101) | 4 |
| 102 | [RightHandAudioRecordController](#tag-102) | 6 |
| 103 | [RightHandAuditController](#tag-103) | 9 |
| 104 | [RightHandBalanceLogController](#tag-104) | 6 |
| 105 | [RightHandComicEpisodeController](#tag-105) | 6 |
| 106 | [RightHandComicProjectController](#tag-106) | 6 |
| 107 | [RightHandComicScriptController](#tag-107) | 6 |
| 108 | [RightHandConfigController](#tag-108) | 7 |
| 109 | [RightHandDashboardController](#tag-109) | 1 |
| 110 | [RightHandEpisodeEditorController](#tag-110) | 6 |
| 111 | [RightHandErrorLogController](#tag-111) | 4 |
| 112 | [RightHandExtractTaskController](#tag-112) | 7 |
| 113 | [RightHandFaqController](#tag-113) | 6 |
| 114 | [RightHandGenAgentPoolController](#tag-114) | 10 |
| 115 | [RightHandGenRecordController](#tag-115) | 6 |
| 116 | [RightHandHomeBannerController](#tag-116) | 6 |
| 117 | [RightHandNoticeController](#tag-117) | 6 |
| 118 | [RightHandPromptLibController](#tag-118) | 11 |
| 119 | [RightHandProviderErrorRuleController](#tag-119) | 9 |
| 120 | [RightHandPublishController](#tag-120) | 9 |
| 121 | [RightHandRolePropSceneController](#tag-121) | 6 |
| 122 | [RightHandRolePropSceneFormController](#tag-122) | 6 |
| 123 | [RightHandRoleVoiceBindingController](#tag-123) | 5 |
| 124 | [RightHandStoryboardController](#tag-124) | 6 |
| 125 | [RightHandUserAiConfigController](#tag-125) | 6 |
| 126 | [RightHandUserComicAssetController](#tag-126) | 6 |
| 127 | [RightHandUserProfileController](#tag-127) | 9 |
| 128 | [RoleVoiceBindingController](#tag-128) | 3 |
| 129 | [RpsController](#tag-129) | 15 |
| 130 | [RuntimeAgentAdminController](#tag-130) | 22 |
| 131 | [RuntimeCreatorController](#tag-131) | 17 |
| 132 | [RuntimeDelegatedController](#tag-132) | 4 |
| 133 | [SceneAssistantAvailabilityController](#tag-133) | 1 |
| 134 | [SceneAssistantSettingsController](#tag-134) | 2 |
| 135 | [SeoManagementController](#tag-135) | 11 |
| 136 | [SeoPublicController](#tag-136) | 4 |
| 137 | [ServerController](#tag-137) | 1 |
| 138 | [Skill management](#tag-138) | 27 |
| 139 | [Skill Runtime](#tag-139) | 8 |
| 140 | [Standalone 3D project](#tag-140) | 17 |
| 141 | [StorageConfigController](#tag-141) | 2 |
| 142 | [StoryboardGenerationController](#tag-142) | 30 |
| 143 | [StoryboardWorkbenchController](#tag-143) | 6 |
| 144 | [SysConfigController](#tag-144) | 8 |
| 145 | [SysIndexController](#tag-145) | 8 |
| 146 | [SysLoginController](#tag-146) | 2 |
| 147 | [SysLogininforController](#tag-147) | 4 |
| 148 | [SysMenuController](#tag-148) | 7 |
| 149 | [SysNoticeController](#tag-149) | 5 |
| 150 | [SysOperlogController](#tag-150) | 4 |
| 151 | [SysRoleController](#tag-151) | 13 |
| 152 | [SystemUpgradeController](#tag-152) | 24 |
| 153 | [SysUserController](#tag-153) | 12 |
| 154 | [SysUserOnlineController](#tag-154) | 3 |
| 155 | [TencentAsrConfigController](#tag-155) | 3 |
| 156 | [TencentMediaConfigController](#tag-156) | 6 |
| 157 | [TokenDance account](#tag-157) | 6 |
| 158 | [User onboarding progress](#tag-158) | 5 |
| 159 | [UserEpisodeController](#tag-159) | 6 |
| 160 | [UserNotificationController](#tag-160) | 6 |
| 161 | [UserProjectController](#tag-161) | 8 |
| 162 | [UserScriptController](#tag-162) | 8 |
| 163 | [UserSkillPublicationController](#tag-163) | 3 |
| 164 | [UserStyleAnalysisController](#tag-164) | 3 |
| 165 | [UserTaskController](#tag-165) | 6 |
| 166 | [ViduCallbackController](#tag-166) | 1 |
| 167 | [VoiceLibraryController](#tag-167) | 2 |
| 168 | [VoicePreviewController](#tag-168) | 1 |
| 169 | [VoiceWorkbenchController](#tag-169) | 6 |

## 接口明细

<a id="tag-1"></a>

### 1. Admin official asset management（7 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/comicasset` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/comicasset` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/comicasset/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/comicasset/list` | Queries the official asset list |
| `GET` | `/apis/right-hand.tolim.cn/v1/comicasset/style/categories` | Queries style category options |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/comicasset/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/comicasset/{id}` | Get Info |

**补充说明**

- **GET** `/apis/right-hand.tolim.cn/v1/comicasset/list`：Style assets support category filtering, with recommended items first, then sort number ascending, then ID ascending

<a id="tag-2"></a>

### 2. AdminBrandConfigController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/adminBrand/public` | Get Public Config |

<a id="tag-3"></a>

### 3. AdminEntryController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/adminEntry/status` | Status |
| `POST` | `/apis/right-hand.tolim.cn/v1/adminEntry/verify` | Verify |

<a id="tag-4"></a>

### 4. AgentClientController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/agent/info` | Info |
| `POST` | `/apis/right-hand.tolim.cn/v1/agent/list` | List |

<a id="tag-5"></a>

### 5. AiModelController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/model/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/model/listByFunc` | List By Func |

<a id="tag-6"></a>

### 6. API encryption（1 个接口）

> RSA public key distribution

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/auth/crypto/public-key` | Gets the encryption public key |

**补充说明**

- **POST** `/apis/right-hand.tolim.cn/v1/auth/crypto/public-key`：Returns the RSA public key for the frontend to encrypt a one-time AES key

<a id="tag-7"></a>

### 7. AssetCenterController（3 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/center/category/tree` | Category Tree |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/center/detail` | Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/center/list` | List |

<a id="tag-8"></a>

### 8. AssetExtractController（7 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/extract/estimate` | Estimate |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/extract/form/generate` | Generate Form |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/extract/form/generate-card-image` | Generate Card Image |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/extract/form/generate-creation-image` | Generate Edit Chat Image |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/extract/form/generate-image` | Generate Form Image |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/extract/form/generate-multi-view-image` | Generate Multi View Image |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/extract/parallel` | Parallel Extract |

<a id="tag-9"></a>

### 9. AssistantAdminController（7 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/assistant/admin/budget/detail` | Budget Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/assistant/admin/budget/list` | Budget List |
| `POST` | `/apis/right-hand.tolim.cn/v1/assistant/admin/input/detail` | Input Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/assistant/admin/input/list` | Input List |
| `POST` | `/apis/right-hand.tolim.cn/v1/assistant/admin/run/detail` | Run Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/assistant/admin/run/list` | Run List |
| `POST` | `/apis/right-hand.tolim.cn/v1/assistant/admin/tool/catalog` | Tool Catalog |

<a id="tag-10"></a>

### 10. AssistantArtifactController（11 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/artifact/adopt` | Adopt |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/artifact/adoption/capabilities` | Adoption Capabilities |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/artifact/content` | Content |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/artifact/detail` | Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/artifact/media` | Media |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/artifact/page` | Page |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/artifact/review/page` | Reviews |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/artifact/source/content` | Source Content |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/artifact/source/coverage` | Coverage |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/artifact/source/manifest` | Source Manifest |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/artifact/source/page` | Sources |

<a id="tag-11"></a>

### 11. AssistantCommandRecoveryController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/commands/lookup` | Lookup |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/commands/page` | Page |

<a id="tag-12"></a>

### 12. AssistantController（27 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/approval/confirm` | Confirm Approval |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/approval/detail` | Approval Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/budget/detail` | Budget Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/budget/revise` | Revise Budget |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/capabilities` | Capabilities |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/context/refresh` | Refresh Context |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/effect/resolve` | Resolve Effect |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/input/draft/save` | Save Draft |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/input/submit` | Submit Input |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/input/suspend` | Suspend Input |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/input/view/save` | Save View |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/message/send` | Send Message |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/operation/approval/confirm` | Confirm Operation Approval |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/operation/quote` | Quote Operation |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/plan/confirm` | Confirm Plan |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/planning/quote` | Quote Planning |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/realtime/ticket` | Issues a real-time connection ticket for the assistant |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/reasoning/read` | Reasoning History |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/run/detail` | Run Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/run/pause` | Pause Run |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/run/resume` | Resume Run |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/run/step/page` | Page Run Steps |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/run/stop` | Stop Run |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/session/detail` | Session Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/session/events/page` | Page Events |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/session/open` | Open Session |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/session/page` | Page Sessions |

**补充说明**

- **POST** `/apis/right-hand.tolim.cn/v1/user/assistant/realtime/ticket`：The single-use ticket authorizes only the current user to connect to the specified assistant session and resume persistent events from afterSeq

<a id="tag-13"></a>

### 13. AssistantSeriesAdoptionController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/artifact/adoption/series` | Commit |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/artifact/adoption/series/capabilities` | Capabilities |

<a id="tag-14"></a>

### 14. AssistantSessionDeletionController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/session/delete` | Delete |

<a id="tag-15"></a>

### 15. AssistantSkillDirectoryController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/skills/page` | Page |

<a id="tag-16"></a>

### 16. AssistantSourceImportController（7 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/source/import/advance` | Advance |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/source/import/cancel` | Cancel |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/source/import/command` | Command |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/source/import/content` | Content |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/source/import/detail` | Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/source/import/page` | Page |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/assistant/source/import/upload` | Upload |

<a id="tag-17"></a>

### 17. AudioAssetController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/audio-asset/delete` | Delete |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/audio-asset/detail` | Get Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/audio-asset/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/audio-asset/personal/update` | Update Personal |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/audio-asset/personal/upload` | Upload Personal |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/audio-asset/rename` | Rename |

<a id="tag-18"></a>

### 18. BillingController（3 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/billing/preview` | Billing Preview |
| `GET` | `/apis/right-hand.tolim.cn/v1/billing/text-failure-refund/{taskId}` | Text Failure Refund Preview |
| `POST` | `/apis/right-hand.tolim.cn/v1/billing/text-failure-refund/{taskId}` | Text Failure Refund |

<a id="tag-19"></a>

### 19. BillingDetailController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/public/billing/detail` | Detail |

<a id="tag-20"></a>

### 20. BillingQuoteController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/billing/quote` | Quote |

<a id="tag-21"></a>

### 21. BrainID sign-in（3 个接口）

> Unified sign-in via BrainID OIDC

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/auth/brainid/callback` | BrainID sign-in callback |
| `GET` | `/apis/right-hand.tolim.cn/v1/auth/brainid/login` | Redirects to BrainID sign-in |
| `POST` | `/apis/right-hand.tolim.cn/v1/auth/logout` | Log out |

<a id="tag-22"></a>

### 22. BusinessEntrypointController（5 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/funcconfig/entrypoints` | Save |
| `POST` | `/apis/right-hand.tolim.cn/v1/funcconfig/entrypoints/compute-pool` | Compute |
| `GET` | `/apis/right-hand.tolim.cn/v1/funcconfig/entrypoints/{scene}` | Read |
| `GET` | `/apis/right-hand.tolim.cn/v1/funcconfig/entrypoints/{scene}/compute-pool` | Compute |
| `GET` | `/apis/right-hand.tolim.cn/v1/funcconfig/entrypoints/{scene}/options` | Options |

<a id="tag-23"></a>

### 23. BusinessGroupAdminController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/business-group/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/business-group/member/list` | Members |
| `POST` | `/apis/right-hand.tolim.cn/v1/business-group/member/remove` | Remove Member |
| `POST` | `/apis/right-hand.tolim.cn/v1/business-group/member/save` | Save Member |
| `POST` | `/apis/right-hand.tolim.cn/v1/business-group/remove` | Remove |
| `POST` | `/apis/right-hand.tolim.cn/v1/business-group/save` | Save |

<a id="tag-24"></a>

### 24. BusinessSceneController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/user/business-scene/{scene}/catalog` | Catalog |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/business-scene/{scene}/quote` | Quote |

<a id="tag-25"></a>

### 25. BusinessSceneStorageController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/funcconfig/entrypoints/storage-policy` | Save |
| `GET` | `/apis/right-hand.tolim.cn/v1/funcconfig/entrypoints/{scene}/storage-policy` | Read |

<a id="tag-26"></a>

### 26. CacheController（7 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/monitor/cache` | Get Info |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/monitor/cache/clearCacheAll` | Clear Cache All |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/monitor/cache/clearCacheKey/{cacheKey}` | Clear Cache Key |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/monitor/cache/clearCacheName/{cacheName}` | Clear Cache Name |
| `GET` | `/apis/right-hand.tolim.cn/v1/monitor/cache/getKeys/{cacheName}` | Get Cache Keys |
| `GET` | `/apis/right-hand.tolim.cn/v1/monitor/cache/getNames` | Cache |
| `GET` | `/apis/right-hand.tolim.cn/v1/monitor/cache/getValue/{cacheName}/{cacheKey}` | Get Cache Value |

<a id="tag-27"></a>

### 27. CallbackController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/callback/media/{providerCode}` | On Callback |

<a id="tag-28"></a>

### 28. CanvasAdminController（13 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/canvas/audit/list` | Audits |
| `GET` | `/apis/right-hand.tolim.cn/v1/canvas/config` | Config |
| `PUT` | `/apis/right-hand.tolim.cn/v1/canvas/config` | Update Config |
| `GET` | `/apis/right-hand.tolim.cn/v1/canvas/entitlement/default` | Defaults |
| `PUT` | `/apis/right-hand.tolim.cn/v1/canvas/entitlement/default` | Update Defaults |
| `POST` | `/apis/right-hand.tolim.cn/v1/canvas/entitlement/override` | Add Override |
| `GET` | `/apis/right-hand.tolim.cn/v1/canvas/entitlement/override/list` | Overrides |
| `POST` | `/apis/right-hand.tolim.cn/v1/canvas/entitlement/override/revoke` | Revoke Override |
| `GET` | `/apis/right-hand.tolim.cn/v1/canvas/lock/list` | Locks |
| `GET` | `/apis/right-hand.tolim.cn/v1/canvas/project/list` | Projects |
| `GET` | `/apis/right-hand.tolim.cn/v1/canvas/project/{projectId}` | Project |
| `GET` | `/apis/right-hand.tolim.cn/v1/canvas/session/list` | Sessions |
| `POST` | `/apis/right-hand.tolim.cn/v1/canvas/session/terminate` | Terminate |

<a id="tag-29"></a>

### 29. CanvasConversationController（13 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/conversation/detail` | Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/conversation/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/conversation/message/quote` | Quote |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/conversation/message/requote` | Requote |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/conversation/message/retry` | Retry |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/conversation/message/send` | Send |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/conversation/open` | Open |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/conversation/plan/confirm` | Confirm |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/conversation/plan/quote` | Plan Quote |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/conversation/plan/update` | Update |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/conversation/run/cancel` | Cancel |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/conversation/run/events` | Events |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/conversation/step/confirm` | Step |

<a id="tag-30"></a>

### 30. CanvasModelLibraryAdminController（8 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/canvas/model/categories` | Categories |
| `POST` | `/apis/right-hand.tolim.cn/v1/canvas/model/category/save` | Category |
| `POST` | `/apis/right-hand.tolim.cn/v1/canvas/model/detail` | Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/canvas/model/edit` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/canvas/model/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/canvas/model/preview` | Preview |
| `POST` | `/apis/right-hand.tolim.cn/v1/canvas/model/remove` | Remove |
| `POST` | `/apis/right-hand.tolim.cn/v1/canvas/model/upload` | Upload |

<a id="tag-31"></a>

### 31. CanvasModelLibraryUserController（5 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/model/categories` | Categories |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/model/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/model/preview` | Preview |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/model/resources/read` | Resources |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/model/use` | Use |

<a id="tag-32"></a>

### 32. CanvasPublicationAdminController（5 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/audit/canvas/detail` | Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/audit/canvas/list` | List |
| `GET` | `/apis/right-hand.tolim.cn/v1/audit/canvas/media` | Media |
| `POST` | `/apis/right-hand.tolim.cn/v1/audit/canvas/offline` | Offline |
| `POST` | `/apis/right-hand.tolim.cn/v1/audit/canvas/review` | Review |

<a id="tag-33"></a>

### 33. CanvasPublicationBundleController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/publication/model/scene-asset` | Scene Asset |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/publication/model/upload` | Upload |

<a id="tag-34"></a>

### 34. CanvasPublicationController（14 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/publication/change` | Change |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/publication/copy` | Copy |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/publication/copy/cancel` | Cancel Copy |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/publication/copy/retry` | Retry Copy |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/publication/copy/status` | Copy Status |
| `GET` | `/apis/right-hand.tolim.cn/v1/user/canvas/publication/media` | Media |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/publication/prepare` | Prepare |
| `GET` | `/apis/right-hand.tolim.cn/v1/user/canvas/publication/resource/content` | Resource |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/publication/scenes/read` | Scenes |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/publication/scenes/save` | Save Scenes |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/publication/status` | Status |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/publication/submit` | Submit |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/publication/version/detail` | Version |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/publication/versions` | Versions |

<a id="tag-35"></a>

### 35. CanvasPublicationPublicController（4 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/public/canvas/channel` | Channel |
| `POST` | `/apis/right-hand.tolim.cn/v1/public/canvas/detail` | Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/public/canvas/list` | List |
| `GET` | `/apis/right-hand.tolim.cn/v1/public/canvas/media` | Media |

<a id="tag-36"></a>

### 36. CanvasUserController（59 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/application/apply` | Apply |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/application/list` | Applications |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/application/review` | Review |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/collaboration/lock/acquire` | Acquire |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/collaboration/lock/release` | Release |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/collaboration/lock/renew` | Renew |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/collaboration/state` | Collaboration State |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/collaboration/ticket` | Ticket |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/entitlement/effective` | Effective |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/generate/audio` | Audio node generation |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/generate/audio/attachment` | Registers an audio reference attachment |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/generate/audio/quote` | Audio node quote |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/generate/history` | Task History |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/generate/image` | Generate Image |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/generate/result/select` | Select Result |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/generate/task` | Task |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/generate/video` | Generate Video |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/generate/video/quote` | Quote Video Tool |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/image/layer/merge` | Merges registered image layers on the canvas |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/image/split` | Crops the canvas image by original image pixels |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/invite/create` | Create Invite |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/invite/list` | Invites |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/invite/revoke` | Revoke Invite |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/member/exit` | Exit |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/member/list` | Members |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/member/remove` | Remove Member |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/member/role` | Member Role |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/project/create` | Create Project |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/project/delete` | Delete Project |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/project/detail` | Project Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/project/import` | Import Project |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/project/list` | Project List |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/project/setting/list` | Project Settings |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/project/setting/update` | Update Project Setting |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/project/update` | Update Project |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/resource/metadata/prepare` | Prepares canvas video asset information |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/resource/register` | Register Resource |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/resource/transfer` | Transfer Resource |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/resource/upload` | Upload Resource |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/share/create` | Create Share |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/share/detail` | Share Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/share/list` | Shares |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/share/revoke` | Revoke Share |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/share/update` | Update Share |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/text/import` | Import Text |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/text/result/adopt` | Adopt Text Result |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/text/sessions` | Text Sessions |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/video/subject/detect` | Detect Video Subject |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/workspace/changes` | Changes |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/workspace/copy` | Copy |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/workspace/draft/delete` | Delete Draft |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/workspace/draft/list` | Drafts |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/workspace/draft/save` | Save Draft |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/workspace/load` | Load |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/workspace/mutate` | Mutate |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/workspace/tasks/active` | Query in-progress node tasks on the canvas |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/workspace/undo` | Undo |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/workspace/view/load` | Load View |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/canvas/workspace/view/save` | Save View |

**补充说明**

- **POST** `/apis/right-hand.tolim.cn/v1/user/canvas/generate/audio`：Reuses business capability bindings, node leases, and unified media tasks; parameters are determined by the current audio capability
- **POST** `/apis/right-hand.tolim.cn/v1/user/canvas/generate/audio/attachment`：Uses only assets authorized in the current workspace; reuses official upload and ownership records without creating generation tasks or charging fees
- **POST** `/apis/right-hand.tolim.cn/v1/user/canvas/generate/audio/quote`：Read-only validation of current business capabilities, workspace assets, and pricing parameters; does not create tasks or freeze credits
- **POST** `/apis/right-hand.tolim.cn/v1/user/canvas/image/layer/merge`：Deterministically generates and registers a transparent PNG without creating a media task or deducting credits.
- **POST** `/apis/right-hand.tolim.cn/v1/user/canvas/image/split`：Generates and registers image assets without initiating a model task or deducting generation credits.
- **POST** `/apis/right-hand.tolim.cn/v1/user/canvas/resource/metadata/prepare`：Only parses and stores trusted metadata for videos registered on this site; does not create generation tasks or deduct credits.
- **POST** `/apis/right-hand.tolim.cn/v1/user/canvas/workspace/tasks/active`：Returns all non-terminal node tasks in the workspace in one call, reading only local task state.

<a id="tag-37"></a>

### 37. CommonController（4 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/common/download` | File Download |
| `GET` | `/apis/right-hand.tolim.cn/v1/common/download/resource` | Resource Download |
| `POST` | `/apis/right-hand.tolim.cn/v1/common/upload` | Upload File |
| `POST` | `/apis/right-hand.tolim.cn/v1/common/uploads` | Upload Files |

<a id="tag-38"></a>

### 38. ComposeController（3 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/compose/cancel` | Stops one-click dubbing |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/compose/status` | Status |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/compose/voiceover` | Voiceover |

<a id="tag-39"></a>

### 39. ComputeNodeController（8 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/compute/node` | Save |
| `POST` | `/apis/right-hand.tolim.cn/v1/compute/node/activate` | Activate |
| `POST` | `/apis/right-hand.tolim.cn/v1/compute/node/certificate/inspect` | Inspect Certificate |
| `POST` | `/apis/right-hand.tolim.cn/v1/compute/node/health` | Health |
| `GET` | `/apis/right-hand.tolim.cn/v1/compute/node/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/compute/node/maintenance` | Maintenance |
| `POST` | `/apis/right-hand.tolim.cn/v1/compute/node/probe` | Probe |
| `GET` | `/apis/right-hand.tolim.cn/v1/compute/node/{key}` | Detail |

<a id="tag-40"></a>

### 40. ConfigConnectivityTestController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/system/config/test` | Test |

<a id="tag-41"></a>

### 41. Consumer-facing official assets（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/official/query` | Queries official assets |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/style/category/list` | Query style categories |

**补充说明**

- **POST** `/apis/right-hand.tolim.cn/v1/user/asset/official/query`：Supports filtering by type, name, and style category; recommended styles come first with stable sorting
- **POST** `/apis/right-hand.tolim.cn/v1/user/asset/style/category/list`：Returns a stable code and Chinese label; the first entry, all, is a virtual category representing all categories

<a id="tag-42"></a>

### 42. CreationStepController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/step/advance` | Advance |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/step/status` | Status |

<a id="tag-43"></a>

### 43. CreditConsumeController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/credit/consume/list` | Consume List |

<a id="tag-44"></a>

### 44. DiagnosticAdminController（12 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/diagnostics/access` | Verifies the current server's actual egress authorization |
| `POST` | `/apis/right-hand.tolim.cn/v1/diagnostics/applications` | Submits a manual whitelist request using the server's actual outbound IP |
| `GET` | `/apis/right-hand.tolim.cn/v1/diagnostics/applications/status` | Query the whitelist request status for this instance |
| `GET` | `/apis/right-hand.tolim.cn/v1/diagnostics/events` | Reads the error index with pagination without returning diagnostic details |
| `GET` | `/apis/right-hand.tolim.cn/v1/diagnostics/events/{id}` | Reads the full diagnostic JSON for the specified error |
| `POST` | `/apis/right-hand.tolim.cn/v1/diagnostics/key` | Securely generates and saves an AES key |
| `POST` | `/apis/right-hand.tolim.cn/v1/diagnostics/reports` | Atomically submits the asynchronous send task; the same error is not sent repeatedly |
| `POST` | `/apis/right-hand.tolim.cn/v1/diagnostics/reports/{id}/retry` | Manually query an unknown report, or retry an unconfirmed send using the first saved ciphertext |
| `GET` | `/apis/right-hand.tolim.cn/v1/diagnostics/settings` | Reads collection configuration and signature-verified official configuration |
| `PUT` | `/apis/right-hand.tolim.cn/v1/diagnostics/settings` | Modifies the collection switch and AES key |
| `POST` | `/apis/right-hand.tolim.cn/v1/diagnostics/support-verifications` | Encrypts and submits optional server details for connection validation |
| `GET` | `/apis/right-hand.tolim.cn/v1/diagnostics/support-verifications/status` | Queries the verification result of the current connection |

<a id="tag-45"></a>

### 45. DiagnosticClientController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/diagnostics/capture` | Append the actual error visible in the browser |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/diagnostics/status` | Reads whether error collection is enabled for the current instance |

**补充说明**

- **POST** `/apis/right-hand.tolim.cn/v1/user/diagnostics/capture`：The request includes a UUID eventId, a UUID requestId, an ISO8601 requestTime, and a diagnostic object. Only appends evidence from the current user's browser; does not overwrite the original server text.
- **POST** `/apis/right-hand.tolim.cn/v1/user/diagnostics/status`：No business parameters. data.enabled is a boolean; no configuration secrets are returned.

<a id="tag-46"></a>

### 46. DirectorController（19 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/scene/delete` | Delete |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/scene/detail` | Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/scene/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/scene/save` | Save |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/virtual-camera/recording/apply` | Apply |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/virtual-camera/recording/chunk` | Chunk |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/virtual-camera/recording/confirm` | Confirm |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/virtual-camera/recording/control` | Control |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/virtual-camera/recording/discard` | Discard |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/virtual-camera/recording/finalize` | Finalize Take |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/virtual-camera/recording/list` | Recording List |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/virtual-camera/recording/read` | Read |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/virtual-camera/recording/recover` | Recover |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/virtual-camera/recording/state` | Recording State |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/virtual-camera/session/action` | Action |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/virtual-camera/session/close` | Close |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/virtual-camera/session/create` | Create |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/virtual-camera/session/lease` | Lease |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/virtual-camera/session/negotiate` | Negotiate |

<a id="tag-47"></a>

### 47. DirectorGuestController（4 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/virtual-camera/session/join` | Join |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/virtual-camera/session/state` | State |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/studio/director/virtual-camera/session/ticket` | Ticket |
| `GET` | `/apis/right-hand.tolim.cn/v1/user/studio/director/virtual-camera/ws` | Upgrade Required |

<a id="tag-48"></a>

### 48. Discover content management（6 个接口）

> Manages discovery content placement and independent submission review; does not participate in project workflow review

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/discovery/add` | Adds and publishes discovery content |
| `POST` | `/apis/right-hand.tolim.cn/v1/discovery/detail` | Query discovery content details |
| `POST` | `/apis/right-hand.tolim.cn/v1/discovery/edit` | Edit discovery content |
| `POST` | `/apis/right-hand.tolim.cn/v1/discovery/list` | Paginated query of discovery content |
| `POST` | `/apis/right-hand.tolim.cn/v1/discovery/remove` | Deletes discovery content |
| `POST` | `/apis/right-hand.tolim.cn/v1/discovery/review` | Review or restore discovery content |

**补充说明**

- **POST** `/apis/right-hand.tolim.cn/v1/discovery/add`：Admins can add images or videos; videos must have a cover, and images reuse the cover field
- **POST** `/apis/right-hand.tolim.cn/v1/discovery/detail`：Returns management fields, reserved prompts, and separate moderation operation records in reverse chronological order; admin only
- **POST** `/apis/right-hand.tolim.cn/v1/discovery/edit`：Admin edits take effect immediately and are recorded in the operation log without changing the current review status
- **POST** `/apis/right-hand.tolim.cn/v1/discovery/list`：Filters by name, media type, source, and moderation status; the list does not return prompts
- **POST** `/apis/right-hand.tolim.cn/v1/discovery/remove`：Soft-deletes and immediately stops public display, while writing an operation record
- **POST** `/apis/right-hand.tolim.cn/v1/discovery/review`：Supports approve, reject, and revoke; reject and revoke reasons are required; admin-created content can be re-published after revocation

<a id="tag-49"></a>

### 49. End-user discovery submissions（5 个接口）

> Endpoints for user video submissions, status queries, resubmission, and deletion

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/discovery/delete` | Deletes my Discover submission |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/discovery/my/detail` | Queries details of my Discover submission |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/discovery/my/page` | Retrieves my Discover submissions with pagination |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/discovery/resubmit` | Resubmits a Discover video |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/discovery/submit` | Submits a Discover video |

**补充说明**

- **POST** `/apis/right-hand.tolim.cn/v1/user/discovery/delete`：Deletes the caller's submission; public content immediately stops being displayed
- **POST** `/apis/right-hand.tolim.cn/v1/user/discovery/my/detail`：Returns the moderation status, latest reason, and time; does not return management-reserved prompts
- **POST** `/apis/right-hand.tolim.cn/v1/user/discovery/my/page`：Returns only the current user's submissions; does not expose backend reviewer accounts
- **POST** `/apis/right-hand.tolim.cn/v1/user/discovery/resubmit`：Only the user's own videos that were rejected or revoked can be resubmitted and returned to pending review
- **POST** `/apis/right-hand.tolim.cn/v1/user/discovery/submit`：Video only, and a cover is required; after submission, enters a separate pending review state

<a id="tag-50"></a>

### 50. End-user personal reference assets（7 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/custom/create` | Create |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/custom/delete` | Delete |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/custom/detail` | Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/custom/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/custom/page` | Paginates a merged query of personal and official assets |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/custom/type/list` | Type List |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/custom/update` | Update |

**补充说明**

- **POST** `/apis/right-hand.tolim.cn/v1/user/asset/custom/page`：When signed out, returns only official assets; when signed in, returns personal assets, official recommendations, and official non-recommended items in that order; supports filtering by style category

<a id="tag-51"></a>

### 51. EnumDictController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/dict/enum/list` | Enum List |

<a id="tag-52"></a>

### 52. EpisodeExportController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/episode/export` | Export |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/episode/export/cancel` | Stops video export |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/episode/export/download` | Download |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/episode/export/segments` | Segments |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/episode/export/segments/zip` | Segments Zip |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/episode/export/status` | Status |

<a id="tag-53"></a>

### 53. EpisodeTimelineController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/episode/timeline/get` | Get |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/episode/timeline/save` | Save |

<a id="tag-54"></a>

### 54. FaqController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/faq/detail` | Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/faq/list` | List |

<a id="tag-55"></a>

### 55. General generation（10 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/generation/image` | General image generation |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/generation/image/quote` | General image generation quote |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/generation/sessions/list` | List the caller's general generation sessions |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/generation/sessions/messages` | General generation session history |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/generation/task/status` | General generation task status |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/generation/text` | General text generation / General text streaming generation |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/generation/text/cancel` | Cancels the current user's text generation task |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/generation/text/quote` | General text generation quote |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/generation/video` | General video generation |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/generation/video/quote` | General video generation quote |

**补充说明**

- **POST** `/apis/right-hand.tolim.cn/v1/user/generation/image`：Creates a unified image media task and optionally associates it with a canvas node; reference assets are authorized in bulk by workspace resource ID while preserving request order.
- **POST** `/apis/right-hand.tolim.cn/v1/user/generation/image/quote`：Returns a read-only quote using the same model, capabilities, business bindings, and image editing parameters as a formal submission, without creating a task or occupying canvas nodes.
- **POST** `/apis/right-hand.tolim.cn/v1/user/generation/sessions/messages`：Reads the current user's general generation session by message sequence cursor; content blocks are loaded in batches and kept in order.
- **POST** `/apis/right-hand.tolim.cn/v1/user/generation/task/status`：Returns only the current signed-in user's own unified media tasks.
- **POST** `/apis/right-hand.tolim.cn/v1/user/generation/text`：Non-streaming creation of a unified text media task that returns task status; optionally links a canvas node; multimodal content accepts only authorized resource IDs. Optionally associates with a canvas node; SSE returns prepared, delta, reasoning_delta, done, detached, or failed events.
- **POST** `/apis/right-hand.tolim.cn/v1/user/generation/text/cancel`：Accepted OpenAI asynchronous tasks have their terminal state confirmed by the provider; billing settles through the media task.
- **POST** `/apis/right-hand.tolim.cn/v1/user/generation/text/quote`：Performs read-only resolution of existing sessions, canvas text references, and registered assets from the formal text request; does not create sessions, tasks, or canvas leases.
- **POST** `/apis/right-hand.tolim.cn/v1/user/generation/video`：Creates a unified video media task and optionally links a canvas node; the first frame, last frame, and reference assets are ultimately validated by the model capability contract.
- **POST** `/apis/right-hand.tolim.cn/v1/user/generation/video/quote`：Performs read-only resolution of model capabilities and registered assets from the formal video request; does not create sessions, tasks, or canvas leases.

<a id="tag-56"></a>

### 56. GenericRuntimeController（9 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/catalog/groups` | Groups |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/catalog/members` | Members |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/catalog/models` | Models |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/input/respond` | Respond |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/invoke` | Invoke |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/run/cancel` | Cancel |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/run/detail` | Run |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/run/history` | History |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/test-grant/create` | Test Grant |

<a id="tag-57"></a>

### 57. GenRecordController（4 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/record/delete` | Delete |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/record/detail` | Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/record/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/record/list-by-storyboard` | List By Storyboard |

<a id="tag-58"></a>

### 58. HomeBannerController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/home/banner/list` | List |

<a id="tag-59"></a>

### 59. ImageDetectionConfigController（3 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/config/image-detection/config` | Get Config |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/image-detection/config` | Save Config |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/image-detection/test` | Test |

<a id="tag-60"></a>

### 60. ImageModerationConfigController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/config/imgmoderation/config` | Get Config |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/imgmoderation/config` | Save Config |

<a id="tag-61"></a>

### 61. ImageModerationTestController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/imgmoderation/test` | Test Image Moderation |

<a id="tag-62"></a>

### 62. ImsCallbackController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/media/callback/ims` | On Callback |

<a id="tag-63"></a>

### 63. Kling task callback（1 个接口）

> Receives Kling task status notifications and verifies their signatures

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/media/callback/kling` | Receives Kling callbacks |

**补充说明**

- **POST** `/apis/right-hand.tolim.cn/v1/media/callback/kling`：Verifies the signature using the raw request body and idempotently finalizes the task status

<a id="tag-64"></a>

### 64. LegacyRuntimeAgentAdminController（19 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-plan-agent/create` | Create |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-plan-agent/detail` | Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-plan-agent/draft/detail` | Draft |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-plan-agent/draft/publish` | Publish |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-plan-agent/draft/save` | Save Draft |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-plan-agent/draft/try-run` | Try Draft |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-plan-agent/draft/validate` | Validate |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-plan-agent/identity/edit` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-plan-agent/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-plan-agent/model/options` | Model Options |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-plan-agent/remove` | Remove |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-plan-agent/run/detail` | Run |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-plan-agent/run/list` | Runs |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-plan-agent/skill/options` | Skill Options |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-plan-agent/status` | Status |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-plan-agent/tool/options` | Tool Options |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-plan-agent/version/activate` | Activate |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-plan-agent/version/detail` | Version |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-plan-agent/version/list` | Versions |

<a id="tag-65"></a>

### 65. LocalStorageRootController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/config/local-storage` | Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/local-storage` | Save |

<a id="tag-66"></a>

### 66. MediaTaskAnomalyController（9 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/media/task/anomaly/config` | Config |
| `PUT` | `/apis/right-hand.tolim.cn/v1/system/media/task/anomaly/config` | Config |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/media/task/anomaly/list` | List |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/media/task/anomaly/summary` | Summary |
| `POST` | `/apis/right-hand.tolim.cn/v1/system/media/task/anomaly/task/{taskId}/recheck` | Recheck Task |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/media/task/anomaly/{id}` | Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/system/media/task/anomaly/{id}/confirm-failure` | Fail |
| `POST` | `/apis/right-hand.tolim.cn/v1/system/media/task/anomaly/{id}/continue-wait` | Wait More |
| `POST` | `/apis/right-hand.tolim.cn/v1/system/media/task/anomaly/{id}/recheck` | Recheck |

<a id="tag-67"></a>

### 67. MinimaxH3CallbackController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/media/callback/minimax-h3` | On Callback |

<a id="tag-68"></a>

### 68. MinimaxMusicController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/music/generate` | Generate |

<a id="tag-69"></a>

### 69. ModelQueueMonitorController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/modelmonitor/route-health` | Route Health |
| `GET` | `/apis/right-hand.tolim.cn/v1/modelmonitor/snapshot` | Snapshot |

<a id="tag-70"></a>

### 70. ModelRequestLogController（4 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/model-request-log` | List |
| `GET` | `/apis/right-hand.tolim.cn/v1/model-request-log/settings` | Settings |
| `PUT` | `/apis/right-hand.tolim.cn/v1/model-request-log/settings` | Save |
| `GET` | `/apis/right-hand.tolim.cn/v1/model-request-log/{id}` | Detail |

<a id="tag-71"></a>

### 71. MpsCallbackController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/media/callback/mps` | On Mps Callback |

<a id="tag-72"></a>

### 72. MpsConfigController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/config/mps/config` | Get Config |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/mps/config` | Save Config |

<a id="tag-73"></a>

### 73. NewApiController（5 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/newapi/{providerId}/account` | Account |
| `POST` | `/apis/right-hand.tolim.cn/v1/newapi/{providerId}/bind-token` | Bind |
| `GET` | `/apis/right-hand.tolim.cn/v1/newapi/{providerId}/catalog` | Catalog |
| `POST` | `/apis/right-hand.tolim.cn/v1/newapi/{providerId}/create-token` | Create |
| `GET` | `/apis/right-hand.tolim.cn/v1/newapi/{providerId}/tokens` | Tokens |

<a id="tag-74"></a>

### 74. NginxManagementController（4 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/config/upgrade/nginx` | Reads the managed Nginx configuration |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/upgrade/nginx/apply` | Applies and gracefully reloads Nginx |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/upgrade/nginx/rollback` | Restore the previous Nginx configuration |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/upgrade/nginx/validate` | Validates the candidate Nginx configuration |

**补充说明**

- **GET** `/apis/right-hand.tolim.cn/v1/config/upgrade/nginx`：Returns the configuration snapshot, revision summary, and current configuration preview, without returning credentials.
- **POST** `/apis/right-hand.tolim.cn/v1/config/upgrade/nginx/apply`：Validates the revision digest, backs up, then writes the managed configuration; automatically restores on failure without restarting the application.
- **POST** `/apis/right-hand.tolim.cn/v1/config/upgrade/nginx/rollback`：Restores only Nginx fields and does not roll back database or other deployment configuration; returns the task ID.
- **POST** `/apis/right-hand.tolim.cn/v1/config/upgrade/nginx/validate`：Only generates and validates a temporary configuration without changing the active configuration; returns a task ID.

<a id="tag-75"></a>

### 75. NoticeController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/notice/detail` | Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/notice/list` | List |

<a id="tag-76"></a>

### 76. NotificationAdminController（7 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/notification/cancel-schedule` | Cancel scheduled publishing |
| `POST` | `/apis/right-hand.tolim.cn/v1/notification/detail` | Queries details of an in-app system notification |
| `POST` | `/apis/right-hand.tolim.cn/v1/notification/list` | Paginated query of in-app system notifications |
| `POST` | `/apis/right-hand.tolim.cn/v1/notification/publish` | Publishes or schedules an in-app system notification |
| `POST` | `/apis/right-hand.tolim.cn/v1/notification/recipients` | Lists notification recipients with pagination |
| `POST` | `/apis/right-hand.tolim.cn/v1/notification/save` | Save in-app system notification draft |
| `POST` | `/apis/right-hand.tolim.cn/v1/notification/withdraw` | Withdraws a published notification |

**补充说明**

- **POST** `/apis/right-hand.tolim.cn/v1/notification/cancel-schedule`：Restores a scheduled notification to an editable draft
- **POST** `/apis/right-hand.tolim.cn/v1/notification/detail`：Returns the body, optimistic lock version, and fixed recipients
- **POST** `/apis/right-hand.tolim.cn/v1/notification/list`：Queries draft, scheduled, published, and withdrawn notifications by status and keyword
- **POST** `/apis/right-hand.tolim.cn/v1/notification/publish`：A future scheduledTime enters scheduled state; otherwise publishes immediately
- **POST** `/apis/right-hand.tolim.cn/v1/notification/recipients`：Queries real consumer accounts; disabled accounts are display-only and cannot publish
- **POST** `/apis/right-hand.tolim.cn/v1/notification/save`：Create a draft or edit it by expectedVersion and validate actual consumer recipients
- **POST** `/apis/right-hand.tolim.cn/v1/notification/withdraw`：After withdrawal, it is immediately hidden from end users and the global visibility revision is advanced

<a id="tag-77"></a>

### 77. OfficialAudioAdminController（4 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/officialAudio/contracts` | Contracts |
| `POST` | `/apis/right-hand.tolim.cn/v1/officialAudio/generate` | Generate |
| `POST` | `/apis/right-hand.tolim.cn/v1/officialAudio/task/status` | Status |
| `GET` | `/apis/right-hand.tolim.cn/v1/officialAudio/template` | Template |

<a id="tag-78"></a>

### 78. OfficialAudioController（5 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/audio/generate` | Generate |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/audio/quote` | Quote |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/audio/storyboard/soundtrack/generate` | Generate Storyboard Soundtrack |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/audio/storyboard/soundtrack/quote` | Quote Storyboard Soundtrack |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/audio/task/status` | Status |

<a id="tag-79"></a>

### 79. OfficialPromptController（3 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/prompt/official/category/list` | Category List |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/prompt/official/item/detail` | Item Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/prompt/official/item/list` | Item List |

<a id="tag-80"></a>

### 80. OfficialRelayController（7 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/official-relay/{id}/catalog` | Catalog |
| `PUT` | `/apis/right-hand.tolim.cn/v1/official-relay/{id}/connection` | Connection |
| `PUT` | `/apis/right-hand.tolim.cn/v1/official-relay/{id}/credential` | Credential |
| `PUT` | `/apis/right-hand.tolim.cn/v1/official-relay/{id}/display` | Display |
| `PUT` | `/apis/right-hand.tolim.cn/v1/official-relay/{id}/selection` | Selection |
| `POST` | `/apis/right-hand.tolim.cn/v1/official-relay/{id}/sync` | Sync |
| `GET` | `/apis/right-hand.tolim.cn/v1/official-relay/{id}/usage` | Usage |

<a id="tag-81"></a>

### 81. OssUploadController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/oss/upload` | Upload |

<a id="tag-82"></a>

### 82. PrevizDocumentController（5 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/document/current` | Current |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/document/history` | History |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/document/read` | Read |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/document/restore` | Restore |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/document/save` | Save |

<a id="tag-83"></a>

### 83. PrevizMembershipController（5 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/project/lifecycle` | Lifecycle |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/project/member/change` | Change |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/project/members` | Members |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/project/page` | Page |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/project/trash/page` | Trash |

<a id="tag-84"></a>

### 84. PrevizProjectAssetController（5 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/asset/read-chunk` | Read |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/asset/upload/begin` | Begin |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/asset/upload/cancel` | Cancel |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/asset/upload/chunk` | Chunk |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/asset/upload/complete` | Complete |

<a id="tag-85"></a>

### 85. PrevizSceneEditController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/scene-edit/receipt` | Receipt |

<a id="tag-86"></a>

### 86. Project copy management（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/project-copy/label` | Modify tags of a copied project |
| `POST` | `/apis/right-hand.tolim.cn/v1/project-copy/snapshot/rebuild` | Rebuilds the publish snapshot |

**补充说明**

- **POST** `/apis/right-hand.tolim.cn/v1/project-copy/label`：Can be set only on projects with a copy source; an empty value restores the default label
- **POST** `/apis/right-hand.tolim.cn/v1/project-copy/snapshot/rebuild`：Generates a new revision only when the reviewed content of the published project has not changed; identical content is not regenerated

<a id="tag-87"></a>

### 87. Project publishing workflow（2 个接口）

> Reads an immutable workflow snapshot that has been approved and made public by its author

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/public/project/preview` | Preview the project publishing flow |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/project/copy` | Copies a film project |

**补充说明**

- **POST** `/apis/right-hand.tolim.cn/v1/public/project/preview`：Returns readable nodes and connections from the currently approved version; subsequent author edits to the draft do not change this response
- **POST** `/apis/right-hand.tolim.cn/v1/user/project/copy`：Copies only the workflow and preview timeline, not the final video; requestId is used for safe retries and deduplication

<a id="tag-88"></a>

### 88. ProjectGenConfigController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/project/gen-config/get` | Get |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/project/gen-config/save` | Save |

<a id="tag-89"></a>

### 89. Provider balance monitoring（21 个接口）

> Provider balance checks, simulated balances, reminder recipients, and alert event management

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/provider-balance/balance-rules` | Balance Rules |
| `POST` | `/apis/right-hand.tolim.cn/v1/provider-balance/balance-rules` | Add Balance Rule |
| `PUT` | `/apis/right-hand.tolim.cn/v1/provider-balance/balance-rules` | Edit Balance Rule |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/provider-balance/balance-rules/{ids}` | Remove Balance Rules |
| `POST` | `/apis/right-hand.tolim.cn/v1/provider-balance/balance-rules/{id}/toggle` | Toggle Balance Rule |
| `GET` | `/apis/right-hand.tolim.cn/v1/provider-balance/channels` | Channels |
| `GET` | `/apis/right-hand.tolim.cn/v1/provider-balance/deliveries` | Deliveries |
| `GET` | `/apis/right-hand.tolim.cn/v1/provider-balance/incidents` | Incidents |
| `POST` | `/apis/right-hand.tolim.cn/v1/provider-balance/incidents/{incidentId}/acknowledge` | Acknowledge |
| `GET` | `/apis/right-hand.tolim.cn/v1/provider-balance/overview` | Overview |
| `GET` | `/apis/right-hand.tolim.cn/v1/provider-balance/providers` | Providers |
| `PUT` | `/apis/right-hand.tolim.cn/v1/provider-balance/providers/{providerId}` | Save Provider |
| `POST` | `/apis/right-hand.tolim.cn/v1/provider-balance/providers/{providerId}/check` | Immediately checks the selected provider |
| `PUT` | `/apis/right-hand.tolim.cn/v1/provider-balance/providers/{providerId}/notifications` | Set Provider Notifications |
| `PUT` | `/apis/right-hand.tolim.cn/v1/provider-balance/providers/{providerId}/resume-official` | Resume Official |
| `GET` | `/apis/right-hand.tolim.cn/v1/provider-balance/recipients` | Recipients |
| `POST` | `/apis/right-hand.tolim.cn/v1/provider-balance/recipients` | Add Recipient |
| `PUT` | `/apis/right-hand.tolim.cn/v1/provider-balance/recipients` | Edit Recipient |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/provider-balance/recipients/{ids}` | Remove Recipients |
| `POST` | `/apis/right-hand.tolim.cn/v1/provider-balance/recipients/{recipientId}/test` | Test Recipient |
| `PUT` | `/apis/right-hand.tolim.cn/v1/provider-balance/settings` | Save Settings |

<a id="tag-90"></a>

### 90. Provider upstream operations（3 个接口）

> Queries balance and upstream tasks according to provider capabilities

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/provider/{providerId}/operations/balance` | Queries upstream balance |
| `GET` | `/apis/right-hand.tolim.cn/v1/provider/{providerId}/operations/capabilities` | Queries upstream operations capabilities |
| `POST` | `/apis/right-hand.tolim.cn/v1/provider/{providerId}/operations/tasks` | Query upstream tasks |

**补充说明**

- **GET** `/apis/right-hand.tolim.cn/v1/provider/{providerId}/operations/balance`：Queries provider resource package balances within a time range
- **GET** `/apis/right-hand.tolim.cn/v1/provider/{providerId}/operations/capabilities`：Returns the balance and task query capabilities declared by the current provider
- **POST** `/apis/right-hand.tolim.cn/v1/provider/{providerId}/operations/tasks`：Queries provider tasks filtered by exact task number or cursor

<a id="tag-91"></a>

### 91. Public Discover content（2 个接口）

> Discover masonry feed and detail endpoints that do not require login

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/public/discovery/detail` | Queries public discovery content details |
| `POST` | `/apis/right-hand.tolim.cn/v1/public/discovery/page` | Paginates publicly discoverable content |

**补充说明**

- **POST** `/apis/right-hand.tolim.cn/v1/public/discovery/detail`：Does not return user IDs, moderation reasons, reviewers, or reserved prompts
- **POST** `/apis/right-hand.tolim.cn/v1/public/discovery/page`：No login required; returns approved and enabled public content regardless of publication source; pagination fields are at the top level of the response

<a id="tag-92"></a>

### 92. PublicProjectController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/public/project/detail` | Get Public Project Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/public/project/video` | List Public Video |

<a id="tag-93"></a>

### 93. ReferenceAudioController（5 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/reference-audio/delete` | Delete |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/reference-audio/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/reference-audio/rename` | Rename |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/reference-audio/upload` | Upload |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/reference-audio/upload-file` | Upload File |

<a id="tag-94"></a>

### 94. RightHandAgentController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/agent` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/agent` | Edit |
| `GET` | `/apis/right-hand.tolim.cn/v1/agent/list` | List |
| `GET` | `/apis/right-hand.tolim.cn/v1/agent/listByBizCategory` | List By Biz Category |
| `GET` | `/apis/right-hand.tolim.cn/v1/agent/{id}` | Get Info |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/agent/{id}` | Remove |

<a id="tag-95"></a>

### 95. RightHandAiModelController（17 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/model` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/model` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/model/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/model/heart-routes` | Query Heart gateway model routes |
| `GET` | `/apis/right-hand.tolim.cn/v1/model/list` | List |
| `GET` | `/apis/right-hand.tolim.cn/v1/model/listByFunc` | List By Func |
| `GET` | `/apis/right-hand.tolim.cn/v1/model/management-page` | Management Page |
| `GET` | `/apis/right-hand.tolim.cn/v1/model/management-pools` | Management Pools |
| `POST` | `/apis/right-hand.tolim.cn/v1/model/pool-bindings/bind` | Batch bind model pools |
| `POST` | `/apis/right-hand.tolim.cn/v1/model/pool-bindings/query` | Queries model pool binding relationships |
| `POST` | `/apis/right-hand.tolim.cn/v1/model/pool-bindings/removal-preview` | Previews business references to the model being removed |
| `POST` | `/apis/right-hand.tolim.cn/v1/model/pool-bindings/unbind` | Removes models from a model pool in bulk |
| `GET` | `/apis/right-hand.tolim.cn/v1/model/realModelOverview` | Real Model Overview |
| `POST` | `/apis/right-hand.tolim.cn/v1/model/references` | Paginates model or capability bindings that prevent deletion |
| `POST` | `/apis/right-hand.tolim.cn/v1/model/sku-coverage` | Checks model capabilities and SKU coverage |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/model/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/model/{id}` | Get Info |

**补充说明**

- **GET** `/apis/right-hand.tolim.cn/v1/model/heart-routes`：Reads routes from the Heart model registry so model SKUs can select a heartRouteKey; does not modify Heart configuration.
- **POST** `/apis/right-hand.tolim.cn/v1/model/pool-bindings/bind`：Updates ordered model relationships transactionally per model pool; duplicate bindings remain idempotent and do not modify model capabilities, SKU, pricing, or status.
- **POST** `/apis/right-hand.tolim.cn/v1/model/pool-bindings/query`：Returns active models, model pools, and current ordered bindings; queries all models when the model list is empty.
- **POST** `/apis/right-hand.tolim.cn/v1/model/pool-bindings/removal-preview`：Returns agent, matrix, and project reference counts for each business pool in read-only mode, along with available fallback text models retained in the pool; does not invoke models or modify configuration.
- **POST** `/apis/right-hand.tolim.cn/v1/model/pool-bindings/unbind`：Removes relations per model pool in a transaction; repeated removals are idempotent, enabled model pools cannot be emptied, and active references remain protected by unified orchestration validation.
- **POST** `/apis/right-hand.tolim.cn/v1/model/sku-coverage`：Read-only check of bounded billing combinations for the current draft, returning unpriced combinations, condition conflicts, and items pending verification; does not create prices or tasks.

<a id="tag-96"></a>

### 96. RightHandAiModelFuncConfigController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/funcconfig` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/funcconfig` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/funcconfig/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/funcconfig/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/funcconfig/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/funcconfig/{id}` | Get Info |

<a id="tag-97"></a>

### 97. RightHandAiOrchestrationController（4 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/orchestration/agents/{id}/impact` | Preview Agent |
| `POST` | `/apis/right-hand.tolim.cn/v1/orchestration/agents/{id}/retire` | Retire Agent |
| `GET` | `/apis/right-hand.tolim.cn/v1/orchestration/models/{id}/impact` | Preview Model |
| `POST` | `/apis/right-hand.tolim.cn/v1/orchestration/models/{id}/retire` | Retire Model |

<a id="tag-98"></a>

### 98. RightHandAiProviderController（8 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/provider` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/provider` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/provider/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/provider/list` | List |
| `GET` | `/apis/right-hand.tolim.cn/v1/provider/management-summary` | Management Summary |
| `PUT` | `/apis/right-hand.tolim.cn/v1/provider/status` | Update Status |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/provider/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/provider/{id}` | Get Info |

<a id="tag-99"></a>

### 99. RightHandAiVoiceLibraryController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `PUT` | `/apis/right-hand.tolim.cn/v1/voice-library` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/voice-library/add` | Add |
| `POST` | `/apis/right-hand.tolim.cn/v1/voice-library/list` | List |
| `PUT` | `/apis/right-hand.tolim.cn/v1/voice-library/status` | Update Status |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/voice-library/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/voice-library/{id}` | Get Info |

<a id="tag-100"></a>

### 100. RightHandAiVoiceTagController（5 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `PUT` | `/apis/right-hand.tolim.cn/v1/voice-tag` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/voice-tag/add` | Add |
| `POST` | `/apis/right-hand.tolim.cn/v1/voice-tag/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/voice-tag/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/voice-tag/{id}` | Get Info |

<a id="tag-101"></a>

### 101. RightHandAudioAssetController（4 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/audio-asset/export` | Export |
| `POST` | `/apis/right-hand.tolim.cn/v1/audio-asset/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/audio-asset/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/audio-asset/{id}` | Get Info |

<a id="tag-102"></a>

### 102. RightHandAudioRecordController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/audiorecord` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/audiorecord` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/audiorecord/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/audiorecord/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/audiorecord/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/audiorecord/{id}` | Get Info |

<a id="tag-103"></a>

### 103. RightHandAuditController（9 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/audit/episode/audit` | Audit Episode |
| `POST` | `/apis/right-hand.tolim.cn/v1/audit/episode/detail` | Episode Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/audit/episode/list` | Episode List |
| `POST` | `/apis/right-hand.tolim.cn/v1/audit/movie/detail` | Movie Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/audit/movie/list` | Movie List |
| `POST` | `/apis/right-hand.tolim.cn/v1/audit/project/audit` | Audit Project |
| `POST` | `/apis/right-hand.tolim.cn/v1/audit/project/detail` | Project Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/audit/project/list` | Project List |
| `POST` | `/apis/right-hand.tolim.cn/v1/audit/record/list` | Record List |

<a id="tag-104"></a>

### 104. RightHandBalanceLogController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/balancelog` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/balancelog` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/balancelog/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/balancelog/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/balancelog/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/balancelog/{id}` | Get Info |

<a id="tag-105"></a>

### 105. RightHandComicEpisodeController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/comicepisode` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/comicepisode` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/comicepisode/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/comicepisode/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/comicepisode/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/comicepisode/{id}` | Get Info |

<a id="tag-106"></a>

### 106. RightHandComicProjectController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/project` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/project` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/project/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/project/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/project/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/project/{id}` | Get Info |

<a id="tag-107"></a>

### 107. RightHandComicScriptController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/script` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/script` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/script/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/script/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/script/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/script/{id}` | Get Info |

<a id="tag-108"></a>

### 108. RightHandConfigController（7 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/config` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/config/config` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/config/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/config/config/list` | List |
| `GET` | `/apis/right-hand.tolim.cn/v1/config/config/realtime-origins` | Realtime Origins |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/config/config/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/config/config/{id}` | Get Info |

<a id="tag-109"></a>

### 109. RightHandDashboardController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/dashboard/overview` | Overview |

<a id="tag-110"></a>

### 110. RightHandEpisodeEditorController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/pisodeeditor` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/pisodeeditor` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/pisodeeditor/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/pisodeeditor/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/pisodeeditor/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/pisodeeditor/{id}` | Get Info |

<a id="tag-111"></a>

### 111. RightHandErrorLogController（4 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/errorlog/convert` | Convert |
| `GET` | `/apis/right-hand.tolim.cn/v1/errorlog/list` | List |
| `GET` | `/apis/right-hand.tolim.cn/v1/errorlog/{id}` | Get Info |
| `GET` | `/apis/right-hand.tolim.cn/v1/errorlog/{id}/rule-draft` | Get Rule Draft |

<a id="tag-112"></a>

### 112. RightHandExtractTaskController（7 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/extracttask` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/extracttask` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/extracttask/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/extracttask/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/extracttask/reclaim/{taskId}` | Reclaim Task |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/extracttask/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/extracttask/{id}` | Get Info |

<a id="tag-113"></a>

### 113. RightHandFaqController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/faq` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/faq` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/faq/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/faq/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/faq/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/faq/{id}` | Get Info |

<a id="tag-114"></a>

### 114. RightHandGenAgentPoolController（10 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/genagentpool` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/genagentpool` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/genagentpool/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/genagentpool/list` | List |
| `GET` | `/apis/right-hand.tolim.cn/v1/genagentpool/matrix` | Matrix |
| `POST` | `/apis/right-hand.tolim.cn/v1/genagentpool/matrix/delete` | Delete Cell |
| `POST` | `/apis/right-hand.tolim.cn/v1/genagentpool/matrix/save` | Save Cell |
| `GET` | `/apis/right-hand.tolim.cn/v1/genagentpool/options` | Options |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/genagentpool/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/genagentpool/{id}` | Get Info |

<a id="tag-115"></a>

### 115. RightHandGenRecordController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/genrecord` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/genrecord` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/genrecord/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/genrecord/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/genrecord/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/genrecord/{id}` | Get Info |

<a id="tag-116"></a>

### 116. RightHandHomeBannerController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/homebanner` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/homebanner` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/homebanner/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/homebanner/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/homebanner/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/homebanner/{id}` | Get Info |

<a id="tag-117"></a>

### 117. RightHandNoticeController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/notice` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/notice` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/notice/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/notice/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/notice/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/notice/{id}` | Get Info |

<a id="tag-118"></a>

### 118. RightHandPromptLibController（11 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/promptlib` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/promptlib` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/promptlib/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/promptlib/list` | List |
| `GET` | `/apis/right-hand.tolim.cn/v1/promptlib/systemCheckUpdate` | System Check Update |
| `GET` | `/apis/right-hand.tolim.cn/v1/promptlib/systemList` | System List |
| `PUT` | `/apis/right-hand.tolim.cn/v1/promptlib/systemPullUpdate/{remark}` | System Pull Update |
| `PUT` | `/apis/right-hand.tolim.cn/v1/promptlib/systemUpdate` | System Update |
| `GET` | `/apis/right-hand.tolim.cn/v1/promptlib/systemVersions/{remark}` | System Versions |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/promptlib/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/promptlib/{id}` | Get Info |

<a id="tag-119"></a>

### 119. RightHandProviderErrorRuleController（9 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/errorrule` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/errorrule` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/errorrule/cache/rebuild` | Rebuild Cache |
| `GET` | `/apis/right-hand.tolim.cn/v1/errorrule/error-codes` | List Error Codes |
| `GET` | `/apis/right-hand.tolim.cn/v1/errorrule/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/errorrule/test` | Test |
| `POST` | `/apis/right-hand.tolim.cn/v1/errorrule/toggle` | Toggle |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/errorrule/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/errorrule/{id}` | Get Info |

<a id="tag-120"></a>

### 120. RightHandPublishController（9 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/publish/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/publish/offline` | Offline |
| `POST` | `/apis/right-hand.tolim.cn/v1/publish/online` | Online |
| `POST` | `/apis/right-hand.tolim.cn/v1/publish/revoke` | Revoke |
| `POST` | `/apis/right-hand.tolim.cn/v1/publish/user/permission` | User Permission |
| `POST` | `/apis/right-hand.tolim.cn/v1/publish/user/search` | User Search |
| `POST` | `/apis/right-hand.tolim.cn/v1/publish/whitelist/add` | Whitelist Add |
| `POST` | `/apis/right-hand.tolim.cn/v1/publish/whitelist/list` | Whitelist List |
| `POST` | `/apis/right-hand.tolim.cn/v1/publish/whitelist/remove` | Whitelist Remove |

<a id="tag-121"></a>

### 121. RightHandRolePropSceneController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/scenecp` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/scenecp` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/scenecp/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/scenecp/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/scenecp/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/scenecp/{id}` | Get Info |

<a id="tag-122"></a>

### 122. RightHandRolePropSceneFormController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/rolepropsceneform` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/rolepropsceneform` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/rolepropsceneform/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/rolepropsceneform/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/rolepropsceneform/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/rolepropsceneform/{id}` | Get Info |

<a id="tag-123"></a>

### 123. RightHandRoleVoiceBindingController（5 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `PUT` | `/apis/right-hand.tolim.cn/v1/role-voice-binding` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/role-voice-binding/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/role-voice-binding/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/role-voice-binding/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/role-voice-binding/{id}` | Get Info |

<a id="tag-124"></a>

### 124. RightHandStoryboardController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/storyboard` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/storyboard` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/storyboard/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/storyboard/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/storyboard/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/storyboard/{id}` | Get Info |

<a id="tag-125"></a>

### 125. RightHandUserAiConfigController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/diymodelconfig` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/diymodelconfig` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/diymodelconfig/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/diymodelconfig/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/diymodelconfig/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/diymodelconfig/{id}` | Get Info |

<a id="tag-126"></a>

### 126. RightHandUserComicAssetController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/assetuser` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/assetuser` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/assetuser/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/assetuser/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/assetuser/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/assetuser/{id}` | Get Info |

<a id="tag-127"></a>

### 127. RightHandUserProfileController（9 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/extenduserprofile` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/extenduserprofile` | Edit |
| `POST` | `/apis/right-hand.tolim.cn/v1/extenduserprofile/adjustBalance` | Adjust Balance |
| `PUT` | `/apis/right-hand.tolim.cn/v1/extenduserprofile/changeStatus` | Change Status |
| `POST` | `/apis/right-hand.tolim.cn/v1/extenduserprofile/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/extenduserprofile/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/extenduserprofile/user/{userId}` | Delete User |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/extenduserprofile/{ids}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/extenduserprofile/{id}` | Get Info |

<a id="tag-128"></a>

### 128. RoleVoiceBindingController（3 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/rps/voice/bind` | Bind |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/rps/voice/query` | Query |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/rps/voice/unbind` | Unbind |

<a id="tag-129"></a>

### 129. RpsController（15 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/rps/create` | Create |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/rps/delete` | Delete |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/rps/form-image/create` | Form Image Create |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/rps/form-image/delete` | Form Image Delete |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/rps/form-image/list` | Form Image List |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/rps/form-image/scene/split` | Scene Split |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/rps/form-image/update` | Form Image Update |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/rps/form-image/upscale` | Form Image Upscale |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/rps/form/create` | Form Create |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/rps/form/list` | Form List |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/rps/form/unuse` | Unuse Form |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/rps/form/use` | Use Form |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/rps/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/rps/update-form` | Update Form |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/rps/update-main` | Update Main |

<a id="tag-130"></a>

### 130. RuntimeAgentAdminController（22 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/builtin/import` | Import Builtin |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/builtin/skill-dependencies` | Builtin Skill Dependencies |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/builtin/skill-dependencies/prepare` | Prepare Builtin Skill Dependencies |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/create` | Create |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/detail` | Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/draft/detail` | Draft |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/draft/publish` | Publish |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/draft/save` | Save Draft |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/draft/validate` | Validate Draft |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/identity/edit` | Edit Identity |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/model/options` | Model Options |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/module-binding/activate` | Activate Module Binding |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/module-binding/list` | Module Bindings |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/remove` | Remove |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/restore` | Restore |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/skill/options` | Skill Options |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/status` | Status |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/tool/options` | Tool Options |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/version/activate` | Activate |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/version/detail` | Version |
| `POST` | `/apis/right-hand.tolim.cn/v1/runtime-agent/version/list` | Versions |

<a id="tag-131"></a>

### 131. RuntimeCreatorController（17 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/creator/agent/create` | Create Agent |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/creator/agent/draft/detail` | Agent Draft |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/creator/agent/draft/publish` | Publish Agent |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/creator/agent/draft/save` | Save Agent Draft |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/creator/agent/draft/validate` | Validate Agent Draft |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/creator/agent/list` | Own Agents |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/creator/agent/status` | Agent Status |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/creator/agent/version/activate` | Activate Agent |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/creator/agent/version/list` | Own Agent Versions |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/creator/skill/draft/detail` | Skill Draft |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/creator/skill/draft/publish` | Publish Skill |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/creator/skill/draft/save` | Save Skill Draft |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/creator/skill/draft/validate` | Validate Skill Draft |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/creator/skill/list` | Own Skills |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/creator/skill/status` | Skill Status |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/creator/skill/version/activate` | Activate Skill |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/creator/skill/version/list` | Own Skill Versions |

<a id="tag-132"></a>

### 132. RuntimeDelegatedController（4 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/delegated/input/respond` | Respond |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/delegated/run/cancel` | Cancel |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/delegated/run/detail` | Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/delegated/run/events` | Events |

<a id="tag-133"></a>

### 133. SceneAssistantAvailabilityController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/scene-assistant/availability` | Availability |

<a id="tag-134"></a>

### 134. SceneAssistantSettingsController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/compute/scene-assistant` | Read |
| `PUT` | `/apis/right-hand.tolim.cn/v1/compute/scene-assistant` | Update |

<a id="tag-135"></a>

### 135. SeoManagementController（11 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/seo/logs` | Logs |
| `GET` | `/apis/right-hand.tolim.cn/v1/seo/overview` | Overview |
| `GET` | `/apis/right-hand.tolim.cn/v1/seo/pages` | Pages |
| `POST` | `/apis/right-hand.tolim.cn/v1/seo/pages` | Add Page |
| `PUT` | `/apis/right-hand.tolim.cn/v1/seo/pages` | Edit Page |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/seo/pages/{pageId}` | Archive Page |
| `POST` | `/apis/right-hand.tolim.cn/v1/seo/scan` | Scan |
| `GET` | `/apis/right-hand.tolim.cn/v1/seo/settings` | Settings |
| `PUT` | `/apis/right-hand.tolim.cn/v1/seo/settings` | Save Settings |
| `POST` | `/apis/right-hand.tolim.cn/v1/seo/submit/baidu` | Submit Baidu |
| `POST` | `/apis/right-hand.tolim.cn/v1/seo/submit/manual-confirm` | Confirm Manual |

<a id="tag-136"></a>

### 136. SeoPublicController（4 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/seo/public/meta` | Meta |
| `GET` | `/apis/right-hand.tolim.cn/v1/seo/public/page` | Public detail documentation |
| `GET` | `/apis/right-hand.tolim.cn/v1/seo/public/robots.txt` | Robots |
| `GET` | `/apis/right-hand.tolim.cn/v1/seo/public/sitemap.xml` | Sitemap |

**补充说明**

- **GET** `/apis/right-hand.tolim.cn/v1/seo/public/page`：The gateway forwards the raw path and generates HTML according to current publication permissions; returns 404 if the resource does not exist or is no longer public.

<a id="tag-137"></a>

### 137. ServerController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/monitor/server` | Get Info |

<a id="tag-138"></a>

### 138. Skill management（27 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/cover/upload` | Uploads a Skill cover to object storage |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/create` | Create a stable Skill identity |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/dependency/labels` | Batch queries version tags of the selected sub-Skills |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/dependency/options` | Paginated query of pinnable child Skills |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/dependency/version/options` | Paginated query of pinnable sub-Skill versions |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/draft/detail` | Queries the current administrator's Skill draft |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/draft/discard` | Discards a Skill draft |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/draft/publish` | Publishes an immutable Skill version |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/draft/save` | Saves a Skill draft |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/draft/try-run` | Try Draft |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/draft/validate` | Validates a Skill draft |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/identity/edit` | Saves the stable Skill identity |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/list` | Paginates Skill summaries |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/model/options` | Queries selectable text models |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/moderation/unpublish` | Withdraws the user's public Skill back to private |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/publication/settings` | Queries the user Skill's public configuration |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/publication/settings/save` | Saves the public configuration of a user Skill |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/remove` | Soft-deletes a Skill |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/restore` | Restores a deleted Skill |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/run/detail` | Queries Skill Run details |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/run/list` | Lists Skill Run audit summaries with pagination |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/runtime-run/detail` | Runtime Run |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/runtime-run/list` | Runtime Runs |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/status` | Enables or disables a Skill |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/version/activate` | Switches the current running Skill version |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/version/detail` | Queries immutable Skill version details |
| `POST` | `/apis/right-hand.tolim.cn/v1/skill/version/list` | Lists immutable Skill versions |

**补充说明**

- **POST** `/apis/right-hand.tolim.cn/v1/skill/create`：skillCode is a 2-64 character snake_case code that starts with a lowercase letter and contains only lowercase letters, digits, and underscores
- **POST** `/apis/right-hand.tolim.cn/v1/skill/draft/detail`：When no draft exists, returns a read-only seed based on the current version; when no current version exists, creates a draft under the stable identity without writing to the database
- **POST** `/apis/right-hand.tolim.cn/v1/skill/draft/discard`：Releases the current active draft so drafting can restart from any historical version
- **POST** `/apis/right-hand.tolim.cn/v1/skill/draft/publish`：Does not switch the current version automatically after publishing, preventing accidental draft operations from affecting runtime
- **POST** `/apis/right-hand.tolim.cn/v1/skill/draft/save`：Saves the draft only; does not change the current running version
- **POST** `/apis/right-hand.tolim.cn/v1/skill/draft/validate`：Read-only validation; does not save or publish
- **POST** `/apis/right-hand.tolim.cn/v1/skill/identity/edit`：Updates only the name, description, icon, and master switch; does not transfer or modify version package contents
- **POST** `/apis/right-hand.tolim.cn/v1/skill/model/options`：Returns the model code, name, Logo, provider, enabled/disabled status, structured capabilities, and pricing; disabled legacy references remain recognizable but cannot be selected for new use
- **POST** `/apis/right-hand.tolim.cn/v1/skill/publication/settings/save`：When disabled, only blocks new publication and republication; does not affect reading existing public Skills
- **POST** `/apis/right-hand.tolim.cn/v1/skill/restore`：After restoration, it remains disabled and must be manually confirmed before being enabled

<a id="tag-139"></a>

### 139. Skill Runtime（8 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/skill/execution/catalog` | List callable Skill Runtime entrypoints |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/skill/execution/input/respond` | Submit a dynamic clarification answer |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/skill/execution/invoke` | Invoke the entry Skill |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/skill/execution/run/cancel` | Cancel a Runtime Run |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/skill/execution/run/detail` | Query a Runtime Run |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/skill/execution/run/events` | Paginated recovery of Runtime events |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/skill/execution/run/events/stream` | Subscribes to the Runtime SSE |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/skill/execution/run/history` | Paginated recovery of Runtime session history |

**补充说明**

- **POST** `/apis/right-hand.tolim.cn/v1/user/skill/execution/input/respond`：Answers must bind to requestId, context version, and a question structure digest
- **POST** `/apis/right-hand.tolim.cn/v1/user/skill/execution/invoke`：Coalesces in-progress Web/API/CLI calls with the same principal and idempotency key
- **POST** `/apis/right-hand.tolim.cn/v1/user/skill/execution/run/cancel`：Cancels the linked existing media task and reuses its billing finalization
- **POST** `/apis/right-hand.tolim.cn/v1/user/skill/execution/run/detail`：Media status and billing status are derived from the associated right_hand_media_task
- **POST** `/apis/right-hand.tolim.cn/v1/user/skill/execution/run/events`：afterSeq is an exclusive cursor; stage and content deltas resume by seq, while model-exposed creative reasoning is streamed in real time only
- **POST** `/apis/right-hand.tolim.cn/v1/user/skill/execution/run/events/stream`：Replays persisted events after afterSeq first, then pushes content, stage, and terminal state in real time; creative reasoning deltas are not persisted
- **POST** `/apis/right-hand.tolim.cn/v1/user/skill/execution/run/history`：Returns historical Runs only within the scope of the current user, project, series, and Skill

<a id="tag-140"></a>

### 140. Standalone 3D project（17 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/build/artifact` | Read confirmed build artifacts |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/build/manifest` | Reads the archived build manifest |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/build/native-file` | Downloads an archived Blender project |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/build/preview` | Preview |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/editor/current` | Editor Current |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/editor/read` | Editor Read |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/editor/save` | Editor Save |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/model/catalog` | Read available text models for creating a 3D project |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/model/options` | Reads project text model options |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/preview/result` | Preview Result |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/project/create` | Creates an independent 3D project |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/project/detail` | Reads a standalone 3D project |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/reference-image/read` | Reference Image |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/reference-image/save` | Saves a standalone project reference image |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/source/current` | Read the current source code version |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/source/read` | Reads the pinned source code version |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/previz/source/save` | Save source code version |

**补充说明**

- **POST** `/apis/right-hand.tolim.cn/v1/user/previz/build/artifact`：Verifies project permissions, the original task receipt, and the file fingerprint; does not accept server paths supplied by the model
- **POST** `/apis/right-hand.tolim.cn/v1/user/previz/build/manifest`：Returns only metadata for successful steps accessible to the current project, without reading large file contents
- **POST** `/apis/right-hand.tolim.cn/v1/user/previz/build/native-file`：Verifies project permission, successful steps, file size, and original archive fingerprint, then streams the native project
- **POST** `/apis/right-hand.tolim.cn/v1/user/previz/model/catalog`：Reuses model readiness validation for the fixed Agent version; read-only, does not create projects or invoke models
- **POST** `/apis/right-hand.tolim.cn/v1/user/previz/model/options`：Reuses validation of the current space's fixed Agent version and model protocol; does not return provider credentials
- **POST** `/apis/right-hand.tolim.cn/v1/user/previz/project/create`：The current signed-in user is the owner; does not create a free-form canvas workspace
- **POST** `/apis/right-hand.tolim.cn/v1/user/previz/project/detail`：Validates current project member permission, then returns project metadata
- **POST** `/apis/right-hand.tolim.cn/v1/user/previz/reference-image/save`：Saves an immutable image after validating project permissions and image content; returns the content fingerprint, not the disk path
- **POST** `/apis/right-hand.tolim.cn/v1/user/previz/source/current`：Validates project permission; sourceVersionId is null when source code has not been saved yet
- **POST** `/apis/right-hand.tolim.cn/v1/user/previz/source/read`：Validates project permission and content fingerprint, then returns the text file without returning the server path
- **POST** `/apis/right-hand.tolim.cn/v1/user/previz/source/save`：Uses the expected version for concurrency validation; writes UTF-8 source code to private disk storage without storing file contents in the database

<a id="tag-141"></a>

### 141. StorageConfigController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/config/storage/config` | Get Config |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/storage/config` | Save Config |

<a id="tag-142"></a>

### 142. StoryboardGenerationController（30 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/audio/detail` | Get Audio Task Detail |
| `GET` | `/apis/right-hand.tolim.cn/v1/user/storyboard/audio/{taskId}` | Get Audio Task |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/generate/audio` | Generate Audio |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/generate/audio/batch` | Batch Generate Audio |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/generate/edit-image` | Generate Storyboard Edit Image |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/generate/image` | Generate Storyboard Image |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/generate/image-prompt` | Batch Generate Image Prompt |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/generate/image-with-prompt` | Batch Generate Image With Prompt |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/generate/media` | Generate Media |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/generate/multi-view-grid-image` | Generate Storyboard Multi View Grid Image |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/generate/script` | Batch Generate Script |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/generate/upscale` | Upscale Storyboard Image |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/generate/video` | Generate Storyboard Video |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/generate/video-prompt` | Batch Generate Video Prompt |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/generate/video-prompt-grid` | Batch Generate Video Prompt Grid |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/generate/video-prompt-image` | Batch Generate Video Prompt Image |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/generate/video-with-prompt` | Batch Generate Video With Prompt |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/generate/video/edge` | Generate Storyboard Video From Edge |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/generate/video/grid` | Generate Storyboard Video From Grid |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/generate/video/image` | Generate Storyboard Video From Image |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/image-prompt/resolve` | Resolve Image Prompt References |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/lipSync` | Lip Sync |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/lipSync/batch` | Batch Lip Sync |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/save/video-prompt` | Save Manual Video Prompt |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/setFinal` | Set Final Selection |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/setFinalImage` | Set Final Image |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/setFinalVideo` | Set Final Video |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/unSetFinalImage` | Unset Final Image |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/unSetFinalVideo` | Unset Final Video |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/upload` | Upload Storyboard Image |

<a id="tag-143"></a>

### 143. StoryboardWorkbenchController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/create` | Create |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/delete` | Delete |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/detail` | Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/sort` | Sort |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/storyboard/update` | Update |

<a id="tag-144"></a>

### 144. SysConfigController（8 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/system/config` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/system/config` | Edit |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/config/configKey/{configKey}` | Get Config Key |
| `POST` | `/apis/right-hand.tolim.cn/v1/system/config/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/config/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/system/config/refreshCache` | Refresh Cache |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/system/config/{configIds}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/config/{configId}` | Get Info |

<a id="tag-145"></a>

### 145. SysIndexController（8 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1` | Index |
| `POST` | `/apis/right-hand.tolim.cn/v1` | Index |
| `PUT` | `/apis/right-hand.tolim.cn/v1` | Index |
| `PATCH` | `/apis/right-hand.tolim.cn/v1` | Index |
| `DELETE` | `/apis/right-hand.tolim.cn/v1` | Index |
| `HEAD` | `/apis/right-hand.tolim.cn/v1` | Index |
| `OPTIONS` | `/apis/right-hand.tolim.cn/v1` | Index |
| `TRACE` | `/apis/right-hand.tolim.cn/v1` | Index |

<a id="tag-146"></a>

### 146. SysLoginController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/getInfo` | Get Info |
| `GET` | `/apis/right-hand.tolim.cn/v1/getRouters` | Get Routers |

<a id="tag-147"></a>

### 147. SysLogininforController（4 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/monitor/logininfor/clean` | Clean |
| `POST` | `/apis/right-hand.tolim.cn/v1/monitor/logininfor/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/monitor/logininfor/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/monitor/logininfor/{infoIds}` | Remove |

<a id="tag-148"></a>

### 148. SysMenuController（7 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/system/menu` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/system/menu` | Edit |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/menu/list` | List |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/menu/roleMenuTreeselect/{roleId}` | Role Menu Treeselect |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/menu/treeselect` | Treeselect |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/menu/{menuId}` | Get Info |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/system/menu/{menuId}` | Remove |

<a id="tag-149"></a>

### 149. SysNoticeController（5 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/system/notice` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/system/notice` | Edit |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/notice/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/system/notice/{noticeIds}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/notice/{noticeId}` | Get Info |

<a id="tag-150"></a>

### 150. SysOperlogController（4 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/monitor/operlog/clean` | Clean |
| `POST` | `/apis/right-hand.tolim.cn/v1/monitor/operlog/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/monitor/operlog/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/monitor/operlog/{operIds}` | Remove |

<a id="tag-151"></a>

### 151. SysRoleController（13 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/system/role` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/system/role` | Edit |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/role/authUser/allocatedList` | Allocated List |
| `PUT` | `/apis/right-hand.tolim.cn/v1/system/role/authUser/cancel` | Cancel Auth User |
| `PUT` | `/apis/right-hand.tolim.cn/v1/system/role/authUser/cancelAll` | Cancel Auth User All |
| `PUT` | `/apis/right-hand.tolim.cn/v1/system/role/authUser/selectAll` | Select Auth User All |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/role/authUser/unallocatedList` | Unallocated List |
| `PUT` | `/apis/right-hand.tolim.cn/v1/system/role/changeStatus` | Change Status |
| `POST` | `/apis/right-hand.tolim.cn/v1/system/role/export` | Export |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/role/list` | List |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/role/optionselect` | Optionselect |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/system/role/{roleIds}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/role/{roleId}` | Get Info |

<a id="tag-152"></a>

### 152. SystemUpgradeController（24 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/config/upgrade/backups` | Version Backups |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/upgrade/backups/settings` | Save Version Backup Settings |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/upgrade/cancel` | Cancel |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/upgrade/check` | Check |
| `GET` | `/apis/right-hand.tolim.cn/v1/config/upgrade/deployment-config` | Deployment Config |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/upgrade/deployment-config/apply` | Apply Deployment Config |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/upgrade/deployment-config/certificate` | Install Https Certificate |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/upgrade/deployment-config/rollback` | Rollback Deployment Config |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/upgrade/deployment-config/test` | Test Deployment Config |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/upgrade/deployment-config/validate` | Validate Deployment Config |
| `GET` | `/apis/right-hand.tolim.cn/v1/config/upgrade/doc-links` | Doc Links |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/upgrade/official-api/apply` | Apply Official Api |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/upgrade/official-api/fetch` | Fetch Official Api |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/upgrade/official-assets/install` | Install Official Assets |
| `GET` | `/apis/right-hand.tolim.cn/v1/config/upgrade/official-assets/status` | Official Assets Status |
| `GET` | `/apis/right-hand.tolim.cn/v1/config/upgrade/official-gateway` | Get Official Gateway |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/upgrade/official-gateway` | Save Official Gateway |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/upgrade/rollback` | Rollback |
| `GET` | `/apis/right-hand.tolim.cn/v1/config/upgrade/source` | Get Source |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/upgrade/source` | Save Source |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/upgrade/start` | Start |
| `GET` | `/apis/right-hand.tolim.cn/v1/config/upgrade/status` | Status |
| `GET` | `/apis/right-hand.tolim.cn/v1/config/upgrade/updater/logs` | Updater Logs |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/upgrade/updater/upgrade` | Upgrade Updater |

<a id="tag-153"></a>

### 153. SysUserController（12 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/user` | Get Info |
| `POST` | `/apis/right-hand.tolim.cn/v1/system/user` | Add |
| `PUT` | `/apis/right-hand.tolim.cn/v1/system/user` | Edit |
| `PUT` | `/apis/right-hand.tolim.cn/v1/system/user/authRole` | Insert Auth Role |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/user/authRole/{userId}` | Auth Role |
| `PUT` | `/apis/right-hand.tolim.cn/v1/system/user/changeStatus` | Change Status |
| `POST` | `/apis/right-hand.tolim.cn/v1/system/user/export` | Export |
| `POST` | `/apis/right-hand.tolim.cn/v1/system/user/importData` | Import Data |
| `POST` | `/apis/right-hand.tolim.cn/v1/system/user/importTemplate` | Import Template |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/user/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/system/user/{userIds}` | Remove |
| `GET` | `/apis/right-hand.tolim.cn/v1/system/user/{userId}` | Get Info |

<a id="tag-154"></a>

### 154. SysUserOnlineController（3 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/monitor/online/list` | List |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/monitor/online/user/{userId}` | Force Logout By User |
| `DELETE` | `/apis/right-hand.tolim.cn/v1/monitor/online/{tokenId}` | Force Logout |

<a id="tag-155"></a>

### 155. TencentAsrConfigController（3 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/config/tencent-asr/config` | Get Config |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/tencent-asr/config` | Save Config |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/tencent-asr/test` | Test |

<a id="tag-156"></a>

### 156. TencentMediaConfigController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/config/tencent-media/cos` | Read |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/tencent-media/cos` | Save |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/tencent-media/cos/check` | Check Cos |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/tencent-media/cos/import-site` | Import Site Cos |
| `GET` | `/apis/right-hand.tolim.cn/v1/config/tencent-media/service/{service}` | Service |
| `POST` | `/apis/right-hand.tolim.cn/v1/config/tencent-media/service/{service}` | Save Service |

<a id="tag-157"></a>

### 157. TokenDance account（6 个接口）

> TokenDance credential authorization and balance management

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/tokendance/providers/{providerId}/balance` | Queries the official TokenDance balance |
| `GET` | `/apis/right-hand.tolim.cn/v1/tokendance/providers/{providerId}/credential` | Queries credential binding status |
| `POST` | `/apis/right-hand.tolim.cn/v1/tokendance/providers/{providerId}/credential/revoke` | Revokes the local active credential |
| `POST` | `/apis/right-hand.tolim.cn/v1/tokendance/providers/{providerId}/oauth/authorizations` | Initiates API Key authorization |
| `POST` | `/apis/right-hand.tolim.cn/v1/tokendance/providers/{providerId}/oauth/authorizations/complete` | Complete API Key authorization |
| `GET` | `/apis/right-hand.tolim.cn/v1/tokendance/providers/{providerId}/oauth/authorizations/{authorizationRef}` | Queries authorization status |

**补充说明**

- **GET** `/apis/right-hand.tolim.cn/v1/tokendance/providers/{providerId}/balance`：Micro-units are converted to RMB only once on the server
- **GET** `/apis/right-hand.tolim.cn/v1/tokendance/providers/{providerId}/credential`：Returns only the version and masked suffix; does not return the full Key
- **POST** `/apis/right-hand.tolim.cn/v1/tokendance/providers/{providerId}/credential/revoke`：After revocation, neither new calls nor historical tasks pinned to that version can resolve the Key again
- **POST** `/apis/right-hand.tolim.cn/v1/tokendance/providers/{providerId}/oauth/authorizations`：Initiates callback or Headless authorization using S256 PKCE
- **POST** `/apis/right-hand.tolim.cn/v1/tokendance/providers/{providerId}/oauth/authorizations/complete`：Exchanges a one-time authorization code from a browser callback or manual copy; the full Key is stored only on the server

<a id="tag-158"></a>

### 158. User onboarding progress（5 个接口）

> Onboarding progress retrieval, reporting, synchronization, reset, and global switch

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/onboarding/progress/dismiss` | Globally disables or restores the onboarding guide |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/onboarding/progress/get` | Gets onboarding progress |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/onboarding/progress/report` | Reports progress for a single Tour |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/onboarding/progress/reset` | Resets onboarding progress |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/onboarding/progress/sync` | Synchronizes progress in bulk |

**补充说明**

- **POST** `/apis/right-hand.tolim.cn/v1/user/onboarding/progress/dismiss`：true = no longer show the onboarding guide automatically, false = restore automatic triggering
- **POST** `/apis/right-hand.tolim.cn/v1/user/onboarding/progress/get`：Returns full Tour progress and the global switch for the current signed-in user; returns an empty list on first visit
- **POST** `/apis/right-hand.tolim.cn/v1/user/onboarding/progress/report`：Repeated calls with the same userId+tourId are treated as an UPSERT; conflicts are merged by clientUpdatedAt
- **POST** `/apis/right-hand.tolim.cn/v1/user/onboarding/progress/reset`：When tourIds is empty, resets all Tours; otherwise, resets only the specified Tours
- **POST** `/apis/right-hand.tolim.cn/v1/user/onboarding/progress/sync`：Merges conflicts item by item and returns the full snapshot

<a id="tag-159"></a>

### 159. UserEpisodeController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/episode/create` | Add |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/episode/delete` | Remove |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/episode/detail` | Get Info |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/episode/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/episode/submit-audit` | Submit Audit |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/episode/update` | Edit |

<a id="tag-160"></a>

### 160. UserNotificationController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/notification/detail` | Query details of the caller's system notification |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/notification/list` | Paginated query of the caller's system notifications |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/notification/read` | Marks a notification of the current user as read |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/notification/read-all` | Mark all of the caller's current notifications as read |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/notification/ticket` | Issue a notification WebSocket ticket |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/notification/unread` | Queries the current user's notification unread status |

**补充说明**

- **POST** `/apis/right-hand.tolim.cn/v1/user/notification/detail`：Returns only the content of published notifications visible to the current account
- **POST** `/apis/right-hand.tolim.cn/v1/user/notification/list`：Provides stable pagination in descending order of publish time and publish sequence, with filtering by read status
- **POST** `/apis/right-hand.tolim.cn/v1/user/notification/read`：Lazily writes on first read; repeated requests remain idempotent
- **POST** `/apis/right-hand.tolim.cn/v1/user/notification/read-all`：Establishes a concurrency-safe watermark using the strict publish sequence, so messages published concurrently are not misread
- **POST** `/apis/right-hand.tolim.cn/v1/user/notification/ticket`：Returns a short-lived single-use ticket; the ticket must be provided via Sec-WebSocket-Protocol and must not be appended to the URL
- **POST** `/apis/right-hand.tolim.cn/v1/user/notification/unread`：Returns unreadCount and stateVersion in a consistent snapshot

<a id="tag-161"></a>

### 161. UserProjectController（8 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/project/create` | Add |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/project/delete` | Remove |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/project/detail` | Get Info |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/project/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/project/publish` | Publish |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/project/submit-audit` | Submit Audit |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/project/unpublish` | Unpublish |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/project/update` | Edit |

<a id="tag-162"></a>

### 162. UserScriptController（8 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/script/autoSave` | Auto Save |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/script/delete` | Remove |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/script/detailByProject` | Get Info By Project |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/script/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/script/save` | Save |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/script/split/confirm` | Split Confirm |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/script/split/preview` | Split Preview |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/script/upload` | Upload |

<a id="tag-163"></a>

### 163. UserSkillPublicationController（3 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/creator/skill/cover/upload` | Upload Cover |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/creator/skill/identity/edit` | Edit Identity |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/runtime/creator/skill/publication/settings` | Publication Settings |

<a id="tag-164"></a>

### 164. UserStyleAnalysisController（3 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/style/analysis/active` | Active |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/style/analysis/status` | Status |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/asset/style/analysis/submit` | Submit |

<a id="tag-165"></a>

### 165. UserTaskController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/task/cancel` | Cancel Task |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/task/cancel-batch` | Cancel Batch |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/task/detail` | Detail |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/task/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/task/resume` | Resume Task |
| `GET` | `/apis/right-hand.tolim.cn/v1/user/task/stream/{taskId}` | Stream Task Progress |

<a id="tag-166"></a>

### 166. ViduCallbackController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/media/callback/vidu` | On Vidu Callback |

<a id="tag-167"></a>

### 167. VoiceLibraryController（2 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/voice-library/list` | List |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/voice-library/tags` | Tags |

<a id="tag-168"></a>

### 168. VoicePreviewController（1 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `POST` | `/apis/right-hand.tolim.cn/v1/user/voice/preview` | Preview |

<a id="tag-169"></a>

### 169. VoiceWorkbenchController（6 个接口）

| 方法 | 路径 | 摘要 |
| --- | --- | --- |
| `GET` | `/apis/right-hand.tolim.cn/v1/voice-workbench/capabilities` | Queries model voice creation capabilities and limits |
| `POST` | `/apis/right-hand.tolim.cn/v1/voice-workbench/create` | Creates a unified voice task after confirming upstream costs |
| `POST` | `/apis/right-hand.tolim.cn/v1/voice-workbench/publish` | Saves the persisted creation result as a draft or publishes it to the voice library |
| `POST` | `/apis/right-hand.tolim.cn/v1/voice-workbench/quote` | Quotes and issues a quote reference bound to the administrator and model configuration |
| `POST` | `/apis/right-hand.tolim.cn/v1/voice-workbench/samples` | Validates and uploads an authorized clone sample |
| `GET` | `/apis/right-hand.tolim.cn/v1/voice-workbench/tasks/{taskId}` | Read-only query of the caller's backend voice tasks; does not trigger upstream polling or rebuilding |
