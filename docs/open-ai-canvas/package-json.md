# open-ai-canvas `web/package.json` 说明

> 文件：`/Users/byte/Downloads/open-ai-canvas-main/web/package.json`
> 规模：68 个运行时依赖、16 个开发依赖、40 个 overrides。
> 锁文件：`bun.lock`；测试框架：`bun:test`；构建：Vite 8。
> 包管理器：`bun@1.3.9`（`packageManager` 字段）。

## 1. 基本信息

| 字段 | 值 | 说明 |
| --- | --- | --- |
| `name` | `yingce` | 包名（影策） |
| `version` | `0.1.0` | 版本 |
| `private` | `true` | 不发布 |
| `type` | `module` | ESM |
| `packageManager` | `bun@1.3.9` | 锁定 bun 版本 |
| `engines` | 无 | Node 版本未声明，需自行锁定 |

配套文件：`bun.lock`（依赖锁定）、`bunfig.toml`（测试 preload 指向 `./test/preload-locale.ts`，固定中文 locale）。

## 2. scripts（命令与用途）

| 命令 | 实际执行 | 说明 |
| --- | --- | --- |
| `dev` | `vite --host 0.0.0.0 --port 3000` | 开发服务器（监听 0.0.0.0:3000） |
| `build` | `tsc --noEmit && vite build` | 先全量类型检查再打包 |
| `typecheck` | `tsc --noEmit` | 类型检查 |
| `lint` | `eslint src test` | ESLint 9 |
| `format` | `prettier --write .` | 格式化 |
| `format:check` | `prettier --check .` | 格式检查（CI） |
| `pretest` | `bun test` 固定 8 个测试 + canvas-grid-viewport | npm 生命周期前置钩子 |
| `test` | `bun test --timeout 15000` | 全量测试（bun 内建测试器） |
| `test:canvas` | `bun test` 三个画布专项 | 画布性能/标题交互/空间索引 |
| `test:previs:e2e` | `bun scripts/previs-p0-chrome-e2e.mjs` | 真实 Chrome E2E（脚本只用 node 内置模块） |
| `start` | `vite preview --host 0.0.0.0 --port 3000` | 预览构建产物 |

注意：`pretest` 里的测试文件列表是硬编码的，删除或移动测试文件必须同步修改。

## 3. dependencies（68）

### 3.1 框架与 UI

| 包 | 版本 | 用途 |
| --- | --- | --- |
| `react` / `react-dom` | `19.2.7`（精确） | React 运行时 |
| `react-router` | `^8.2.0` | 路由 |
| `antd` | `^6.5.1` | Ant Design 6 |
| `@ant-design/icons` | `^6.3.2` | AntD 图标 |
| `@ant-design/x` | `^2.9.0` | AntD AI 对话组件 |
| `@lobehub/icons` | `5.16.0`（精确） | 模型厂商图标 |
| `lucide-react` | `^1.25.0` | 通用图标 |
| `shadcn` | `^4.13.1` | shadcn CLI/样式 |
| `class-variance-authority` | `^0.7.1` | 变体样式 |
| `clsx` / `tailwind-merge` | `^2.1.1` / `^3.6.0` | className 合并 |
| `tailwindcss` | `^4.3.3` | Tailwind 4 |
| `tw-animate-css` | `^1.4.0` | Tailwind 动画 |
| `react-aria-components` | `^1.21.1` | 无样式可访问组件 |

### 3.2 画布、绘图与 3D

| 包 | 版本 | 用途 |
| --- | --- | --- |
| `leafer-ui` | `^2.2.7` | LeaferJS 图形层（连线/选框/参考线） |
| `tldraw` | `5.2.5`（精确） | 绘图编辑器（需授权） |
| `@excalidraw/excalidraw` | `0.18.1`（精确） | Excalidraw 绘图编辑器 |
| `three` | `^0.185.1` | 3D 基础 |
| `three-stdlib` | `^2.36.1` | Three 工具库 |
| `@react-three/fiber` | `^9.6.1` | R3F 渲染器（previs） |
| `@react-three/drei` | `^10.7.7` | R3F 辅助组件 |
| `pixi.js` | `6.5.10`（精确） | 2D 渲染（Live2D 头像） |
| `pixi-live2d-display` | `0.4.0`（精确） | Live2D 显示 |

### 3.3 编辑器与代码

| 包 | 版本 | 用途 |
| --- | --- | --- |
| `@tiptap/core` 及 10 个扩展（character-count / color / highlight / placeholder / text-align / text-style / extensions / pm / react / starter-kit） | `3.28.0`（精确） | 富文本编辑器 |
| `@uiw/react-codemirror` | `^4.25.11` | CodeMirror React 封装 |
| `@codemirror/lang-json` | `^6.0.2` | JSON 语言支持 |

### 3.4 媒体、AI 与本地处理

| 包 | 版本 | 用途 |
| --- | --- | --- |
| `@ffmpeg/core` / `@ffmpeg/ffmpeg` / `@ffmpeg/util` | `0.12.10` / `^0.12.15` / `^0.12.2` | 浏览器端 FFmpeg |
| `@mediapipe/tasks-vision` | `^1.0.1` | 人脸/姿态/手势视觉 |
| `@vidstack/react` | `1.15.6`（精确） | 视频播放器 |
| `demucs-web` | `1.0.2`（精确） | 浏览器端人声/伴奏分离 |
| `onnxruntime-web` | `1.31.1`（精确） | 浏览器端 ONNX 推理 |
| `mammoth` | `^1.12.0` | DOCX 解析 |
| `papaparse` | `5.7.0`（精确） | CSV 解析 |
| `file-saver` | `^2.0.5` | 文件保存 |
| `fflate` | `^0.8.3` | 压缩/解压 |

### 3.5 消息、Markdown、动效与 i18n

| 包 | 版本 | 用途 |
| --- | --- | --- |
| `streamdown` / `@streamdown/code` | `^2.5.0` / `^1.1.1` | 流式 Markdown 渲染 |
| `react-markdown` / `remark-gfm` | `^10.1.0` / `^4.0.1` | Markdown/GFM |
| `motion` | `^12.42.2` | 动画 |
| `i18next` / `react-i18next` | `^26.7.1` / `^17.1.12` | 国际化 |
| `@fontsource-variable/inter` / `jetbrains-mono` | `^5.3.0` | 字体 |

### 3.6 状态、数据与工具

| 包 | 版本 | 用途 |
| --- | --- | --- |
| `zustand` | `^5.0.14` | 全局状态 |
| `@tanstack/react-query` | `^5.101.2` | 请求缓存 |
| `@tanstack/react-virtual` | `^3.14.8` | 虚拟滚动 |
| `idb` / `localforage` | `8.0.3` / `^1.10.0` | IndexedDB/本地存储 |
| `axios` | `^1.18.1` | HTTP 客户端 |
| `dayjs` | `^1.11.21` | 日期时间 |
| `nanoid` | `^6.0.0` | ID 生成 |
| `json-canonicalize` | `2.0.0`（精确） | JSON 规范化（状态哈希） |
| `copy-to-clipboard` | `^4.0.2` | 复制 |
| `recharts` | `^3.9.2` | 图表 |

## 4. devDependencies（16）

| 分类 | 包 | 版本 |
| --- | --- | --- |
| 构建 | `vite` `^8.1.5`、`@vitejs/plugin-react` `^6.0.3`、`typescript` `^7.0.2` | |
| Lint | `eslint` `9.39.5`、`@babel/core` `7.29.7`、`@babel/eslint-parser` `7.28.6`、`@babel/preset-typescript` `7.28.5` | |
| CSS | `@tailwindcss/postcss` `^4.3.3` | |
| 测试 | `happy-dom` `20.14.6` | |
| 格式化 | `prettier` `^3.9.5` | |
| 类型 | `@types/node` `^20.19.43`、`@types/react` `19.2.17`、`@types/react-dom` `19.2.3`、`@types/three` `0.185.4`、`@types/file-saver`、`@types/papaparse` | |

补充：bun 内建测试器不需要 vitest/jest；`bunfig.toml` 通过 `[test] preload` 在测试前固定 locale。

## 5. overrides（40）

### 5.1 安全/兼容锁定（6）

| 包 | 锁定版本 |
| --- | --- |
| `@babel/core` | `7.29.7` |
| `form-data` | `4.0.6` |
| `hono` | `4.12.30` |
| `js-yaml` | `4.3.0` |
| `prismjs` | `1.30.0` |
| `qs` | `6.15.3` |

### 5.2 TipTap 全家族统一（34 项）

把 `@tiptap/core` 及其全部子扩展（包括间接依赖的 blockquote、bold、bubble-menu、code、code-block、document、dropcursor、floating-menu、heading、link、list、list-item、ordered-list、paragraph、strike、text、underline、starter-kit 等）强制锁定到 **`3.28.0`**，避免子依赖版本漂移导致 ProseMirror 崩溃。

## 6. 关键特征与风险

1. **工具链为 bun 全家桶**：`bun install` / `bun run` / `bun test`，锁文件 `bun.lock`；CI 建议 `bun install --frozen-lockfile`。测试文件全部 `import ... from "bun:test"`，切 npm 需要先迁移测试运行器。
2. **无 `engines` 字段**：Node 版本未声明，建议补 `.nvmrc` 或 `engines`，避免与 Vite 8 / TS 7 不兼容。
3. **版本非常激进**：`typescript ^7.0.2`、`vite ^8.1.5`、`react 19.2.7`，升级前需确认插件链兼容。
4. **大量精确锁定**：画布/媒体/编辑器核心包（tldraw、excalidraw、ffmpeg core、vidstack、demucs、onnxruntime、pixi、tiptap 全家、papaparse、json-canonicalize）都是精确版本，升级需人工回归。
5. **重资源依赖**：FFmpeg WASM、ONNX Runtime、MediaPipe、Live2D、tldraw/Excalidraw 会显著影响构建体积和首屏，需要按路由懒加载。
6. **许可风险**：`tldraw` 为商业许可（需 license key）、Live2D 模型与字体需确认再分发授权。
7. **`pretest` 硬编码列表**：移动测试文件时必须同步修改 `package.json`。
8. **40 个 overrides**：npm 同样支持（≥8.3），若迁移到 npm，overrides 可原样保留。
