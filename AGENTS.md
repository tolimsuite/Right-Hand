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

- The frontend package is implemented in `right-hand-web/` with `@umijs/max@4.7.46` and a full
  fork of `the reference component suite`. Page implementations and page-local components live
  under `src/modules/<domain>/<page>/`; cross-page shared components remain under
  `src/components`. The fork was not replaced by simplified local UI.
- The frontend uses `react@19.2.8`, `react-dom@19.2.8`, Ant Design 6 (`antd@6.7.3` resolved by
  the lockfile), `@ant-design/x@2.10.0`, `@xyflow/react@12.12.1`, TypeScript 5, and
  Vitest 4.0.18. The verified local runtime is Node 26.15.0 with npm 11.21.3;
  `right-hand-web/package-lock.json` is the only lockfile.
- The routed frontend entry is `src/modules/studio/free-canvas/index.tsx` (`/`, free canvas),
  declared in `config/routes.ts` and the only Umi route. Flow orchestration components remain
  under `src/components/studio/flow` as forked source material, but the active shell does not
  mount the flow runtime and no flow route, flow canvas, or flow-creation entry is registered.
  `src/app.tsx` provides the Umi runtime/theme container and `src/layouts/index.tsx` is the
  layout. Pages are organized under `src/modules`; `src/pages` is removed and `src/app/` retains
  only the unmounted Next root layout and global styles as source material. Module entries must
  not re-export page implementations from `src/components`; only shared components, themes,
  hooks, and UI primitives may be imported from `src/components`.
- Canvas components live under `src/components/studio/canvas`, shell components under
  `src/components/studio/shell`, flow orchestration and composers under
  `src/components/studio/flow`, and Agent components under `src/components/assistant`,
  `src/components/agent-conversation`, and `src/components/common/agent-conversation`.
- The forked flow implementations remain under `src/components/studio/flow/composer` and
  `src/components/studio/flow/agent`; they are not mounted by the active free-canvas route. The
  pre-fork Umi flow runtime, pipeline, composer, and drawer are preserved in
  `src/components/studio/flow/legacy/`; keep them when adapting the fork instead of deleting the
  local implementations.
- `src/shims/` provides minimal `next`, `next/navigation`, `next/dynamic`, `next/link`,
  `next/image`, and `@ant-design/nextjs-registry` compatibility. `config/config.ts` must keep
  narrow `next/*` aliases before the broad `next` alias.
- Canvas graph state is held in `src/stores/studioUi.ts` and persisted in browser `localStorage`
  through `src/utils/studio/mockStudioApi.ts`. Agent state is held in
  `src/stores/assistantSession.ts`.
- Browser storage keys use the `right_hand` prefix with lower snake-case segments.
- The anonymous local Agent uses the real `AgentConversationPanel` shell through
  `src/components/studio/shell/StudioLocalAssistantPanel.tsx`; it adds free-canvas nodes and does
  not expose flow creation. The production server-backed Agent path remains in the fork and is
  not called by the anonymous pages.
- The active Studio topbar exposes only publishing/sharing and a local credit balance. The credit
  balance is fixed local experience data and does not call billing APIs. Login, registration,
  account settings, logout, recharge, and session components remain as fork source material but
  are not mounted by the active route.
- No backend API, authentication, collaboration sync, remote task runtime, model pricing, or
  production billing is wired. Canvas data is browser-local only.
- Tests cover graph mutations and connection failures, local Agent command proposals, local
  draft helpers, and core store transitions under `src/**/*.test.ts`.
- The current frontend has no login, registration, password recovery, account settings, or
  authentication route guard, and no active logout or session controls; it uses an anonymous
  local workspace.
- The five planning documents under `docs/` are intentionally written in Chinese for the current
  request; do not translate them without a new request.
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
npm test
npm run build
npm ls antd
```

- The default route is served by `npm run dev`; browser verification must confirm the page loads
  without console errors when confirming UI wiring.
- Report only checks that actually ran. Never present a skipped or failed check as passing.
- A task is done only when every applicable check passes or the user explicitly waives it.

## Workflow

- Inspect the current repository state before adding abstractions or dependencies.
- State assumptions when the request leaves a decision open; prefer a question over a guess.
- Use the `review` skill for reviews and the `commit` skill only when the user asks to commit.
- Commit on `main` unless the user asks for a separate branch. Never push, amend, rebase, or
  rewrite history unless the user explicitly asks.
