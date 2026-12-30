# RightHand 单镜像部署说明

RightHand 使用单个镜像打包 Next.js 用户端（`/`）、Vite 管理端（`/admin/`）、Spring Boot 后端（内部 `127.0.0.1:18080`）与 nginx（对外 `8080`）。容器内由 supervisord 管理 `backend`、`web`、`nginx` 三个常驻进程，以及按需启用的 `oidc-loopback` 转发进程，运行时以非 root 用户 `10001:10001`（`righthand`）运行。

## 版本与镜像

- 版本唯一来源：仓库根目录 `VERSIONS`。`right-hand-apps` 的 `application.yml` 通过 Gradle 资源过滤读取该文件，镜像标签与 OCI `org.opencontainers.image.version` 也由构建参数传入。
- 镜像命名：`ccr.ccs.tencentyun.com/tolim/right-hand:${RIGHT_HAND_VERSION:-latest}`。

构建示例（在仓库根目录执行，确保当前没有其它 Gradle 构建占用构建锁）：

```bash
VERSION="$(cat VERSIONS)"
docker build \
  --build-arg RIGHT_HAND_VERSION="${VERSION}" \
  -t "ccr.ccs.tencentyun.com/tolim/right-hand:${VERSION}" \
  -t "right-hand:${VERSION}-local" \
  .
```

Dockerfile 不使用 `# syntax=` 指令，因此构建时不需要从 Docker Hub 拉取外部 `docker/dockerfile` frontend；`RUN --mount=type=cache`、`COPY --chmod` 等语法由现代 Docker BuildKit 内置 frontend 直接支持。若使用不支持这些特性的旧版 Docker，请升级 Docker/BuildKit，或按需预拉取并本地标记与 BuildKit 版本匹配的 `docker/dockerfile:1` 镜像后再显式添加兼容语法。构建输出中不应出现 `resolve image config for docker-image://docker.io/docker/dockerfile:1`。

后端镜像构建阶段默认通过 `GRADLE_DISTRIBUTION_URL` 使用华为云 Gradle 镜像（`https://mirrors.huaweicloud.com/gradle/gradle-9.9.3-bin.zip`）下载 wrapper，并把容器内 wrapper 下载超时调至 60 秒，避免 `services.gradle.org`/GitHub release 在部分网络环境下 10 秒读超时导致构建失败；仓库内 `gradle/wrapper/gradle-wrapper.properties` 不变。如需改回官方分发或其它镜像，可在构建时传入 `--build-arg GRADLE_DISTRIBUTION_URL=<url>`（版本须与仓库 wrapper 一致）。

Dockerfile 为多阶段构建：

- `web`：`node:22.22.0-bookworm-slim`，`npm ci` + `npm run build`（Next.js，内部 `127.0.0.1:3000`）。
- `admin`：`node:22.22.0-bookworm-slim`，`npm ci` + `npm run build -- --base=/admin/`（Vite 产物位于 `/app/admin`，路由 basename 使用 `import.meta.env.BASE_URL` 自动适配 `/admin/`）。
- `backend`：`eclipse-temurin:25-jdk`，使用 Gradle wrapper 执行 `:right-hand-apps:bootJar`，产出 `right-hand-apps.jar`。镜像构建会通过 `deploy/gradle/init.gradle` 优先使用阿里云 Maven/Gradle 插件镜像（原 `settings.gradle` 的 Maven Central 仍作为回退），以适配本机网络下 Gradle Plugin Portal TLS 不稳定的情况。
- `runtime`：`eclipse-temurin:25-jre`（Ubuntu），安装 nginx、gettext-base、curl、supervisor、ca-certificates、tzdata、ffmpeg、fonts-noto-cjk、fontconfig、socat，复制 Node 22.22.0 二进制与三个构建产物，非 root 用户，`EXPOSE 8080`，含 `HEALTHCHECK`。

## 运行

```bash
cp deploy/.env.example deploy/.env
# 编辑 deploy/.env，填写真实数据库/Redis/TOKEN_SECRET/OIDC 配置
set -a; . deploy/.env; set +a
docker compose -f deploy/docker-compose.yml up -d
```

- 容器内进程：Java 后端 `127.0.0.1:18080`，Next `127.0.0.1:3000`，nginx `0.0.0.0:8080`。
- OIDC loopback 转发：当 `BRAINID_OIDC_ISSUER` 的 host 为 `127.0.0.1` 或 `localhost` 时，`supervisord` 启动 `oidc-loopback`，通过 `socat` 将容器内 `127.0.0.1:<issuer 端口>` 转发到 `RIGHT_HAND_OIDC_LOOPBACK_TARGET`（默认 `host.docker.internal`）的同端口，仅供本地/开发在 bridge 网络容器内访问宿主上的 BrainID 等 loopback 发行方；不会监听非 loopback 地址，也不暴露新端口到宿主机。生产使用公网域名 issuer（如 `https://sso.example.com/...`）时该进程自动以退出码 0 结束且不重启，无需此转发。
- nginx 路由：
  - `/` → Next.js（含 `_next` 静态资源、SSE/RSC 页面）
  - `/admin/` → `/app/admin` 静态 SPA（`/admin` 308 到 `/admin/`）
  - `/apis/`、`/apis/right-hand.tolim.cn/v1/ws/` → Java（WebSocket Upgrade、长连接、不缓冲）
  - `/url/` → 剥离 `/url/` 前缀转发到 Java（兼容开发态路径）
  - `/profile/` → Java（上传文件静态读取）
  - `/prod-api/` → 剥离 `/prod-api/` 前缀转发到 Java（管理端 `VITE_APP_BASE_API=/prod-api`）
  - `/healthz` → 200 `ok`
  - 访问日志：server 级显式使用 `right_hand_safe` 格式，只记录 method、不含 query 的 `$uri`、状态码、耗时、Host、User-Agent，不记录 query string 与 Referer，避免 OIDC `code`/`state` 与前端 `?token=` 进入日志；`/healthz` 关闭访问日志
- 健康检查脚本 `deploy/scripts/healthcheck.sh` 仅检查内部后端 `/auth/public-config`、Next `/` 和 nginx `/healthz`，不依赖 BrainID、Heart 或外部网络。
- 持久化：命名卷挂载到 `/data`；`RIGHT_HAND_PROFILE=/data/profile`、`RIGHT_HAND_PREVIZ_SOURCE_ROOT=/data/previz`、日志文件目录 `/data/logs`（同时输出到容器 stdout/stderr）。
- 管理端与用户端同源登录：`BRAINID_OIDC_REDIRECT_URI` 指向对外地址的 `/apis/right-hand.tolim.cn/v1/auth/brainid/callback`；`RIGHT_HAND_SSO_ALLOWED_REDIRECT_ORIGINS` 填写允许的登录返回来源（如 `http://127.0.0.1:8080`）。
- Heart 默认地址：`RIGHT_HAND_HEART_BASE_URL` 在 compose / `.env.example` 中默认为 `http://host.docker.internal:8000`（与 Heart 单镜像 compose 默认端口一致）；如 Heart 运行在其它端口（例如本地单镜像的 `18099`），在 env 中显式覆盖即可。

## 本地开发 / 本地单容器端口映射

- 现有开发服务保持不动：Next 3100、Vite 5173、Heart 8000/8001、画布 WS 3015、后端 8080。
- 本地单镜像部署可使用独立的 compose 项目名与端口，例如项目 `right-hand-single`、端口绑定 `127.0.0.1:18088:8080`、独立数据库 `right_hand_single` 和独立 Redis DB：
  - 在 `deploy/docker-compose.yml` 基础上用本地 override 设置 `container_name: right-hand-single-local`；
  - `--env-file` 传入本地 test 环境变量（不要提交）；
  - `docker compose -p right-hand-single -f deploy/docker-compose.yml -f <local-override.yml> up -d`；
  - 通过 compose 启动的容器会自动带有 `com.docker.compose.project=right-hand-single`、`com.docker.compose.service=right-hand` 标签，Docker Desktop 会将其归入 `right-hand-single` 分组，不影响既有 `right-hand` 分组（PostgreSQL/Redis）。
- `deploy/docker-compose.local.yml` 只是本地 PostgreSQL(`5432`)/Redis(`6380`) 中间件模板，**不要**在本机已运行 `right-hand-postgres-local`/`right-hand-redis-local` 时执行，以免端口/数据冲突。

## 本地数据库初始化参考

数据库表结构及种子 SQL 位于 `deploy/sql/`（本次未改动）。新环境首次部署前按 `deploy/DEPLOYMENT_CHECKLIST.md` 与 `deploy/sql/README.md` 准备数据库；`rocketmq.enabled` 默认 `false`，无需 RocketMQ 即可启动。
