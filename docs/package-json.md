# Right-Hand `package.json` 说明

状态：前端工程骨架已初始化到 `right-hand-web/`，依赖已安装并生成 npm 锁文件；尚无可运行页面、路由、布局、测试或后端契约。本文记录当前版本基线与后续依赖决策。前端框架固定为 `@umijs/max`。

配套文档：[canvas-agent-flow-components.md](canvas-agent-flow-components.md)、[components-inventory.md](components-inventory.md)、[hooks-and-dependencies.md](hooks-and-dependencies.md)、[studio-canvas-files.md](studio-canvas-files.md)。

## 1. 基本信息

| 字段 | 建议值 | 说明 |
| --- | --- | --- |
| `name` | `right-hand-web` | Web 应用包名 |
| `version` | `0.1.0` | 初始版本 |
| `private` | `true` | 不发布 npm |
| `packageManager` | `npm@11.21.3` | 按当前本机 npm 锁定 |
| `engines.node` | `26.15.0` | 按当前本机 Node 锁定 |
| `engines.npm` | `11.21.3` | 按当前本机 npm 锁定 |
| 框架 | UmiJS Max 4（`@umijs/max@4.7.46`） | 约定式路由、`src/app.tsx` 运行时、`src/layouts/index.tsx` 布局和 Umi 构建链 |
| 语言 | TypeScript 5 | 全量类型检查 |
| 测试 | Vitest 4.0.18 + jsdom | 已在 Node 26.15.0 / npm 11.21.3 下完成安装验证；升级前重新验证 |

不采用 `open-ai-canvas` 的 Bun + Vite 组合作为主基线。`@umijs/max` 负责路由、构建、运行时入口、布局和请求能力；画布、Agent 和流程组件继续采用 `aid-studio` 的职责拆分，但不继承其文件路由实现。源码根为 `src/`，Umi 使用约定式 `src/pages` 路由，七步创作页面放在 `src/pages/create/*`，运行时入口是 `src/app.tsx`，应用布局是 `src/layouts/index.tsx`。

采用 `@umijs/max@4.7.46`。该版本的包元数据仍声明 `antd ^4.20.6` 作为兼容依赖，但 Umi 的 Ant Design 插件会优先解析应用声明的 `antd`，并明确支持 Ant Design 6；因此应用必须显式声明 `antd@^6`，并在安装后用 `npm ls antd` 验证不会把 Ant Design 4 暴露给应用代码。候选 `package.json` 使用 npm `overrides` 把 `@umijs/max` 的 Ant Design 兼容依赖对齐到根依赖；若实际安装仍出现重复版本，则先修正依赖树，不能带着两个 Ant Design 版本实现。`@ant-design/x` 只作为同体系展示层，不引入其他框架专属样式适配包。

使用 Max 的约定式路由、布局和请求配置，但不启用登录态：不创建 `src/access.ts`，不配置 `access` 路由权限、`loginPath` 或认证型 `initialState`；当前匿名工作区由 `LocalWorkspaceProvider` 和项目 API 承担。

当前前端不接登录：不包含登录页、注册、找回密码、账号设置或认证路由守卫；默认匿名本地工作区。`auth` 相关 UI 和路由不在本基线，后端认证接口如保留也不接入当前前端。

## 2. scripts

| 命令 | 建议执行 | 用途 |
| --- | --- | --- |
| `dev` | `max dev` | Max 本地开发服务器；画布 WebSocket 服务在需要时另加 `dev:canvas-ws` |
| `dev:canvas-ws` | `node scripts/dev-with-canvas-ws.mjs` | 包装 `max dev` 与独立画布 WebSocket，仅在本地需要时启用 |
| `build` | `max build` | Max 生产构建，默认输出 `dist/` |
| `start` | `max preview` | 本地预览生产产物，不作为生产服务器部署方案 |
| `setup` | `max setup` | 生成 `.umi` 临时类型与入口；配置或路由变化后手动执行 |
| `postinstall` | `max setup` | 安装后自动生成运行时代码，保证 `typecheck` 首次可运行 |
| `lint` | `max lint` | 使用 Max/Umi 预设的 ESLint 规则 |
| `typecheck` | `tsc --noEmit` | 主工程类型检查 |
| `test` | `vitest run` | 单次测试 |
| `test:watch` | `vitest` | 开发期测试 |
| `test:e2e` | `playwright test` | 首份端到端测试落地后加入 |
| `check` | `npm run typecheck && npm run lint && npm test` | 提交前检查组合 |

暂不加入 `db:migrate`、`worker` 等脚本。后端语言、数据库和部署方式尚未决定，不能在空仓库里预造命令。Umi 的 `generate` 仅用于脚手架生成，不作为业务构建脚本。

`max lint` 还需要工程根级的 `.eslintrc.js`；没有该文件时，TSX/ESM 文件会被当成脚本解析并失败。第一份实现应提交最小配置：

```js
module.exports = {
  extends: [require.resolve('@umijs/max/eslint')],
};
```

`aid-studio` 的 `predev/prebuild` 会下载或生成抠图、表情视觉和导演模型资源；Right-Hand 不继承这套隐式下载。重型资源必须按需安装、显式版本化，并能离线复现。`postinstall` 只允许执行 `max setup` 这类本地代码生成，不得下载模型、字体或素材。

## 3. 核心依赖

### 3.1 框架与 UI

| 包 | 候选版本 | 用途 | 决策 |
| --- | --- | --- | --- |
| `@umijs/max` | `4.7.46` | 约定式路由、布局、请求、运行时入口与构建 | 采用；不单独声明 `umi`，Max 会检查并拒绝重复依赖 |
| `react` / `react-dom` | `19.2.8` | UI 运行时 | 采用，精确锁定 |
| `antd` | `^6.6.0` | 组件库 | 采用，唯一基础组件库 |
| `@ant-design/icons` | `^6.3.2` | 图标 | 采用 |
| `@ant-design/x` | `^2.9.0` | Agent 消息与输入展示 primitive | 采用；不持有会话状态 |
| `antd-style` | `^4.1.0` | Ant Design 6 的 CSS-in-JS 与主题 token 适配 | 采用；只消费同一套 token，不是第二套组件/设计体系 |
| `antd-img-crop` | `^4.30.0` | 图片上传前裁剪与比例处理 | 采用；封装为独立上传组件，不扩展为画布编辑引擎 |

### 3.2 画布与状态

| 包 | 候选版本 | 用途 | 决策 |
| --- | --- | --- | --- |
| `@xyflow/react` | `^12.11.3` | 唯一画布引擎 | 采用 |
| `zustand` | `^5.0.15` | 画布/Agent 功能 store | 采用 |

### 3.3 富文本

| 包 | 候选版本 | 用途 | 决策 |
| --- | --- | --- | --- |
| `@tiptap/core` | `^3.31.2` | 富文本核心 | 采用 |
| `@tiptap/react` / `@tiptap/pm` | `^3.31.2` | React 绑定与 ProseMirror | 采用 |
| `@tiptap/starter-kit` | `^3.31.2` | 基础节点与标记 | 采用 |
| `@tiptap/extension-placeholder` | `^3.31.2` | 空态提示 | 采用 |

不引入 Quill。`aid-studio` 的 Quill 路径属于旧组件兼容，不作为 Right-Hand 的第二套富文本栈。

### 3.4 请求、时间与校验

| 包 | 候选版本 | 用途 | 决策 |
| --- | --- | --- | --- |
| `axios` | `^1.19.0` | HTTP 客户端 | 采用；统一超时、取消、错误映射 |
| `dayjs` | `^1.11.21` | 日期时间 | 采用；UTC 存储，本地展示 |
| schema validator | Phase 0 决定 | API/事件载荷校验 | 只选一个；不在本文锁定具体包 |

### 3.5 测试与构建

| 包 | 候选版本 | 用途 |
| --- | --- | --- |
| `typescript` | `^5` | 类型检查 |
| `eslint` | `^8.57.1` | Lint；与 Umi 4 的 lint 预设保持兼容 |
| `@umijs/lint` | `4.7.46` | Umi ESLint/stylelint 规则预设 |
| `vitest` | `4.0.18` | 单元/集成测试；当前基线锁定，升级前重新验证 |
| `jsdom` | `^26.1.0` | DOM 测试环境 |
| `@types/node` | `^26.6.12` | Node 类型，与 Node 26 运行时对齐 |
| `@types/react` / `@types/react-dom` | `^19` | React 类型 |

## 4. 已确认需要的扩展依赖

以下依赖已确认需要，纳入基线；对应功能可以按阶段启用，重型浏览器能力按需懒加载，但不能从 `package.json` 中省略。`antd-style` 与 `antd-img-crop` 也属于已确认依赖，前者服务主题与样式适配，后者只服务上传前裁剪。

| 能力 | 必需包 | 版本基线 | 说明 |
| --- | --- | --- | --- |
| 3D 导演/预演 | `three`、`@react-three/fiber`、`@react-three/drei` | `^0.185.1`、`^9.7.0`、`^10.7.8` | 路由级懒加载，不进入首屏 |
| 浏览器媒体封装 | `mediabunny`、`@webav/av-canvas`、`@webav/av-cliper`、`@webav/av-recorder` | `1.65.2`、`^1.2.8`、`^1.2.8`、`^1.2.8` | 媒体工作台与合成 |
| 背景移除 | `@imgly/background-removal` | `^1.7.0` | 资源显式版本化，不做隐式下载 |
| 视觉/姿态 | `@mediapipe/tasks-vision` | `0.10.32` | 需模型与许可审计 |
| Live2D | `pixi.js`、`pixi-live2d-display` | `6.5.10`、`0.4.0` | 只用于 Live2D 头像层，不作为画布引擎 |
| Agent 展示 | `@ant-design/x` | `^2.9.0` | 只用于消息/输入展示 primitive；会话运行时仍是 `AssistantSessionRuntime` |
| 样式适配 | `antd-style` | `^4.1.0` | 消费 Ant Design token；不建立第二套 token 或组件库 |
| 上传裁剪 | `antd-img-crop` | `^4.30.0` | 图片上传前裁剪；用于 `StudioImageCropUpload`，不作为画布裁剪引擎 |
| 动效 | `gsap` | `^3.15.0` | 唯一 JavaScript 动画引擎；简单状态用 CSS |
| 拖拽排序 | `sortablejs`、`react-sortablejs` | `^1.15.7`、`^6.1.4` | 流程步骤、列表排序 |
| 瀑布流 | `masonic` | `^4.1.0` | 资产/画廊虚拟化 |
| 压缩与分享 | `pako`、`qrcode` | `^3.0.1`、`^1.5.4` | 便携传输、分享码 |

对应开发类型：

| 包 | 版本基线 |
| --- | --- |
| `@types/three` | `^0.185.4` |
| `@types/pako` | `^2.0.4` |
| `@types/qrcode` | `^1.5.6` |
| `@types/sortablejs` | `^1.15.9` |

## 5. 明确不加入主依赖

| 包/类别 | 原因 |
| --- | --- |
| `quill` | 与 TipTap 重复 |
| `tldraw`、`@excalidraw/excalidraw` | 引入第二套画布/绘图引擎，且有商业/许可条款 |
| `leafer-ui` | `open-ai-canvas` 的 DOM 画布依赖，不采用 |
| `shadcn`、`react-aria-components` | 与 Ant Design 基础体系重复 |
| `motion` | 已选择 GSAP，不引入第二套动画引擎 |
| `driver.js` | 首次引导改用 Ant Design Tour，不增加第二套 tour 运行时 |
| `@ffmpeg/*`、`onnxruntime-web`、`demucs-web` | 重型浏览器运行时，P2 且按需 |
| `i18next` / `react-i18next` | 产品国际化需求未确认，不在首版基线 |
| 支付、电商、推荐、案例广场相关包 | 不属于 V1 |

`open-ai-canvas` 的缺口页面直接依赖 `@tanstack/react-query`、`react-i18next`、`lucide-react`、`file-saver`、`localforage`、`nanoid` 等实现细节。Right-Hand 只借信息架构，默认用 Ant Design、`axios`、Zustand、`crypto.randomUUID()` 和浏览器下载能力重写，不把这些包加入基线；若未来决定整组件直接复用，必须另行做依赖、许可和体积评审。

## 6. 版本与锁定策略

- 只使用 npm，保留一个 `package-lock.json`；不得同时提交 Bun lockfile。工程根必须提供 `.npmrc`：

```ini
engine-strict=true
```

否则 Node/npm 版本不匹配时 npm 只警告、不失败。
- `@umijs/max`、`react`、`react-dom` 建议精确锁定，避免运行时、路由和 React 类型漂移。
- `antd` 与 `@ant-design/x` 必须按同一 Ant Design 大版本验证；`@umijs/max` 的兼容依赖由 `overrides` 对齐，不能把 Ant Design 4 暴露给业务代码。
- UI、图标、TipTap 扩展可以使用 `^`，但由 lockfile 固定实际版本。
- TypeScript 主版本升级必须单独验证 Max、Umi 生成的类型、ESLint、Vitest 与编辑器插件。
- 任何新增依赖必须说明：使用方、替代方案、体积影响、许可、维护状态和移除条件。
- 不在 `package.json` 里写环境特定 URL、token、模型路径或私有 registry 凭证。

## 7. 候选 `package.json` 骨架

以下内容与 `right-hand-web/package.json` 的初始化基线一致：

```json
{
  "name": "right-hand-web",
  "version": "0.1.0",
  "private": true,
  "packageManager": "npm@11.21.3",
  "engines": {
    "node": "26.15.0",
    "npm": "11.21.3"
  },
  "scripts": {
    "dev": "max dev",
    "build": "max build",
    "start": "max preview",
    "setup": "max setup",
    "postinstall": "max setup",
    "lint": "max lint",
    "typecheck": "tsc --noEmit",
    "test": "vitest run",
    "test:watch": "vitest",
    "check": "npm run typecheck && npm run lint && npm test"
  },
  "dependencies": {
    "@ant-design/icons": "^6.3.2",
    "@umijs/max": "4.7.46",
    "@ant-design/x": "^2.9.0",
    "@imgly/background-removal": "^1.7.0",
    "@mediapipe/tasks-vision": "0.10.32",
    "@react-three/drei": "^10.7.8",
    "@react-three/fiber": "^9.7.0",
    "@tiptap/core": "^3.31.2",
    "@tiptap/extension-placeholder": "^3.31.2",
    "@tiptap/pm": "^3.31.2",
    "@tiptap/react": "^3.31.2",
    "@tiptap/starter-kit": "^3.31.2",
    "@webav/av-canvas": "^1.2.8",
    "@webav/av-cliper": "^1.2.8",
    "@webav/av-recorder": "^1.2.8",
    "@xyflow/react": "^12.11.3",
    "antd": "^6.6.0",
    "antd-img-crop": "^4.30.0",
    "antd-style": "^4.1.0",
    "axios": "^1.19.0",
    "dayjs": "^1.11.21",
    "gsap": "^3.15.0",
    "masonic": "^4.1.0",
    "mediabunny": "1.65.2",
    "pako": "^3.0.1",
    "pixi-live2d-display": "0.4.0",
    "pixi.js": "6.5.10",
    "qrcode": "^1.5.4",
    "react": "19.2.8",
    "react-dom": "19.2.8",
    "react-sortablejs": "^6.1.4",
    "sortablejs": "^1.15.7",
    "three": "^0.185.1",
    "zustand": "^5.0.15"
  },
  "devDependencies": {
    "@umijs/lint": "4.7.46",
    "@types/node": "^26.6.12",
    "@types/pako": "^2.0.4",
    "@types/qrcode": "^1.5.6",
    "@types/react": "^19",
    "@types/react-dom": "^19",
    "@types/sortablejs": "^1.15.9",
    "@types/three": "^0.185.4",
    "eslint": "^8.57.1",
    "jsdom": "^26.1.0",
    "typescript": "^5",
    "vitest": "4.0.18"
  },
  "overrides": {
    "@umijs/max": {
      "antd": "$antd"
    }
  }
}
```

## 8. 与两个参考项目的取舍

| 维度 | `aid-studio` | `open-ai-canvas` | Right-Hand |
| --- | --- | --- | --- |
| 包管理器 | npm | bun | npm |
| 构建 | 参考原生构建 | Vite 8 | `@umijs/max` 4.7.46 |
| 画布 | `@xyflow/react` | 自研 DOM + LeaferJS | `@xyflow/react` |
| 富文本 | TipTap + Quill | TipTap | 只用 TipTap |
| Agent UI | 自定义 Assistant 组件 | Ant Design X + 自定义云端 Agent | `@ant-design/x` 展示层 + 自定义 `AssistantSessionRuntime` |
| 运行时依赖量 | 36 | 68 + 40 overrides | 先保持最小核心，按阶段增加 |
| 测试 | Vitest | bun:test | Vitest |

## 9. 风险

- **Node 精确锁定**：`engines`、`packageManager`、CI 必须一致；同时提交 `.npmrc` 的 `engine-strict=true`，否则版本不一致只会产生 `EBADENGINE` 警告。
- **隐式资源下载**：不继承 `predev/prebuild` 下载模型的做法；模型和素材必须显式版本化。
- **重复组件体系**：Ant Design 与 `@ant-design/x` 属于同一体系，可以使用；shadcn、React Aria 不能并存。
- **样式体系**：`antd-style` 只作为 Ant Design token 的 CSS-in-JS 适配；不得同时建立另一套颜色、间距、圆角或组件 token。
- **裁剪职责**：`antd-img-crop` 只处理上传前裁剪；节点内的扩图、蒙版、重绘仍按图像操作链实现，不能把上传裁剪组件当作画布编辑器。
- **重复富文本/画布**：TipTap + Quill、React Flow + Leafer 都会造成不可接受的双实现。
- **Agent 双运行时**：`@ant-design/x` 只提供消息/输入展示，不得再建第二套会话、审批、预算或产物状态。
- **动画引擎**：只使用 GSAP；不要同时引入 Motion 或临时动画运行时。
- **重资源首屏**：3D、媒体、FFmpeg、ONNX、Live2D 必须路由级懒加载。
- **许可**：tldraw、Live2D、字体、模型和品牌资源需要单独审计；MIT 只覆盖代码仓库本身。
- **版本漂移**：没有 `AGENTS.md` 记录的精确版本和验证命令，不得开始实现。
- **Vitest 解析**：当前基线锁定 `vitest@4.0.18`，并已在 Node 26.15.0 / npm 11.21.3 下完成安装验证；升级前先重新生成并验证 lockfile。
- **Max 与 Ant Design 版本**：`@umijs/max@4.7.46` 的元数据仍带 Ant Design 4 兼容依赖；必须显式声明 Ant Design 6、配置 overrides，并以 `npm ls antd` 确认业务依赖树只有 6.x。安装异常时先修正依赖，不要用双版本运行。
- **生成目录**：`.umi/` 是 `max setup` 生成物，不手改、不提交；路由或配置变化后重新生成再类型检查。
- **路由约定**：页面放 `src/pages`，应用壳放 `src/layouts/index.tsx`，运行时放 `src/app.tsx`；不要建立 `app/` 页面目录。
- **无登录约束**：不启用 Max access 路由守卫，不创建 `src/access.ts`，不配置 `loginPath`；匿名本地工作区不是认证态。

## 10. 验证

当前已初始化 `right-hand-web/package.json`、依赖和锁文件。可运行的引导验证命令为：

```text
cd right-hand-web
npm ci
npm run setup
npm ls antd
```

`typecheck`、`lint`、`test` 和 `build` 依赖尚未落地的工程配置、源码和测试文件，当前不视为可执行验证。任何未运行的检查都必须明确标记为未运行，不能报告为通过。
