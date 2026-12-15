# Right-Hand 前端依赖与运行基线

状态：`right-hand-web/` 已落地 UmiJS Max 前端，并完整保留 `aid-studio-main/frontend/web/components` 的 fork。画布、节点卡片、Agent 面板、流程编排组件、编辑器与媒体工具均来自参考项目，本地只增加 Umi/Next shim、匿名本地运行时和适配层。当前应用只挂载自由画布，流程编排组件保留为源码素材，不作为产品入口。

当前已接通：

- `/`：自由画布，使用真实 `StudioWorkspace`、`StudioCanvas`、节点卡片、工具栏和侧栏；当前唯一 Umi 路由。
- 流程编排组件：fork 的七步流程与编排组件保留在源码中，但当前不注册流程路由、不挂载流程运行时，也不露出流程画布或流程创作入口。参考项目的 `/create/*` 未迁移为 Umi 路由。
- 匿名 Agent：使用真实 `AgentConversationPanel` 壳和本地会话状态；无登录门禁，只提案新增自由画布节点。
- 本地积分：顶栏保留独立积分入口，展示固定的本地体验额度；不调用账户、积分或充值接口，也不产生真实扣费。
- 本地持久化：画布布局、节点和提示词写入浏览器 `localStorage`。

当前未接通：后端 API、认证、协作同步、远程任务、模型报价、生产计费和真实 Agent 服务。真实服务端 Agent 路径仍保留在 fork 组件中，只是匿名本地页面不会调用。登录、注册、找回密码、账户设置、退出登录、登录设备、通知和充值宿主组件均保留为 fork 源码，不挂载到当前路由。

配套文档：[canvas-agent-flow-components.md](canvas-agent-flow-components.md)、[components-inventory.md](components-inventory.md)、[hooks-and-dependencies.md](hooks-and-dependencies.md)、[studio-canvas-files.md](studio-canvas-files.md)。

## 1. 基本信息

| 字段 | 实际值 | 说明 |
| --- | --- | --- |
| 包名 | `right-hand-web` | Web 应用包 |
| 版本 | `0.1.0` | 初始版本 |
| 包管理器 | `npm@11.21.3` | 按本机版本锁定 |
| Node | `26.15.0` | `engines`、`.nvmrc`、CI 必须一致 |
| 框架 | `@umijs/max@4.7.46` | 约定式路由、应用运行时、布局和构建 |
| React | `react@19.2.8` / `react-dom@19.2.8` | 精确锁定 |
| UI | `antd@6.7.3` | 锁文件解析结果；Umi 和 `@ant-design/x` 均 deduped 到该版本 |
| 画布 | `@xyflow/react@12.12.1` | 唯一画布引擎 |
| 测试 | `vitest@4.0.18` + `jsdom@26.1.0` | 单元和组件测试 |
| 语言 | TypeScript 5 | `tsc --noEmit` 全量检查 |

## 2. scripts

`package.json` 当前脚本：

| 命令 | 实际执行 | 用途 |
| --- | --- | --- |
| `dev` | `max dev` | 本地开发服务器 |
| `build` | `max build` | 生产构建，输出 `dist/` |
| `start` | `max preview` | 预览构建产物 |
| `setup` | `max setup` | 生成 `.umi` 临时入口和类型 |
| `postinstall` | `max setup` | 安装后生成运行时代码 |
| `lint` | `max lint` | Umi ESLint 预设 |
| `typecheck` | `tsc --noEmit` | 主工程类型检查 |
| `test` | `vitest run` | 单次测试 |
| `test:watch` | `vitest` | 监听模式 |
| `check` | `npm run typecheck && npm run lint && npm test` | 提交前组合检查 |

参考项目的 `predev/prebuild` 会下载或生成模型资源，Right-Hand 不继承这些隐式下载；当前构建不依赖本地模型文件。

## 3. 依赖与用途

依赖以 `right-hand-web/package.json` 为准，以下只记录关键决策。

### 3.1 框架与 UI

| 包 | 版本 | 用途 |
| --- | --- | --- |
| `@umijs/max` | `4.7.46` | 路由、布局、运行时和构建 |
| `react` / `react-dom` | `19.2.8` | UI 运行时 |
| `antd` | `^6.6.0`（锁定 `6.7.3`） | 唯一基础组件库 |
| `@ant-design/icons` | `^6.3.2` | 图标 |
| `@ant-design/x` | `^2.9.0`（锁定 `2.10.0`） | Agent 消息与输入 primitive |
| `antd-style` | `^4.1.0` | Ant Design token 适配 |
| `antd-img-crop` | `^4.30.0` | 上传前裁剪 |

`package.json` 通过 `overrides` 把 `@umijs/max` 的 Ant Design 兼容依赖对齐到根依赖。`npm ls antd` 必须保持单一 6.x 版本。

### 3.2 画布、状态与交互

| 包 | 版本 | 用途 |
| --- | --- | --- |
| `@xyflow/react` | `^12.11.3` | 自由画布与流程画布 |
| `zustand` | `^5.0.15` | 画布、流程、Agent 本地状态 |
| `gsap` | `^3.15.0` | 画布与面板动效 |
| `driver.js` | `^1.8.0` | fork 组件内的首次引导 |
| `sortablejs` / `react-sortablejs` | `^1.15.7` / `^6.1.4` | 列表与流程排序 |
| `masonic` | `^4.1.0` | 资产/画廊虚拟化 |

### 3.3 富文本与内容编辑

| 包 | 版本 | 用途 |
| --- | --- | --- |
| `@tiptap/*` | `^3.31.2` | 画布文本、剧本和提示词编辑 |
| `quill` | `^2.0.3` | fork 组件保留的旧富文本路径 |
| `pako` | `^3.0.1` | 压缩与便携传输 |
| `qrcode` | `^1.5.4` | 分享二维码 |

TipTap 与 Quill 同时存在是 fork 兼容结果，不代表新代码应继续扩展 Quill 路径。新编辑器优先 TipTap。

### 3.4 3D、媒体与视觉

| 包 | 版本 | 用途 |
| --- | --- | --- |
| `three` / `@react-three/fiber` / `@react-three/drei` | `^0.185.1` / `^9.7.0` / `^10.7.8` | 导演台、3D 预演、打光与多角度 |
| `mediabunny` / `@webav/*` | `1.65.2` / `^1.2.8` | 媒体工作台、时间轴与合成 |
| `@imgly/background-removal` | `^1.7.0` | 背景移除 |
| `@mediapipe/tasks-vision` | `0.10.32` | 视觉/姿态能力 |
| `pixi.js` / `pixi-live2d-display` | `6.5.10` / `0.4.0` | Live2D 展示层 |

重型能力应路由级或交互级懒加载，不进入首屏。

### 3.5 请求与时间

| 包 | 版本 | 用途 |
| --- | --- | --- |
| `axios` | `^1.19.0` | HTTP 客户端 |
| `dayjs` | `^1.11.21` | 日期时间 |
| `@noble/hashes` | `1.8.0` | 内容哈希 |

后端契约尚未落地；本地匿名页面不会发起 Canvas/Assistant 业务请求。

### 3.6 测试与构建

| 包 | 版本 |
| --- | --- |
| `typescript` | `^5` |
| `eslint` | `^8.57.1` |
| `@umijs/lint` | `4.7.46` |
| `vitest` | `4.0.18` |
| `jsdom` | `^26.1.0` |
| `tailwindcss` | `^4` |
| `postcss-pxtorem` | `^6.1.0` |

## 4. Umi 迁移适配

参考项目是 Next.js。迁移保留组件源码，不保留 Next 运行时：

- `src/shims/next.ts`：`usePathname` 等最小兼容。
- `src/shims/next-navigation.ts`：`useRouter`、`useSearchParams`、`useParams`。
- `src/shims/next-dynamic.tsx`：映射到 `React.lazy`/Suspense。
- `src/shims/next-link.tsx`：映射到 Umi `Link`。
- `src/shims/next-image.tsx`：映射到原生图片。
- `src/shims/ant-design-nextjs-registry.tsx`：空壳兼容。
- `config/config.ts` 中的 Next 别名必须按“窄别名在前、`next` 在后”声明，避免 `next/navigation` 被 `next` 前缀抢解析。
- `tsconfig.json` 显式包含 `src/.umi/**/*.d.ts`、`src`、`config` 和 `vitest.config.ts`。

页面入口统一放在 `src/modules/`，由 `config/routes.ts` 显式声明并传入 `config/config.ts`。当前只注册 `/` 自由画布；应用运行时为 `src/app.tsx`，布局为 `src/layouts/index.tsx`。`src/app/` 只保留未接入的 Next 根布局和全局样式。

## 5. 本地匿名运行时

- 画布：`src/stores/studioUi.ts` + `src/utils/studio/mockStudioApi.ts`，浏览器 `localStorage` 持久化。
- 流程：本地七步流程种子已移除；fork 的流程运行时、Composer 和工具保留在 `src/components/studio/flow` 与 `src/utils/studio/studioFlow*` 中，当前不接入自由画布。
- Agent：`src/components/studio/shell/StudioLocalAssistantPanel.tsx` 复用真实 `AgentConversationPanel` 壳和 `@ant-design/x` 的 `Bubble`/`Sender`，本地提案由 `src/stores/assistantSession.ts` 管理。
- 积分：`src/components/studio/shell/StudioCreditMenuPanel.tsx` 提供固定的本地体验额度展示，`StudioUserMenu.tsx` 仅作为顶栏积分菜单适配层；当前不挂载 `StudioRechargeHost`。
- 真实服务端 Agent 路径仍在 `StudioCanvasAssistantPanel`、`AssistantSessionPanel` 和 `src/utils/business/assistant.ts` 中保留；匿名页面不调用。

`useStudioWorkspace` 中仍保留 fork 的流程布局序列化分支；当前自由画布入口固定传入 `studioMode='free'`，不会触发。若后续接入流程编排，需要继续保留 `projectId == null` 时保存完整业务节点的分支，避免布局-only 序列化清空标题和正文。

## 6. 明确不采用的基线

| 包/类别 | 原因 |
| --- | --- |
| `next` | 当前框架固定为 Umi；Next 仅以 shim 形式兼容组件导入 |
| Bun / Vite 作为主构建 | 已选 `@umijs/max` |
| `tldraw`、`@excalidraw/excalidraw` | 第二套画布/绘图引擎，且许可复杂 |
| `leafer-ui` | 不采用 open-ai-canvas 的 DOM 画布 |
| `shadcn`、`react-aria-components` | 与 Ant Design 体系重复 |
| 第二套动画引擎 | 已选 GSAP |
| `@ffmpeg/*`、`onnxruntime-web`、`demucs-web` | 重型浏览器运行时，按需后置 |
| 支付、电商、推荐、案例广场 | 不属于当前 V1 |

## 7. 版本与锁定策略

- 只使用 npm；只提交 `right-hand-web/package-lock.json`。
- `.npmrc` 必须保持 `engine-strict=true`。
- `@umijs/max`、React、React DOM 精确锁定。
- `antd` 与 `@ant-design/x` 必须共用同一 Ant Design 6 实例；升级后执行 `npm ls antd`。
- `.umi/`、`.umi-production/`、`dist/`、`node_modules/` 不提交。
- 新增依赖必须说明使用方、替代方案、体积、许可和维护状态。

## 8. 验证

```text
cd right-hand-web
npm ci
npm run setup
npm run typecheck
npm run lint
npm test
npm run build
npm ls antd
```

浏览器检查使用 `npm run dev`：

- `/` 自由画布、节点卡片、工具栏和匿名 Agent 正常。
- 顶栏没有“流程创作”标签或流程模式入口，左右面板没有流程导航。
- 顶栏没有头像、登录、注册、账户设置、登录设备、退出登录或充值入口；本地积分入口仍可见。
- 匿名 Agent 能打开、发送消息、接受提案并新增节点。
- 刷新后本地画布与节点仍在。

只报告实际运行过的检查；未运行的项目必须明确标记。

## 9. 风险

- **fork 组件与后端契约**：真实 Agent 和流程运行层依赖服务端接口；匿名适配层不能替代生产鉴权、任务状态和计费。
- **Umi/Next 差异**：新增 fork 代码如果引入新的 `next/*` 能力，必须同步补 shim 和别名。
- **别名顺序**：`next` 宽别名必须最后声明。
- **样式体积**：参考组件 CSS 和首屏 chunk 较大；后续按路由/交互拆分。
- **双富文本栈**：TipTap 优先，Quill 仅保留兼容。
- **本地存储**：匿名数据只存在当前浏览器；清理站点数据会丢失。
- **Ant Design 版本**：Umi 元数据仍带旧兼容依赖，必须用 `overrides` 和 `npm ls antd` 守住单实例。
