# RightHand model override + function pool replay

Script: `deploy/model-config-replay/replay.mjs` (Node 20+, no external dependencies).
It only talks to the existing RightHand admin HTTP API on `RIGHT_HAND_API_BASE` (default `http://127.0.0.1:8080`) with an admin Bearer token.
It never writes the database directly, never prints the token, and never calls a model/provider.

## What is in the bundle

- `models[]`: admin `GET /model/{id}` read-back for all models (effective capabilities, rules, presentation, business bindings).
- `overrides[]`: `GET /config/config/list?category=model_capability_override` documents (`configName`, `configValue`). These are the PUT /model derived diffs (including P0 N9 display fields, Hy preview/v3.5 choices/rules/hidden settings, P11/P12/P13 overrides).
- `pools[]`: `GET /funcconfig/{id}` sanitized model bindings/membership for every function pool (`canvas.video.generate`, `canvas.text.generate`, `canvas.audio.generate`).
- `userModels[]`: `POST /user/model/list` baseline for verification.

The bundle contains no credentials. Keep generated bundles/logs in `.right-hand-local/` (gitignored); do not commit them as a substitute for deployment.

## Commands

```powershell
# 1. Export from the reference/current environment (admin token: env RIGHT_HAND_TOKEN or --token-file)
node deploy/model-config-replay/replay.mjs export --out .right-hand-local/p14-replay-bundle.json

# 2. Target: verify + see what would change (no writes)
node deploy/model-config-replay/replay.mjs import --in <bundle.json> --dry-run

# 3. Apply. A pre-import backup is written to .right-hand-local/p14-replay-pre-import-backup.json.
#    A second run should report models.changed=[] / pools.changed=[] (idempotent).
node deploy/model-config-replay/replay.mjs import --in <bundle.json>

# 4. Verify admin details, override documents, pools and /user/model/list against the bundle
node deploy/model-config-replay/replay.mjs verify --bundle <bundle.json> --out .right-hand-local/p14-replay-verify-report.json
```

`--prune-overrides` removes override documents whose route is not in the bundle (use only for an intentional clean-baseline restore).
`clear-overrides --confirm-clear-local-test-config` is a loopback-only **test** helper and refuses non-loopback bases.

## Execution order / permissions / rollback

1. Release Heart registry/adapter and RightHand together, restart both, wait until `/health` and `/user/auth/public-config` respond.
2. Run `import --dry-run`; models are applied through `PUT /model` (`right-hand:ai-model:edit` style admin permission); pools through `PUT/POST /funcconfig`.
   Override documents themselves are read via `right-hand-config:right-hand-config:list`; pruning uses `right-hand-config:right-hand-config:remove`.
3. Apply `import`; pre-import backup is the rollback input (run `import --in .right-hand-local/p14-replay-pre-import-backup.json`).
4. On a fresh/cleared local test config (54 override rows deleted via admin API), replay restored admin model readback and `/user/model/list` exactly; second dry-run reports 0 changes.

## Replay guarantees and known normalizations

- User-editable fields are replayed through `PUT /model`; wire protocol fields (capability code/protocol, parameter names/types/required/choices/defaults/bindings) come from the same bundle and are re-validated by the backend against Heart (`heartOwned`).
- When a target is cleared and replayed, `PUT /model` derives only real diffs. One stale no-op override (`tencent:pixverse-video-v7`) is normalized away: the effective admin detail and `/user/model/list` stay identical, raw override count becomes 53 instead of 54. The verifier treats this as acceptable only when all effective admin detail fields are equal.
- Rebuilding a function pool through `PUT /funcconfig` makes the backend normalize binding `sortOrder` to sequential global order (old P13 left duplicate/per-model values). Membership, capability codes, default flags and `/user/model/list` are unchanged; the regenerated canonical bundle records this normalized order.

## Local verification evidence (2026-12-23)

- `.right-hand-local/p14-replay-bundle.json` — canonical bundle after replay (53 overrides, 3 pools, 121 models).
- `.right-hand-local/p14-replay-verify-vs-original.json` / `p14-replay-verify-final.json` — verification reports.
- `.right-hand-local/p14-replay-import-result.json` — first/second import results.