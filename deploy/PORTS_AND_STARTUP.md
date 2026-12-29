# ENV-01 端口与前端启动路径（固定口径）

> 适用范围：本机联调与部署核对。本文只固化端口和启动路径口径，不授权启动、停止、重启或改端口。事实来源为仓库配置、脚本及只读运行快照，核对日期：2026-12-28（Asia/Shanghai）。

## 1. 固定端口总表

| 服务 | 目录/入口 | 监听地址与端口 | 权威依据 |
|---|---|---|---|
| Heart 后端 | Heart `app.core.main:app` | `127.0.0.1:8000` | Heart `docs/operations/release-runbook.md:53`；`app/core/main.py:139` |
| Heart 管理端（UmiJS） | `G:\Project\Heart\admin` | `127.0.0.1:8001` | Heart `admin/package.json` 的 `dev: max dev --port 8001`；`admin/README.md` |
| RightHand 后端 | `right-hand-apps/src/main/java/cn/tolim/righthand/apps/RightHandApplication.java` | `8080` | `right-hand-apps/src/main/resources/application.yml:93-94` |
| RightHand 管理端（Vite） | `right-hand-web/admin` | `5173` | `right-hand-web/admin/vite.config.ts:36-39` |
| RightHand 用户端（Next.js） | `right-hand-web/web` | `127.0.0.1:3100`（固定显式参数；脚本默认是 3000） | `scripts/dev-with-canvas-ws.mjs:13-14,38-41`、`scripts/dev-session.mjs:26-38` |

## 2. 启动口径与代理

### 2.1 Heart 后端

- 本地固定启动命令：`uvicorn app.core.main:app --host 127.0.0.1 --port 8000`。仓库发布手册写作 `python -m uvicorn app.core.main:app --host 0.0.0.0 --port 8000`（`G:\Project\Heart\docs\operations\release-runbook.md:53`）；本机口径仅绑定回环地址，模块、端口不变。
- 健康检查：`GET http://127.0.0.1:8000/health`（`G:\Project\Heart\app\core\main.py:139` 的 `@app.get("/health")`）。

### 2.2 Heart 管理端（UmiJS）

- 目录：`G:\Project\Heart\admin`。执行 `npm run dev` 后访问 `http://127.0.0.1:8001`；`admin/package.json` 的 `dev` 已是 `max dev --port 8001`。
- 代理：Heart `admin/.umirc.ts:4,43-45` 将 `/api`、`/auth` 转发到 `heartApiTarget`；`heartApiTarget = process.env.HEART_ADMIN_API_TARGET || 'http://127.0.0.1:8000'`。`HEART_ADMIN_API_TARGET` 只用于显式覆盖，默认必须保持 `http://127.0.0.1:8000`。
- 不改 Heart 工作区、依赖或配置；该管理端不属于本批改动范围。

### 2.3 RightHand 后端

- 入口：`right-hand-apps/src/main/java/cn/tolim/righthand/apps/RightHandApplication.java`；`right-hand-apps/src/main/resources/application.yml:93-94` 为 `server.port: 8080`。
- 接口统一前缀：`/apis/right-hand.tolim.cn/v1`（`right-hand-support/src/main/java/cn/tolim/righthand/support/constant/RightHandConstants.java:4` 的 `RightHandConstants.API_PATH`）。
- 仓库目前没有可核实的 Gradle `bootRun`/`java -jar` 或独立生产启动脚本，故本文不固化猜测的启动命令；按现有发布/IDE 配置以 `RightHandApplication` 为入口启动。

### 2.4 RightHand 管理端（Vite）

- 目录：`G:\Project\Right-Hand\right-hand-web\admin`。执行 `npm.cmd run dev`（PowerShell；等价 `cmd /c npm run dev`）后监听 `5173`。`package.json` 为 `vite --mode development`，`vite.config.ts:36-39` 固定 `port: 5173`。
- 开发代理：`VITE_APP_BASE_API` 默认 `/dev-api`（`.env.development:4`）转发到 `VITE_BACKEND_HOST` 默认 `http://127.0.0.1:8080`（`.env.development:7`、`vite.config.ts:9,41-44`）。
- 生产构建：`npm.cmd run build`；`VITE_APP_BASE_API=/prod-api`，`VITE_APP_CONTEXT_PATH=/`（`.env.production:3,6`，并以该文件为准）。**注意：题述曾写生产上下文 `/admin/`，但当前 HEAD 与该工作树环境文件的真实值均为 `/`；`vite.config.ts:12-13` 的注释只是说明可通过环境变量改为 `/admin/`。本批 ENV-01 不改环境变量，文档按仓库真实值 `/` 固化。**

### 2.5 RightHand 用户端（Next.js）

- 目录：`G:\Project\Right-Hand\right-hand-web\web`。必须使用仓库 `devEngines` 固定的 Node `22.22.0` 与 npm `10.9.4`。
- 仅执行 `npm.cmd run dev` 时脚本会为 Next 补 `--port 3000`（`scripts/dev-with-canvas-ws.mjs:38-41`、`scripts/dev-session.mjs:26-38`），因此**不是 3100**。固定 3100 的本地口径为：`npm.cmd run dev -- --hostname 127.0.0.1 --port 3100`；其最终传给 Next 的参数等价于当前运行的 `next dev --hostname 127.0.0.1 --port 3100`。`--port 3100`（或 `--port=3100`）会被 `nextDevPort` 识别；设置 `PORT=3100` 也会跳过默认 3000，但文档首选显式 `--port 3100`。
- 脚本入口是 `scripts/dev-with-canvas-ws.mjs`；它同时启动画布 WebSocket 开发代理并把代理环境传给 Next。不要绕过该脚本仅用 `next dev` 猜测 3100，也不要在本批实际启动或重启。

## 3. ENV-01 运行快照说明

- 只读快照与 PID 前后对照保存在交付证据 `evidence/ENV-01/`；文档写入前后 5 个端口监听 PID 一致。
- 本批开工初次（14:53 左右）端口尚未监听；随后由其他会话在 14:53–15:02 启动了 8000/8001/8080/3100/5173。ENV-01 记录的是文档写入前已稳定的这组 PID，未由本批启动、停止或重启。
- 进程形态与规范口径的差异：快照中 8000 为部署包装脚本、8001 为静态代理脚本、3100 为脚本拉起的 Next server；端口与本文口径一致，但不能把包装脚本等同于上文的规范启动命令。

## 4. 变更边界

- ENV-01 仅新增本文并在 `deploy/DEPLOYMENT_CHECKLIST.md` 增加链接章节；不改源码、`package.json`、Vite/Next 配置、环境变量文件、hosts、防火墙，也不重启任何服务。
- 未修改既有未跟踪的 `docs/frontend/admin.md`。
