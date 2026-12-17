# Data and Storage Rules

These rules apply to schemas, migrations, storage names, and persistence changes.

## Approved Stores

- PostgreSQL is the production relational store (runtime driver only). H2 in PostgreSQL
  compatibility mode is used by tests. Both are accessed through Spring Data JPA.
- Do not introduce another relational database, document store, key-value store, cache, or
  vector store without an explicit rule change recorded in the repository. Realtime fan-out uses
  the existing database outbox and polling; do not add a broker dependency ad hoc.
- JPA uses `ddl-auto: none`; Liquibase is the only schema source. Do not add ad-hoc SQL schema
  files or rely on Hibernate DDL generation.

## Schema Changes

- The master changelog is
  `right-hand-communal/src/main/resources/db/right-hand-changelog-master.xml`. It includes
  versioned `db/x.y.z-changelog.xml` files. Add a new forward-only versioned file, include it in
  the master changelog, and never edit a changeset that may already have run.
- Liquibase metadata uses `rh_changelog_table` and `rh_changelog_lock_table`. Do not change
  those names or bypass Liquibase.
- Migrations must be reviewable, deterministic, and safe against a populated database.
  Destructive changes — dropping tables or columns, rewriting data, narrowing types — require an
  explicit plan and an approved backup or rollback path in the change description.
- Do not add comments to migration files; let identifiers and keys speak.

## Naming and Modeling

- Use lower snake case, singular table names and column names; existing tables use the `rh_`
  prefix. Keep constraint/index names consistent with existing changelogs.
- Enforce referential integrity with foreign keys and index every foreign key column. Add an
  index for real query patterns, not speculatively.
- Store timestamps as timezone-aware values in UTC; do not store dates or times as strings or
  epoch integers. Hibernate's JDBC time zone is configured as UTC.
- Functions, triggers, and stored procedures require an explicit decision; prefer application
  code.
- `right-hand-mgt` read models may use read-only `JdbcTemplate` aggregate queries. Writes go
  through the owning domain's services.

## Asset Storage

- Asset bytes live under `right-hand.asset.storage-root` when local download is enabled;
  metadata remains in `rh_asset`. Never expose internal storage keys in API responses.
- Asset downloads are capped by `right-hand.asset.max-download-bytes` (50 MiB default), may be
  restricted by `right-hand.asset.allowed-hosts`, never auto-follow redirects, and remove their
  stored file when the surrounding database transaction fails.
- Assets without local content return `ASSET_CONTENT_NOT_FOUND` for content reads.
