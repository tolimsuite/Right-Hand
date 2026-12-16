# Repository Instructions

## Scope

These instructions apply to the entire repository. A nested `AGENTS.md` overrides within its
directory.

## Project

- Right-Hand is an AI canvas platform. The product scope covers canvas editing and operation
  sync, task orchestration and progress delivery, model channels and media generation, agent
  tools and memory, authentication, and operations.
- The previous implementation was removed intentionally in the `refactor` reset. The repository
  currently contains only this instruction set; the old code remains in git history and is not
  the current design.
- Do not rebuild the old architecture from history. When the implementation is re-established,
  record the chosen architecture here before or in the same change that introduces it.

## Current State

- A rebuilt component-only frontend lives under the tracked `right-hand-web/` directory. It
  contains canvas components under `src/components/canvas/`, shared UI components migrated from
  the archived frontend's `src/components/common/` under `src/components/share/`, creation-step
  components under `src/components/steps/`, and the archived `create`, `previz`, `assistant`,
  `atoms`, and `case` groups under `src/components/<group>/`. The archived `studio` group is now
  under `src/components/studio/` (`composer/`, `director/`, `shell/`, `flow/`, `theme/`,
  `skills/`, `free/`, and top-level workspace files), and the archived layout components are under
  `src/components/layout/`. The missing canvas project collection/panel and publication components
  were added under `src/components/canvas/`. All of these are reusable UI components, not pages, and
  must not be migrated into `src/modules/` or given routes. The shared UI is grouped into
  `agent-conversation/`, `billing/`, `composer-send/`, `editor/`, `feedback/`, `liquid-orb/`,
  `media/`, `panels/`, `picker/`, `publication/`, and `viewport/`. Build configuration exists, but
  no page modules or placeholder routes are registered. Store state is migrated under
  `src/stores/` (`canvas/` with studio
  naming removed, plus `assistant-session.ts` and `app.ts`); the archived onboarding store is
  intentionally not migrated. Archival `hooks/` are migrated into `src/hooks/` following the
  archived grouping:
  root hooks directly under `src/hooks/`, and `assistant/`, `studio/`, `previz/`,
  `create-flow-extract-agents/` (formerly `createFlowExtractAgents/`), and
  `create-flow-route-steps/` (formerly `createFlowRouteSteps/`). Archival `types/` are flat under
  `src/types/` (for example `route-like.ts`, `flow.ts`, `canvas-skill-api.ts`, `assistant.ts`,
  `case-plaza.ts`, `notification.ts`, with the former `types/studio.ts` as
  `types/index.ts` and the former `types/index.ts` as `types/creation.ts`). Archival `utils/`
  are migrated into `src/utils/` following the archived grouping: root utilities directly under
  `src/utils/`, the general canvas utilities under `src/utils/canvas/`, and `assistant/`,
  `business/`, `previz/`, `quill/`, `compute/`, `studio/`, and `test-support/` (formerly
  `testSupport/`) subdirectories. Migration tests were copied with the files. Canvas authentication
  and creation persistence keys are centralized in `src/stores/canvas/storage-keys.ts`.
  The archived onboarding content/store and production recharge modal/consumption drawer are
  intentionally not migrated. Reusable shell and modal primitives needed by retained components
  live under `src/components/app/`, `src/components/home/`, `src/components/layout/`, and
  `src/components/modal-title-watermark.tsx`. Flow components render flow nodes through
  `StudioFlowComposerRouter` and do not import page modules. TypeScript uses the root
  `right-hand-web/tsconfig.json`, which
  extends the generated Umi config with `@/*`, `~/*`, `~/composables/*`, `next/*`, and Umi path
  aliases. ESLint uses `right-hand-web/.eslintrc.js` with ESLint 8.57.1, and ignores only the
  generated MediaPipe vision bundle under `src/assets/studio/emotion/vision/`. Code formatting
  uses Prettier 3.10.3 with `right-hand-web/.prettierrc.json` and `right-hand-web/.prettierignore`;
  run `npm run format` from `right-hand-web/` to format. UI styling uses one
  shared `antd-style` instance exported from
  `src/styles/antd-style.ts`, with design tokens exposed through `--ant-*` and `--right-hand-*`
  variables. Legacy global class and DOM contracts are owned by `createGlobalStyle` modules under
  `src/styles/`; they register with `src/styles/global-style-registry.tsx`, which renders every
  registered style once from the root `GlobalStyleHost`. New component-local styles should use
  `createStyles` or `createStaticStyles` instead of adding global modules. No project-owned Less,
  CSS, SCSS, Sass, or Stylus source files remain under `src/`; the only stylesheet import is the
  third-party `quill/dist/quill.snow.css` dynamically loaded by the rich-text editor mount. Home
  and Studio themes use pure TypeScript token configurations wrapped by the shared `ThemeProvider`
  and `StyleProvider`, without reading computed CSS variables at runtime. Local studio-prefixed
  names are removed from canvas, share,
  steps, create, previz, assistant, atoms, and case, while the studio and layout groups intentionally
  retain studio file and component names. Cross-group contracts were aligned during the studio
  migration: old canvas class names map to the current canvas classes, `.studio-workspace*` became
  `.canvas-workspace*`, `data-studio-free-theme*` became `data-canvas-free-theme*`,
  `data-studio-guide` became `data-guide`, and share classes such as
  `studio-publication-badge`, `studio-canvas-liquid-orb`, and `studio-chat-message` use their
  migrated share names. Remaining studio references are mostly file/component names, imports of
  still-unmigrated configuration, and backend tool codes `studio.previz.*`. Brand artwork colors in
  `src/components/atoms/right-hand-mark-styles.tsx` keep literal fallbacks but are overridable
  through the `--right-hand-*` tokens.
  Runtime media is stored under `src/assets/`: `src/assets/studio/` contains the audio reference
  cover, emotion preview model, face detector, and MediaPipe vision runtime; `src/assets/director/`
  contains the mannequin and 10 built-in prop models. Resources are imported through Umi asset
  modules or explicit `new URL` URL sets rather than copied to `public/`; the MediaPipe loader
  script is emitted as an asset by the `emotion-vision-runtime` rule in `config/config.ts`.
- Legacy global styles and fonts are migrated into `src/styles/` by domain (`fonts/`, `tokens/`,
  `base/`, `themes/`, `case/`, `steps/`, `create-flow/`, `feedback/`, and `viewport/`).
  `src/styles/application-styles.tsx` imports style modules in cascade order, and
  `src/styles/global-styles.tsx` provides the root height and margin reset; both are side-effect
  imports from `src/app.tsx`. `themes/surface/` replaces the former `v10/` directory while retaining
  the existing `v10` CSS selectors and variables. Font-family names remain unchanged for
  compatibility, while font files use kebab-case and are emitted from `src/styles/fonts/`.
- The previous frontend package was moved from `right-hand-web/` to `backup/`; `backup/` is
  git-ignored and retained only as local reference, not as the tracked project.
- The notes below describe that archived frontend under `backup/` (formerly
  `right-hand-web/`) with `@umijs/max@4.7.46` and a full
  fork of `the reference component suite`. Page implementations and page-local components live
  under `src/modules/<domain>/<page>/`; cross-page shared components remain under
  `src/components`. The fork was not replaced by simplified local UI.
- The frontend uses `react@19.3.1`, `react-dom@19.3.1`, Ant Design 6 (`antd@6.7.4` resolved by
  the lockfile), `antd-style@4.1.0`, `@ant-design/x@2.10.0`, `@xyflow/react@13.1.0`, TypeScript
  5.9.3, ESLint 8.57.1, and Vitest 5.1.2. The verified local runtime is Node 26.15.0 with npm
  11.21.3;
  `right-hand-web/package-lock.json` is the only lockfile.
- No page modules or routes are currently registered. `src/modules/` is removed, `config/config.ts`
  registers an empty route list, and no placeholder page is mounted. Migrated components, stores,
  hooks, types, utilities, and styles remain reusable source material until real pages are
  implemented. `src/app.tsx` provides the Umi runtime/theme container. Module entries must not
  re-export page implementations from `src/components`; only shared components, themes, hooks, and
  UI primitives may be imported from `src/components`.
- Localization follows BrainID's locale-file layout: Simplified Chinese and US English copy live
  directly in default-exported TypeScript dictionaries at `src/locales/zh-CN/zh-CN.ts` and
  `src/locales/en-US/en-US.ts`. The locale runtime under `src/locales/` provides interpolation,
  persistence (`right_hand:locale`), Ant Design locale selection, and React hooks; component copy
  must use translation keys instead of hardcoded strings.
- Canvas components live under `src/components/canvas`, Studio shell and composer components under
  `src/components/studio`, flow orchestration and composers under `src/components/studio/flow`,
  and Agent components under `src/components/assistant`,
  `src/components/share/agent-conversation`, and `src/components/studio/flow/agent`.
- The current flow implementations live under `src/components/studio/flow/composer` and
  `src/components/studio/flow/agent`; they are not mounted by any route. The pre-fork legacy flow
  runtime, pipeline, composer, and drawer have been removed during consolidation.
  `StudioFlowEditorDrawer` renders a built-in workspace that summarizes the active step's flow
  nodes and locates them on the canvas; it neither depends on a host-injected step renderer nor
  remounts node composers.
- `src/shims/` provides minimal `next`, `next/navigation`, `next/dynamic`, `next/link`,
  `next/image`, and `@ant-design/nextjs-registry` compatibility. `config/config.ts` must keep
  narrow `next/*` aliases before the broad `next` alias.
- Canvas graph state is held in `src/stores/canvas/ui.ts` and persisted in browser `localStorage`
  through `src/utils/studio/mock-api.ts`. The archived Agent session store is migrated at
  `src/stores/assistant-session.ts`.
- Browser storage keys use the `right_hand` prefix with lower snake-case segments.
- The anonymous local Agent uses the real `AgentConversationPanel` shell through
  `src/components/studio/shell/StudioLocalAssistantPanel.tsx`; it adds free-canvas nodes and does
  not expose flow creation. The production server-backed Agent path remains in the fork and is
  not called by the anonymous local component shell.
- Retained Studio topbar components expose only publishing/sharing and a local credit balance. The
  credit balance is fixed local experience data and does not call billing APIs. Login,
  registration, account settings, logout, recharge, and session components remain as source
  material only in `backup/` and are not imported or mounted.
- No backend API, authentication, collaboration sync, remote task runtime, model pricing, or
  production billing is wired. Canvas data is browser-local only.
- Tests cover graph mutations and connection failures, local Agent command proposals, local
  draft helpers, local studio prompt handoff, and core store transitions under
  `src/**/*.test.ts` and `src/**/*.test.tsx`.
- The current frontend has no login, registration, password recovery, account settings, or
  authentication route guard, and no active logout or session controls; it uses an anonymous
  local workspace.
- Do not create speculative modules, packages, or directories ahead of a concrete need.
- When the first implementation lands, record in this file: the stacks and versions, module or
  package layout, entry points, and the exact verification commands.

## Language

- Use English for identifiers, code comments, commit messages, pull request text, and documents
  intended for agents or contributors.
- Use kebab-case for frontend source, style, and test filenames. Keep framework-reserved
  filenames and generated `.umi*` files unchanged.

## Change Management

- Keep changes scoped. Do not reformat, rename, or refactor untouched code.
- When a structural decision changes, update this file and the matching rule in the same change.
- Never commit secrets, credentials, private keys, or environment-specific values.

## Rule Loading

Read the matching rule under `.agents/rules/` before changing files:

- `code-style`, `defensive-programming`, `testing`, `comment`, `logging`: source and test changes.
- `dependencies`: adding, replacing, or removing a dependency.
- `security`, `encryption`, `authentication-session`: secrets, authorization, authentication,
  cryptography.
- `database`: schemas, migrations, storage names, cache keys.
- `web`, `api-routing`, `error-handling`: HTTP surfaces, routes, error translation.
- `frontend-ui`: frontend code, once a frontend exists.
- `commit`, `pull-request`: staging and committing, drafting a pull request.

Rules are mandatory. Report a conflict between a task and a rule instead of silently ignoring
either.

## Verification

- Run the full verification from `right-hand-web/` after source, resource, contract, or build
  changes:

```text
npm ci
npm run setup
npm run typecheck
npm run lint
npm run format:check
npm test
npm run build
npm ls antd
```

- The component-only frontend currently registers no default page route. Once a page route is
  introduced, `npm run dev` must be used to confirm that the page loads without console errors
  when verifying UI wiring.
- Report only checks that actually ran. Never present a skipped or failed check as passing.
- A task is done only when every applicable check passes or the user explicitly waives it.

## Workflow

- Inspect the current repository state before adding abstractions or dependencies.
- State assumptions when the request leaves a decision open; prefer a question over a guess.
- Use the `review` skill for reviews and the `commit` skill only when the user asks to commit.
- Commit on `main` unless the user asks for a separate branch. Never push, amend, rebase, or
  rewrite history unless the user explicitly asks.
