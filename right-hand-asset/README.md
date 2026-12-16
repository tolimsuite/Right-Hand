# right-hand-asset

Owns asset metadata records, references, and content storage. Generated image results are registered from a provider URL; when `right-hand.asset.download-enabled` is true the bytes are downloaded over http/https and stored through the configured storage provider. Extraction workflows are not implemented yet.

## Listing and deletion

`GET /api/v1/assets?page=0&size=20` requires authentication and returns a `PageResponse` of the
caller's own, non-deleted assets ordered by `createdAt` descending then `id` descending. Pages are
zero-based and `size` must be between 1 and 100 (`INVALID_PAGE` and `INVALID_PAGE_SIZE` otherwise).
ADMIN accounts use the same owner-scoped list and do not see other users' assets.

`DELETE /api/v1/assets/{assetId}` soft-deletes an asset and returns `204 No Content`. The owner or an
ADMIN may delete it; a missing asset returns `404 ASSET_NOT_FOUND`, another owner's asset returns
`403 ASSET_ACCESS_DENIED`, and repeated deletion is an idempotent success that keeps the original
`deleted_at` timestamp. Deletion only sets `deleted_at`; stored content is retained so the asset can
be restored during the restore grace window. Owner-facing metadata, content, and list endpoints treat
deleted assets as absent (`404 ASSET_NOT_FOUND`). The internal `AssetService.getAsset(long)` lookup
still resolves deleted assets so image generation task views can return their `resultUrl`; no
storage key is exposed through API responses.

`POST /api/v1/assets/{assetId}/restore` restores a soft-deleted asset for its owner or an ADMIN and
returns `200` with the current `AssetResponse`. Restoring an asset that is not deleted is an
idempotent success. Once content has been purged, restore returns
`409 ASSET_NOT_RESTORABLE`. A missing asset returns `404 ASSET_NOT_FOUND` and another owner's asset
returns `403 ASSET_ACCESS_DENIED`.

`POST /api/v1/assets/{assetId}/purge` immediately and permanently removes the stored content of a
soft-deleted asset for its owner or an ADMIN and returns `204 No Content`. Purging an asset that is
not deleted returns `409 ASSET_NOT_DELETED`; repeated purges and purging an already purged asset
are idempotent `204` successes. The purge deletes the local file or remote object recorded by the
asset's `storage_provider`, clears `storage_key`, `content_type`, `size_bytes` and `sha256`, and
sets `content_purged_at`. The metadata row is retained as a tombstone for foreign keys and result
URLs; it is no longer restorable or downloadable.

## Cleanup and GC

`AssetCleanupService` purges soft-deleted assets whose `deleted_at` is older than
`right-hand.asset.restore-grace-seconds` (default 86400). Assets deleted more recently are left
untouched so they can still be restored. A purge removes the stored content, clears
`storage_key`, `content_type`, `size_bytes` and `sha256`, and sets `content_purged_at`; metadata
and `deleted_at` are retained. Assets without a storage key are marked purged once their restore
grace expires as well.

Deleted-content cleanup is coordinated through the `rh_asset_cleanup_cursor` table. The
`deleted_content` cursor row holds `next_id`, and each run claims one batch of at most
`right-hand.asset.cleanup-batch-size` not-yet-purged assets with `id > next_id` and an expired
restore grace. The cursor advances to the last scanned id, or wraps to `0` when the scan returns
fewer than a full batch. Reading and advancing the cursor happen in a transaction under a
`PESSIMISTIC_WRITE` row lock, so multiple instances claim disjoint batches serially; each asset is
then purged in its own transaction. A failed storage deletion leaves its storage key and
`content_purged_at` unchanged, and the asset is retried after the cursor wraps around. Already
purged rows are skipped idempotently.

The same service scans the files listed by every configured storage provider and removes
unreferenced files older than the orphan grace period, ignoring invalid names, directories and
symlinks. Orphan deletion is idempotent and is not cursor-driven. `AssetCleanupScheduler` is
enabled by `right-hand.asset.cleanup-enabled` (default true) and is controlled by
`cleanup-delay-ms` (default 60000), `cleanup-batch-size` (default 100),
`orphan-grace-seconds` (default 86400) and `restore-grace-seconds` (default 86400).

## Storage providers

`right-hand.asset.storage-provider` selects the provider used for newly stored content: `LOCAL`
(default) writes to `right-hand.asset.storage-root`; `HTTP_REMOTE` writes to the configured HTTP
object store. Each asset row records its `storage_provider` (`LOCAL` for rows created before
1.6.0). Reads, deletes and listings route by the row's `storage_provider`, so previously stored
assets remain accessible after the configured write provider changes. A row whose provider is not
configured fails loudly. The `AssetResponse` boolean `hasLocalContent` keeps its existing name and
indicates that stored content is present for the asset's provider.

### HTTP remote protocol

Configure `right-hand.asset.remote.base-url` (for example `https://objects.example.test/assets`),
optionally `right-hand.asset.remote.token` for a bearer token, and optionally
`right-hand.asset.remote.allowed-hosts` with the same exact-host / leading-dot suffix syntax as
`right-hand.asset.allowed-hosts` (empty allows any host). The base URL must use http or https,
must contain a host, and must not contain user info, a query or a fragment. Object URLs are the base
URL (normalized with a trailing slash) followed by the storage key; only UUID storage keys are
accepted as path segments.

Every request carries `Authorization: Bearer <token>` when a token is configured. Tokens are never
logged or returned in API responses or error messages. Redirects are never followed; a 3xx response
is rejected with `ASSET_STORAGE_REDIRECT_NOT_ALLOWED`. Connect and request timeouts are 5 seconds,
response media types are validated, and response bodies are bounded by
`right-hand.asset.max-download-bytes`.

- `PUT {base-url}/{key}` stores the raw request body with the asset media type in `Content-Type`;
  any 2xx response is accepted.
- `GET {base-url}/{key}` returns the stored bytes with a non-wildcard `Content-Type`. `404` means
  the content is missing.
- `DELETE {base-url}/{key}` deletes the object; any 2xx response or `404` succeeds idempotently.
- `GET {base-url}` with `Accept: application/json` lists stored objects for orphan GC as a JSON
  array of `{"key":"<uuid>","lastModified":"<ISO-8601 instant>"}` objects with
  `Content-Type: application/json`. Any other shape is rejected.

Non-2xx statuses, timeouts and invalid responses surface as
`ASSET_STORAGE_WRITE_FAILED`, `ASSET_STORAGE_READ_FAILED`, `ASSET_STORAGE_DELETE_FAILED` or
`ASSET_STORAGE_LIST_FAILED` without including credentials. The properties can be supplied through
the Spring environment, for example `RIGHT_HAND_ASSET_STORAGE_PROVIDER`,
`RIGHT_HAND_ASSET_REMOTE_BASE_URL`, `RIGHT_HAND_ASSET_REMOTE_TOKEN`,
`RIGHT_HAND_ASSET_REMOTE_ALLOWED_HOSTS` and `RIGHT_HAND_ASSET_RESTORE_GRACE_SECONDS`.

## Download hardening

Downloads are capped by `right-hand.asset.max-download-bytes` (default 50 MiB) using both the
declared `Content-Length` and a streaming byte count for chunked responses. HTTP redirects are
rejected rather than followed. `right-hand.asset.allowed-hosts` is disabled when empty; when set,
each entry is an exact host or a leading-dot suffix such as `.example.com` that matches only its
subdomains. Hosts are compared case-insensitively.
