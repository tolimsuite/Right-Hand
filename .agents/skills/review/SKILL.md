---
name: review
description: Review staged or unstaged changes against repository rules, run verification, and report actionable findings without editing code.
---

# Review

Use this skill when the user asks for a code review or a pre-commit quality gate. Do not modify
files unless the user separately asks for fixes.

## 1. Define the Scope

Identify the changes under review. If the user names a base branch or commit, compare against it;
otherwise review both staged and unstaged changes:

```bash
git status --short
git diff --stat
git diff --cached --stat
```

Read the applicable rule files before judging the changes. Start with
`architecture.md`, `code-style.md`, `testing.md`, and `comment.md`; then read the rules for the
surfaces the change touches:

- HTTP/API: `.agents/rules/web.md`, `api-routing.md`, `error-handling.md`, `openapi.md`
- Persistence: `.agents/rules/database.md`
- Security/auth/crypto: `.agents/rules/security.md`, `authentication-session.md`, `encryption.md`
- Runtime/logging/deps: `.agents/rules/logging.md`, `dependencies.md`, `defensive-programming.md`
- Git workflow: `.agents/rules/commit.md`, `pull-request.md`

This repository is backend-only: there is no frontend or Node toolchain. Do not ask for or run
removed frontend checks.

## 2. Inspect the Change

Review correctness, not formatting preferences:

- Does the change satisfy the requested behavior and preserve existing contracts?
- Does it respect the module boundaries in `architecture.md` (no server imports in domains, no
  cross-module persistence access, no cycles or unexpected dependency edges)?
- Are error, null, transaction, concurrency, and security boundaries correct?
- Are new dependencies and abstractions justified by a present need and declared in the version
  catalog?
- Do tests cover the changed behavior and important failure paths? Do they use H2/test profile
  without live external services?
- Did any controller, request/response type, route, or API annotation change? If so, was the
  OpenAPI contract regenerated and does the generated diff match the change?
- Are secrets, generated artifacts, temporary files, or unrelated edits included?
- Do comments follow the comment rule, and did any non-source file gain a comment?

## 3. Run Verification

Use the verification section of `AGENTS.md`:

- For source, resource, contract, or build changes run `./gradlew build`; add focused tests while
  developing but do not treat them as a replacement for the full build.
- For API changes, check `./gradlew :api-docs:generateOpenApiDocs` and
  `./gradlew :api-docs:validateOpenApiDocs` as documented in `openapi.md`.
- For every review run `git diff --check` and `git diff --cached --check`.
- A docs-only change does not require a Gradle build; report that tests were not applicable.
- If a command does not exist or cannot run, state that instead of claiming a pass. Do not claim
  a check passed if it was skipped or failed.

## 4. Report

Lead with findings, ordered by severity:

- `P0`: correctness, security, data loss, or a broken build.
- `P1`: likely bug, missing test coverage for changed behavior, or rule violation.
- `P2`: maintainability concern or concrete suggestion.

For each finding, include the file and line, the problem, its impact, and the expected fix. Avoid
comments that merely restate style preferences not defined by the rules. If there are no
findings, say so and list residual risks. End with the verification commands that were run and
their results.
