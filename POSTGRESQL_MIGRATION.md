# RightHand PostgreSQL migration notes

This change switches the local datasource configuration from MySQL to PostgreSQL. It has not been connected to a live PostgreSQL instance yet.

## Code changes

- `right-hand-apps/build.gradle` now uses `org.postgresql:postgresql` via the `postgresql` alias in `gradle/libs.versions.toml`.
- `application-druid.yml` uses `org.postgresql.Driver` and `jdbc:postgresql://${DB_HOST:localhost}:${DB_PORT:5432}/${DB_NAME:right_hand}?stringtype=unspecified`.
- `MybatisPlusConfig` uses `DbType.POSTGRE_SQL`; `pagehelper.helperDialect` is `postgresql`.
- MySQL SQL constructs were converted to PostgreSQL: JSONB operators/functions, `ON CONFLICT` upserts, `ON CONFLICT DO NOTHING`, `COALESCE`, `CASE`, `STRPOS`, `IS NOT DISTINCT FROM`, interval arithmetic, `EXTRACT(EPOCH ...)`, array aggregation, and `LIMIT/OFFSET`.

## Schema assumptions to verify before running

- JSON columns used by the converted SQL must be castable to `jsonb`; the converted queries use `::jsonb` explicitly.
- Boolean model fields used in `RightHandAiModelMapper.xml` (`supports_image_input`) are treated as PostgreSQL booleans.
- The following unique constraints must exist for converted `ON CONFLICT` targets:
  - `right_hand_project_gen_config (project_id, user_id, scene_code)`
  - `right_hand_error_log (sample_hash)`
  - `right_hand_media_eta_stat (bucket_date, phase, profile_key, provider_key, model_code, media_type, workload_key)`
  - `right_hand_media_result (task_id, result_index)`
  - `right_hand_provider_balance_config (provider_id)`
  - `right_hand_model_request_log_policy (id)`
  - `right_hand_ai_relay_selection (provider_id, model_id)`
  - `right_hand_canvas_owner_quota (user_id)`
  - `right_hand_canvas_object_fence (workspace_id, object_id)`
  - `right_hand_canvas_resource (workspace_id, source_type, source_id)`
  - `right_hand_entitlement_definition (scope_code, entitlement_code)`
  - `right_hand_media_task_file (provider_token, file_role)`

## Verification

- `./gradlew clean build --rerun-tasks --warning-mode all --console=plain` passes (compilation, 20 tests, Spotless, OpenAPI validation).
- No live PostgreSQL connection is available in this workspace, so SQL runtime behavior and schema compatibility remain unverified.
