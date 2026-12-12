# Data and Storage Rules

These rules apply to schemas, migrations, storage names, and cache and stream keys.

## Store Decisions

- Record the approved stores in `AGENTS.md` when persistence lands. Do not introduce another
  relational database, document store, key-value store, or vector store without an explicit rule
  change recorded in the repository.
- Use each store's native syntax and types; do not copy idioms from another engine.

## Schema Changes

- Use one approved migration tool per store as the only schema source. Record the tool and the
  migration directory in `AGENTS.md` when it is introduced.
- Keep one changelog or entry point and append new changes as new, forward-only files. Never edit
  a migration that may already have run.
- Migrations must be reviewable, deterministic, and safe to run against a populated database.
- Do not add comments to migration files; let identifiers and keys speak.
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

## Cache, Queue, and Streams

- Prefix every cache key and stream name with the product prefix recorded in `AGENTS.md`; keep
  key segments lower snake case and include the payload schema version when the shape can change.
- Give every cache key an explicit time-to-live. Persistent state belongs in the system of
  record, not the cache.
- Document stream names and consumer group names in one place per service; do not invent ad-hoc
  names.

## Review

- Confirm the change uses only the approved stores.
- Confirm every schema change is a migration under the documented directory, with no ad-hoc SQL
  files involved.
- Confirm names, keys, indexes, TTLs, and stream names follow the conventions above.
- Confirm destructive changes carry a rollback or backup plan.
