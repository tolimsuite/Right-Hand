# Data and Storage Rules

These rules apply to schemas, migrations, storage names, and cache and stream keys.

## Allowed Stores

- PostgreSQL is the system of record for durable relational state: tasks, canvas state,
  operations, audit, and billing records.
- Redis is the approved store for the task queue (Redis Streams), ephemeral cache, and progress
  fan-out. Do not introduce another relational database, document store, key-value store, or
  vector store without an explicit rule change recorded in the repository.
- The Python memory backend is decided: SQLite (WAL) plus append-only JSONL shards under the
  configured memory directory (`right-hand.memory_dir`, default `./data/memory`), using only the
  standard library. External embedding providers are reached through the inference gateway; do not
  add a vector-store dependency without a recorded decision.
- Use each store's native syntax and types; do not copy idioms from another engine.

## Schema Changes

- Flyway is the approved migration tool and the only schema source. Migrations live at
  `right-hand-infra/src/main/resources/db/migration` as forward-only
  `V<n>__<description>.sql` files. Shell scripts, container init directories, and manual
  patches are not schema sources.
- Keep one master changelog or entry point and append new changesets as new, forward-only files.
  Never edit a changeset that may already have run.
- Changesets must be reviewable, deterministic, and safe to run against a populated database.
- Do not add comments to migration files; let the changeset identifiers and keys speak.
- Destructive changes — dropping tables or columns, rewriting data, narrowing types — require an
  explicit plan and an approved backup or rollback path in the change description.

## Naming

- Use lower snake case for table names, column names, keys, and key segments.
- Use plural nouns for tables and apply the project's table prefix if one is defined.
- Name indexes and constraints consistently: `idx_` for indexes, `uq_` for unique constraints,
  `fk_` for foreign keys, followed by the table and column names.

## Modeling

- Enforce referential integrity with foreign keys and index every foreign key column.
- Add an index per real query pattern, not speculatively.
- Store timestamps as timezone-aware values in UTC; do not store dates or times as strings or
  epoch integers.
- Functions, triggers, and stored procedures require an explicit decision; prefer application
  code.
- Canvas versions and operation application follow the frozen contract: apply batches atomically
  against `canvasVersion`, and deduplicate operations by `(canvasId, idempotencyKey)`.

## Cache, Queue, and Streams

- Prefix every Redis key with `right-hand:` followed by the entity. Keep key segments lower snake
  case and include the payload schema version when the shape can change.
- Give every cache key an explicit time-to-live. Persistent state belongs in PostgreSQL, not the
  cache.
- Document stream names and consumer group names in one place per service; do not invent ad-hoc
  names.

## Review

- Confirm the change uses only the approved stores.
- Confirm every schema change is a migration under the documented directory, with no ad-hoc SQL
  files involved.
- Confirm names, keys, indexes, TTLs, and stream names follow the conventions above.
- Confirm destructive changes carry a rollback or backup plan.
