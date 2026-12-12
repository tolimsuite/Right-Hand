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

Read the applicable rule files before judging the changes:

- `.agents/rules/code-style.md`
- `.agents/rules/web.md`
- `.agents/rules/api-routing.md`
- `.agents/rules/error-handling.md`
- `.agents/rules/defensive-programming.md`
- `.agents/rules/security.md`
- `.agents/rules/authentication-session.md`
- `.agents/rules/encryption.md`
- `.agents/rules/database.md`
- `.agents/rules/testing.md`
- `.agents/rules/frontend-ui.md`
- `.agents/rules/comment.md`
- `.agents/rules/commit.md`

Read only the rules that apply to the changed files. Changes touching
`contracts/openapi/apis_api_agent_v1.yaml` also require checking that the Pydantic mirror in
`right-hand-core-base/src/contracts/agent_api.py` was updated in the same change.

## 2. Inspect the Change

Review correctness, not formatting preferences:

- Does the change satisfy the requested behavior and preserve existing contracts?
- Are the frozen Operation envelope, TaskStatus transitions, and SSE event formats unchanged,
  or changed together with their Java and Python counterparts?
- Are error, null, transaction, concurrency, and security boundaries correct?
- Are new dependencies and abstractions justified by a present need?
- Do tests cover the changed behavior and important failure paths?
- Are secrets, generated files, temporary files, or unrelated edits included?
- Do comments follow the comment rule, and did any non-source file gain a comment?

## 3. Run Verification

Run the relevant checks and record their actual results:

- `./gradlew build`;
- `npx --yes @redocly/cli lint contracts/openapi/apis_api_agent_v1.yaml`;
- Python tests once a runner is configured;
- `git diff --check` and `git diff --cached --check`.

If a command does not exist yet or cannot run, state that instead of claiming a pass. Do not
claim a check passed if it was skipped or failed.

## 4. Report

Lead with findings, ordered by severity:

- `P0`: correctness, security, data loss, or a broken build.
- `P1`: likely bug, missing test coverage for changed behavior, or rule violation.
- `P2`: maintainability concern or concrete suggestion.

For each finding, include the file and line, the problem, its impact, and the expected fix. Avoid
comments that merely restate style preferences not defined by the rules. If there are no
findings, say so and list residual risks. End with the verification commands that were run and
their results.
