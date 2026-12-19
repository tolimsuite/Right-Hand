<p align="center">
  <img src="assets/Right-Hand.svg" alt="右手 AI" width="88" height="88">
</p>

<h1 align="center">右手 AI</h1>

<p align="center">
  <strong>面向 AI 原生创作的统一后端。</strong>
</p>

<p align="center">
  模型、智能体、Skill、媒体任务、资产与计费共用一套模块化平台。<br>
  RightHand 是右手 AI 产品的后端服务。
</p>

<p align="center">
  <img alt="Java 25" src="https://img.shields.io/badge/Java-25-orange.svg">
  <img alt="Spring Boot 4.2" src="https://img.shields.io/badge/Spring_Boot-4.2-6DB33F.svg">
  <img alt="Gradle 9.9" src="https://img.shields.io/badge/Gradle-9.9-02303A.svg">
  <img alt="OpenAPI 3.0.1" src="https://img.shields.io/badge/OpenAPI-3.0.1-6BA539.svg">
</p>

<p align="center">
  <a href="README.md">English</a> · <a href="README.zh-CN.md"><strong>简体中文</strong></a>
</p>

<p align="center">
  <a href="#快速开始">快速开始</a> ·
  <a href="#架构">架构</a> ·
  <a href="#仓库结构">仓库结构</a> ·
  <a href="#配置">配置</a> ·
  <a href="#构建与验证">构建与验证</a> ·
  <a href="#api-文档">API 文档</a> ·
  <a href="#参与贡献">参与贡献</a> ·
  <a href="#安全">安全</a> ·
  <a href="CHANGELOG.zh.md">更新日志</a>
</p>

## RightHand 是什么

RightHand（右手 AI）是一个面向 AI 原生创作场景的模块化后端。它在一个 Spring Boot 平台中
连接模型供应商、智能体运行时、内置 Skill、项目与画布工作流、图片 / 视频 / 音频生成、资产与计费。

本仓库只包含后端。应用由 Gradle 多模块组成，唯一的 Spring Boot 启动入口位于
`right-hand-apps`。仓库不包含前端、部署编排或在线升级器。当前版本为 `0.1.0-SNAPSHOT`。

RightHand 是企业内部系统。用户通过 BrainID OIDC登录：系统把用户跳转到 BrainID，
认证完成后再跳回 RightHand。系统不提供本地注册或密码登录、微信扫码登录、实名认证、账号安全、
个人资料、部门、岗位、字典、充值或邀请功能。

## 核心能力

- **智能体与 Skill。** 智能体 / 助手运行时、工具执行、上下文与产物管理、流式会话，以及
  带 manifest 校验的内置 Skill 包。
- **创作流水线。** 图片、视频与音频生成适配器，分镜、画布、预演、合成、提示词库与资产管理。
- **媒体任务编排。** 任务队列与租约、供应商回调、任务补偿、模型目录以及请求 / 模型健康诊断。
- **BrainID 登录。** 认证由 BrainID 通过 OIDC 统一完成：用户被跳转到 BrainID 登录，
  认证后再跳回 RightHand。账号使用 `usertype` 区分普通用户与管理员。
- **计费与额度。** 计费快照、报价、额度消费与余额记录。
- **管理与安全。** 接口信封加密、动态配置、诊断、审计支持与管理接口。
- **接口契约。** 从 Controller 生成 OpenAPI 3.0.1 契约，并把校验纳入 Gradle 构建。

## 架构

```text
right-hand-apps（RightHandApplication，HTTP 端口 8080）
  ├── right-hand-consumer    C 端 / 公开 HTTP、WebSocket、SSE、MQ 消费
  ├── right-hand-mgt         管理端 HTTP 接口
  └── right-hand-application-all
        ├── right-hand-application-core    业务领域、Service、Mapper、实体
        └── right-hand-application-quartz  Quartz 任务与调度
                  │
                  ▼
        right-hand-core → right-hand-communal → right-hand-support
                  │
                  ▼
    PostgreSQL · Redis/Redisson · 可选 RocketMQ · 对象存储 · 模型供应商
```

`right-hand-apps` 是唯一的启动入口，承载运行时配置。`right-hand-consumer` 提供 C 端与公开接口，
`right-hand-mgt` 提供管理端接口。可复用业务逻辑位于 `right-hand-application-core`，定时任务位于
`right-hand-application-quartz`。

启动时必须能够连接 PostgreSQL 和 Redis。RocketMQ 是可选组件，默认关闭（`rocketmq.enabled=false`）。
对象存储、通知与模型供应商的集成通过应用配置和动态配置表管理。

`api-docs` 模块只负责文档。它通过反射扫描 `right-hand-consumer` 与 `right-hand-mgt` 的编译后
Controller，不启动 Spring 容器，也不连接 PostgreSQL、Redis 或 RocketMQ。

## 仓库结构

| 路径 | 用途 |
| --- | --- |
| `right-hand-support/` | 通用返回体、异常、枚举、工具与加解密辅助 |
| `right-hand-communal/` | 存储、消息、通知与外部集成的共享适配器和配置管理器 |
| `right-hand-core/` | Spring 基础设施：安全、登录集成、数据源、Redis、MyBatis-Plus、拦截器与全局异常 |
| `right-hand-application/right-hand-application-core/` | 主要业务领域、Service、Mapper 与实体模型 |
| `right-hand-application/right-hand-application-quartz/` | Quartz 调度、固定任务与任务管理 |
| `right-hand-application/right-hand-application-all/` | 聚合 application-core 与 application-quartz |
| `right-hand-consumer/` | C 端 / 公开 HTTP 接口、WebSocket / SSE 流与 MQ 消费 |
| `right-hand-mgt/` | 管理端 HTTP 接口 |
| `right-hand-apps/` | 启动入口、运行时配置与资源 |
| `api-docs/` | OpenAPI 生成器、校验器与已提交的契约 |
| `gradle/libs.versions.toml` | 统一的依赖与插件版本目录 |
| `AGENTS.md`、`.agents/` | 仓库说明、规则以及提交 / 审查技能 |

## 快速开始

### 环境要求

- JDK 25。
- 运行时环境可访问的 PostgreSQL 与 Redis。
- 可选：当 `ROCKETMQ_ENABLED=true` 时使用 RocketMQ。
- 使用仓库自带的 Gradle Wrapper（`./gradlew`），会自动下载 Gradle 9.9.3。

### 构建

```bash
./gradlew clean build --rerun-tasks --warning-mode all --console=plain
```

当前构建对 `right-hand-apps` 使用的是 `java-library` 插件，而不是 Spring Boot 插件，因此产物是普通
JVM jar，没有配置 `bootRun` 或可执行的 Boot jar 任务。请在 IDE 或部署运行时中，带着
`right-hand-apps` 的运行类路径和所需环境变量启动 `cn.tolim.righthand.apps.RightHandApplication`。
默认 HTTP 端口为 `8080`，默认激活的 profile 为 `druid`。

仓库不包含 SQL 迁移脚本；目标数据库必须已经存在 Right-Hand 的数据结构与对应的权限数据。
品牌迁移之后，数据库表、字段、权限、配置键和环境变量使用下文的 RightHand 命名。

### 核心环境变量

| 变量 | 默认值 | 用途 |
| --- | --- | --- |
| `DB_HOST` / `DB_PORT` | `localhost` / `5432` | PostgreSQL 连接 |
| `DB_NAME` | `right_hand` | 数据库名 |
| `DB_USERNAME` / `DB_PASSWORD` | `right_hand` / 必填 | PostgreSQL 凭据 |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` | Redis 连接 |
| `REDIS_USERNAME` / `REDIS_PASSWORD` | 空 | 可选的 Redis ACL 凭据 |
| `REDIS_DATABASE` | `0` | Redis 数据库索引 |
| `TOKEN_SECRET` | 必填 | Token 签名密钥 |
| `RIGHT_HAND_PROFILE` | `D:/right-hand/uploadPath` | 文件上传目录；在部署环境中按操作系统覆盖 |
| `ROCKETMQ_ENABLED` | `false` | 启用可选 RocketMQ 集成 |
| `ROCKETMQ_NAMESERVER` | `127.0.0.1:9876` | 启用时的 RocketMQ NameServer |
| `BRAINID_OIDC_ISSUER` | 登录必填 | BrainID OIDC issuer；从发现文档解析 OIDC 端点 |
| `BRAINID_OIDC_CLIENT_ID` / `BRAINID_OIDC_CLIENT_SECRET` | 登录必填 | BrainID OIDC 客户端凭据 |
| `BRAINID_OIDC_REDIRECT_URI` | 根据请求推导 | 已登记的回调地址；默认为 `/auth/brainid/callback` |
| `RIGHT_HAND_SSO_SUCCESS_REDIRECT` | `/` | 登录成功后的前端地址，会附带 `token` 查询参数 |
| `BRAINID_OIDC_SCOPES` | `openid profile email` | 请求的 OIDC scope |

其他配置位于 `right-hand-apps/src/main/resources/application.yml`，以及 `application-druid.yml`
中的 `druid` profile。配置属性命名空间为 `right-hand.*`，环境变量覆盖前缀为 `RIGHT_HAND_*`。
敏感信息应放在环境变量或密钥管理工具中，不要提交到仓库。

## 配置

- 运行时配置位于 `right-hand-apps/src/main/resources/application.yml`；数据源配置位于
  `application-druid.yml`。
- 动态配置保存在 `right_hand_config` 中，按 category 与 name 组织。部分配置由 Manager 缓存并按
  自己的周期刷新，因此并非每次改库都会立即生效。
- 品牌命名在所有契约中保持一致：英文标识符使用 RightHand / rightHand / right-hand /
  right_hand / RIGHT_HAND，中文品牌名为“右手 AI”。
- 登录入口为 `GET /auth/brainid/login`，BrainID 回调地址为 `GET /auth/brainid/callback`。
  登录成功后浏览器跳转到配置的前端地址，并附带 `token` 查询参数。BrainID 的 `user_type` 会映射到
  本地用户类型并用于判断管理员权限；必须通过已配置的 BrainID OIDC 登录，`POST /auth/logout` 用于
  注销本地令牌会话。
- 接口信封加密由 `api_crypto` 配置类别控制；静态加解密 / 豁免路径配置在
  `right-hand.api-crypto.path`。
- 仓库没有 SQL 迁移脚本。已有部署必须把表名与字段名、权限码、配置键和环境变量对齐到当前代码。

### Heart 完整 AI 编排（可选）

> 最新接法（2026-12-19）：`invocationMode=HEART` 的模型提交到 Heart 的 `/api/v1/generation/tasks`，走 Prompt 增强、记忆、Harness、路由、质量门禁完整编排。下面提到的 `/api/v1/upstream/{routeKey}` 是历史兼容转接路径。

RightHand 保留文本、图片、音频、视频的模型 SKU、ProviderClient 协议请求构造、业务任务与计费。
Heart 只按 `routeKey` 把已经构造好的上游 HTTP 请求转接至上游并注入上游凭据，不执行 Prompt 增强、
Harness 或质量门。`HEART` 模式对所有模型类型通用（text / image / audio / video），没有按模态的白名单。

- 在 Heart 的 `configs/models/registry.<vendor>.json` 中为模型配置 `route_key`、
  `upstream.base_url`（或 `upstream.base_url_env`）与 `upstream.api_key_env` 等；并设置
  `MEMORY_GATEWAY_SERVICE_TOKEN`。四类模态使用同一套 `upstream` 配置。
- RightHand 设置 `RIGHT_HAND_HEART_ENABLED=true`、`RIGHT_HAND_HEART_BASE_URL`、
  `RIGHT_HAND_HEART_SERVICE_TOKEN`（与 Heart 的 service token 相同）、可选的
  `RIGHT_HAND_HEART_TENANT_ID` 与超时。`GET /right-hand/right-hand-model/heart-routes`
  读取 Heart 路由，返回的 `relayReady` 表示该路由是否已配置 `upstream`。响应还带出
  `modality`、`task`、`availability` 与能力上限摘要（`maxDurationSeconds`、`resolutions`、
  `aspectRatios`、`dimensions`、`contextLength` 等）；这些是路由目录元数据，不替代 RightHand
  模型能力定义里的参数约束。
- 模型保存时设置 `invocationMode=HEART` 与 `heartRouteKey`；原有能力绑定的 protocol 不需要
  改动。运行时 RightHand 会把该模型配置的 `baseUrl` 改为
  `{RIGHT_HAND_HEART_BASE_URL}/api/v1/upstream/{heartRouteKey}`、`apiKey` 改为 Heart 服务令牌、
  认证头改为 `Authorization: Bearer`，并保留原 protocol、apiSuffix 与 ProviderClient 请求构造。
  Heart 用该 route 的上游凭据覆盖认证头，转发路径、查询串、请求头与请求体，上游响应（包括流式响应）
  原样返回。Heart 模式会清除 provider 的 `extraHeadersJson` / `extraQueryJson`，必要的静态上游头请配置到
  Heart 的 `upstream.extra_headers`。对依赖请求签名的上游协议（例如即梦），Heart 的通用转接不重新签名；
  切换前需在 Heart 侧补充签名适配或暂缓该协议的 HEART 模式。
- `HEART` 模型仍保留 `providerId` / `providerCode` 以兼容现有校验与协议选择，但不使用该 provider
  的上游 `baseUrl` / `apiKey`。用户计费、额度和报价仍归 RightHand。
- 硬切现有模型时，先确认 Heart 为每个 `route_key` 配好 `upstream`，再对模型执行
  `UPDATE right_hand_ai_model SET invocation_mode='HEART', heart_route_key='<route_key>' WHERE id=...;`。
- 升级前必须手工为 `right_hand_ai_model` 增加两列：
  `ALTER TABLE right_hand_ai_model ADD COLUMN invocation_mode varchar(16) NOT NULL DEFAULT 'DIRECT', ADD COLUMN heart_route_key varchar(128) NULL;`。
  回滚时把 `invocation_mode` 改为 `DIRECT` 即可，原有调用协议无需恢复；随后可删除这两列。

## 构建与验证

```bash
./gradlew clean build --rerun-tasks --warning-mode all --console=plain
```

完整构建会编译所有模块、运行已有测试、打包产物、检查 Java 格式，并校验已提交的 OpenAPI 契约。

```bash
./gradlew spotlessApply   # 格式化全部 Java 源码
./gradlew spotlessCheck   # 校验格式，已纳入构建
```

格式由 Spotless + Palantir Java Format 强制保证，版本统一在 `gradle/libs.versions.toml` 中管理。

当前自动化测试位于 `right-hand-support`（5 个测试类，15 个测试）与
`right-hand-application-core`（Heart 网关相关测试，2 个测试类，5 个测试），其他模块目前没有
测试源码。不要把 `NO-SOURCE` 的测试结果当作已有覆盖。

## API 文档

OpenAPI 3.0.1 契约提交在：

`api-docs/openapi/v3_0/apis_api_0.1.0-SNAPSHOT.json`

从编译后的 Controller 重新生成：

```bash
./gradlew :api-docs:generateOpenApiDocs
```

校验已提交的契约：

```bash
./gradlew :api-docs:validateOpenApiDocs
```

当前契约包含 1,010 条路径、1,077 个操作与 94 个 schema。生成和校验是两个独立步骤：修改接口路径、
参数、DTO、`@Operation` 或 `@Tag` 元数据后需要重新生成。不要手工修改生成的 JSON。

## 参与贡献

修改代码前先阅读 `AGENTS.md`、`.agents/rules/` 下的规则，以及 `.agents/skills/` 中的审查 /
提交技能。修改 Java 后运行 `./gradlew spotlessApply`，保持模块依赖方向，不要在未获批准时新增
模块。重要变更需要同时更新英文与中文更新日志。

## 安全

请勿在公开 issue 中报告安全漏洞。请通过私下渠道联系仓库维护者，并提供重现步骤和受影响版本。
不要提交凭据、令牌、私钥或生产数据。

## 更新日志

英文见 `CHANGELOG.md`，中文见 `CHANGELOG.zh.md`。