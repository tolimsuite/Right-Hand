# open-ai-canvas：组件依赖的 Hooks 与支撑模块

> 来源：`open-ai-canvas-main/web/src`（Vite + React 19 + Zustand）
> 规模：24 个 hook、27 个 Zustand store、101 个 API 模块、84 个 services 领域模块、194 个 `lib/canvas` 逻辑模块（含 previs 46 个）。
> 用途：说明 `components/*` 背后的 hook、store、service 与 lib 依赖；组件本身见同目录其他文档。

## 1. Hooks（src/hooks，24）

| 文件 | 作用 |
| --- | --- |
| `hooks/use-account-file-storage-usage.ts` | 账号文件存储用量 |
| `hooks/use-ark-library-reconcile.ts` | 方舟素材库与服务端对账 |
| `hooks/use-audio-sample-rate.ts` | 读取音频采样率 |
| `hooks/use-auth-entry.ts` | 登录入口方式（弹窗/独立页） |
| `hooks/use-cached-resource-url.ts` | 图片资源 URL 缓存与生命周期 |
| `hooks/use-canvas-transfer-access.ts` | 画布导入导出权限（前端仅控制入口） |
| `hooks/use-copy-text.ts` | 复制文本 |
| `hooks/use-count-up.ts` | 数字滚动动画 |
| `hooks/use-creation-sidebar-history.ts` | 创作侧栏历史 |
| `hooks/use-debounced-value.ts` | 防抖值 |
| `hooks/use-dismiss-popup-on-anchor-move.ts` | 锚点移动时收起弹层 |
| `hooks/use-external-asset-sources.ts` | 外部素材源 |
| `hooks/use-focus-mode.ts` | 专注模式 |
| `hooks/use-image-tool-source.ts` | 图片工具源素材 |
| `hooks/use-media-query.ts` | 响应式断点（含旋转/缩放） |
| `hooks/use-popover-anchor-align.ts` | 移动容器内 Popover 对齐 |
| `hooks/use-space-credit-overview.ts` | 空间积分概览 |
| `hooks/use-speech-recognition.ts` | 浏览器语音识别 |
| `hooks/use-task-elapsed.ts` | 任务已用时（共享秒级时钟） |
| `hooks/use-user-protocol-catalog.ts` | 用户可选协议插件目录 |
| `hooks/use-voice-recording.ts` | MediaRecorder 录音 |
| `hooks/use-wallet-balance.ts` | 钱包余额 |
| `hooks/use-workspace-document-title.ts` | 浏览器标签页标题 |
| `hooks/use-workspace-logout.ts` | 工作区退出登录（侧栏/账户菜单共用） |

特点：hook 数量少且偏通用；画布/Agent 的重逻辑不在 hooks，而在 `stores/canvas/*`、`lib/canvas/*`、`services/*`。

## 2. Stores（src/stores，27）

### 2.1 画布状态（`stores/canvas/`，7）

| 文件 | 作用 |
| --- | --- |
| `use-canvas-store.ts` | 画布主 store：节点/连接/视口/选择 |
| `use-canvas-ui-store.ts` | 画布 UI 状态（面板/浮层/工具） |
| `use-canvas-history-store.ts` | 撤销/重做历史 |
| `use-canvas-theme-store.ts` | 画布主题 |
| `use-canvas-transfer-store.ts` | 画布导入导出 |
| `use-canvas-prompt-preferences-store.ts` | 提示词偏好 |
| `use-previs-workbench-store.ts` | 3D 预演工作台 |

### 2.2 全局状态

| 文件 | 作用 |
| --- | --- |
| `use-user-store.ts` | 用户、登录态、功能开关 |
| `use-auth-dialog-store.ts` / `use-auth-settings-store.ts` | 登录弹窗与认证设置 |
| `use-config-store.ts` + `config-model-options.ts` + `config-workflow-fields.ts` | 生成配置、模型选项、工作流字段 |
| `use-model-catalog-store.ts` | 模型目录 |
| `use-plugin-store.ts` | 插件启用状态 |
| `use-global-agent-store.ts` | 全局 Agent 状态 |
| `use-asset-store.ts` | 素材 |
| `use-inspiration-store.ts` | 灵感内容 |
| `use-creation-preferences-store.ts` | 创作偏好 |
| `use-appearance-store.ts` / `use-appearance-preferences-store.ts` | 外观与偏好 |
| `use-theme-store.ts` | 主题 |
| `use-locale-store.ts` | 语言 |
| `use-document-title-store.ts` | 文档标题 |
| `use-local-runtime-store.ts` | 本地运行时 |
| `use-notification-preferences-store.ts` | 通知偏好 |
| `use-sync-progress-store.ts` | 同步进度 |

## 3. Services（src/services，185）

### 3.1 `services/api/`（101）— HTTP/SSE 接口封装

| 域 | 模块 |
| --- | --- |
| 认证与账号 | `auth`、`captcha`、`verification`、`sms`、`wechat`、`profile`、`user-data`、`user-groups`、`membership`、`referral`、`login-logs`、`email` |
| 画布与项目 | `canvas-share`、`canvas-transfer`、`projects`、`resources`、`storage-grants`、`welcome`、`announcements`、`appearance` |
| 任务与生成 | `task-center`、`task-text-stream`、`generation-task` |
| Agent 与技能 | `agent`、`agent-mcp`、`agent-memories`、`agent-memory`、`admin-agent-lessons`、`project-agent-tools`、`skills`、`admin-skills`、`skill-curation`、`tools`、`workbench` |
| 渠道/模型/协议 | `logical-models`、`provider-catalog`、`plugin-catalog`、`plugins`、`request-protocols`、`channel-order`、`channel-transport`、`channel-websites`、`custom-channel-relay`、`model-group-order`、`error-codes`、`runninghub` |
| 图片 | `image`、`image-contracts`、`image-models`、`image-protocols`、`image-response`、`image-streaming`、`image-transport`、`image-validation` |
| 视频 | `video`、`video-contracts`、`video-transport`、`video-response`、`video-validation`、`video-reference-roles`、`video-provider-agnes`、`video-provider-deps`、`video-provider-gemini`、`video-provider-minimax`、`video-provider-newapi`、`video-provider-novita`、`video-provider-openai`、`video-provider-seedance`、`jimeng` |
| 媒体与素材 | `audio`、`eagle`、`pose-library`、`official-assets`、`official-asset-recommendations`、`style-profiles` |
| 短剧/创作/发现 | `drama`、`drama-export`、`drama-settings-presets`、`creation-history`、`creation-runs`、`inspiration-feed`、`discover`、`feedback` |
| 电商 | `ecommerce`、`ecommerce-categories`、`ecommerce-knowledge`、`ecommerce-skills` |
| 外部导入 | `libtv`、`tapnow` |
| 支付 | `payments`、`wallet` |
| 系统/管理 | `admin-storage`、`database-backup`、`system-performance`、`system-update`、`site-traffic`、`request`、`response-interception`、`text-wire` |

### 3.2 `services/` 根级（84）— 运行时长任务与领域服务

| 分组 | 代表模块 |
| --- | --- |
| 画布运行时 | `canvas-realtime`、`canvas-realtime-client`、`canvas-sync-polling`、`canvas-mutation-batches`、`canvas-generation-consumer`、`canvas-edit-leases`、`canvas-missing-resources`、`canvas-asset-repair`、`canvas-transfer(-drawings)`、`canvas-upload-preview`、`canvas-video-preview`、`canvas-image-layer-*`、`canvas-raster-source`、`canvas-audio-playback` |
| Agent | `agent-canvas-sync`、`agent-image-preview`、`cloud-agent-conversations`、`cloud-agent-history`、`cloud-agent-outbox`、`creative-agent-controller`、`creative-agent-recovery`、`approved-tool-execution` |
| 生成链路 | `generation-artifact-sink`、`generation-asset-repository`、`generation-completion-tracker`、`generation-consumer-dedupe`、`generation-consumer-lifecycle`、`generation-task-materializer`、`provider-neutral-generation-effects`、`storyboard-submission` |
| 媒体与本地运行时 | `audio-stem`（含 worker/model/sample-rate）、`depth-runtime`、`lineart-runtime`、`pose-runtime`、`live2d-loader`、`local-runtime(-session)`、`local-media-object-urls`、`resource-blob-cache`、`file-storage`、`image-storage`、`browser-download`、`notification-sound` |
| 创作与短剧 | `creation-canvas-conversation`、`creation-conversation-snapshot`、`creation-conversation-store`、`creation-history-media`、`creation-history-payload`、`creation-history-sync`、`creation-text-task-recovery`、`drama-asset-import`、`drama-canvas`、`drama-cut-media`、`drama-cut-render`、`drama-export`、`drama-prompt-rewrite`、`drama-timeline-studio`、`jimeng-import-media` |
| 其他 | `appearance-bootstrap`、`ark-asset-upload`、`art-critique-execution`、`ecommerce-session`、`external-asset-sources`、`inspiration-catalog`、`plugin-host`、`profile-avatar`、`profile-session`、`project-asset-sync`、`skill-defaults`、`skill-runtime`、`site-traffic`、`tab-attention`、`team-asset-publication`、`user-data-sync(-media)` |

## 4. lib/ — 组件直接调用的领域逻辑

### 4.1 `lib/canvas/`（194，另 previs 46）

| 分组 | 代表模块 |
| --- | --- |
| 视口与渲染 | `canvas-viewport`、`canvas-leafer-viewport`、`canvas-live-viewport`、`canvas-wheel*`、`canvas-selection`、`canvas-spatial-index`、`canvas-node-lod`、`canvas-render-budget` |
| 节点与连线 | `canvas-node-*`、`canvas-connection-*`、`canvas-operation-contract`、`canvas-layout`、`canvas-content`、`canvas-document`、`canvas-node-stack-order` |
| Agent | `agent-canvas-actions`、`agent-canvas-patch`、`agent-canvas-snapshot`、`agent-canvas-undo`、`agent-canvas-focus`、`agent-context-*`、`agent-tool-*`、`cloud-agent-plan`、`cloud-agent-events`、`cloud-agent-follow`、`cloud-agent-media-batch`、`cloud-agent-model-restore` |
| 生成与任务 | `canvas-generation-*`、`canvas-task-*`、`task-ticker`、`image-*`、`video-*`、`canvas-batch-*`、`canvas-media-*` |
| 故事/分镜/短剧 | `canvas-short-drama`、`storyboard-*`、`drama-*`、`chapter-*`、`project-*`、`canvas-project-domain` |
| 工作流 | `canvas-workflow`、`canvas-workflow-builder`、`generation-contract*` |
| 导入 | `libtv-import`、`tapnow-import`、`jimeng-import`、`migrate-canvas-node-model` |
| 预演 | `lib/canvas/previs/`（46 个模块） |

### 4.2 其他 lib

| 模块 | 作用 |
| --- | --- |
| `lib/agent-page-context.ts` | Agent 页面上下文（画布/短剧/工作区目标） |
| `lib/agent-page-controls.ts` | Agent 页面控制（导航、表单、审批） |
| `lib/canvas-theme.ts` | 画布主题 |
| `lib/aceternity-motion.ts` | 动效预设 |
| `lib/skill-access.ts` | 技能访问控制 |
| `lib/i18n` / `lib/user-scope` | 国际化与用户作用域 |
| `lib/canvas/tool-registry` / `node-registry` | 工具栏与节点定义注册表 |

## 5. 组件内嵌的 Context / Provider

| 组件 | 提供内容 |
| --- | --- |
| `components/layout/app-providers.tsx` | 应用全局 Provider 装配（主题、Query、路由、认证） |
| `components/auth/require-auth.tsx` / `require-feature.tsx` / `require-skill-admin.tsx` | 登录/功能/管理员守卫 |
| `components/canvas/canvas-node-graph-context.ts` | 上游节点图上下文（扩展节点读取上游） |
| `components/canvas/canvas-node-action-context.ts` | 节点动作上下文 |
| `components/canvas/canvas-overlay-layer.tsx` | 浮层 Portal 上下文 |
| `components/canvas/previs/previs-viewport-rig.ts` | 预演相机/视口上下文 |
| `components/canvas/live2d-avatar.tsx` + `services/live2d-loader.ts` | Live2D 运行时加载 |

## 6. 依赖关系

```text
components/*（视图）
   ├─ hooks/*（24，通用行为）
   ├─ stores/*（27，Zustand；canvas/ 7 个为画布中枢）
   ├─ services/*（185：api 101 + 领域服务 84）
   ├─ lib/canvas/*（194：视口/节点/Agent/生成/工作流/previs）
   └─ lib/agent-page-*（Agent 页面控制）
```

## 7. 使用与迁移注意

1. **画布状态集中在 `stores/canvas`**：节点、连接、视口、历史、主题、导入导出、提示词偏好、预演工作台共 7 个 store；组件通过 selector 订阅。
2. **Agent 逻辑分三层**：UI 在 `components/canvas/canvas-cloud-agent-*`，会话/事件在 `services/cloud-agent-*`，画布补丁与计划在 `lib/canvas/agent-canvas-*` / `cloud-agent-plan`。
3. **SSE 与任务**：`services/api/task-center`、`task-text-stream`、`services/generation-*`、`lib/canvas/task-ticker` 组成任务链路；组件里的任务面板直接消费。
4. **重资源运行时**：FFmpeg WASM、ONNX、MediaPipe、Demucs、Live2D 都有独立 service（`audio-stem`、`depth-runtime`、`lineart-runtime`、`pose-runtime`、`live2d-loader`），建议按需加载。
5. **hook 目录使用 kebab-case**，与组件 PascalCase 分离；新增 hook 建议沿用。
6. **`lib/canvas` 是最大的纯逻辑层**（194 个模块），迁移时可完全脱离 React 复用；`components/canvas` 中的组件主要是它的渲染壳。
7. **工作流与外部导入**：`lib/canvas/canvas-workflow-builder` + 根级 `workflow-graph-editor` 组件；`libtv-import` / `tapnow-import` 支持导入对应画布格式。
