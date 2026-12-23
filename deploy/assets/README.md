# Official cover asset deployment manifest

Script: `deploy/assets/asset-manifest.mjs` (Node 20+, no external dependencies).

Assets are **not** committed: the local profile lives in the gitignored `RIGHT_HAND_PROFILE` (`.right-hand-local/right-hand-upload`). The manifest records official DB cover URLs, profile-relative paths, SHA-256, size and Content-Type without credentials.

## Commands

```powershell
$env:RIGHT_HAND_TOKEN='<admin bearer token>'   # or --token-file
node deploy/assets/asset-manifest.mjs build  --profile $env:RIGHT_HAND_PROFILE --out .right-hand-local/p14-assets-manifest.json
node deploy/assets/asset-manifest.mjs verify --manifest .right-hand-local/p14-assets-manifest.json --profile $env:RIGHT_HAND_PROFILE
```

`build` reads `GET /comicasset/list` and `GET /promptlib/list`, collects every unique `/profile/...` URL, resolves the file on disk and fails on missing/unsupported/orphan files.
`verify` checks SHA-256/paths on disk and fetches every URL from both `http://127.0.0.1:8080` (API) and `http://127.0.0.1:3100/url` (web proxy), comparing status/Content-Type/size/hash. Use `--skip-http` for offline integrity only.

## Deployment steps

1. On an approved machine, extract the official asset package into `RIGHT_HAND_PROFILE` preserving the relative directory structure (`aid/lib/...`, `aid/storyboard/{img,video}/...`).
2. Linux: keep official original filenames (including the 8 names containing `:`). Windows: filesystem cannot store `:`; ship the fullwidth alias `：` for those 8 files (the manifest has `windowsAliasPath` and `storedRelativePath`). `ProfileResourceAliasResolver` reads the fullwidth alias only for `/profile/**` static reads. Never rewrite DB `coverUrl`, API responses, or generation requests.
3. Run `build` (or copy the already-built manifest) and `verify`; expect `ok=true`, `diskHashOk=apiOk=webOk=entries`, `failureCount=0`.
4. No DB write is needed: official import channels (`/comicasset/official/import`, `/promptlib/official/import`) seed rows; assets are files referenced by existing cover URLs.
5. User-visible `sketch`: admin comic rows are 306 including 30 sketch rows; user-facing ALLOWED_ASSET_TYPES still excludes sketch. Leave it closed until product confirms; do not widen visibility as part of deployment.

## Local verification (2026-12-23)

- Manifest: 435 unique `/profile/` cover URLs — 306 comicasset + 129 unique prompt covers (promptlib admin has 143 rows; 129 unique profile covers: 100 images + 29 mp4).
- Content types: image/png 273, image/jpeg 133, video/mp4 29. 8 Windows fullwidth aliases. Total 334,673,195 bytes; 0 orphan files.
- `.right-hand-local/p14-assets-verify.json`: diskHashOk 435, 8080 ok 435, 3100 /url ok 435, failureCount 0.