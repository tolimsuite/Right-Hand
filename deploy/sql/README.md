# RightHand SQL 变更脚本

仓库没有 SQL migration 框架；`deploy/sql` 下是可执行 SQL，部署时必须按文件名日期顺序手工执行。执行前备份，并在目标库确认当前结构。

## 2026-12-25 right_hand_error_log.sample_hash 唯一索引

脚本：`2026-12-25-right-hand-error-log-sample-hash-unique.sql`

原因：`RightHandErrorLogMapper.xml` 的 `upsertSample` 使用 `ON CONFLICT (sample_hash) DO UPDATE`，PostgreSQL 需要 `sample_hash` 上的唯一索引或唯一约束匹配。旧库只有主键，错误日志采样时报 `there is no unique or exclusion constraint matching the ON CONFLICT specification`，并让当前事务进入 aborted 状态，导致 Heart 异步 FAILED 的终态写回失败、任务卡在 RUNNING。

### 部署必须执行

1. 先做只读重复值预检：

```sql
SELECT sample_hash, count(*) AS occurrences, array_agg(id ORDER BY id) AS ids
FROM right_hand_error_log
WHERE sample_hash IS NOT NULL
GROUP BY sample_hash
HAVING count(*) > 1
ORDER BY occurrences DESC
;
```

2. 如预检返回任何行，先停止并确定去重策略：备份后保留一行并汇总 `occurrence_count`、保留最大 `last_seen` 并删除重复行，或者为重复项重新分配 `sample_hash` 以保留独立样本；处理后再次预检应为 0 行。脚本自身也会在发现重复时 `RAISE EXCEPTION` 中止，不会在重复数据上创建无效唯一索引。
3. 执行脚本（必须不在事务块内执行，`CONCURRENTLY` 不允许在事务块中）：

```powershell
psql -v ON_ERROR_STOP=1 -f deploy/sql/2026-12-25-right-hand-error-log-sample-hash-unique.sql
```

4. 验证索引存在且有效：

```sql
SELECT indexname, indexdef FROM pg_indexes WHERE tablename = 'right_hand_error_log';
SELECT indisvalid FROM pg_index WHERE indexrelid = 'uk_right_hand_error_log_sample_hash'::regclass;
```

5. 仅索引回滚（在本迁移导致问题时）：

```sql
DROP INDEX CONCURRENTLY IF EXISTS uk_right_hand_error_log_sample_hash;
```

说明：该索引是普通唯一索引（非 partial），与 `ON CONFLICT (sample_hash)` 匹配；PostgreSQL 唯一索引允许多个 `NULL`。`RightHandErrorLogService` 对空白 raw message 不写入，实际 `sample_hash` 均非 NULL。

发布前须在目标库按上述流程执行预检；只有预检返回 0 行且新建索引 `indisvalid=true` 后，才验证 ErrorLog upsert 成功且重复失败会递增 `occurrence_count`。
