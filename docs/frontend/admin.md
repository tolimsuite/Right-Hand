# RightHand 管理端（right-hand-web/admin）

RightHand 管理端是 `right-hand-web/` 下的独立 Vite 工程，提供运营管理能力；用户创作端位于同级的 `right-hand-web/web`。

## 技术栈

- Vite 5
- React 18
- Ant Design 5
- TypeScript
- React Router 6、Zustand、Axios、Less

## 目录结构

```text
right-hand-web/
├─ web/        # Next.js 用户创作端
└─ admin/      # Vite 运营管理端
   └─ src/
      ├─ api/          # 按模块划分的 API 与类型
      ├─ components/   # 通用组件
      ├─ hooks/        # useAuth / useDict / useTheme
      ├─ layouts/      # 侧边栏与页签导航
      ├─ router/       # 常量路由 + 后端动态路由
      ├─ store/        # Zustand 全局状态
      ├─ utils/        # request 封装、鉴权、校验
      └─ views/        # 业务与系统管理页面
```

## 本地开发

在 `right-hand-web/admin/` 目录执行：

```powershell
npm ci
npm run dev        # 5173，代理到本地 RightHand 后端 8080
npm run typecheck  # tsc --noEmit
npm run build      # 生产构建，产物位于 dist/
npm run lint       # ESLint
```

开发代理和接口前缀：

- `VITE_APP_BASE_API=/dev-api`（开发）或 `/prod-api`（生产）
- `VITE_BACKEND_HOST=http://127.0.0.1:8080`（仅本地开发代理使用）

## 与后端对接

- 管理端调用 RightHand 后端，API 前缀统一为 `/apis/right-hand.tolim.cn/v1`。
- 登录态使用 `Admin-Token` cookie，请求头为 `Authorization: Bearer <token>`。
- 响应体统一为 `{ code, msg, data }`，`code=401` 时重新登录。

## 构建与版本管理

- `right-hand-web/admin/node_modules/`、`dist/`、`.next/` 等构建产物不提交。
- 生产部署由部署流程单独构建并将 `dist/` 交给 Nginx 托管。
- 本仓库的完整前端与后端目录说明见根目录 `AGENTS.md`。
