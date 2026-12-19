# Data and Storage Rules

These rules apply to PostgreSQL, MyBatis-Plus, Druid, Redis/Redisson, cache keys, table and column names, and schema contracts.

## Approved Stores

- Relational data uses the PostgreSQL + Druid + MyBatis-Plus stack. Caches and distributed locks use the existing Redis/Redisson facilities. Do not add another database, ORM, or cache client for the same purpose.
- Prefer MyBatis-Plus mappers or existing XML mappers for SQL. Bind parameters with #{} and never concatenate external input.
- Read-only reporting or diagnostics may use parameterized JdbcTemplate, but do not put complex business logic in controllers.

## Schema and Naming

- Use lower snake_case for new tables, columns, and index names. Table names use the right_hand_* prefix (for example right_hand_config and right_hand_media_task).
- After the brand migration, code uses right_hand_* identifiers. Do not restore the previous prefix. The repository currently has no SQL migration tool or migration scripts, so existing database schemas, menu data, and other data will not change automatically with code. Provide a migration and rollback plan, and confirm deployment execution, for such changes.
- Add indexes for real query patterns, not speculatively. Keep index and constraint naming consistent (idx_, uq_, fk_).
- Use the existing time-with-zone convention for time columns. New code should avoid storing timezone-ambiguous datetime strings or epoch integers.

## Transactions and Concurrency

- Protect multi-table writes with @Transactional in the service layer, not in controllers.
- For concurrent updates, prefer the existing MyBatis-Plus optimistic-lock plugin (when the entity has a version field) or row locks/conditional updates. Do not implement a naive read-then-write flow without concurrency protection.
- MyBatis-Plus BlockAttackInnerInterceptor blocks unconditional full-table updates and deletes. Do not bypass it with native SQL.
- Background jobs and recovery flows must be idempotent and must use leases or idempotency keys where needed. Do not treat another instance's active task as a zombie.

## Cache and Dynamic Configuration

- Reuse the existing RedisCache, RedisTemplate, RedissonClient, and related abstractions. Do not create ad-hoc Redis clients in business code.
- Follow existing cache-key conventions and set an explicit TTL. Do not keep the only durable copy of state in the cache.
- Dynamic configuration such as right_hand_config is read and refreshed by its Manager. Not every update is hot-reloaded; confirm the refresh policy before changing one.

## Review

Confirm no new store was introduced, SQL uses parameter binding, transaction and concurrency boundaries are correct, and naming matches the migration requirements.
