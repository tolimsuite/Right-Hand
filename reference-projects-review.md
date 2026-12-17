# 三个参考项目功能对照与 Right-Hand 参考价值

> 调研范围：`/Users/byte/Global/Reference` 下的 `Toonflow-app-master`、`aid-studio`、`open-ai-canvas-main`。只读调研，未修改参考项目。

## 0. 对照口径

- Right-Hand 仓库内没有找到独立命名为《功能清单》的文件。本报告以 `AGENTS.md` 的 Project / Current State 与各领域模块 README 为基线，把 Right-Hand 能力整理成 13 个功能域，逐项对照三个参考项目。
- `open-ai-canvas-main/docs/content/docs/overview/features.mdx` 的标题就是《功能清单》（936 行，按功能增量记录），本报告把它作为 open-ai-canvas 的细项来源。若贵方另有一份“功能清单”，可按同一表格重排。
- 三项目均为 MIT 许可。可借鉴思路和交互，代码复用需保留许可与版权声明；后端不能跨技术栈照搬。

## 1. 一句话结论

| 项目 | 定位 | 技术栈 / 形态 | 对 Right-Hand 的参考价值 |
| --- | --- | --- | --- |
| **Toonflow-app-master** | AI 短剧 / 漫剧 / 视频创作平台，突出「剧本 → 3D 白模预演 → 镜头出片 → 剪辑」 | Bun 1.4.5 + TypeScript、Vue 3 / Vite / Vue Flow、Express 5、Drizzle（SQLite 默认，MySQL 8）、Three.js、FFmpeg、Pi Agent SDK；Web / 桌面（Electrobun）/ Android / Server / Docker；22 种语言 | ★★★★：**3D 白模预演（TrumanMap）**、画布 Agent 直接读写、MCP / A2A、插件市场、多端与多语言最有参考价值；独立部署默认无登录鉴权，不可照搬 |
| **aid-studio** | 可自托管的开源 AI 漫剧 / 短剧 / 影视创作工作台，核心是「剧本 → 成片」7 段流水线 | Java 17 / Spring Boot / MyBatis-Plus / MySQL 8 / Redis / Quartz（可选 RocketMQ）+ Next.js 16 / React 19 / @xyflow/react / Three.js + React 管理端；Docker / systemd / 升级器 | ★★★★★：**与 Right-Hand 前端组件血缘最近**（同目录群、同技术栈），7 段创作页、导演台 / 3D 预演、音色、任务并发与模型计费语义最贴近 |
| **open-ai-canvas-main（影策）** | 开源 AI 影视 / 短剧工作台：小说 → 成片流水线 + 无限画布 + 画布 Agent + 自部署运营后台 | Go 1.25 / Gin / GORM、React 19 / Vite / TypeScript、SQLite 或 PostgreSQL 17 + Redis 7.4；Docker Compose + Nginx；纯 Web | ★★★★★：**产品功能面最完整**，短剧状态机、画布字段级 CAS、声明式协议包与锁版、团队空间、用量计费/定价、Agent 审批治理都可作为 Right-Hand 的产品上限参照 |

### 关键发现：aid-studio 与 Right-Hand 前端同源

Right-Hand 现有 `right-hand-web/src/components` 与 `aid-studio/frontend/web/components` 的目录、组件名与技术依赖高度重合：归一化后 Right-Hand 886 个组件名中 513 个在 aid-studio 也有（`studio/composer/emotion|lighting|multi-angle`、`studio/director`、`studio/flow`、`steps/*`、`previz`、`case` 等）。因此 aid-studio 是补 Right-Hand 前端页面/交互的第一参考；但 Right-Hand 的认证、后端 API、数据库与模块边界必须按本仓库规则实现。

## 2. 按 Right-Hand 功能域对照

| 功能域 | Right-Hand 现状 | Toonflow-app-master | aid-studio | open-ai-canvas（影策） |
| --- | --- | --- | --- | --- |
| **无限画布与节点** | 后端已有画布对象、操作历史、revision、fencing；前端 canvas/store/hooks 已迁移，但 `routes: []`、未接 API | Vue Flow 无限画布；9 类内置节点（文/图/视/音、生成、frameAnalysis、trumanMap）；文档视图与 @ 资产；100 步结构撤销；整文件 JSON 持久化 | React Flow；节点工具很丰富（裁剪、打光、分镜构图、截帧、音频裁切/变速、运镜广场）；revision + eventSeq + 对象级锁 | 自由/专业双模；框选、小地图、撤销重做、批量创作表、结构化分镜节点；只读分享、发现广场、含依赖的导入导出、第三方画布导入 |
| **画布同步与协作** | canvas 操作/版本/协作租约/publication state；real-time WS/SSE ticket、outbox、presence、change feed | 无实时协作 / CRDT；本地工作区文件 + 前端单写者 | 对象级 expectedVersion + lockToken / lock_fence；操作对象前后快照；WS ticket + Redis 集群广播；个人严格版本撤销 | 同账号多窗 WS presence（光标、拖拽轮廓）；字段级 CAS + mutationId receipt + 编辑租约 + 客户端 journal 三方合并；**无跨账号协作 / CRDT** |
| **短剧 / 漫剧流水线** | studio works、episodes、7 个 stage document（全局设置→剧本→场景角色→分镜脚本→分镜视频→配音→预览）+ 生成任务 + SSE；完整剧集/分镜内容模型和自动化未实现 | workflow Skill S0–S7 + 49 SOP；剧本分镜 → 角色场景 → 白模预演 → 镜头视频 → 剪辑；生成前确认 | 7 段创作页；分镜 `scenes[].shots[]`；分镜覆盖规划、首尾帧、多视角、连续性、批量配音、ASR 字幕、音画同步、导出；剧本上传 / 自动拆集 | 小说/剧本/分镜三源 → 集 → 镜头 → 剧情段 → 成片；角色/场景/道具 + 造型 + 音色；take 多版本、样片审核、预算/暂停、尾帧续接/并行出片、分步模型/技能、资产包/剪映草稿 |
| **导演台 / 3D 预演** | previz 组件、`right-hand-compute` 的节点/预约/队列/场景助手设置；探测由管理员提交，暂无 worker 探测和完整预演执行链 | **TrumanMap**：64 套景模板、8 万+素材、白模、走位/时间轴、机位、天气/地形/光照；导出 720/1080 视频、镜头表、分镜图、四视图回画布 | 导演台（机位、运镜、轨迹、监视器）；3D 预演台（白模、灯光、动作、时间轴录制）；`tools/scene-worker`（Node + Three + Blender 容器隔离）；虚拟摄影机 WebRTC 信令 | 世界引擎（**内测/待验收**）：3D 场景/灯光/多机位、关键帧/路径动画、25 种运镜、姿态库；beauty/clay/depth/normal/pose 输出 |
| **模型渠道与协议** | 模型目录、能力/协议绑定、渠道/路由/池/库、provider 运营与请求日志；OpenAI-compatible + TokenHub 多协议；`tokenhub-configurable-http` 数据驱动；**只有同步 http-media-generation** | provider 以 TS 声明（rules、durationResolutionMap、voices、首尾帧、多参考）；publicId → route → upstream；本地/第三方/ComfyUI；成本/售价、加密、revision 冻结 | 能力 + 生成模式 + protocol binding 数据表达；4 类 ProviderClient；`ModelProtocolRegistry`；官方能力证据台账；计费启用闸门；公开 Provider 接入指南 | 声明式请求协议 DSL（$ref/$merge/$map/$if）、离线校验、SemVer 发行包+归档；任务按入队协议摘要锁定，可批量升级/回退；约 129 个协议插件；多渠道多 Key、价格档 |
| **生成任务 / 队列** | image 任务重试/恢复/可续 SSE；studio 生成作业幂等/取消/重试/写回；**缺异步厂商任务轮询、取消对账、生成媒体入资产** | media task JSON 状态机 + checkpoint（providerData/assets/blobs sha256）可恢复；owner 隔离、chargeId；无分布式队列 | 统一 `aid_media_task`：报价→预冻结→提交→轮询/回调→结算/退款；四维并发（全局/用户/模型/供应商）、持久许可、不确定态、等待原因、租约、5/10/20/30s 退避对账 | Task 租约续租、NextPollAt 异步轮询、ProviderCancelStatus 对账、重试恢复、文本 delta 游标回放、跨设备创作历史 |
| **Agent / 工具 / 审批 / 记忆** | Assistant 会话/运行、SSE 流式、规划、工具、审批、记忆、预算/产物/来源/引用/命令；runtime agent + sandbox loop（4 个 sandbox 工具） | Pi Agent SDK；画布可读写、队列/steer/branch/plan/goal/subAgent/automation；12 工具包（canvas、workspace、browser、sandbox、ffmpeg 等）；MCP + A2A | 原生 tool-call Assistant 循环；审批、预算、输入请求、命令恢复、长文产物、来源分片；`assistant-realtime/v1` WS，授权复核、重放和重连退避 | 服务端 run + journal / checkpoint；**审批按内容快照哈希**；上下文 token 预算；56 工具；技能版本；记忆修订/提案；MCP 连接、用户授权、工具白名单、密钥加密 |
| **Skill / 插件 / MCP** | skill 目录/版本/依赖/资源/运行（多步、澄清、取消、超时恢复）；runtime agents；sandbox；**无通用插件包/MCP** | 节点/工具/技能安装市场；MCP（HTTP+stdio+Bearer）、A2A、appOperation；技能渐进披露 | 约 34 个内置 Skill；`aid-skill.json` 版本、invocationScope、executorType、固定版本 children、resource digest；版本/依赖/安装/运行/澄清/幂等/SSE；无 MCP | 协议插件（129 包）与技能库；GitHub 子目录同步、版本管理、策展；MCP HTTP/SSE、平台/用户连接、工具白名单；流程步骤绑定技能版本 |
| **素材 / 角色 / 音色** | 资产上传、分类/标签、自定义素材、风格分析、音频、参考音频、音色库、抽取任务、本地/HTTP 远程存储、软删/恢复/GC | 文件 + 工作区资产；SHA256 revision；无角色实体；图像多角度/打光/超分/重绘；视频抠像/字幕/补帧；音频降噪/人声分离/TTS；frameAnalysis | 官方/用户素材统一分页；`reference_character / scene / prop / ...` 白名单；漫剧素材；音频资产、参考音频、音色工作台、样本授权/试听/发布；素材提取任务 | `Resource/Asset/AssetVersion/Representation`；官方素材库+推荐审核、角色卡分享、姿势库、项目资产候选、造型、跨季复用、Demucs 人声/伴奏分离；本地/OSS/COS、GC/额度 |
| **团队 / 身份 / 权限** | BrainID 唯一身份（JWT + 浏览器授权码 PKCE）；本地角色/权限；项目/工作区成员、邀请、分享 | 独立部署无登录鉴权（README 明确）；账号/多租户仍在开发、入口未开放；无组织成员共享 | 项目 OWNER/EDITOR/VIEWER；邀请 tokenHash/maxUses/过期、申请审批、分享；RuoYi RBAC；**单租户**，无多租户/i18n/MCP | 公司→小组→成员、邀请、owner/member；公司/小组钱包与额度分配、团队素材独立副本；仅 mgt/user 两角色；团队空间默认关闭；非企业多租户 |
| **计费 / 定价 / 运营后台** | 报价/倍率/账本/预冻结/结算/退款/管理调整；**不含支付**；后台设置/字典/内容运营/内容审核/看板/诊断/任务监控；审计/通知 | SQL 钱包（CNY/USD、微单位、预留→结算/释放、requestHash 幂等）、管理员充值；无在线支付；后台 7 页；37 个 `/api/channel/*` 接 Toonflow 云（账号/钱包/插件市场/社区/广告） | 余额/流水/充值套餐/支付宝/微信支付/邀请返佣；模型倍率、token/张/秒/次与 SKU 计价；后台模型/业务绑定、画布审核、算力节点、任务异常、错误规则、提示词、FAQ/公告/SEO/升级诊断 | 积分账本、充值/订单/支付插件、会员卡、兑换码、推广；用户组倍率/币种、分时 + 上下文 token 价、图片用量计费；后台用户/渠道/逻辑模型/协议/日志/公告/存储/备份/更新 |
| **实时 / 通知 / 审核 / 反馈** | WebSocket/SSE ticket、集群 outbox、presence/heartbeat、用户事件中心；站内通知/偏好/活动/公告/签名 webhook；内容审核；审计筛选/导出/保留 | 文本 SSE、Agent NDJSON；无审计/站内通知/审核 | 画布协作 ticket + Redis 广播；Assistant 实时通道；发布审核；后台审计/日志/异常任务 | SSE/WS；反馈收件箱；登录日志；审核流（官方素材推荐/发布）；公告与通知；诊断包 |
| **剪辑 / 导出 / 多端 / 国际化** | 前端组件化、无页面路由、不接 API；locale zh-CN/en-US；无时间线/成片导出 | 视频/音频节点剪辑（字幕、抠像、补帧、超分）、FFmpeg 工具；Web / Desktop / Android / Server 多端；22 locale | 剧集时间线/导出、音画同步、ASR、虚拟摄影机移动端；中文单语 | 时间线剪辑、本机 MP4、剪映草稿、SRT（features 文档称手工时间线入口已移除，README 仍留有旧文案，需注意文档漂移）；6 locale；纯 Web |

## 3. 三个项目各自值得重点借鉴的实现

### Toonflow-app-master

- **3D 白模预演与素材系统**：README 的十大看点用大量篇幅写 TrumanMap（64 套景、8 万+素材、天气时间地形、预演导出）。节点包在 `packages/nodes/trumanMap`，可参考其场景文档、镜头覆盖、机位与时间轴的数据划分。
- **Agent 直接操作画布**：`packages/tools/canvas/src/runtime.ts` 的 18 个画布操作与 callId 桥；同一套操作 schema 供 UI/Agent/MCP 使用，并有同画布串行、120s 超时、取消语义。比只做会话式聊天更有参考价值。
- **Agent 编排**：subAgent、goal、steer、automation、branch、队列；MCP 的 HTTP/stdio/Bearer、分页、资源 URI；A2A 接口。Right-Hand 的 runtime 目前只执行 4 个 sandbox 工具，可以把这些作为后续路线。
- **任务可恢复与计费顺序**：任务状态机带 providerData/assets/blobs 的 sha256 checkpoint；`intent → reserve → chargeId → request → settle/release`，未知结果保持预占；计费使用微单位并做 requestHash 幂等。
- **多端与国际化**：22 locale、桌面 6 目标、Android 双内核、设备互联、updateServer。Right-Hand 当前只有中英 locale，若有多端规划可直接参考其分层。
- **不可照搬**：独立模式没有登录鉴权（README 明确要求反向代理/防火墙保护）；多租户仍在开发且入口未开放；画布是整文件 JSON 覆盖、没有 operation/revision/change feed；单进程内存态，无分布式队列/租约；TS provider 使用 `Bun.Transpiler + node:vm`，Right-Hand 不应引入这种扩展执行模型。

### aid-studio

- **直接对照前端功能**：`frontend/web/app/create/{global-setting,story-script,scene-character,storyboard-script,storyboard-video,dubbing,preview}` 就是 7 段流水线的页面级参考；`frontend/mgt/src/views/**` 覆盖模型、业务绑定、算力、任务异常、提示词、审核等后台。Right-Hand 现有同名组件可直接搭配这些页面补路由。
- **任务队列与并发准入**：`aid_media_task` 统一任务；报价→预冻结→提交→轮询/回调→结算/退款；`TaskQueueService` / `MediaConcurrencyLimiter` 的四维并发（全局/用户/模型/供应商）、持久执行许可、不确定态、等待原因、租约和退避对账，是 Right-Hand `right-hand-generation` / `billing` / `compute` 最直接的样板。
- **异步媒体 Provider 契约**：README 文档《公开 Provider 接入指南》明确「终态只认官方查询、查询失败 ≠ 生成失败、成功先落本地存储再写回」，可以按 Java provider 接口重写，不能照搬实现。
- **画布协作语义**：`CanvasProjectServiceImpl` 的 revision/eventSeq、operationId 幂等、对象级 expectedVersion、lockToken/lock_fence；`aid_canvas_operation_object` 前后快照支持「仅本人、严格版本」撤销；WS 60s ticket + 30s 锁租 + Redis 集群广播。
- **模型治理**：能力 + 协议绑定数据表、`ModelProtocolRegistry`、官方能力证据台账、启用前计费完整性校验、任务终态对账；可补 Right-Hand 的模型可启用条件。
- **Skill 包契约**：34 个内置 Skill 的 `aid-skill.json` 含版本、适用范围、执行器类型、固定版本子技能、资源 digest；`SkillRuntimeController` 的幂等 invoke/澄清/可续 SSE。
- **3D 预演与导演台**：`tools/scene-worker` 的场景文档版本化、source edits、build/preview 回执、GLB 输出，以及虚拟摄影机的配对码/ticket/epoch/幂等/lease；可作 compute/sandbox 的扩展路线。
- **不可照搬**：Java 17 + MyBatis-Plus + MySQL 与 Right-Hand 的 Java 25 + Spring Boot + JPA + PostgreSQL/Liquibase 不同；自建登录/短信/微信/支付/充值/返佣超出 Right-Hand 范围；单租户，无 i18n、无 MCP；`/api/user` 不符合 Right-Hand 的 `/apis/right-hand.tolim.cn/{version}` 规范。

### open-ai-canvas-main（影策）

- **短剧生产状态机**：小说/剧本/分镜三源 → 集 → 镜头 → 剧情段 → 视频 → 成片；take 多版本、样片审核、预算/暂停、尾帧续接/并行出片；`backend/internal/model/models_drama.go` 与 `docs/content/docs/overview/features.mdx` 有大量细节。Right-Hand studio 已有 7 阶段文档，可借它的「结构化分镜 + take + 审核闸门 + 预算/暂停」而非另造一套表。
- **画布 operations 同步**：`docs/content/docs/backend/canvas-operations-sync.mdx` 写明字段级 CAS（before/expected）+ mutationId receipt + 编辑租约 + 客户端 journal 三方合并，迟到写返回 object_missing；这是对 Right-Hand 现有 operation/revision 机制的直接强化。它只有同账号多窗 presence，不是跨账号协作，也没有 CRDT。
- **声明式协议包**：`docs/content/docs/backend/request-protocols.mdx` 的 DSL（$ref/$merge/$map/$if）、离线校验、SemVer 发行包/历史归档、绑定批量升级/回退；任务入队时锁定 `ProtocolBindingJSON` 摘要，不受之后改绑影响。Right-Hand 的 `tokenhub-configurable-http` 可以往这个方向演进。
- **异步任务与对账**：Task 租约续租、NextPollAt、ProviderCancelStatus 对账、重试恢复、文本 delta 游标回放、跨设备历史；补 Right-Hand 当前同步 `http-media-generation` 的缺口。
- **Agent 治理**：服务端 run 的 journal/checkpoint、内容快照哈希审批（内容变化则旧审批失效）、按 contextWindowTokens/maxOutputTokens 的上下文预算、记忆提案、MCP 授权连接。Right-Hand 已有 approval/memory，可参考这些「何时重批/如何压缩/如何恢复」的细节。
- **素材与团队**：官方素材库 + 推荐审核 + 角色卡分享 + 音色绑定 + 姿势库 + 人声/伴奏分离，以及公司/小组、额度分配/划转、团队素材独立副本。Right-Hand 已有 asset/review/project 模块，可优先只借「素材引用关系 + 审核/白名单 + 快照」这条链。
- **计费定价**：图片按输入图张数 + 实际输出像素档进行报价冻结与补差；文本分时/上下文 token 价格；用户组/币种/倍率。只建议借内部账本与报价语义，不引入支付/会员/推广。
- **缺口**：本地密码/短信/微信/Linux.do 登录与 BrainID 唯一身份冲突；支付/会员/充值/推广/兑换码不在 Right-Hand 范围；无企业多租户、SAML/SCIM；世界引擎标「内测/待验收」；文档漂移（README 仍提时间线剪辑，features 文档称已移除）；纯 Web、Go + 独立 Node Agent 运行，不能直接搬 Java。

## 4. 对 Right-Hand 的参考价值：建议优先级

> 前置项：Right-Hand 当前最大的落地缺口不是后端领域，而是前端没有页面路由、没有接 API（`right-hand-web/config/config.ts` 的 `routes: []`，没有 `src/modules`、`src/services/api`）。这一步用 aid-studio 的页面/路由做映射即可；页面代码要按 Right-Hand 的组件、locale、API 与权限重写，不直接迁移 Next.js 页面。

### P0：马上能补 Right-Hand 当前明确缺口

| 建议 | 参考来源 | 对应模块 | 说明 |
| --- | --- | --- | --- |
| **1. 异步媒体生成全链路**：提交→保存厂商 taskId→轮询/回调→终态确认→成功下载并登记 asset→结算；失败重试、取消对账、超时恢复；幂等键贯穿 | aid-studio 的 `aid_media_task` / Provider 指南；open-ai-canvas 的 Task 租约 + NextPollAt + cancel 对账；Toonflow 的 checkpoint/chargeId | `right-hand-generation`、`right-hand-provider`、`right-hand-asset`、`right-hand-billing` | Right-Hand 现在只有同步 `http-media-generation`；AGENTS 也把它列为未实现。建议先扩 Provider 契约，保持现有 image task 幂等与退款保护 |
| **2. 画布字段级 CAS + receipt + 编辑租约 + 客户端 journal**：对现有 canvas operation 补更强并发语义，Agent/媒体回写必须走同一路径，迟到写不得复活已删除对象 | open-ai-canvas `canvas-operations-sync.mdx`、`backend/internal/canvas/edit_leases.go`、`models_canvas_sync.go`；aid-studio 的对象锁/fencing/严格版本撤销 | `right-hand-canvas`、`right-hand-realtime`、`right-hand-assistant` | Right-Hand 已有 revision/fencing/lease，宜增量加强，不引入 CRDT、不重造一套存储 |
| **3. Studio 结构化分镜与生产状态机**：在 7 个 stage document 之上定义集→镜头→剧情段→take→视频/成片；审阅闸门、预算、暂停、首尾帧续接/并行、重试与人工接管 | open-ai-canvas 的短剧模型/状态机/features；aid-studio 的 `scenes[].shots[]`、覆盖规划、首尾帧、配音与导出 | `right-hand-studio`、`right-hand-generation`、`right-hand-skill` | Right-Hand 已有 studio jobs/阶段文档，建议在现有 schema 上演进，先做「分镜数据结构 + take + 审核 + 写回」最小闭环；不要照搬整张模型表 |
| **4. Agent 审批内容快照与上下文预算**：审批时记录目标内容/引用的哈希快照，内容变更后旧审批失效；按模型上下文窗口预算裁剪并保留 journal/checkpoint，支持恢复 | open-ai-canvas 审批快照哈希 / 上下文预算 / cloud agent journal；aid-studio 原生 tool-call 审批与实时授权复核；Toonflow 的 subAgent/goal/steer | `right-hand-assistant`、`right-hand-runtime` | Right-Hand 已有 approvals/planning，可加「快照哈希 + 过期重批 + 上下文预算」，避免让 Agent 大改后直接执行旧审批 |
| **5. 官方素材库、推荐审核、角色卡、音频参考**：官方/个人素材视图、提交推荐、审核发布/退回/拒绝、引用计数与保留、角色卡白名单分享、音频参考绑定 | open-ai-canvas `FEATURE_SPECIFICATION.md` 的四段流程；aid-studio 的官方/用户素材、音色工作台；Toonflow 的 @ 资产引用 | `right-hand-asset`、`right-hand-mgt`、`right-hand-studio` | 和 Right-Hand 现有 asset/categories/style/content-review 很匹配；先借「素材引用 + 审核快照 + 分享白名单」的流程与数据约束 |

### P1：能力强化的下一档

- **声明式协议管理与锁版**：把 `tokenhub-configurable-http` 的 definition JSON 做成可离线校验、可复制模板、SemVer 发版、绑定可升级/回退的发行物；生成任务入队锁定协议快照（open-ai-canvas 的 `request-protocols.mdx`，可参考其 DSL，但按 Right-Hand Provider SPI 实现）。
- **四维并发准入与等待原因**：在 right-hand-generation/compute 上补全局/用户/模型/供应商配额、持久执行许可、不确定态和可解释的排队原因（aid-studio `TaskQueueService` / `MediaConcurrencyLimiter`）。
- **模型启用闸门与能力证据**：模型必须绑定已验证协议、明确计费/成本配置后才可启用；记录能力证据与版本（aid-studio 的 `ModelProtocolRegistry`、计费启用校验、能力证据；open-ai-canvas 的渠道/价格档与模型组）。
- **Skill 包与步骤绑定**：给 Right-Hand skill 版本补资源 digest、依赖版本固定、调用范围，把 studio 7 个步骤绑定到技能版本；补可恢复的 SSE/幂等 invoke 语义（aid-studio `aid-skill.json`；open-ai-canvas 技能策展）。
- **MCP 连接与权限**：若要让外部工具进入 Assistant，按 Toonflow / open-ai-canvas 的「平台连接 + 用户授权 + 工具白名单 + 密钥加密」做，并保留 BrainID 权限边界；不要做无作用域的本地 stdio 直通。
- **3D 预演先做数据与导出**：先借 open-ai-canvas `web/src/types/previs.ts` 或 Toonflow `trumanMap` 的场景/机位/时间轴 schema，输出镜头表、分镜图、白模/深度素材，再谈执行渲染；Right-Hand 已有 previz 组件、compute 场景助手设置，但 scene-worker/Blender 链路尚未建设。
- **用量计费与报价快照**：只做内部账本：报价时留价格快照，完成按真实输入/输出用量补差；图片用量档、token 分时档可参考 open-ai-canvas `image-usage-billing.mdx`，不要加支付/会员/推广。

### P2：大工程或可选方向

- **时间线/成片导出、剪映草稿、SRT**：open-ai-canvas/aid-studio 较完整，Right-Hand 当前无时间线；ROI 取决于是否做「成片」。
- **虚拟摄影机、3D 全景引擎、全量 3D 预演**：三个参考都投入很重；建议先做 schema 与轻量输出，验证真实用户再投入 compute/sandbox 重算力。
- **多端（桌面/Android）与 22 语言**：Toonflow 最完整；Right-Hand 当前仓库是 Web（组件化）与 zh-CN / en-US 两套 locale，可后置。
- **团队空间/多币种/会员卡/推广中心**：open-ai-canvas 模式很完整，但涉及组织、钱包、支付等大范围产品决策，Right-Hand 当前只有项目级 membership/invitation/sharing，不建议先做。
- **插件市场 / 通用插件运行沙箱**：Toonflow 与 open-ai-canvas 都有；Right-Hand 已用 Tencent AgentSandbox，不建议引入 TS UMD+VM。

## 5. 不要照搬的边界（重要）

1. **身份**：Right-Hand 唯一 IdP 是 BrainID。三个参考中的自建账号/密码、短信/邮箱验证码、微信/Linux.do 登录、本地会话、登录日志等都不能带入。
2. **支付**：Right-Hand 范围内明确不接支付渠道。三个参考的充值、会员卡、订单、兑换码、推广返佣、支付插件都不在范围；账单/报价/冻结/结算/退款仍可参考。
3. **数据与事务**：`right-hand-*` 使用 Java + Spring JPA + Liquibase + PostgreSQL/H2，参考项目的 MySQL/MyBatis/GORM/SQLite schema 只能借语义。新增表/迁移要走 Liquibase 与模块边界。
4. **认证/租户**：Toonflow 独立模式无鉴权、多租户入口未开放；aid-studio 单租户；open-ai-canvas 非企业租户，且团队空间禁用图片/视频/音频生成与公开分享等。参考其隔离模型可以，不能假设它们的安全性满足 Right-Hand。
5. **代码架构**：前端是组件化重构态，不能回退成参考项目的页面/路由结构，也不能把组件重新挂成页面模块（AGENTS.md 明确）。后端跨模块调用只走发布服务/事件，不读别的模块持久化类型。
6. **文档漂移与未验收**：open-ai-canvas 的 README 仍写「时间线剪辑、服务端成片导出」，其 features 文档却写手工时间线入口已移除；世界引擎标注内测/待验收，待测项 1798 个未勾。引用功能清单时要区分「已实现」「文档描述」「待验收」。

## 6. 证据索引

- Toonflow：`Toonflow-app-master/README.md`（十大看点）、`Toonflow-app-master/packages/nodes/trumanMap`、`packages/tools/canvas/src/runtime.ts`、`apps/server/src/routes/{agent,skills,mcp,multiTenant}`、`.agent/multiTenantContext.md`。
- aid-studio：`aid-studio/README.zh-CN.md`、`aid-studio/frontend/web/app/create/*`、`aid-studio/frontend/mgt/src/views/**`、`aid-studio/aid-business/**`（198 个业务 Controller）、`doc/公开Provider接入指南.md`。
- open-ai-canvas：`open-ai-canvas-main/README.md`、`open-ai-canvas-main/docs/content/docs/overview/features.mdx`（《功能清单》）、`docs/content/docs/backend/{canvas-operations-sync,request-protocols,image-usage-billing}.mdx`、`backend/internal/{model,app,canvas}`、`plugin-packages/*.yingce-plugin`、`web/src/types/previs.ts`。
- Right-Hand：`AGENTS.md`、各 `right-hand-*/README.md`、`right-hand-web/config/config.ts`（`routes: []`）、`right-hand-apps/src/main/java`（89 个 Controller）。

---

**建议的下一步（如要继续）**：从 P0 第 1 项「异步媒体生成」和第 3 项「Studio 结构化分镜」先各开一份技术设计（对齐现有模块、表与 API），前端页面则以 aid-studio 的 create 流程 + Right-Hand API 做逐页映射。
