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

## 2026-12-28 right_hand_canvas_history_stack 共享画布重做双栈

脚本：`2026-12-28-right-hand-canvas-history-stack.sql`，回滚：`2026-12-28-right-hand-canvas-history-stack-rollback.sql`

原因：共享画布此前只有前端内存 undo 栈和 `/workspace/undo`，没有服务端 redo 栈/历史游标；刷新后 undo/redo 状态不可恢复，且无法安全支持多步 undo→redo→undo。新增表按 workspace+user 持久化 UNDO/REDO 两套栈，每个条目引用一条 `right_hand_canvas_operation`，栈顶由 `sequence` 最大者决定。

### 部署必须执行

1. 备份目标库。
2. 执行：

```powershell
psql -v ON_ERROR_STOP=1 -f deploy/sql/2026-12-28-right-hand-canvas-history-stack.sql
```

3. 验证表、约束和索引：

```sql
SELECT to_regclass('public.right_hand_canvas_history_stack');
SELECT conname FROM pg_constraint WHERE conrelid = 'right_hand_canvas_history_stack'::regclass ORDER BY conname;
SELECT indexname FROM pg_indexes WHERE tablename = 'right_hand_canvas_history_stack';
```

4. 回滚（仅当需要撤回本迁移）：

```powershell
psql -v ON_ERROR_STOP=1 -f deploy/sql/2026-12-28-right-hand-canvas-history-stack-rollback.sql
```

说明：

- 迁移不回填历史操作：上线前已存在的 operation 行没有服务端栈条目，因此不会出现在 undo/redo 可用性中；上线后新产生的可撤销操作才会进入栈。这是有意的安全策略，避免把未知历史暴露为新按钮。
- 任何新的 mutation 会清空该 workspace 的 REDO 栈（跨用户失效），保证 redo 不回放被后续写入破坏的旧状态。
- undo/redo 的场景文档仍依赖 `right_hand_canvas_scene_write_history`，该表只保留最近 20 版场景；目标场景版本被清理后 undo/redo 会返回明确 409/历史快照错误，而不是静默覆盖。
- 旧版前端不会调用 `/workspace/redo`；新前端在加载 workspace 时读取 `undoAvailable/redoAvailable` 与 target id。

## 2026-12-28 sys_menu 权限码与菜单组件去 aid 化

脚本：`2026-12-28-right-hand-menu-permission-migration.sql`，回滚：`2026-12-28-right-hand-menu-permission-migration-rollback.sql`

变更说明：将 `sys_menu.perms` 的 `aid:*`/`aidconfig:*` 与 `sys_menu.component` 的 `aid/*`/`aidconfig/*` 按权威映射迁移为 `right-hand:*`/`right-hand-config:*` 与 `right-hand/*`/`right-hand-config/*`（含 comicasset/comicepisode/model/project/script 与 `aidconfig/aidconfig` 特殊映射）。只执行 3 条 `UPDATE sys_menu`（仅 `perms`、`component`），不 INSERT/DELETE/TRUNCATE/DDL，不改 `menu_id/parent_id/path/route_name/query/remark`，不触碰 `sys_role_menu`。迁移/回滚在单事务内用相对基线断言校验：总行数不变、`sys_role_menu` 行数不变且无悬挂、旧/新前缀与 component 行数一一对应、目标前缀无预先碰撞、旧前缀归零；幂等重跑影响 0 行。

适用基线：SQL 不写死本地计数，按事务开始时实际行数相对校验；本地参考基线为 `sys_menu` 224 行、`aid:%` 148 / `aidconfig:%` 14 / 组件 24+2、`sys_role_menu` 1 行（role 1 → menu 1316）。现场/生产库角色与菜单数未知，**不得假设本地 224 行 / `sys_role_menu=1`**；执行前必须先只读 `precheck` 并将实际计数与角色菜单核对结果与测试环境基线对照，按现场实际调整本地验收脚本中的精确断言，另行授权后才可执行迁移。

上线顺序（与阶段一 PLAN.md §6 一致）：① 准备 admin 前端构建（61 个权限字面量迁移文件，61 文件/202 处，先 typecheck/build 通过）→ ② 只读 `precheck` + 备份 `sys_menu`/`sys_role_menu` → ③ 维护窗口同一事务执行迁移 SQL → ④ 发布/生效 admin 新前端 → ⑤ 刷新页面触发 `/getInfo` 或重新登录，刷新缓存中的权限集 → ⑥ 执行 `postcheck` 与管理员 UI/接口验收。已登录会话未刷新前可能仍持有旧权限缓存，需刷新或重登后验证；本地普通角色 `role 2` 无 `sys_role_menu`，普通角色 UI 验收未授权时标 BLOCKED。

执行步骤：

```powershell
# 0) 仅针对明确的本地容器库；现场库需另行授权并使用对应 psql 连接
# 1) 只读预检（脚本位于阶段二交付目录；现场必须按实际计数调整断言）
docker exec -i right-hand-postgres-local psql -U root -d right_hand -v ON_ERROR_STOP=1 -f - < .right-hand-local/aid02-menu-migration/phase2/sql/precheck.sql
# 2) 备份 sys_menu / sys_role_menu 数据（示例）
docker exec right-hand-postgres-local pg_dump -U root -d right_hand -t sys_menu -t sys_role_menu --no-owner --no-privileges > sys_menu_sys_role_menu_backup.sql
# 3) 执行迁移（单事务，ON_ERROR_STOP=1；任一断言失败事务自动回滚）
docker exec -i right-hand-postgres-local psql -U root -d right_hand -v ON_ERROR_STOP=1 -f - < deploy/sql/2026-12-28-right-hand-menu-permission-migration.sql
# 4) 只读后检与本地精确断言（本地参考基线；现场须按 precheck 实际调整）
docker exec -i right-hand-postgres-local psql -U root -d right_hand -v ON_ERROR_STOP=1 -f - < .right-hand-local/aid02-menu-migration/phase2/sql/postcheck.sql
# 5) 幂等复跑（应影响 0 行且仍通过）
docker exec -i right-hand-postgres-local psql -U root -d right_hand -v ON_ERROR_STOP=1 -f - < deploy/sql/2026-12-28-right-hand-menu-permission-migration.sql
```

回滚步骤（仅在迁移导致问题时，且需按上线顺序先回退 admin 前端构建）：

```powershell
docker exec -i right-hand-postgres-local psql -U root -d right_hand -v ON_ERROR_STOP=1 -f - < deploy/sql/2026-12-28-right-hand-menu-permission-migration-rollback.sql
docker exec -i right-hand-postgres-local psql -U root -d right_hand -v ON_ERROR_STOP=1 -f - < .right-hand-local/aid02-menu-migration/phase2/sql/rollback-verify.sql
```

说明：

- 迁移后需全量替换 admin 前端权限字面量并发布，否则普通角色会出现权限窗口；超级管理员 `*:*:*` 不受前缀迁移影响。回滚时同步恢复旧 admin 构建并刷新/重登会话。
- `precheck.sql`/`postcheck.sql`/`rollback-verify.sql` 的最终版本位于 `.right-hand-local/aid02-menu-migration/phase2/sql/`；其中 `postcheck.sql` 与 `rollback-verify.sql` 含本地参考精确断言（224 行、148/14/24/2、`sys_role_menu=1`、role 1→menu 1316 等），现场执行前必须按实际 precheck 结果调整，不能直接照搬。
- 前端缺失 `sys_menu` 行的 64 个旧 token 与 24 个后端独有权限不在本次 SQL 新增/删除范围；另立后续任务处理。
- 本轮仅对本地 `right-hand-postgres-local/right_hand` 执行过迁移/幂等/回滚/恢复演练；现场/生产库未连接、未修改。

## 2026-12-29 sys_menu 菜单缺口补齐（64/74/24 去重 98 权限，仅新增 99 行）

脚本：`2026-12-29-right-hand-menu-gap-fill.sql`，回滚：`2026-12-29-right-hand-menu-gap-fill-rollback.sql`

变更说明：补齐阶段二报告附录 B/C/D 的缺口。B（64 个旧前端 token）全部映射到 C（74 个前端引用且后端 `@PreAuthorize` 存在但 `sys_menu` 缺行的 canonical 权限，其中 `audiorecord`/`homebanner` 为前缀 token，分别覆盖 6 个权限）；C 与 D（24 个后端独有权限）交集为 0；去重并集 **98 个权限**。迁移仅新增 **99 行**：20 个 C 菜单（`menu_id` 1400–1419）+ 79 个 F 按钮/权限行（1420–1498），显式确定性 ID，覆盖 98 个权限（C 行承载 19 个读权限，其中 1402 `right-hand/authoring/index` 为组合工作区入口、`perms` 为空；79 个 F 行承载其余 79 个权限）。不改既有 `sys_menu` 行、不删除/重建、不修改 `sys_role_menu`/`sys_user`/`sys_role`/`sys_user_role`、不修改序列、不执行 DDL。

范围与归属要点：
- 新 C 菜单复用既有父目录：`1260 AI 能力中心`（Skill 管理、Agent 管理、Agent 与 Skill 编制、助手运行治理、业务分组、计算节点、自由画布协作配置、自由画布权益、错误处理）、`1261 漫剧运营`（画布模型库、自由画布项目、分镜配音业务记录）、`1262 运营管理`（流程审核、画布审核、发布管理、首页Banner、SEO 管理中心）、`2 监控管理`（供应商余额监控、自由画布协作会话）、`108 日志管理`（自由画布操作审计）。
- 既有 C 菜单挂 F：`1225 模型管理`（`right-hand-model` 5、`right-hand-provider` 6、`diymodelconfig` 6）、`1226 角色道具场景`（`role-voice-binding:list` 1）、`1265 AI业务编排`（`funcconfig:list` 1）、`1296 错误规则管理`（`errorrule:query` 1）、`1311 策略矩阵`（`genagentpool:export` 1）、`1350 项目升级配置`（`upgrade:nginx` 1）。无独立 admin 视图的后端权限（`diymodelconfig`、`role-voice-binding:list`）不新增无组件死路由，只以 F 行授权。
- 既有 10 行孤儿菜单（1220–1224 / 1287–1290 / 1320）、既有 3 组重复权限（1303/1304、1296/1297、1316/1317）和范围外视图（如 `right-hand/notification/index` 使用的 `system:notification:*`）均保持原样。
- 本地参考基线的 `sys_menu_menu_id_seq` 为 `last_value=1, is_called=false`，与最大 `menu_id=1357` 不一致；本脚本使用显式 ID 插入，不调用 `nextval`、不修改 sequence。现场若 1400–1498 或任一目标权限码已存在，脚本会 precheck 失败并中止，须先人工核对/调整。

执行步骤（现场/生产库须另行授权后操作；以下仅示意本地容器库，本地验收脚本含本地精确断言，现场不可照搬）：

```powershell
# 0) 先备份目标库（至少 sys_menu/sys_role_menu/sys_user/sys_role/sys_user_role 或整库）
# 1) 只读预检：确认 sys_menu 实际计数、角色菜单基线、ID 1400-1498 未被占用、98 个目标权限码尚不存在
docker exec -i right-hand-postgres-local psql -U root -d right_hand -v ON_ERROR_STOP=1 -f - < .right-hand-local/aid02-menu-gap-fill-20261229/sql/precheck.sql
# 2) 执行迁移（单事务，ON_ERROR_STOP=1；任一断言失败事务中止）
docker exec -i right-hand-postgres-local psql -U root -d right_hand -v ON_ERROR_STOP=1 -f - < deploy/sql/2026-12-29-right-hand-menu-gap-fill.sql
# 3) 只读后检（本地参考断言；现场须按 precheck 实际计数调整）
docker exec -i right-hand-postgres-local psql -U root -d right_hand -v ON_ERROR_STOP=1 -f - < .right-hand-local/aid02-menu-gap-fill-20261229/sql/postcheck.sql
# 4) 幂等复跑：应插入 0 行且校验通过
docker exec -i right-hand-postgres-local psql -U root -d right_hand -v ON_ERROR_STOP=1 -f - < deploy/sql/2026-12-29-right-hand-menu-gap-fill.sql
```

回滚步骤（仅在需要撤回且以下前置条件均满足时）：

```powershell
# 前置：先将 sys_role_menu 中引用新增 menu_id 1400-1498 的行人工移除（迁移/回滚都不会修改 sys_role_menu）
#       确认没有其它菜单以新增 ID 为 parent_id，并确认新增行内容未被改动
docker exec -i right-hand-postgres-local psql -U root -d right_hand -v ON_ERROR_STOP=1 -f - < deploy/sql/2026-12-29-right-hand-menu-gap-fill-rollback.sql
docker exec -i right-hand-postgres-local psql -U root -d right_hand -v ON_ERROR_STOP=1 -f - < .right-hand-local/aid02-menu-gap-fill-20261229/sql/rollback-verify.sql
```

说明：
- 迁移单事务内做 pre/post 相对断言：只接受 1400–1498 全部不存在（首次）或 99 行全部存在且内容一致（幂等重跑）；断言父级存在且类型正确（C 行挂 M，F 行挂 C/新 C）、无同级重名/order 冲突、无全局 M/C path 冲突、无目标权限行预先存在、`sys_role_menu` 行数及无悬挂不变、新增 99 行内容与权限覆盖 98/98 完全一致。`ON CONFLICT (menu_id) DO NOTHING` 仅用于幂等重跑，首次插入必须是 99 行。
- 回滚单事务内仅执行一条 `DELETE FROM sys_menu ... USING expected`，要求 `menu_id`、`menu_name`、`parent_id`、`order_num`、`path`、`component`、`menu_type`、`perms`、`icon`、状态字段等与迁移期望完全一致；若任一 1400–1498 行被 `sys_role_menu` 引用、被其它菜单引用为父级、内容不一致或仅部分存在（既非 0 也非 99 行）即 `RAISE EXCEPTION` 中止。回滚为 0 行或 99→0 行，重复执行幂等；不触碰既有 224 行及角色菜单行。
- 迁移不自动给任何角色授权新菜单；需要在角色管理中由授权管理员按需将新 C/F 行加入 `sys_role_menu` 并刷新/重登会话（`getInfo`/`getRouters`，权限缓存见 `SysLoginController`）。超级管理员 `*:*:*` 不受菜单授权影响。
- 执行后建议用管理员 UI/接口确认新菜单路由可到达（尤其 `authoring` 工作区、`providerbalance`、`canvas/*`、`error-handling`、`skill`、`seo` 等）；新增 C 菜单的 `component` 均已校验存在于 `right-hand-web/admin/src/views/`。
- 本地演练证据位于 `.right-hand-local/aid02-menu-gap-fill-20261229/evidence/`（含缺口矩阵、备份、SQL 静态检查、precheck/postcheck/幂等/回滚/再迁移日志与快照哈希、边界校验与报告）。现场/生产库本轮未连接、未执行，现场须按上述 precheck 结果另行调整本地精确断言并取得授权后操作。
