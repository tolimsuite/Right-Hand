# aid-studio `frontend/web/package.json` 说明

> 文件：`/Users/byte/Downloads/aid-studio-main/frontend/web/package.json`
> 规模：36 个运行时依赖、15 个开发依赖、0 个 overrides。
> 锁文件：`package-lock.json`（npm）；测试框架：Vitest；框架：Next.js 16。

## 1. 基本信息

| 字段 | 值 | 说明 |
| --- | --- | --- |
| `name` | `aid-pc-reset` | 包名 |
| `version` | `0.1.0` | 版本 |
| `private` | `true` | 不发布到 npm |
| `packageManager` | `npm@10.9.4` | 锁定 npm 版本（Corepack 用途） |
| `engines` | `node 22.22.0`、`npm 10.9.4` | 运行时硬约束 |
| `devEngines` | node / npm，`onFail: "error"` | 开发环境不匹配直接报错 |

特点：Node 版本被三处强约束——`engines`、`devEngines`、`preinstall` 的 `scripts/check-node-version.mjs`。迁移到其他 Node 版本必须先改这三处，否则安装即失败。

## 2. scripts（命令与用途）

| 命令 | 实际执行 | 说明 |
| --- | --- | --- |
| `preinstall` | `node scripts/check-node-version.mjs` | 安装前校验 Node 版本 |
| `predev` | check-node-version + prepare-imgly-background-removal + prepare-studio-emotion-vision + prepare-director-models | 开发前准备本地模型/资源 |
| `dev` | `node scripts/dev-with-canvas-ws.mjs` | 启动 Next 开发服务器 + 画布 WebSocket 服务 |
| `prebuild` | 同 predev 的三项准备 | 构建前准备资源 |
| `build` | `node scripts/next-with-node-runtime.mjs build` | Next 构建（Node runtime 包装） |
| `pregenerate` | 同 predev 的三项准备 | 静态导出前准备 |
| `generate` | `node scripts/generate-static.mjs` | 静态站点生成/导出 |
| `start` | `node scripts/next-with-node-runtime.mjs start` | 生产启动（Node runtime） |
| `lint` | `eslint` | ESLint 9 |
| `typecheck` | `tsc --noEmit` | 主工程类型检查 |
| `typecheck:test` | `tsc --noEmit -p tsconfig.test.json` | 测试工程类型检查 |
| `test` | `vitest run` | Vitest 单次运行 |
| `check` | `npm run typecheck && npm test` | 提交前检查组合 |

注意：npm 会自动执行 `pre*` 钩子，因此 `npm run dev/build/generate` 前一定会先跑资源准备脚本；这些脚本依赖 Node 22.22.0。

## 3. dependencies（36）

### 3.1 框架与 UI

| 包 | 版本 | 用途 |
| --- | --- | --- |
| `next` | `16.3.0`（精确） | Next.js 框架 |
| `react` / `react-dom` | `19.2.8`（精确） | React 运行时 |
| `antd` | `^6.6.0` | Ant Design 6 组件库 |
| `@ant-design/icons` | `^6.3.2` | AntD 图标 |
| `@ant-design/nextjs-registry` | `^1.3.0` | AntD 与 Next App Router 的样式收集 |

### 3.2 画布与 3D

| 包 | 版本 | 用途 |
| --- | --- | --- |
| `@xyflow/react` | `^12.11.3` | 自由画布/节点图引擎（Studio 画布） |
| `three` | `^0.185.1` | 3D 基础库 |
| `@react-three/fiber` | `^9.7.0` | React 版 Three 渲染器 |
| `@react-three/drei` | `^10.7.8` | R3F 辅助组件（导演台、灯光、表情场景） |

### 3.3 编辑器与富文本

| 包 | 版本 | 用途 |
| --- | --- | --- |
| `@tiptap/core` | `^3.31.2` | 富文本核心 |
| `@tiptap/react` / `@tiptap/pm` | `^3.31.2` | React 绑定与 ProseMirror |
| `@tiptap/extension-*`（document / hard-break / paragraph / placeholder / text） | `^3.31.2` | 拆分安装的扩展 |
| `quill` | `^2.0.3` | 另一套富文本编辑器（部分旧组件使用） |

### 3.4 媒体处理

| 包 | 版本 | 用途 |
| --- | --- | --- |
| `mediabunny` | `1.65.2`（精确） | 浏览器端媒体封装/转码 |
| `@webav/av-canvas` / `av-cliper` / `av-recorder` | `^1.2.8` | WebAV 视频合成、裁剪、录制 |
| `@imgly/background-removal` | `^1.7.0` | 浏览器端抠图（predev 会准备本地资源） |
| `@mediapipe/tasks-vision` | `0.10.32`（精确） | 人脸/姿态视觉任务 |
| `pako` | `^3.0.1` | zlib 压缩（分镜/画布打包） |
| `qrcode` | `^1.5.4` | 二维码生成 |

### 3.5 交互与动效

| 包 | 版本 | 用途 |
| --- | --- | --- |
| `sortablejs` / `react-sortablejs` | `^1.15.7` / `^6.1.4` | 拖拽排序 |
| `driver.js` | `^1.8.0` | 新手引导/聚光灯 Tour |
| `masonic` | `^4.1.0` | 虚拟化瀑布流（案例广场） |
| `gsap` | `^3.15.0` | 动效 |

### 3.6 状态与数据

| 包 | 版本 | 用途 |
| --- | --- | --- |
| `zustand` | `^5.0.15` | 全局状态 |
| `axios` | `^1.19.0` | HTTP 客户端 |
| `dayjs` | `^1.11.21` | 日期时间 |
| `@noble/hashes` | `1.8.0`（精确） | 哈希/加密工具 |

## 4. devDependencies（15）

| 分类 | 包 | 版本 |
| --- | --- | --- |
| 构建 | `typescript` `^5`、`tailwindcss` `^4`、`@tailwindcss/postcss` `^4`、`postcss-pxtorem` `^6.1.0` | |
| Lint | `eslint` `^9`、`eslint-config-next` `16.3.0` | |
| 测试 | `vitest` `^4.1.10`、`jsdom` `^26.1.0` | |
| 类型 | `@types/node` `^20`、`@types/react` / `@types/react-dom` `^19`、`@types/three` `^0.185.4`、`@types/pako`、`@types/qrcode`、`@types/sortablejs` | |

补充：
- 测试配置在 `vitest.config.mts`，DOM 环境用 `jsdom`。
- Tailwind 4 走 PostCSS 插件（`@tailwindcss/postcss`），`postcss-pxtorem` 负责 px→rem。
- 无 `overrides`；依赖版本由 `package-lock.json` 固定。

## 5. 关键特征与风险

1. **Node 版本强绑定 22.22.0**：`preinstall` + `engines` + `devEngines` 三重校验，换版本需同步修改脚本。
2. **构建前资源准备**：`predev/prebuild/pregenerate` 会下载/生成本地模型（抠图、表情视觉、导演模型），CI 需要能访问对应资源。
3. **双富文本栈**：TipTap 与 Quill 并存，迁移时注意体积与样式冲突。
4. **画布引擎是 `@xyflow/react`**，与 open-ai-canvas 的自研 DOM + LeaferJS 不同。
5. **精确版本锁定**：`next`、`react`、`react-dom`、`mediabunny`、`@mediapipe/tasks-vision`、`@noble/hashes` 均为精确版本，升级需人工验证。
6. **无 overrides**：依赖树完全由 `package-lock.json` 决定，`npm ci` 可复现。
