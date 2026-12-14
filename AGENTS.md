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

- The frontend package is initialized in `right-hand-web/`; no source code, pages, routes,
  layouts, tests, or contracts exist yet.
- The frontend uses `@umijs/max@4.7.46`, `react@19.2.8`, `react-dom@19.2.8`, Ant Design 6
  (`antd@6.7.3` resolved by the lockfile), TypeScript 5.9.3, and Vitest 4.0.18. The verified
  local runtime is Node 26.15.0 with npm 11.21.3; `right-hand-web/package-lock.json` is the only
  lockfile.
- The proposed rebuild baseline is recorded in `docs/canvas-agent-flow-components.md`,
  `docs/components-inventory.md`, `docs/hooks-and-dependencies.md`, `docs/package-json.md`, and
  `docs/studio-canvas-files.md`.
- The frontend package layout is `right-hand-web/`; its planned entry points, not yet created,
  are `src/app.tsx` for runtime, `src/layouts/index.tsx` for layout, and `src/pages` for
  conventional routing.
- The current frontend has no login, registration, password recovery, account settings, or
  authentication route guard; it uses an anonymous local workspace.
- The five planning documents under `docs/` are intentionally written in Chinese for the current
  request; do not translate them without a new request.
- Do not create speculative modules, packages, or directories ahead of a concrete need.
- When the first implementation lands, record in this file: the stacks and versions, module or
  package layout, entry points, and the exact verification commands.

## Language

- Use English for identifiers, code comments, commit messages, pull request text, and documents
  intended for agents or contributors.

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

- Run the available bootstrap checks from `right-hand-web/` after package changes:

```text
npm ci
npm run setup
npm ls antd
```

- Source-dependent checks are not available until their configuration and files exist:
  `npm run typecheck` needs `tsconfig.json` and source files, `npm run lint` needs `.eslintrc.js`,
  `npm test` needs test files, and `npm run build` needs the Umi application configuration and
  pages.
- Report only checks that actually ran. Never present a skipped or failed check as passing.
- A task is done only when every applicable check passes or the user explicitly waives it.

## Workflow

- Inspect the current repository state before adding abstractions or dependencies.
- State assumptions when the request leaves a decision open; prefer a question over a guess.
- Use the `review` skill for reviews and the `commit` skill only when the user asks to commit.
- Commit on `main` unless the user asks for a separate branch. Never push, amend, rebase, or
  rewrite history unless the user explicitly asks.
