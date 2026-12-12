# Deployment

Compose runs the AI plane (`core`), the control plane (`portal`, `mgt`), PostgreSQL and Redis.
`portal`, `mgt` and the `metrics` profile need secrets that are never committed.

## First start

1. Run `deploy/generate-secrets.sh`. It writes `deploy/secrets.env` (database password, internal
   token, channel secret key, bootstrap admin subject) and mirrors the internal token into
   `deploy/internal_token` for the Prometheus scrape. Both files are gitignored.
2. Start the stack with `docker compose --env-file deploy/secrets.env up -d --build`.
3. Log in through BrainID with the configured admin subject to provision the first administrator;
   the management console additionally requires the `mgt.access` permission.

`RIGHT_HAND_CHANNEL_SECRET_KEY` is required: without it channel administration fails with
`SERVICE_UNAVAILABLE` and stored channel credentials cannot be decrypted. Both services must run
with the same value. `RIGHT_HAND_BOOTSTRAP_ADMIN_SUBJECTS` is required so the first login can
grant administration access.

## Metrics

`docker compose --env-file deploy/secrets.env --profile metrics up -d` adds Prometheus, which
authenticates scrapes with the token from `deploy/internal_token` (see `deploy/prometheus.yml`).
Copy `deploy/internal_token.example` to `deploy/internal_token` and paste the same value as
`RIGHT_HAND_INTERNAL_TOKEN` when the token is managed outside the script.

## Release notes

- Images install `ffmpeg` (with `ffprobe`) so video composition works out of the box; the path is
  configurable through `RIGHT_HAND_MEDIA_FFMPEG_PATH`.
- Without `ffmpeg` the services still start; video composition endpoints answer with
  `VIDEO_COMPOSITION_EXECUTABLE_UNAVAILABLE` (503).
- Flyway migrations run at startup; V37 validates the foreign keys added as `NOT VALID` in V31.
