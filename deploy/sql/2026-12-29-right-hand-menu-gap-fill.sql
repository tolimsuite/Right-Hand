-- AID-02 阶段三：RightHand sys_menu 缺口补齐（仅新增 99 行，显式 menu_id 1400-1498）
-- 适用基线：2026-12-28 菜单权限迁移完成后的本地 right_hand 参考状态；现场/生产库执行前必须按 README 只读 precheck 并调整。
-- 范围：20 个 C 菜单（1400-1419）+ 79 个 F 权限行（1420-1498）；覆盖 64 旧前端 token / 74 前端引用后端权限 / 24 后端独有权限去重后的 98 个权限。
-- 约束：本脚本只有 INSERT 语句，不修改已有行，不触碰 sys_role_menu/sys_user/sys_role/sys_user_role，不修改序列。
-- 幂等：首次执行插入 99 行；重复执行插入 0 行且所有校验通过；若显式 ID 或目标权限发生冲突/内容不一致则 RAISE EXCEPTION 中止事务。
BEGIN;

DO $aid02_gap_fill$
DECLARE
  v_expected_rows CONSTANT integer := 99;
  v_expected_perm_rows CONSTANT integer := 98;
  v_expected_c_rows CONSTANT integer := 20;
  v_expected_f_rows CONSTANT integer := 79;
  v_ids CONSTANT bigint[] := ARRAY[1400,1401,1402,1403,1404,1405,1406,1407,1408,1409,1410,1411,1412,1413,1414,1415,1416,1417,1418,1419,1420,1421,1422,1423,1424,1425,1426,1427,1428,1429,1430,1431,1432,1433,1434,1435,1436,1437,1438,1439,1440,1441,1442,1443,1444,1445,1446,1447,1448,1449,1450,1451,1452,1453,1454,1455,1456,1457,1458,1459,1460,1461,1462,1463,1464,1465,1466,1467,1468,1469,1470,1471,1472,1473,1474,1475,1476,1477,1478,1479,1480,1481,1482,1483,1484,1485,1486,1487,1488,1489,1490,1491,1492,1493,1494,1495,1496,1497,1498]::bigint[];
  v_new_c_ids CONSTANT bigint[] := ARRAY[1400,1401,1402,1403,1404,1405,1406,1407,1408,1409,1410,1411,1412,1413,1414,1415,1416,1417,1418,1419]::bigint[];
  v_target_perms CONSTANT text[] := ARRAY['right-hand:skill:list','right-hand:runtimeAgent:query','right-hand:assistant:agent:list','right-hand:businessGroup:query','right-hand:compute:query','right-hand:canvas:config:query','right-hand:canvas:entitlement:list','right-hand:diagnostics:view','right-hand:canvas:audit:list','right-hand:canvasModel:list','right-hand:canvas:project:list','right-hand:audit:list','right-hand:canvasAudit:list','right-hand:publish:list','right-hand:homebanner:list','right-hand:seo:list','right-hand:audiorecord:list','right-hand:providerbalance:list','right-hand:canvas:session:list','right-hand:right-hand-model:query','right-hand:right-hand-model:add','right-hand:right-hand-model:edit','right-hand:right-hand-model:remove','right-hand:right-hand-model:export','right-hand:right-hand-provider:list','right-hand:right-hand-provider:query','right-hand:right-hand-provider:add','right-hand:right-hand-provider:edit','right-hand:right-hand-provider:remove','right-hand:right-hand-provider:export','right-hand:diymodelconfig:list','right-hand:diymodelconfig:query','right-hand:diymodelconfig:add','right-hand:diymodelconfig:edit','right-hand:diymodelconfig:remove','right-hand:diymodelconfig:export','right-hand:errorrule:query','right-hand:funcconfig:list','right-hand:genagentpool:export','right-hand-config:upgrade:nginx','right-hand:role-voice-binding:list','right-hand:skill:query','right-hand:skill:edit','right-hand:skill:remove','right-hand:skill:restore','right-hand:skill:run:list','right-hand:skill:run:query','right-hand:runtimeAgent:edit','right-hand:runtimeAgent:remove','right-hand:runtimeAgent:run:list','right-hand:runtimeAgent:run:query','right-hand:assistant:agent:query','right-hand:assistant:agent:edit','right-hand:assistant:agent:publish','right-hand:assistant:agent:activate','right-hand:assistant:run:list','right-hand:assistant:run:query','right-hand:assistant:tool:query','right-hand:assistant:budget:list','right-hand:assistant:budget:query','right-hand:assistant:input:list','right-hand:assistant:input:query','right-hand:businessGroup:edit','right-hand:compute:edit','right-hand:canvas:config:edit','right-hand:canvas:entitlement:edit','right-hand:diagnostics:manage','right-hand:diagnostics:send','right-hand:canvasModel:query','right-hand:canvasModel:add','right-hand:canvasModel:edit','right-hand:canvasModel:remove','right-hand:canvas:project:query','right-hand:audit:query','right-hand:audit:audit','right-hand:canvasAudit:query','right-hand:canvasAudit:review','right-hand:canvasAudit:offline','right-hand:publish:query','right-hand:publish:edit','right-hand:publish:whitelist','right-hand:homebanner:query','right-hand:homebanner:add','right-hand:homebanner:edit','right-hand:homebanner:remove','right-hand:homebanner:export','right-hand:seo:query','right-hand:seo:edit','right-hand:seo:submit','right-hand:audiorecord:query','right-hand:audiorecord:add','right-hand:audiorecord:edit','right-hand:audiorecord:remove','right-hand:audiorecord:export','right-hand:providerbalance:query','right-hand:providerbalance:edit','right-hand:providerbalance:test','right-hand:canvas:session:terminate']::text[];
  v_inserted integer := 0;
  v_present_before bigint := 0;
  v_bad_rows bigint := 0;
  v_menu_total_before bigint := 0;
  v_menu_total_after bigint := 0;
  v_role_menu_total_before bigint := 0;
  v_role_menu_total_after bigint := 0;
  v_dangling_role_menu_before bigint := 0;
  v_dangling_role_menu_after bigint := 0;
  v_role_refs_before bigint := 0;
  v_perm_collisions bigint := 0;
  v_name_conflicts bigint := 0;
  v_order_conflicts bigint := 0;
  v_path_conflicts bigint := 0;
  v_bad_parents bigint := 0;
  v_new_rows_present bigint := 0;
  v_new_c_present bigint := 0;
  v_new_f_present bigint := 0;
  v_target_perm_rows bigint := 0;
  v_missing_perms bigint := 0;
  v_duplicate_target_rows bigint := 0;
BEGIN
  SELECT
    (SELECT count(*) FROM sys_menu)::bigint,
    (SELECT count(*) FROM sys_role_menu)::bigint,
    (SELECT count(*) FROM sys_role_menu rm LEFT JOIN sys_menu m ON m.menu_id = rm.menu_id WHERE m.menu_id IS NULL)::bigint,
    (SELECT count(*) FROM sys_menu WHERE menu_id = ANY(v_ids))::bigint,
    (SELECT count(*) FROM sys_role_menu WHERE menu_id = ANY(v_ids))::bigint
  INTO v_menu_total_before, v_role_menu_total_before, v_dangling_role_menu_before, v_present_before, v_role_refs_before;

  IF v_dangling_role_menu_before <> 0 THEN
    RAISE EXCEPTION 'aid02 gap fill precheck failed: sys_role_menu contains % dangling rows', v_dangling_role_menu_before;
  END IF;
  IF v_present_before NOT IN (0, v_expected_rows) THEN
    RAISE EXCEPTION 'aid02 gap fill precheck failed: expected 0 or % rows in menu_id 1400-1498, found %', v_expected_rows, v_present_before;
  END IF;
  IF v_present_before = 0 AND v_role_refs_before <> 0 THEN
    RAISE EXCEPTION 'aid02 gap fill precheck failed: fresh install but sys_role_menu already references % new menu ids', v_role_refs_before;
  END IF;
  IF v_present_before > 0 THEN

    SELECT count(*) INTO v_bad_rows
    FROM (VALUES
      (1400::bigint, 'Skill 管理'::text, 1260::bigint, 9::integer, 'skill'::text, 'right-hand/skill/index'::text, 'C'::text, 'right-hand:skill:list'::text, 'tool'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', 'Skill 列表与运行记录入口'::text),
      (1401, 'Agent 管理'::text, 1260, 10, 'runtimeagent'::text, 'right-hand/runtimeAgent/index'::text, 'C'::text, 'right-hand:runtimeAgent:query'::text, 'skill'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '旧版 Agent 管理入口'::text),
      (1402, 'Agent 与 Skill 编制'::text, 1260, 11, 'authoring'::text, 'right-hand/authoring/index'::text, 'C'::text, ''::text, 'edit'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', 'Agent / Skill 可视化编制工作区入口'::text),
      (1403, '助手运行治理'::text, 1260, 12, 'assistant'::text, 'right-hand/assistant/index'::text, 'C'::text, 'right-hand:assistant:agent:list'::text, 'eye'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '主 Agent 版本、运行审计、工具、预算与输入治理'::text),
      (1404, '业务分组'::text, 1260, 13, 'businessgroup'::text, 'right-hand/businessGroup/index'::text, 'C'::text, 'right-hand:businessGroup:query'::text, 'tree'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '按层级组织 Skill 与 Agent 的业务分组'::text),
      (1405, '计算节点'::text, 1260, 14, 'compute'::text, 'right-hand/compute/index'::text, 'C'::text, 'right-hand:compute:query'::text, 'server'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '预演台计算节点配置与场景助手设置'::text),
      (1406, '自由画布协作配置'::text, 1260, 15, 'canvasconfig'::text, 'canvas/config/index'::text, 'C'::text, 'right-hand:canvas:config:query'::text, 'component'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布系统默认容量与协作安全边界'::text),
      (1407, '自由画布权益'::text, 1260, 16, 'canvasentitlement'::text, 'canvas/entitlement/index'::text, 'C'::text, 'right-hand:canvas:entitlement:list'::text, 'people'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布默认能力与用户特殊授权'::text),
      (1408, '错误处理'::text, 1260, 17, 'errorhandling'::text, 'right-hand/error-handling/index'::text, 'C'::text, 'right-hand:diagnostics:view'::text, 'documentation'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '诊断错误采集、授权与报告提交'::text),
      (1409, '自由画布操作审计'::text, 108, 3, 'canvasopaudit'::text, 'canvas/audit/index'::text, 'C'::text, 'right-hand:canvas:audit:list'::text, 'log'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布后台操作审计查询'::text),
      (1410, '画布模型库'::text, 1261, 29, 'canvasmodels'::text, 'right-hand/canvasModels/index'::text, 'C'::text, 'right-hand:canvasModel:list'::text, 'table'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布 3D 模型与分类管理'::text),
      (1411, '自由画布项目'::text, 1261, 30, 'canvasproject'::text, 'canvas/project/index'::text, 'C'::text, 'right-hand:canvas:project:list'::text, 'list'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布项目、工作区规模与在线协作只读查看'::text),
      (1412, '流程审核'::text, 1262, 5, 'audit'::text, 'right-hand/audit/index'::text, 'C'::text, 'right-hand:audit:list'::text, 'form'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '项目、电影、剧集提审处理与审核记录'::text),
      (1413, '画布审核'::text, 1262, 6, 'canvasaudit'::text, 'right-hand/canvasAudit/index'::text, 'C'::text, 'right-hand:canvasAudit:list'::text, 'eye'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '固定发布版本的画布作品审核、查询与下架'::text),
      (1414, '发布管理'::text, 1262, 7, 'publish'::text, 'right-hand/publishmanage/index'::text, 'C'::text, 'right-hand:publish:list'::text, 'upload'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '作品上下架、回撤与发布白名单管理'::text),
      (1415, '首页Banner'::text, 1262, 8, 'homebanner'::text, 'right-hand/homebanner/index'::text, 'C'::text, 'right-hand:homebanner:list'::text, 'message'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '首页 Banner 运营位管理'::text),
      (1416, 'SEO 管理中心'::text, 1262, 9, 'seo'::text, 'right-hand/seo/index'::text, 'C'::text, 'right-hand:seo:list'::text, 'search'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '搜索引擎可发现页面、抓取规则与提交记录管理'::text),
      (1417, '分镜配音业务记录'::text, 1261, 31, 'audiorecord'::text, 'right-hand/audio/index'::text, 'C'::text, 'right-hand:audiorecord:list'::text, 'log'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '分镜配音与口型业务记录查询'::text),
      (1418, '供应商余额监控'::text, 2, 7, 'providerbalance'::text, 'right-hand/providerbalance/index'::text, 'C'::text, 'right-hand:providerbalance:list'::text, 'money'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '供应商余额监控、提醒人、规则与渠道配置'::text),
      (1419, '自由画布协作会话'::text, 2, 8, 'canvassession'::text, 'canvas/session/index'::text, 'C'::text, 'right-hand:canvas:session:list'::text, 'online'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布在线协作会话查看与终止'::text),
      (1420, '模型查询'::text, 1225, 1, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1421, '模型新增'::text, 1225, 2, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1422, '模型修改'::text, 1225, 3, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1423, '模型删除'::text, 1225, 4, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1424, '模型导出'::text, 1225, 5, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1425, '服务商列表'::text, 1225, 6, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1426, '服务商查询'::text, 1225, 7, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1427, '服务商新增'::text, 1225, 8, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1428, '服务商修改'::text, 1225, 9, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1429, '服务商删除'::text, 1225, 10, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1430, '服务商导出'::text, 1225, 11, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1431, '自定义模型配置列表'::text, 1225, 12, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1432, '自定义模型配置查询'::text, 1225, 13, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1433, '自定义模型配置新增'::text, 1225, 14, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1434, '自定义模型配置修改'::text, 1225, 15, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1435, '自定义模型配置删除'::text, 1225, 16, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1436, '自定义模型配置导出'::text, 1225, 17, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1437, '错误规则详情查询'::text, 1296, 7, '#'::text, ''::text, 'F'::text, 'right-hand:errorrule:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1438, '模型池列表'::text, 1265, 6, '#'::text, ''::text, 'F'::text, 'right-hand:funcconfig:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1439, '矩阵导出'::text, 1311, 5, '#'::text, ''::text, 'F'::text, 'right-hand:genagentpool:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1440, 'Nginx 管理'::text, 1350, 8, '#'::text, ''::text, 'F'::text, 'right-hand-config:upgrade:nginx'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1441, '角色音色绑定列表'::text, 1226, 6, '#'::text, ''::text, 'F'::text, 'right-hand:role-voice-binding:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1442, 'Skill 查询'::text, 1400, 1, '#'::text, ''::text, 'F'::text, 'right-hand:skill:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1443, 'Skill 修改'::text, 1400, 2, '#'::text, ''::text, 'F'::text, 'right-hand:skill:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1444, 'Skill 删除'::text, 1400, 3, '#'::text, ''::text, 'F'::text, 'right-hand:skill:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1445, 'Skill 恢复'::text, 1400, 4, '#'::text, ''::text, 'F'::text, 'right-hand:skill:restore'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1446, 'Skill 运行记录列表'::text, 1400, 5, '#'::text, ''::text, 'F'::text, 'right-hand:skill:run:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1447, 'Skill 运行记录查询'::text, 1400, 6, '#'::text, ''::text, 'F'::text, 'right-hand:skill:run:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1448, 'Agent 修改'::text, 1401, 1, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1449, 'Agent 删除'::text, 1401, 2, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1450, 'Agent 运行记录列表'::text, 1401, 3, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:run:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1451, 'Agent 运行记录查询'::text, 1401, 4, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:run:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1452, 'Agent 版本查询'::text, 1403, 1, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1453, 'Agent 版本修改'::text, 1403, 2, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1454, 'Agent 版本发布'::text, 1403, 3, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:publish'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1455, 'Agent 版本启用'::text, 1403, 4, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:activate'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1456, '助手运行记录列表'::text, 1403, 5, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:run:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1457, '助手运行记录查询'::text, 1403, 6, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:run:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1458, '工具目录查询'::text, 1403, 7, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:tool:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1459, '预算授权列表'::text, 1403, 8, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:budget:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1460, '预算授权查询'::text, 1403, 9, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:budget:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1461, '输入记录列表'::text, 1403, 10, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:input:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1462, '输入记录查询'::text, 1403, 11, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:input:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1463, '业务分组修改'::text, 1404, 1, '#'::text, ''::text, 'F'::text, 'right-hand:businessGroup:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1464, '计算节点修改'::text, 1405, 1, '#'::text, ''::text, 'F'::text, 'right-hand:compute:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1465, '自由画布协作配置修改'::text, 1406, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:config:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1466, '自由画布权益修改'::text, 1407, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:entitlement:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1467, '错误处理管理'::text, 1408, 1, '#'::text, ''::text, 'F'::text, 'right-hand:diagnostics:manage'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1468, '错误报告提交'::text, 1408, 2, '#'::text, ''::text, 'F'::text, 'right-hand:diagnostics:send'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1469, '画布模型查询'::text, 1410, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1470, '画布模型新增'::text, 1410, 2, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1471, '画布模型修改'::text, 1410, 3, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1472, '画布模型删除'::text, 1410, 4, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1473, '自由画布项目查询'::text, 1411, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:project:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1474, '流程审核查询'::text, 1412, 1, '#'::text, ''::text, 'F'::text, 'right-hand:audit:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1475, '流程审核处理'::text, 1412, 2, '#'::text, ''::text, 'F'::text, 'right-hand:audit:audit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1476, '画布审核查询'::text, 1413, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvasAudit:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1477, '画布审核处理'::text, 1413, 2, '#'::text, ''::text, 'F'::text, 'right-hand:canvasAudit:review'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1478, '画布审核下架'::text, 1413, 3, '#'::text, ''::text, 'F'::text, 'right-hand:canvasAudit:offline'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1479, '发布管理查询'::text, 1414, 1, '#'::text, ''::text, 'F'::text, 'right-hand:publish:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1480, '发布管理编辑'::text, 1414, 2, '#'::text, ''::text, 'F'::text, 'right-hand:publish:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1481, '发布白名单管理'::text, 1414, 3, '#'::text, ''::text, 'F'::text, 'right-hand:publish:whitelist'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1482, 'Banner 查询'::text, 1415, 1, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1483, 'Banner 新增'::text, 1415, 2, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1484, 'Banner 修改'::text, 1415, 3, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1485, 'Banner 删除'::text, 1415, 4, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1486, 'Banner 导出'::text, 1415, 5, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1487, 'SEO 页面查询'::text, 1416, 1, '#'::text, ''::text, 'F'::text, 'right-hand:seo:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1488, 'SEO 页面修改'::text, 1416, 2, '#'::text, ''::text, 'F'::text, 'right-hand:seo:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1489, 'SEO 提交'::text, 1416, 3, '#'::text, ''::text, 'F'::text, 'right-hand:seo:submit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1490, '配音记录查询'::text, 1417, 1, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1491, '配音记录新增'::text, 1417, 2, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1492, '配音记录修改'::text, 1417, 3, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1493, '配音记录删除'::text, 1417, 4, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1494, '配音记录导出'::text, 1417, 5, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1495, '供应商余额查询'::text, 1418, 1, '#'::text, ''::text, 'F'::text, 'right-hand:providerbalance:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1496, '供应商余额配置修改'::text, 1418, 2, '#'::text, ''::text, 'F'::text, 'right-hand:providerbalance:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1497, '供应商余额测试'::text, 1418, 3, '#'::text, ''::text, 'F'::text, 'right-hand:providerbalance:test'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1498, '自由画布协作会话终止'::text, 1419, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:session:terminate'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text)
    ) AS e(menu_id, menu_name, parent_id, order_num, path, component, menu_type, perms, icon, create_by, create_time, remark)
    JOIN sys_menu m ON m.menu_id = e.menu_id
    WHERE m.menu_name IS DISTINCT FROM e.menu_name
       OR m.parent_id IS DISTINCT FROM e.parent_id
       OR m.order_num IS DISTINCT FROM e.order_num
       OR COALESCE(m.path, '') IS DISTINCT FROM e.path
       OR COALESCE(m.component, '') IS DISTINCT FROM e.component
       OR COALESCE(m.menu_type, '') IS DISTINCT FROM e.menu_type
       OR COALESCE(m.perms, '') IS DISTINCT FROM e.perms
       OR COALESCE(m.icon, '') IS DISTINCT FROM e.icon
       OR COALESCE(m.remark, '') IS DISTINCT FROM e.remark
       OR COALESCE(m.status, '') IS DISTINCT FROM '0'
       OR COALESCE(m.visible, '') IS DISTINCT FROM '0'
       OR COALESCE(m.is_frame, '') IS DISTINCT FROM '1'
       OR COALESCE(m.is_cache, '') IS DISTINCT FROM '0'
       OR COALESCE(m.route_name, '') IS DISTINCT FROM ''
       OR m.parent_name IS NOT NULL
       OR m.query IS NOT NULL
       OR m.create_by IS DISTINCT FROM e.create_by
       OR m.create_time IS DISTINCT FROM e.create_time
       OR COALESCE(m.update_by, '') IS DISTINCT FROM ''
       OR m.update_time IS NOT NULL;

    IF v_bad_rows <> 0 THEN
      RAISE EXCEPTION 'aid02 gap fill precheck failed: % existing rows in menu_id 1400-1498 have unexpected content', v_bad_rows;
    END IF;
  END IF;

  SELECT count(*) INTO v_perm_collisions FROM sys_menu m WHERE m.menu_id <> ALL(v_ids) AND m.perms = ANY(v_target_perms);
  IF v_perm_collisions <> 0 THEN
    RAISE EXCEPTION 'aid02 gap fill precheck failed: % target permission rows already exist outside menu_id 1400-1498', v_perm_collisions;
  END IF;

  SELECT count(*) INTO v_name_conflicts
  FROM (VALUES
      (1400::bigint, 'Skill 管理'::text, 1260::bigint, 9::integer, 'skill'::text, 'right-hand/skill/index'::text, 'C'::text, 'right-hand:skill:list'::text, 'tool'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', 'Skill 列表与运行记录入口'::text),
      (1401, 'Agent 管理'::text, 1260, 10, 'runtimeagent'::text, 'right-hand/runtimeAgent/index'::text, 'C'::text, 'right-hand:runtimeAgent:query'::text, 'skill'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '旧版 Agent 管理入口'::text),
      (1402, 'Agent 与 Skill 编制'::text, 1260, 11, 'authoring'::text, 'right-hand/authoring/index'::text, 'C'::text, ''::text, 'edit'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', 'Agent / Skill 可视化编制工作区入口'::text),
      (1403, '助手运行治理'::text, 1260, 12, 'assistant'::text, 'right-hand/assistant/index'::text, 'C'::text, 'right-hand:assistant:agent:list'::text, 'eye'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '主 Agent 版本、运行审计、工具、预算与输入治理'::text),
      (1404, '业务分组'::text, 1260, 13, 'businessgroup'::text, 'right-hand/businessGroup/index'::text, 'C'::text, 'right-hand:businessGroup:query'::text, 'tree'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '按层级组织 Skill 与 Agent 的业务分组'::text),
      (1405, '计算节点'::text, 1260, 14, 'compute'::text, 'right-hand/compute/index'::text, 'C'::text, 'right-hand:compute:query'::text, 'server'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '预演台计算节点配置与场景助手设置'::text),
      (1406, '自由画布协作配置'::text, 1260, 15, 'canvasconfig'::text, 'canvas/config/index'::text, 'C'::text, 'right-hand:canvas:config:query'::text, 'component'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布系统默认容量与协作安全边界'::text),
      (1407, '自由画布权益'::text, 1260, 16, 'canvasentitlement'::text, 'canvas/entitlement/index'::text, 'C'::text, 'right-hand:canvas:entitlement:list'::text, 'people'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布默认能力与用户特殊授权'::text),
      (1408, '错误处理'::text, 1260, 17, 'errorhandling'::text, 'right-hand/error-handling/index'::text, 'C'::text, 'right-hand:diagnostics:view'::text, 'documentation'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '诊断错误采集、授权与报告提交'::text),
      (1409, '自由画布操作审计'::text, 108, 3, 'canvasopaudit'::text, 'canvas/audit/index'::text, 'C'::text, 'right-hand:canvas:audit:list'::text, 'log'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布后台操作审计查询'::text),
      (1410, '画布模型库'::text, 1261, 29, 'canvasmodels'::text, 'right-hand/canvasModels/index'::text, 'C'::text, 'right-hand:canvasModel:list'::text, 'table'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布 3D 模型与分类管理'::text),
      (1411, '自由画布项目'::text, 1261, 30, 'canvasproject'::text, 'canvas/project/index'::text, 'C'::text, 'right-hand:canvas:project:list'::text, 'list'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布项目、工作区规模与在线协作只读查看'::text),
      (1412, '流程审核'::text, 1262, 5, 'audit'::text, 'right-hand/audit/index'::text, 'C'::text, 'right-hand:audit:list'::text, 'form'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '项目、电影、剧集提审处理与审核记录'::text),
      (1413, '画布审核'::text, 1262, 6, 'canvasaudit'::text, 'right-hand/canvasAudit/index'::text, 'C'::text, 'right-hand:canvasAudit:list'::text, 'eye'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '固定发布版本的画布作品审核、查询与下架'::text),
      (1414, '发布管理'::text, 1262, 7, 'publish'::text, 'right-hand/publishmanage/index'::text, 'C'::text, 'right-hand:publish:list'::text, 'upload'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '作品上下架、回撤与发布白名单管理'::text),
      (1415, '首页Banner'::text, 1262, 8, 'homebanner'::text, 'right-hand/homebanner/index'::text, 'C'::text, 'right-hand:homebanner:list'::text, 'message'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '首页 Banner 运营位管理'::text),
      (1416, 'SEO 管理中心'::text, 1262, 9, 'seo'::text, 'right-hand/seo/index'::text, 'C'::text, 'right-hand:seo:list'::text, 'search'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '搜索引擎可发现页面、抓取规则与提交记录管理'::text),
      (1417, '分镜配音业务记录'::text, 1261, 31, 'audiorecord'::text, 'right-hand/audio/index'::text, 'C'::text, 'right-hand:audiorecord:list'::text, 'log'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '分镜配音与口型业务记录查询'::text),
      (1418, '供应商余额监控'::text, 2, 7, 'providerbalance'::text, 'right-hand/providerbalance/index'::text, 'C'::text, 'right-hand:providerbalance:list'::text, 'money'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '供应商余额监控、提醒人、规则与渠道配置'::text),
      (1419, '自由画布协作会话'::text, 2, 8, 'canvassession'::text, 'canvas/session/index'::text, 'C'::text, 'right-hand:canvas:session:list'::text, 'online'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布在线协作会话查看与终止'::text),
      (1420, '模型查询'::text, 1225, 1, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1421, '模型新增'::text, 1225, 2, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1422, '模型修改'::text, 1225, 3, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1423, '模型删除'::text, 1225, 4, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1424, '模型导出'::text, 1225, 5, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1425, '服务商列表'::text, 1225, 6, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1426, '服务商查询'::text, 1225, 7, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1427, '服务商新增'::text, 1225, 8, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1428, '服务商修改'::text, 1225, 9, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1429, '服务商删除'::text, 1225, 10, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1430, '服务商导出'::text, 1225, 11, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1431, '自定义模型配置列表'::text, 1225, 12, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1432, '自定义模型配置查询'::text, 1225, 13, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1433, '自定义模型配置新增'::text, 1225, 14, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1434, '自定义模型配置修改'::text, 1225, 15, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1435, '自定义模型配置删除'::text, 1225, 16, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1436, '自定义模型配置导出'::text, 1225, 17, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1437, '错误规则详情查询'::text, 1296, 7, '#'::text, ''::text, 'F'::text, 'right-hand:errorrule:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1438, '模型池列表'::text, 1265, 6, '#'::text, ''::text, 'F'::text, 'right-hand:funcconfig:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1439, '矩阵导出'::text, 1311, 5, '#'::text, ''::text, 'F'::text, 'right-hand:genagentpool:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1440, 'Nginx 管理'::text, 1350, 8, '#'::text, ''::text, 'F'::text, 'right-hand-config:upgrade:nginx'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1441, '角色音色绑定列表'::text, 1226, 6, '#'::text, ''::text, 'F'::text, 'right-hand:role-voice-binding:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1442, 'Skill 查询'::text, 1400, 1, '#'::text, ''::text, 'F'::text, 'right-hand:skill:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1443, 'Skill 修改'::text, 1400, 2, '#'::text, ''::text, 'F'::text, 'right-hand:skill:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1444, 'Skill 删除'::text, 1400, 3, '#'::text, ''::text, 'F'::text, 'right-hand:skill:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1445, 'Skill 恢复'::text, 1400, 4, '#'::text, ''::text, 'F'::text, 'right-hand:skill:restore'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1446, 'Skill 运行记录列表'::text, 1400, 5, '#'::text, ''::text, 'F'::text, 'right-hand:skill:run:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1447, 'Skill 运行记录查询'::text, 1400, 6, '#'::text, ''::text, 'F'::text, 'right-hand:skill:run:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1448, 'Agent 修改'::text, 1401, 1, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1449, 'Agent 删除'::text, 1401, 2, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1450, 'Agent 运行记录列表'::text, 1401, 3, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:run:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1451, 'Agent 运行记录查询'::text, 1401, 4, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:run:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1452, 'Agent 版本查询'::text, 1403, 1, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1453, 'Agent 版本修改'::text, 1403, 2, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1454, 'Agent 版本发布'::text, 1403, 3, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:publish'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1455, 'Agent 版本启用'::text, 1403, 4, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:activate'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1456, '助手运行记录列表'::text, 1403, 5, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:run:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1457, '助手运行记录查询'::text, 1403, 6, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:run:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1458, '工具目录查询'::text, 1403, 7, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:tool:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1459, '预算授权列表'::text, 1403, 8, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:budget:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1460, '预算授权查询'::text, 1403, 9, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:budget:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1461, '输入记录列表'::text, 1403, 10, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:input:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1462, '输入记录查询'::text, 1403, 11, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:input:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1463, '业务分组修改'::text, 1404, 1, '#'::text, ''::text, 'F'::text, 'right-hand:businessGroup:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1464, '计算节点修改'::text, 1405, 1, '#'::text, ''::text, 'F'::text, 'right-hand:compute:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1465, '自由画布协作配置修改'::text, 1406, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:config:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1466, '自由画布权益修改'::text, 1407, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:entitlement:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1467, '错误处理管理'::text, 1408, 1, '#'::text, ''::text, 'F'::text, 'right-hand:diagnostics:manage'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1468, '错误报告提交'::text, 1408, 2, '#'::text, ''::text, 'F'::text, 'right-hand:diagnostics:send'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1469, '画布模型查询'::text, 1410, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1470, '画布模型新增'::text, 1410, 2, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1471, '画布模型修改'::text, 1410, 3, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1472, '画布模型删除'::text, 1410, 4, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1473, '自由画布项目查询'::text, 1411, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:project:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1474, '流程审核查询'::text, 1412, 1, '#'::text, ''::text, 'F'::text, 'right-hand:audit:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1475, '流程审核处理'::text, 1412, 2, '#'::text, ''::text, 'F'::text, 'right-hand:audit:audit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1476, '画布审核查询'::text, 1413, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvasAudit:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1477, '画布审核处理'::text, 1413, 2, '#'::text, ''::text, 'F'::text, 'right-hand:canvasAudit:review'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1478, '画布审核下架'::text, 1413, 3, '#'::text, ''::text, 'F'::text, 'right-hand:canvasAudit:offline'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1479, '发布管理查询'::text, 1414, 1, '#'::text, ''::text, 'F'::text, 'right-hand:publish:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1480, '发布管理编辑'::text, 1414, 2, '#'::text, ''::text, 'F'::text, 'right-hand:publish:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1481, '发布白名单管理'::text, 1414, 3, '#'::text, ''::text, 'F'::text, 'right-hand:publish:whitelist'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1482, 'Banner 查询'::text, 1415, 1, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1483, 'Banner 新增'::text, 1415, 2, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1484, 'Banner 修改'::text, 1415, 3, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1485, 'Banner 删除'::text, 1415, 4, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1486, 'Banner 导出'::text, 1415, 5, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1487, 'SEO 页面查询'::text, 1416, 1, '#'::text, ''::text, 'F'::text, 'right-hand:seo:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1488, 'SEO 页面修改'::text, 1416, 2, '#'::text, ''::text, 'F'::text, 'right-hand:seo:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1489, 'SEO 提交'::text, 1416, 3, '#'::text, ''::text, 'F'::text, 'right-hand:seo:submit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1490, '配音记录查询'::text, 1417, 1, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1491, '配音记录新增'::text, 1417, 2, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1492, '配音记录修改'::text, 1417, 3, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1493, '配音记录删除'::text, 1417, 4, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1494, '配音记录导出'::text, 1417, 5, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1495, '供应商余额查询'::text, 1418, 1, '#'::text, ''::text, 'F'::text, 'right-hand:providerbalance:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1496, '供应商余额配置修改'::text, 1418, 2, '#'::text, ''::text, 'F'::text, 'right-hand:providerbalance:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1497, '供应商余额测试'::text, 1418, 3, '#'::text, ''::text, 'F'::text, 'right-hand:providerbalance:test'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1498, '自由画布协作会话终止'::text, 1419, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:session:terminate'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text)
  ) AS e(menu_id, menu_name, parent_id, order_num, path, component, menu_type, perms, icon, create_by, create_time, remark)
  JOIN sys_menu m ON m.menu_id <> ALL(v_ids) AND m.parent_id = e.parent_id AND m.menu_name = e.menu_name;
  IF v_name_conflicts <> 0 THEN
    RAISE EXCEPTION 'aid02 gap fill precheck failed: % sibling menu_name conflicts found', v_name_conflicts;
  END IF;

  SELECT count(*) INTO v_order_conflicts
  FROM (VALUES
      (1400::bigint, 'Skill 管理'::text, 1260::bigint, 9::integer, 'skill'::text, 'right-hand/skill/index'::text, 'C'::text, 'right-hand:skill:list'::text, 'tool'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', 'Skill 列表与运行记录入口'::text),
      (1401, 'Agent 管理'::text, 1260, 10, 'runtimeagent'::text, 'right-hand/runtimeAgent/index'::text, 'C'::text, 'right-hand:runtimeAgent:query'::text, 'skill'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '旧版 Agent 管理入口'::text),
      (1402, 'Agent 与 Skill 编制'::text, 1260, 11, 'authoring'::text, 'right-hand/authoring/index'::text, 'C'::text, ''::text, 'edit'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', 'Agent / Skill 可视化编制工作区入口'::text),
      (1403, '助手运行治理'::text, 1260, 12, 'assistant'::text, 'right-hand/assistant/index'::text, 'C'::text, 'right-hand:assistant:agent:list'::text, 'eye'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '主 Agent 版本、运行审计、工具、预算与输入治理'::text),
      (1404, '业务分组'::text, 1260, 13, 'businessgroup'::text, 'right-hand/businessGroup/index'::text, 'C'::text, 'right-hand:businessGroup:query'::text, 'tree'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '按层级组织 Skill 与 Agent 的业务分组'::text),
      (1405, '计算节点'::text, 1260, 14, 'compute'::text, 'right-hand/compute/index'::text, 'C'::text, 'right-hand:compute:query'::text, 'server'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '预演台计算节点配置与场景助手设置'::text),
      (1406, '自由画布协作配置'::text, 1260, 15, 'canvasconfig'::text, 'canvas/config/index'::text, 'C'::text, 'right-hand:canvas:config:query'::text, 'component'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布系统默认容量与协作安全边界'::text),
      (1407, '自由画布权益'::text, 1260, 16, 'canvasentitlement'::text, 'canvas/entitlement/index'::text, 'C'::text, 'right-hand:canvas:entitlement:list'::text, 'people'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布默认能力与用户特殊授权'::text),
      (1408, '错误处理'::text, 1260, 17, 'errorhandling'::text, 'right-hand/error-handling/index'::text, 'C'::text, 'right-hand:diagnostics:view'::text, 'documentation'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '诊断错误采集、授权与报告提交'::text),
      (1409, '自由画布操作审计'::text, 108, 3, 'canvasopaudit'::text, 'canvas/audit/index'::text, 'C'::text, 'right-hand:canvas:audit:list'::text, 'log'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布后台操作审计查询'::text),
      (1410, '画布模型库'::text, 1261, 29, 'canvasmodels'::text, 'right-hand/canvasModels/index'::text, 'C'::text, 'right-hand:canvasModel:list'::text, 'table'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布 3D 模型与分类管理'::text),
      (1411, '自由画布项目'::text, 1261, 30, 'canvasproject'::text, 'canvas/project/index'::text, 'C'::text, 'right-hand:canvas:project:list'::text, 'list'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布项目、工作区规模与在线协作只读查看'::text),
      (1412, '流程审核'::text, 1262, 5, 'audit'::text, 'right-hand/audit/index'::text, 'C'::text, 'right-hand:audit:list'::text, 'form'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '项目、电影、剧集提审处理与审核记录'::text),
      (1413, '画布审核'::text, 1262, 6, 'canvasaudit'::text, 'right-hand/canvasAudit/index'::text, 'C'::text, 'right-hand:canvasAudit:list'::text, 'eye'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '固定发布版本的画布作品审核、查询与下架'::text),
      (1414, '发布管理'::text, 1262, 7, 'publish'::text, 'right-hand/publishmanage/index'::text, 'C'::text, 'right-hand:publish:list'::text, 'upload'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '作品上下架、回撤与发布白名单管理'::text),
      (1415, '首页Banner'::text, 1262, 8, 'homebanner'::text, 'right-hand/homebanner/index'::text, 'C'::text, 'right-hand:homebanner:list'::text, 'message'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '首页 Banner 运营位管理'::text),
      (1416, 'SEO 管理中心'::text, 1262, 9, 'seo'::text, 'right-hand/seo/index'::text, 'C'::text, 'right-hand:seo:list'::text, 'search'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '搜索引擎可发现页面、抓取规则与提交记录管理'::text),
      (1417, '分镜配音业务记录'::text, 1261, 31, 'audiorecord'::text, 'right-hand/audio/index'::text, 'C'::text, 'right-hand:audiorecord:list'::text, 'log'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '分镜配音与口型业务记录查询'::text),
      (1418, '供应商余额监控'::text, 2, 7, 'providerbalance'::text, 'right-hand/providerbalance/index'::text, 'C'::text, 'right-hand:providerbalance:list'::text, 'money'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '供应商余额监控、提醒人、规则与渠道配置'::text),
      (1419, '自由画布协作会话'::text, 2, 8, 'canvassession'::text, 'canvas/session/index'::text, 'C'::text, 'right-hand:canvas:session:list'::text, 'online'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布在线协作会话查看与终止'::text),
      (1420, '模型查询'::text, 1225, 1, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1421, '模型新增'::text, 1225, 2, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1422, '模型修改'::text, 1225, 3, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1423, '模型删除'::text, 1225, 4, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1424, '模型导出'::text, 1225, 5, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1425, '服务商列表'::text, 1225, 6, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1426, '服务商查询'::text, 1225, 7, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1427, '服务商新增'::text, 1225, 8, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1428, '服务商修改'::text, 1225, 9, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1429, '服务商删除'::text, 1225, 10, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1430, '服务商导出'::text, 1225, 11, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1431, '自定义模型配置列表'::text, 1225, 12, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1432, '自定义模型配置查询'::text, 1225, 13, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1433, '自定义模型配置新增'::text, 1225, 14, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1434, '自定义模型配置修改'::text, 1225, 15, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1435, '自定义模型配置删除'::text, 1225, 16, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1436, '自定义模型配置导出'::text, 1225, 17, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1437, '错误规则详情查询'::text, 1296, 7, '#'::text, ''::text, 'F'::text, 'right-hand:errorrule:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1438, '模型池列表'::text, 1265, 6, '#'::text, ''::text, 'F'::text, 'right-hand:funcconfig:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1439, '矩阵导出'::text, 1311, 5, '#'::text, ''::text, 'F'::text, 'right-hand:genagentpool:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1440, 'Nginx 管理'::text, 1350, 8, '#'::text, ''::text, 'F'::text, 'right-hand-config:upgrade:nginx'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1441, '角色音色绑定列表'::text, 1226, 6, '#'::text, ''::text, 'F'::text, 'right-hand:role-voice-binding:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1442, 'Skill 查询'::text, 1400, 1, '#'::text, ''::text, 'F'::text, 'right-hand:skill:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1443, 'Skill 修改'::text, 1400, 2, '#'::text, ''::text, 'F'::text, 'right-hand:skill:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1444, 'Skill 删除'::text, 1400, 3, '#'::text, ''::text, 'F'::text, 'right-hand:skill:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1445, 'Skill 恢复'::text, 1400, 4, '#'::text, ''::text, 'F'::text, 'right-hand:skill:restore'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1446, 'Skill 运行记录列表'::text, 1400, 5, '#'::text, ''::text, 'F'::text, 'right-hand:skill:run:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1447, 'Skill 运行记录查询'::text, 1400, 6, '#'::text, ''::text, 'F'::text, 'right-hand:skill:run:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1448, 'Agent 修改'::text, 1401, 1, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1449, 'Agent 删除'::text, 1401, 2, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1450, 'Agent 运行记录列表'::text, 1401, 3, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:run:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1451, 'Agent 运行记录查询'::text, 1401, 4, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:run:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1452, 'Agent 版本查询'::text, 1403, 1, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1453, 'Agent 版本修改'::text, 1403, 2, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1454, 'Agent 版本发布'::text, 1403, 3, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:publish'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1455, 'Agent 版本启用'::text, 1403, 4, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:activate'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1456, '助手运行记录列表'::text, 1403, 5, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:run:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1457, '助手运行记录查询'::text, 1403, 6, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:run:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1458, '工具目录查询'::text, 1403, 7, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:tool:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1459, '预算授权列表'::text, 1403, 8, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:budget:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1460, '预算授权查询'::text, 1403, 9, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:budget:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1461, '输入记录列表'::text, 1403, 10, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:input:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1462, '输入记录查询'::text, 1403, 11, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:input:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1463, '业务分组修改'::text, 1404, 1, '#'::text, ''::text, 'F'::text, 'right-hand:businessGroup:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1464, '计算节点修改'::text, 1405, 1, '#'::text, ''::text, 'F'::text, 'right-hand:compute:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1465, '自由画布协作配置修改'::text, 1406, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:config:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1466, '自由画布权益修改'::text, 1407, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:entitlement:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1467, '错误处理管理'::text, 1408, 1, '#'::text, ''::text, 'F'::text, 'right-hand:diagnostics:manage'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1468, '错误报告提交'::text, 1408, 2, '#'::text, ''::text, 'F'::text, 'right-hand:diagnostics:send'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1469, '画布模型查询'::text, 1410, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1470, '画布模型新增'::text, 1410, 2, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1471, '画布模型修改'::text, 1410, 3, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1472, '画布模型删除'::text, 1410, 4, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1473, '自由画布项目查询'::text, 1411, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:project:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1474, '流程审核查询'::text, 1412, 1, '#'::text, ''::text, 'F'::text, 'right-hand:audit:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1475, '流程审核处理'::text, 1412, 2, '#'::text, ''::text, 'F'::text, 'right-hand:audit:audit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1476, '画布审核查询'::text, 1413, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvasAudit:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1477, '画布审核处理'::text, 1413, 2, '#'::text, ''::text, 'F'::text, 'right-hand:canvasAudit:review'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1478, '画布审核下架'::text, 1413, 3, '#'::text, ''::text, 'F'::text, 'right-hand:canvasAudit:offline'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1479, '发布管理查询'::text, 1414, 1, '#'::text, ''::text, 'F'::text, 'right-hand:publish:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1480, '发布管理编辑'::text, 1414, 2, '#'::text, ''::text, 'F'::text, 'right-hand:publish:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1481, '发布白名单管理'::text, 1414, 3, '#'::text, ''::text, 'F'::text, 'right-hand:publish:whitelist'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1482, 'Banner 查询'::text, 1415, 1, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1483, 'Banner 新增'::text, 1415, 2, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1484, 'Banner 修改'::text, 1415, 3, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1485, 'Banner 删除'::text, 1415, 4, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1486, 'Banner 导出'::text, 1415, 5, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1487, 'SEO 页面查询'::text, 1416, 1, '#'::text, ''::text, 'F'::text, 'right-hand:seo:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1488, 'SEO 页面修改'::text, 1416, 2, '#'::text, ''::text, 'F'::text, 'right-hand:seo:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1489, 'SEO 提交'::text, 1416, 3, '#'::text, ''::text, 'F'::text, 'right-hand:seo:submit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1490, '配音记录查询'::text, 1417, 1, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1491, '配音记录新增'::text, 1417, 2, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1492, '配音记录修改'::text, 1417, 3, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1493, '配音记录删除'::text, 1417, 4, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1494, '配音记录导出'::text, 1417, 5, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1495, '供应商余额查询'::text, 1418, 1, '#'::text, ''::text, 'F'::text, 'right-hand:providerbalance:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1496, '供应商余额配置修改'::text, 1418, 2, '#'::text, ''::text, 'F'::text, 'right-hand:providerbalance:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1497, '供应商余额测试'::text, 1418, 3, '#'::text, ''::text, 'F'::text, 'right-hand:providerbalance:test'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1498, '自由画布协作会话终止'::text, 1419, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:session:terminate'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text)
  ) AS e(menu_id, menu_name, parent_id, order_num, path, component, menu_type, perms, icon, create_by, create_time, remark)
  JOIN sys_menu m ON m.menu_id <> ALL(v_ids) AND m.parent_id = e.parent_id AND m.order_num = e.order_num;
  IF v_order_conflicts <> 0 THEN
    RAISE EXCEPTION 'aid02 gap fill precheck failed: % sibling order_num conflicts found', v_order_conflicts;
  END IF;

  SELECT count(*) INTO v_path_conflicts
  FROM (VALUES
      (1400::bigint, 'Skill 管理'::text, 1260::bigint, 9::integer, 'skill'::text, 'right-hand/skill/index'::text, 'C'::text, 'right-hand:skill:list'::text, 'tool'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', 'Skill 列表与运行记录入口'::text),
      (1401, 'Agent 管理'::text, 1260, 10, 'runtimeagent'::text, 'right-hand/runtimeAgent/index'::text, 'C'::text, 'right-hand:runtimeAgent:query'::text, 'skill'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '旧版 Agent 管理入口'::text),
      (1402, 'Agent 与 Skill 编制'::text, 1260, 11, 'authoring'::text, 'right-hand/authoring/index'::text, 'C'::text, ''::text, 'edit'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', 'Agent / Skill 可视化编制工作区入口'::text),
      (1403, '助手运行治理'::text, 1260, 12, 'assistant'::text, 'right-hand/assistant/index'::text, 'C'::text, 'right-hand:assistant:agent:list'::text, 'eye'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '主 Agent 版本、运行审计、工具、预算与输入治理'::text),
      (1404, '业务分组'::text, 1260, 13, 'businessgroup'::text, 'right-hand/businessGroup/index'::text, 'C'::text, 'right-hand:businessGroup:query'::text, 'tree'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '按层级组织 Skill 与 Agent 的业务分组'::text),
      (1405, '计算节点'::text, 1260, 14, 'compute'::text, 'right-hand/compute/index'::text, 'C'::text, 'right-hand:compute:query'::text, 'server'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '预演台计算节点配置与场景助手设置'::text),
      (1406, '自由画布协作配置'::text, 1260, 15, 'canvasconfig'::text, 'canvas/config/index'::text, 'C'::text, 'right-hand:canvas:config:query'::text, 'component'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布系统默认容量与协作安全边界'::text),
      (1407, '自由画布权益'::text, 1260, 16, 'canvasentitlement'::text, 'canvas/entitlement/index'::text, 'C'::text, 'right-hand:canvas:entitlement:list'::text, 'people'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布默认能力与用户特殊授权'::text),
      (1408, '错误处理'::text, 1260, 17, 'errorhandling'::text, 'right-hand/error-handling/index'::text, 'C'::text, 'right-hand:diagnostics:view'::text, 'documentation'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '诊断错误采集、授权与报告提交'::text),
      (1409, '自由画布操作审计'::text, 108, 3, 'canvasopaudit'::text, 'canvas/audit/index'::text, 'C'::text, 'right-hand:canvas:audit:list'::text, 'log'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布后台操作审计查询'::text),
      (1410, '画布模型库'::text, 1261, 29, 'canvasmodels'::text, 'right-hand/canvasModels/index'::text, 'C'::text, 'right-hand:canvasModel:list'::text, 'table'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布 3D 模型与分类管理'::text),
      (1411, '自由画布项目'::text, 1261, 30, 'canvasproject'::text, 'canvas/project/index'::text, 'C'::text, 'right-hand:canvas:project:list'::text, 'list'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布项目、工作区规模与在线协作只读查看'::text),
      (1412, '流程审核'::text, 1262, 5, 'audit'::text, 'right-hand/audit/index'::text, 'C'::text, 'right-hand:audit:list'::text, 'form'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '项目、电影、剧集提审处理与审核记录'::text),
      (1413, '画布审核'::text, 1262, 6, 'canvasaudit'::text, 'right-hand/canvasAudit/index'::text, 'C'::text, 'right-hand:canvasAudit:list'::text, 'eye'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '固定发布版本的画布作品审核、查询与下架'::text),
      (1414, '发布管理'::text, 1262, 7, 'publish'::text, 'right-hand/publishmanage/index'::text, 'C'::text, 'right-hand:publish:list'::text, 'upload'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '作品上下架、回撤与发布白名单管理'::text),
      (1415, '首页Banner'::text, 1262, 8, 'homebanner'::text, 'right-hand/homebanner/index'::text, 'C'::text, 'right-hand:homebanner:list'::text, 'message'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '首页 Banner 运营位管理'::text),
      (1416, 'SEO 管理中心'::text, 1262, 9, 'seo'::text, 'right-hand/seo/index'::text, 'C'::text, 'right-hand:seo:list'::text, 'search'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '搜索引擎可发现页面、抓取规则与提交记录管理'::text),
      (1417, '分镜配音业务记录'::text, 1261, 31, 'audiorecord'::text, 'right-hand/audio/index'::text, 'C'::text, 'right-hand:audiorecord:list'::text, 'log'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '分镜配音与口型业务记录查询'::text),
      (1418, '供应商余额监控'::text, 2, 7, 'providerbalance'::text, 'right-hand/providerbalance/index'::text, 'C'::text, 'right-hand:providerbalance:list'::text, 'money'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '供应商余额监控、提醒人、规则与渠道配置'::text),
      (1419, '自由画布协作会话'::text, 2, 8, 'canvassession'::text, 'canvas/session/index'::text, 'C'::text, 'right-hand:canvas:session:list'::text, 'online'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布在线协作会话查看与终止'::text),
      (1420, '模型查询'::text, 1225, 1, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1421, '模型新增'::text, 1225, 2, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1422, '模型修改'::text, 1225, 3, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1423, '模型删除'::text, 1225, 4, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1424, '模型导出'::text, 1225, 5, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1425, '服务商列表'::text, 1225, 6, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1426, '服务商查询'::text, 1225, 7, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1427, '服务商新增'::text, 1225, 8, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1428, '服务商修改'::text, 1225, 9, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1429, '服务商删除'::text, 1225, 10, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1430, '服务商导出'::text, 1225, 11, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1431, '自定义模型配置列表'::text, 1225, 12, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1432, '自定义模型配置查询'::text, 1225, 13, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1433, '自定义模型配置新增'::text, 1225, 14, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1434, '自定义模型配置修改'::text, 1225, 15, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1435, '自定义模型配置删除'::text, 1225, 16, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1436, '自定义模型配置导出'::text, 1225, 17, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1437, '错误规则详情查询'::text, 1296, 7, '#'::text, ''::text, 'F'::text, 'right-hand:errorrule:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1438, '模型池列表'::text, 1265, 6, '#'::text, ''::text, 'F'::text, 'right-hand:funcconfig:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1439, '矩阵导出'::text, 1311, 5, '#'::text, ''::text, 'F'::text, 'right-hand:genagentpool:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1440, 'Nginx 管理'::text, 1350, 8, '#'::text, ''::text, 'F'::text, 'right-hand-config:upgrade:nginx'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1441, '角色音色绑定列表'::text, 1226, 6, '#'::text, ''::text, 'F'::text, 'right-hand:role-voice-binding:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1442, 'Skill 查询'::text, 1400, 1, '#'::text, ''::text, 'F'::text, 'right-hand:skill:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1443, 'Skill 修改'::text, 1400, 2, '#'::text, ''::text, 'F'::text, 'right-hand:skill:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1444, 'Skill 删除'::text, 1400, 3, '#'::text, ''::text, 'F'::text, 'right-hand:skill:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1445, 'Skill 恢复'::text, 1400, 4, '#'::text, ''::text, 'F'::text, 'right-hand:skill:restore'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1446, 'Skill 运行记录列表'::text, 1400, 5, '#'::text, ''::text, 'F'::text, 'right-hand:skill:run:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1447, 'Skill 运行记录查询'::text, 1400, 6, '#'::text, ''::text, 'F'::text, 'right-hand:skill:run:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1448, 'Agent 修改'::text, 1401, 1, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1449, 'Agent 删除'::text, 1401, 2, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1450, 'Agent 运行记录列表'::text, 1401, 3, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:run:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1451, 'Agent 运行记录查询'::text, 1401, 4, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:run:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1452, 'Agent 版本查询'::text, 1403, 1, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1453, 'Agent 版本修改'::text, 1403, 2, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1454, 'Agent 版本发布'::text, 1403, 3, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:publish'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1455, 'Agent 版本启用'::text, 1403, 4, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:activate'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1456, '助手运行记录列表'::text, 1403, 5, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:run:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1457, '助手运行记录查询'::text, 1403, 6, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:run:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1458, '工具目录查询'::text, 1403, 7, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:tool:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1459, '预算授权列表'::text, 1403, 8, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:budget:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1460, '预算授权查询'::text, 1403, 9, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:budget:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1461, '输入记录列表'::text, 1403, 10, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:input:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1462, '输入记录查询'::text, 1403, 11, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:input:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1463, '业务分组修改'::text, 1404, 1, '#'::text, ''::text, 'F'::text, 'right-hand:businessGroup:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1464, '计算节点修改'::text, 1405, 1, '#'::text, ''::text, 'F'::text, 'right-hand:compute:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1465, '自由画布协作配置修改'::text, 1406, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:config:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1466, '自由画布权益修改'::text, 1407, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:entitlement:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1467, '错误处理管理'::text, 1408, 1, '#'::text, ''::text, 'F'::text, 'right-hand:diagnostics:manage'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1468, '错误报告提交'::text, 1408, 2, '#'::text, ''::text, 'F'::text, 'right-hand:diagnostics:send'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1469, '画布模型查询'::text, 1410, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1470, '画布模型新增'::text, 1410, 2, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1471, '画布模型修改'::text, 1410, 3, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1472, '画布模型删除'::text, 1410, 4, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1473, '自由画布项目查询'::text, 1411, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:project:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1474, '流程审核查询'::text, 1412, 1, '#'::text, ''::text, 'F'::text, 'right-hand:audit:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1475, '流程审核处理'::text, 1412, 2, '#'::text, ''::text, 'F'::text, 'right-hand:audit:audit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1476, '画布审核查询'::text, 1413, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvasAudit:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1477, '画布审核处理'::text, 1413, 2, '#'::text, ''::text, 'F'::text, 'right-hand:canvasAudit:review'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1478, '画布审核下架'::text, 1413, 3, '#'::text, ''::text, 'F'::text, 'right-hand:canvasAudit:offline'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1479, '发布管理查询'::text, 1414, 1, '#'::text, ''::text, 'F'::text, 'right-hand:publish:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1480, '发布管理编辑'::text, 1414, 2, '#'::text, ''::text, 'F'::text, 'right-hand:publish:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1481, '发布白名单管理'::text, 1414, 3, '#'::text, ''::text, 'F'::text, 'right-hand:publish:whitelist'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1482, 'Banner 查询'::text, 1415, 1, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1483, 'Banner 新增'::text, 1415, 2, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1484, 'Banner 修改'::text, 1415, 3, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1485, 'Banner 删除'::text, 1415, 4, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1486, 'Banner 导出'::text, 1415, 5, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1487, 'SEO 页面查询'::text, 1416, 1, '#'::text, ''::text, 'F'::text, 'right-hand:seo:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1488, 'SEO 页面修改'::text, 1416, 2, '#'::text, ''::text, 'F'::text, 'right-hand:seo:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1489, 'SEO 提交'::text, 1416, 3, '#'::text, ''::text, 'F'::text, 'right-hand:seo:submit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1490, '配音记录查询'::text, 1417, 1, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1491, '配音记录新增'::text, 1417, 2, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1492, '配音记录修改'::text, 1417, 3, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1493, '配音记录删除'::text, 1417, 4, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1494, '配音记录导出'::text, 1417, 5, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1495, '供应商余额查询'::text, 1418, 1, '#'::text, ''::text, 'F'::text, 'right-hand:providerbalance:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1496, '供应商余额配置修改'::text, 1418, 2, '#'::text, ''::text, 'F'::text, 'right-hand:providerbalance:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1497, '供应商余额测试'::text, 1418, 3, '#'::text, ''::text, 'F'::text, 'right-hand:providerbalance:test'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1498, '自由画布协作会话终止'::text, 1419, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:session:terminate'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text)
  ) AS e(menu_id, menu_name, parent_id, order_num, path, component, menu_type, perms, icon, create_by, create_time, remark)
  JOIN sys_menu m ON m.menu_id <> ALL(v_ids) AND m.menu_type IN ('M', 'C') AND e.menu_type = 'C' AND lower(m.path) = lower(e.path);
  IF v_path_conflicts <> 0 THEN
    RAISE EXCEPTION 'aid02 gap fill precheck failed: % route path conflicts found', v_path_conflicts;
  END IF;

  SELECT count(*) INTO v_bad_parents
  FROM (VALUES
      (1400::bigint, 'Skill 管理'::text, 1260::bigint, 9::integer, 'skill'::text, 'right-hand/skill/index'::text, 'C'::text, 'right-hand:skill:list'::text, 'tool'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', 'Skill 列表与运行记录入口'::text),
      (1401, 'Agent 管理'::text, 1260, 10, 'runtimeagent'::text, 'right-hand/runtimeAgent/index'::text, 'C'::text, 'right-hand:runtimeAgent:query'::text, 'skill'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '旧版 Agent 管理入口'::text),
      (1402, 'Agent 与 Skill 编制'::text, 1260, 11, 'authoring'::text, 'right-hand/authoring/index'::text, 'C'::text, ''::text, 'edit'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', 'Agent / Skill 可视化编制工作区入口'::text),
      (1403, '助手运行治理'::text, 1260, 12, 'assistant'::text, 'right-hand/assistant/index'::text, 'C'::text, 'right-hand:assistant:agent:list'::text, 'eye'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '主 Agent 版本、运行审计、工具、预算与输入治理'::text),
      (1404, '业务分组'::text, 1260, 13, 'businessgroup'::text, 'right-hand/businessGroup/index'::text, 'C'::text, 'right-hand:businessGroup:query'::text, 'tree'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '按层级组织 Skill 与 Agent 的业务分组'::text),
      (1405, '计算节点'::text, 1260, 14, 'compute'::text, 'right-hand/compute/index'::text, 'C'::text, 'right-hand:compute:query'::text, 'server'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '预演台计算节点配置与场景助手设置'::text),
      (1406, '自由画布协作配置'::text, 1260, 15, 'canvasconfig'::text, 'canvas/config/index'::text, 'C'::text, 'right-hand:canvas:config:query'::text, 'component'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布系统默认容量与协作安全边界'::text),
      (1407, '自由画布权益'::text, 1260, 16, 'canvasentitlement'::text, 'canvas/entitlement/index'::text, 'C'::text, 'right-hand:canvas:entitlement:list'::text, 'people'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布默认能力与用户特殊授权'::text),
      (1408, '错误处理'::text, 1260, 17, 'errorhandling'::text, 'right-hand/error-handling/index'::text, 'C'::text, 'right-hand:diagnostics:view'::text, 'documentation'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '诊断错误采集、授权与报告提交'::text),
      (1409, '自由画布操作审计'::text, 108, 3, 'canvasopaudit'::text, 'canvas/audit/index'::text, 'C'::text, 'right-hand:canvas:audit:list'::text, 'log'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布后台操作审计查询'::text),
      (1410, '画布模型库'::text, 1261, 29, 'canvasmodels'::text, 'right-hand/canvasModels/index'::text, 'C'::text, 'right-hand:canvasModel:list'::text, 'table'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布 3D 模型与分类管理'::text),
      (1411, '自由画布项目'::text, 1261, 30, 'canvasproject'::text, 'canvas/project/index'::text, 'C'::text, 'right-hand:canvas:project:list'::text, 'list'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布项目、工作区规模与在线协作只读查看'::text),
      (1412, '流程审核'::text, 1262, 5, 'audit'::text, 'right-hand/audit/index'::text, 'C'::text, 'right-hand:audit:list'::text, 'form'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '项目、电影、剧集提审处理与审核记录'::text),
      (1413, '画布审核'::text, 1262, 6, 'canvasaudit'::text, 'right-hand/canvasAudit/index'::text, 'C'::text, 'right-hand:canvasAudit:list'::text, 'eye'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '固定发布版本的画布作品审核、查询与下架'::text),
      (1414, '发布管理'::text, 1262, 7, 'publish'::text, 'right-hand/publishmanage/index'::text, 'C'::text, 'right-hand:publish:list'::text, 'upload'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '作品上下架、回撤与发布白名单管理'::text),
      (1415, '首页Banner'::text, 1262, 8, 'homebanner'::text, 'right-hand/homebanner/index'::text, 'C'::text, 'right-hand:homebanner:list'::text, 'message'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '首页 Banner 运营位管理'::text),
      (1416, 'SEO 管理中心'::text, 1262, 9, 'seo'::text, 'right-hand/seo/index'::text, 'C'::text, 'right-hand:seo:list'::text, 'search'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '搜索引擎可发现页面、抓取规则与提交记录管理'::text),
      (1417, '分镜配音业务记录'::text, 1261, 31, 'audiorecord'::text, 'right-hand/audio/index'::text, 'C'::text, 'right-hand:audiorecord:list'::text, 'log'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '分镜配音与口型业务记录查询'::text),
      (1418, '供应商余额监控'::text, 2, 7, 'providerbalance'::text, 'right-hand/providerbalance/index'::text, 'C'::text, 'right-hand:providerbalance:list'::text, 'money'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '供应商余额监控、提醒人、规则与渠道配置'::text),
      (1419, '自由画布协作会话'::text, 2, 8, 'canvassession'::text, 'canvas/session/index'::text, 'C'::text, 'right-hand:canvas:session:list'::text, 'online'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布在线协作会话查看与终止'::text),
      (1420, '模型查询'::text, 1225, 1, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1421, '模型新增'::text, 1225, 2, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1422, '模型修改'::text, 1225, 3, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1423, '模型删除'::text, 1225, 4, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1424, '模型导出'::text, 1225, 5, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1425, '服务商列表'::text, 1225, 6, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1426, '服务商查询'::text, 1225, 7, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1427, '服务商新增'::text, 1225, 8, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1428, '服务商修改'::text, 1225, 9, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1429, '服务商删除'::text, 1225, 10, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1430, '服务商导出'::text, 1225, 11, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1431, '自定义模型配置列表'::text, 1225, 12, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1432, '自定义模型配置查询'::text, 1225, 13, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1433, '自定义模型配置新增'::text, 1225, 14, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1434, '自定义模型配置修改'::text, 1225, 15, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1435, '自定义模型配置删除'::text, 1225, 16, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1436, '自定义模型配置导出'::text, 1225, 17, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1437, '错误规则详情查询'::text, 1296, 7, '#'::text, ''::text, 'F'::text, 'right-hand:errorrule:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1438, '模型池列表'::text, 1265, 6, '#'::text, ''::text, 'F'::text, 'right-hand:funcconfig:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1439, '矩阵导出'::text, 1311, 5, '#'::text, ''::text, 'F'::text, 'right-hand:genagentpool:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1440, 'Nginx 管理'::text, 1350, 8, '#'::text, ''::text, 'F'::text, 'right-hand-config:upgrade:nginx'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1441, '角色音色绑定列表'::text, 1226, 6, '#'::text, ''::text, 'F'::text, 'right-hand:role-voice-binding:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1442, 'Skill 查询'::text, 1400, 1, '#'::text, ''::text, 'F'::text, 'right-hand:skill:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1443, 'Skill 修改'::text, 1400, 2, '#'::text, ''::text, 'F'::text, 'right-hand:skill:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1444, 'Skill 删除'::text, 1400, 3, '#'::text, ''::text, 'F'::text, 'right-hand:skill:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1445, 'Skill 恢复'::text, 1400, 4, '#'::text, ''::text, 'F'::text, 'right-hand:skill:restore'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1446, 'Skill 运行记录列表'::text, 1400, 5, '#'::text, ''::text, 'F'::text, 'right-hand:skill:run:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1447, 'Skill 运行记录查询'::text, 1400, 6, '#'::text, ''::text, 'F'::text, 'right-hand:skill:run:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1448, 'Agent 修改'::text, 1401, 1, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1449, 'Agent 删除'::text, 1401, 2, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1450, 'Agent 运行记录列表'::text, 1401, 3, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:run:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1451, 'Agent 运行记录查询'::text, 1401, 4, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:run:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1452, 'Agent 版本查询'::text, 1403, 1, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1453, 'Agent 版本修改'::text, 1403, 2, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1454, 'Agent 版本发布'::text, 1403, 3, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:publish'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1455, 'Agent 版本启用'::text, 1403, 4, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:activate'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1456, '助手运行记录列表'::text, 1403, 5, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:run:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1457, '助手运行记录查询'::text, 1403, 6, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:run:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1458, '工具目录查询'::text, 1403, 7, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:tool:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1459, '预算授权列表'::text, 1403, 8, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:budget:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1460, '预算授权查询'::text, 1403, 9, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:budget:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1461, '输入记录列表'::text, 1403, 10, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:input:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1462, '输入记录查询'::text, 1403, 11, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:input:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1463, '业务分组修改'::text, 1404, 1, '#'::text, ''::text, 'F'::text, 'right-hand:businessGroup:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1464, '计算节点修改'::text, 1405, 1, '#'::text, ''::text, 'F'::text, 'right-hand:compute:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1465, '自由画布协作配置修改'::text, 1406, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:config:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1466, '自由画布权益修改'::text, 1407, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:entitlement:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1467, '错误处理管理'::text, 1408, 1, '#'::text, ''::text, 'F'::text, 'right-hand:diagnostics:manage'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1468, '错误报告提交'::text, 1408, 2, '#'::text, ''::text, 'F'::text, 'right-hand:diagnostics:send'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1469, '画布模型查询'::text, 1410, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1470, '画布模型新增'::text, 1410, 2, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1471, '画布模型修改'::text, 1410, 3, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1472, '画布模型删除'::text, 1410, 4, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1473, '自由画布项目查询'::text, 1411, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:project:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1474, '流程审核查询'::text, 1412, 1, '#'::text, ''::text, 'F'::text, 'right-hand:audit:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1475, '流程审核处理'::text, 1412, 2, '#'::text, ''::text, 'F'::text, 'right-hand:audit:audit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1476, '画布审核查询'::text, 1413, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvasAudit:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1477, '画布审核处理'::text, 1413, 2, '#'::text, ''::text, 'F'::text, 'right-hand:canvasAudit:review'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1478, '画布审核下架'::text, 1413, 3, '#'::text, ''::text, 'F'::text, 'right-hand:canvasAudit:offline'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1479, '发布管理查询'::text, 1414, 1, '#'::text, ''::text, 'F'::text, 'right-hand:publish:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1480, '发布管理编辑'::text, 1414, 2, '#'::text, ''::text, 'F'::text, 'right-hand:publish:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1481, '发布白名单管理'::text, 1414, 3, '#'::text, ''::text, 'F'::text, 'right-hand:publish:whitelist'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1482, 'Banner 查询'::text, 1415, 1, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1483, 'Banner 新增'::text, 1415, 2, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1484, 'Banner 修改'::text, 1415, 3, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1485, 'Banner 删除'::text, 1415, 4, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1486, 'Banner 导出'::text, 1415, 5, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1487, 'SEO 页面查询'::text, 1416, 1, '#'::text, ''::text, 'F'::text, 'right-hand:seo:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1488, 'SEO 页面修改'::text, 1416, 2, '#'::text, ''::text, 'F'::text, 'right-hand:seo:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1489, 'SEO 提交'::text, 1416, 3, '#'::text, ''::text, 'F'::text, 'right-hand:seo:submit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1490, '配音记录查询'::text, 1417, 1, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1491, '配音记录新增'::text, 1417, 2, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1492, '配音记录修改'::text, 1417, 3, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1493, '配音记录删除'::text, 1417, 4, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1494, '配音记录导出'::text, 1417, 5, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1495, '供应商余额查询'::text, 1418, 1, '#'::text, ''::text, 'F'::text, 'right-hand:providerbalance:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1496, '供应商余额配置修改'::text, 1418, 2, '#'::text, ''::text, 'F'::text, 'right-hand:providerbalance:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1497, '供应商余额测试'::text, 1418, 3, '#'::text, ''::text, 'F'::text, 'right-hand:providerbalance:test'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1498, '自由画布协作会话终止'::text, 1419, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:session:terminate'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text)
  ) AS e(menu_id, menu_name, parent_id, order_num, path, component, menu_type, perms, icon, create_by, create_time, remark)
  LEFT JOIN sys_menu p ON p.menu_id = e.parent_id
  WHERE NOT (
      (e.parent_id = ANY(v_new_c_ids) AND e.menu_type = 'F')
      OR (NOT (e.parent_id = ANY(v_new_c_ids)) AND p.menu_id IS NOT NULL AND p.menu_type = CASE e.menu_type WHEN 'C' THEN 'M' ELSE 'C' END)
  );
  IF v_bad_parents <> 0 THEN
    RAISE EXCEPTION 'aid02 gap fill precheck failed: % expected rows have missing or wrong-type parents', v_bad_parents;
  END IF;

  INSERT INTO sys_menu (
    menu_id, menu_name, parent_name, parent_id, order_num, path, component, query, route_name,
    is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time,
    update_by, update_time, remark
  )
  SELECT
    e.menu_id, e.menu_name, NULL::text, e.parent_id, e.order_num, e.path, e.component, NULL::text, ''::text,
    '1'::text, '0'::text, e.menu_type, '0'::text, '0'::text, e.perms, e.icon, e.create_by, e.create_time,
    ''::text, NULL::timestamp, e.remark
  FROM (VALUES
      (1400::bigint, 'Skill 管理'::text, 1260::bigint, 9::integer, 'skill'::text, 'right-hand/skill/index'::text, 'C'::text, 'right-hand:skill:list'::text, 'tool'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', 'Skill 列表与运行记录入口'::text),
      (1401, 'Agent 管理'::text, 1260, 10, 'runtimeagent'::text, 'right-hand/runtimeAgent/index'::text, 'C'::text, 'right-hand:runtimeAgent:query'::text, 'skill'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '旧版 Agent 管理入口'::text),
      (1402, 'Agent 与 Skill 编制'::text, 1260, 11, 'authoring'::text, 'right-hand/authoring/index'::text, 'C'::text, ''::text, 'edit'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', 'Agent / Skill 可视化编制工作区入口'::text),
      (1403, '助手运行治理'::text, 1260, 12, 'assistant'::text, 'right-hand/assistant/index'::text, 'C'::text, 'right-hand:assistant:agent:list'::text, 'eye'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '主 Agent 版本、运行审计、工具、预算与输入治理'::text),
      (1404, '业务分组'::text, 1260, 13, 'businessgroup'::text, 'right-hand/businessGroup/index'::text, 'C'::text, 'right-hand:businessGroup:query'::text, 'tree'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '按层级组织 Skill 与 Agent 的业务分组'::text),
      (1405, '计算节点'::text, 1260, 14, 'compute'::text, 'right-hand/compute/index'::text, 'C'::text, 'right-hand:compute:query'::text, 'server'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '预演台计算节点配置与场景助手设置'::text),
      (1406, '自由画布协作配置'::text, 1260, 15, 'canvasconfig'::text, 'canvas/config/index'::text, 'C'::text, 'right-hand:canvas:config:query'::text, 'component'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布系统默认容量与协作安全边界'::text),
      (1407, '自由画布权益'::text, 1260, 16, 'canvasentitlement'::text, 'canvas/entitlement/index'::text, 'C'::text, 'right-hand:canvas:entitlement:list'::text, 'people'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布默认能力与用户特殊授权'::text),
      (1408, '错误处理'::text, 1260, 17, 'errorhandling'::text, 'right-hand/error-handling/index'::text, 'C'::text, 'right-hand:diagnostics:view'::text, 'documentation'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '诊断错误采集、授权与报告提交'::text),
      (1409, '自由画布操作审计'::text, 108, 3, 'canvasopaudit'::text, 'canvas/audit/index'::text, 'C'::text, 'right-hand:canvas:audit:list'::text, 'log'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布后台操作审计查询'::text),
      (1410, '画布模型库'::text, 1261, 29, 'canvasmodels'::text, 'right-hand/canvasModels/index'::text, 'C'::text, 'right-hand:canvasModel:list'::text, 'table'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布 3D 模型与分类管理'::text),
      (1411, '自由画布项目'::text, 1261, 30, 'canvasproject'::text, 'canvas/project/index'::text, 'C'::text, 'right-hand:canvas:project:list'::text, 'list'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布项目、工作区规模与在线协作只读查看'::text),
      (1412, '流程审核'::text, 1262, 5, 'audit'::text, 'right-hand/audit/index'::text, 'C'::text, 'right-hand:audit:list'::text, 'form'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '项目、电影、剧集提审处理与审核记录'::text),
      (1413, '画布审核'::text, 1262, 6, 'canvasaudit'::text, 'right-hand/canvasAudit/index'::text, 'C'::text, 'right-hand:canvasAudit:list'::text, 'eye'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '固定发布版本的画布作品审核、查询与下架'::text),
      (1414, '发布管理'::text, 1262, 7, 'publish'::text, 'right-hand/publishmanage/index'::text, 'C'::text, 'right-hand:publish:list'::text, 'upload'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '作品上下架、回撤与发布白名单管理'::text),
      (1415, '首页Banner'::text, 1262, 8, 'homebanner'::text, 'right-hand/homebanner/index'::text, 'C'::text, 'right-hand:homebanner:list'::text, 'message'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '首页 Banner 运营位管理'::text),
      (1416, 'SEO 管理中心'::text, 1262, 9, 'seo'::text, 'right-hand/seo/index'::text, 'C'::text, 'right-hand:seo:list'::text, 'search'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '搜索引擎可发现页面、抓取规则与提交记录管理'::text),
      (1417, '分镜配音业务记录'::text, 1261, 31, 'audiorecord'::text, 'right-hand/audio/index'::text, 'C'::text, 'right-hand:audiorecord:list'::text, 'log'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '分镜配音与口型业务记录查询'::text),
      (1418, '供应商余额监控'::text, 2, 7, 'providerbalance'::text, 'right-hand/providerbalance/index'::text, 'C'::text, 'right-hand:providerbalance:list'::text, 'money'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '供应商余额监控、提醒人、规则与渠道配置'::text),
      (1419, '自由画布协作会话'::text, 2, 8, 'canvassession'::text, 'canvas/session/index'::text, 'C'::text, 'right-hand:canvas:session:list'::text, 'online'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布在线协作会话查看与终止'::text),
      (1420, '模型查询'::text, 1225, 1, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1421, '模型新增'::text, 1225, 2, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1422, '模型修改'::text, 1225, 3, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1423, '模型删除'::text, 1225, 4, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1424, '模型导出'::text, 1225, 5, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1425, '服务商列表'::text, 1225, 6, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1426, '服务商查询'::text, 1225, 7, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1427, '服务商新增'::text, 1225, 8, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1428, '服务商修改'::text, 1225, 9, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1429, '服务商删除'::text, 1225, 10, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1430, '服务商导出'::text, 1225, 11, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1431, '自定义模型配置列表'::text, 1225, 12, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1432, '自定义模型配置查询'::text, 1225, 13, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1433, '自定义模型配置新增'::text, 1225, 14, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1434, '自定义模型配置修改'::text, 1225, 15, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1435, '自定义模型配置删除'::text, 1225, 16, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1436, '自定义模型配置导出'::text, 1225, 17, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1437, '错误规则详情查询'::text, 1296, 7, '#'::text, ''::text, 'F'::text, 'right-hand:errorrule:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1438, '模型池列表'::text, 1265, 6, '#'::text, ''::text, 'F'::text, 'right-hand:funcconfig:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1439, '矩阵导出'::text, 1311, 5, '#'::text, ''::text, 'F'::text, 'right-hand:genagentpool:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1440, 'Nginx 管理'::text, 1350, 8, '#'::text, ''::text, 'F'::text, 'right-hand-config:upgrade:nginx'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1441, '角色音色绑定列表'::text, 1226, 6, '#'::text, ''::text, 'F'::text, 'right-hand:role-voice-binding:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1442, 'Skill 查询'::text, 1400, 1, '#'::text, ''::text, 'F'::text, 'right-hand:skill:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1443, 'Skill 修改'::text, 1400, 2, '#'::text, ''::text, 'F'::text, 'right-hand:skill:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1444, 'Skill 删除'::text, 1400, 3, '#'::text, ''::text, 'F'::text, 'right-hand:skill:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1445, 'Skill 恢复'::text, 1400, 4, '#'::text, ''::text, 'F'::text, 'right-hand:skill:restore'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1446, 'Skill 运行记录列表'::text, 1400, 5, '#'::text, ''::text, 'F'::text, 'right-hand:skill:run:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1447, 'Skill 运行记录查询'::text, 1400, 6, '#'::text, ''::text, 'F'::text, 'right-hand:skill:run:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1448, 'Agent 修改'::text, 1401, 1, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1449, 'Agent 删除'::text, 1401, 2, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1450, 'Agent 运行记录列表'::text, 1401, 3, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:run:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1451, 'Agent 运行记录查询'::text, 1401, 4, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:run:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1452, 'Agent 版本查询'::text, 1403, 1, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1453, 'Agent 版本修改'::text, 1403, 2, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1454, 'Agent 版本发布'::text, 1403, 3, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:publish'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1455, 'Agent 版本启用'::text, 1403, 4, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:activate'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1456, '助手运行记录列表'::text, 1403, 5, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:run:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1457, '助手运行记录查询'::text, 1403, 6, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:run:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1458, '工具目录查询'::text, 1403, 7, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:tool:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1459, '预算授权列表'::text, 1403, 8, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:budget:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1460, '预算授权查询'::text, 1403, 9, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:budget:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1461, '输入记录列表'::text, 1403, 10, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:input:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1462, '输入记录查询'::text, 1403, 11, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:input:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1463, '业务分组修改'::text, 1404, 1, '#'::text, ''::text, 'F'::text, 'right-hand:businessGroup:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1464, '计算节点修改'::text, 1405, 1, '#'::text, ''::text, 'F'::text, 'right-hand:compute:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1465, '自由画布协作配置修改'::text, 1406, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:config:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1466, '自由画布权益修改'::text, 1407, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:entitlement:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1467, '错误处理管理'::text, 1408, 1, '#'::text, ''::text, 'F'::text, 'right-hand:diagnostics:manage'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1468, '错误报告提交'::text, 1408, 2, '#'::text, ''::text, 'F'::text, 'right-hand:diagnostics:send'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1469, '画布模型查询'::text, 1410, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1470, '画布模型新增'::text, 1410, 2, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1471, '画布模型修改'::text, 1410, 3, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1472, '画布模型删除'::text, 1410, 4, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1473, '自由画布项目查询'::text, 1411, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:project:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1474, '流程审核查询'::text, 1412, 1, '#'::text, ''::text, 'F'::text, 'right-hand:audit:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1475, '流程审核处理'::text, 1412, 2, '#'::text, ''::text, 'F'::text, 'right-hand:audit:audit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1476, '画布审核查询'::text, 1413, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvasAudit:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1477, '画布审核处理'::text, 1413, 2, '#'::text, ''::text, 'F'::text, 'right-hand:canvasAudit:review'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1478, '画布审核下架'::text, 1413, 3, '#'::text, ''::text, 'F'::text, 'right-hand:canvasAudit:offline'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1479, '发布管理查询'::text, 1414, 1, '#'::text, ''::text, 'F'::text, 'right-hand:publish:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1480, '发布管理编辑'::text, 1414, 2, '#'::text, ''::text, 'F'::text, 'right-hand:publish:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1481, '发布白名单管理'::text, 1414, 3, '#'::text, ''::text, 'F'::text, 'right-hand:publish:whitelist'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1482, 'Banner 查询'::text, 1415, 1, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1483, 'Banner 新增'::text, 1415, 2, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1484, 'Banner 修改'::text, 1415, 3, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1485, 'Banner 删除'::text, 1415, 4, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1486, 'Banner 导出'::text, 1415, 5, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1487, 'SEO 页面查询'::text, 1416, 1, '#'::text, ''::text, 'F'::text, 'right-hand:seo:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1488, 'SEO 页面修改'::text, 1416, 2, '#'::text, ''::text, 'F'::text, 'right-hand:seo:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1489, 'SEO 提交'::text, 1416, 3, '#'::text, ''::text, 'F'::text, 'right-hand:seo:submit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1490, '配音记录查询'::text, 1417, 1, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1491, '配音记录新增'::text, 1417, 2, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1492, '配音记录修改'::text, 1417, 3, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1493, '配音记录删除'::text, 1417, 4, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1494, '配音记录导出'::text, 1417, 5, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1495, '供应商余额查询'::text, 1418, 1, '#'::text, ''::text, 'F'::text, 'right-hand:providerbalance:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1496, '供应商余额配置修改'::text, 1418, 2, '#'::text, ''::text, 'F'::text, 'right-hand:providerbalance:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1497, '供应商余额测试'::text, 1418, 3, '#'::text, ''::text, 'F'::text, 'right-hand:providerbalance:test'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1498, '自由画布协作会话终止'::text, 1419, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:session:terminate'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text)
  ) AS e(menu_id, menu_name, parent_id, order_num, path, component, menu_type, perms, icon, create_by, create_time, remark)
  ON CONFLICT (menu_id) DO NOTHING;
  GET DIAGNOSTICS v_inserted = ROW_COUNT;

  IF v_inserted <> (v_expected_rows - v_present_before) THEN
    RAISE EXCEPTION 'aid02 gap fill postcheck failed: inserted % rows, expected %', v_inserted, v_expected_rows - v_present_before;
  END IF;

  SELECT
    (SELECT count(*) FROM sys_menu)::bigint,
    (SELECT count(*) FROM sys_role_menu)::bigint,
    (SELECT count(*) FROM sys_role_menu rm LEFT JOIN sys_menu m ON m.menu_id = rm.menu_id WHERE m.menu_id IS NULL)::bigint,
    (SELECT count(*) FROM sys_menu WHERE menu_id = ANY(v_ids))::bigint,
    (SELECT count(*) FROM sys_menu WHERE menu_id = ANY(v_ids) AND menu_type = 'C')::bigint,
    (SELECT count(*) FROM sys_menu WHERE menu_id = ANY(v_ids) AND menu_type = 'F')::bigint,
    (SELECT count(*) FROM sys_menu WHERE menu_id = ANY(v_ids) AND perms = ANY(v_target_perms))::bigint
  INTO v_menu_total_after, v_role_menu_total_after, v_dangling_role_menu_after,
       v_new_rows_present, v_new_c_present, v_new_f_present, v_target_perm_rows;

  IF v_menu_total_after <> v_menu_total_before + v_inserted THEN
    RAISE EXCEPTION 'aid02 gap fill postcheck failed: sys_menu total % -> % after inserting %', v_menu_total_before, v_menu_total_after, v_inserted;
  END IF;
  IF v_role_menu_total_after <> v_role_menu_total_before THEN
    RAISE EXCEPTION 'aid02 gap fill postcheck failed: sys_role_menu count changed from % to %', v_role_menu_total_before, v_role_menu_total_after;
  END IF;
  IF v_dangling_role_menu_after <> 0 THEN
    RAISE EXCEPTION 'aid02 gap fill postcheck failed: sys_role_menu contains % dangling rows', v_dangling_role_menu_after;
  END IF;
  IF v_new_rows_present <> v_expected_rows THEN
    RAISE EXCEPTION 'aid02 gap fill postcheck failed: expected % new menu rows present, found %', v_expected_rows, v_new_rows_present;
  END IF;
  IF v_new_c_present <> v_expected_c_rows OR v_new_f_present <> v_expected_f_rows THEN
    RAISE EXCEPTION 'aid02 gap fill postcheck failed: expected C/F rows %/%, found %/%', v_expected_c_rows, v_expected_f_rows, v_new_c_present, v_new_f_present;
  END IF;

    SELECT count(*) INTO v_bad_rows
    FROM (VALUES
      (1400::bigint, 'Skill 管理'::text, 1260::bigint, 9::integer, 'skill'::text, 'right-hand/skill/index'::text, 'C'::text, 'right-hand:skill:list'::text, 'tool'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', 'Skill 列表与运行记录入口'::text),
      (1401, 'Agent 管理'::text, 1260, 10, 'runtimeagent'::text, 'right-hand/runtimeAgent/index'::text, 'C'::text, 'right-hand:runtimeAgent:query'::text, 'skill'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '旧版 Agent 管理入口'::text),
      (1402, 'Agent 与 Skill 编制'::text, 1260, 11, 'authoring'::text, 'right-hand/authoring/index'::text, 'C'::text, ''::text, 'edit'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', 'Agent / Skill 可视化编制工作区入口'::text),
      (1403, '助手运行治理'::text, 1260, 12, 'assistant'::text, 'right-hand/assistant/index'::text, 'C'::text, 'right-hand:assistant:agent:list'::text, 'eye'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '主 Agent 版本、运行审计、工具、预算与输入治理'::text),
      (1404, '业务分组'::text, 1260, 13, 'businessgroup'::text, 'right-hand/businessGroup/index'::text, 'C'::text, 'right-hand:businessGroup:query'::text, 'tree'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '按层级组织 Skill 与 Agent 的业务分组'::text),
      (1405, '计算节点'::text, 1260, 14, 'compute'::text, 'right-hand/compute/index'::text, 'C'::text, 'right-hand:compute:query'::text, 'server'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '预演台计算节点配置与场景助手设置'::text),
      (1406, '自由画布协作配置'::text, 1260, 15, 'canvasconfig'::text, 'canvas/config/index'::text, 'C'::text, 'right-hand:canvas:config:query'::text, 'component'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布系统默认容量与协作安全边界'::text),
      (1407, '自由画布权益'::text, 1260, 16, 'canvasentitlement'::text, 'canvas/entitlement/index'::text, 'C'::text, 'right-hand:canvas:entitlement:list'::text, 'people'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布默认能力与用户特殊授权'::text),
      (1408, '错误处理'::text, 1260, 17, 'errorhandling'::text, 'right-hand/error-handling/index'::text, 'C'::text, 'right-hand:diagnostics:view'::text, 'documentation'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '诊断错误采集、授权与报告提交'::text),
      (1409, '自由画布操作审计'::text, 108, 3, 'canvasopaudit'::text, 'canvas/audit/index'::text, 'C'::text, 'right-hand:canvas:audit:list'::text, 'log'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布后台操作审计查询'::text),
      (1410, '画布模型库'::text, 1261, 29, 'canvasmodels'::text, 'right-hand/canvasModels/index'::text, 'C'::text, 'right-hand:canvasModel:list'::text, 'table'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布 3D 模型与分类管理'::text),
      (1411, '自由画布项目'::text, 1261, 30, 'canvasproject'::text, 'canvas/project/index'::text, 'C'::text, 'right-hand:canvas:project:list'::text, 'list'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布项目、工作区规模与在线协作只读查看'::text),
      (1412, '流程审核'::text, 1262, 5, 'audit'::text, 'right-hand/audit/index'::text, 'C'::text, 'right-hand:audit:list'::text, 'form'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '项目、电影、剧集提审处理与审核记录'::text),
      (1413, '画布审核'::text, 1262, 6, 'canvasaudit'::text, 'right-hand/canvasAudit/index'::text, 'C'::text, 'right-hand:canvasAudit:list'::text, 'eye'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '固定发布版本的画布作品审核、查询与下架'::text),
      (1414, '发布管理'::text, 1262, 7, 'publish'::text, 'right-hand/publishmanage/index'::text, 'C'::text, 'right-hand:publish:list'::text, 'upload'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '作品上下架、回撤与发布白名单管理'::text),
      (1415, '首页Banner'::text, 1262, 8, 'homebanner'::text, 'right-hand/homebanner/index'::text, 'C'::text, 'right-hand:homebanner:list'::text, 'message'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '首页 Banner 运营位管理'::text),
      (1416, 'SEO 管理中心'::text, 1262, 9, 'seo'::text, 'right-hand/seo/index'::text, 'C'::text, 'right-hand:seo:list'::text, 'search'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '搜索引擎可发现页面、抓取规则与提交记录管理'::text),
      (1417, '分镜配音业务记录'::text, 1261, 31, 'audiorecord'::text, 'right-hand/audio/index'::text, 'C'::text, 'right-hand:audiorecord:list'::text, 'log'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '分镜配音与口型业务记录查询'::text),
      (1418, '供应商余额监控'::text, 2, 7, 'providerbalance'::text, 'right-hand/providerbalance/index'::text, 'C'::text, 'right-hand:providerbalance:list'::text, 'money'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '供应商余额监控、提醒人、规则与渠道配置'::text),
      (1419, '自由画布协作会话'::text, 2, 8, 'canvassession'::text, 'canvas/session/index'::text, 'C'::text, 'right-hand:canvas:session:list'::text, 'online'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', '自由画布在线协作会话查看与终止'::text),
      (1420, '模型查询'::text, 1225, 1, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1421, '模型新增'::text, 1225, 2, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1422, '模型修改'::text, 1225, 3, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1423, '模型删除'::text, 1225, 4, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1424, '模型导出'::text, 1225, 5, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-model:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1425, '服务商列表'::text, 1225, 6, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1426, '服务商查询'::text, 1225, 7, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1427, '服务商新增'::text, 1225, 8, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1428, '服务商修改'::text, 1225, 9, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1429, '服务商删除'::text, 1225, 10, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1430, '服务商导出'::text, 1225, 11, '#'::text, ''::text, 'F'::text, 'right-hand:right-hand-provider:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1431, '自定义模型配置列表'::text, 1225, 12, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1432, '自定义模型配置查询'::text, 1225, 13, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1433, '自定义模型配置新增'::text, 1225, 14, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1434, '自定义模型配置修改'::text, 1225, 15, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1435, '自定义模型配置删除'::text, 1225, 16, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1436, '自定义模型配置导出'::text, 1225, 17, '#'::text, ''::text, 'F'::text, 'right-hand:diymodelconfig:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1437, '错误规则详情查询'::text, 1296, 7, '#'::text, ''::text, 'F'::text, 'right-hand:errorrule:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1438, '模型池列表'::text, 1265, 6, '#'::text, ''::text, 'F'::text, 'right-hand:funcconfig:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1439, '矩阵导出'::text, 1311, 5, '#'::text, ''::text, 'F'::text, 'right-hand:genagentpool:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1440, 'Nginx 管理'::text, 1350, 8, '#'::text, ''::text, 'F'::text, 'right-hand-config:upgrade:nginx'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1441, '角色音色绑定列表'::text, 1226, 6, '#'::text, ''::text, 'F'::text, 'right-hand:role-voice-binding:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1442, 'Skill 查询'::text, 1400, 1, '#'::text, ''::text, 'F'::text, 'right-hand:skill:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1443, 'Skill 修改'::text, 1400, 2, '#'::text, ''::text, 'F'::text, 'right-hand:skill:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1444, 'Skill 删除'::text, 1400, 3, '#'::text, ''::text, 'F'::text, 'right-hand:skill:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1445, 'Skill 恢复'::text, 1400, 4, '#'::text, ''::text, 'F'::text, 'right-hand:skill:restore'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1446, 'Skill 运行记录列表'::text, 1400, 5, '#'::text, ''::text, 'F'::text, 'right-hand:skill:run:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1447, 'Skill 运行记录查询'::text, 1400, 6, '#'::text, ''::text, 'F'::text, 'right-hand:skill:run:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1448, 'Agent 修改'::text, 1401, 1, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1449, 'Agent 删除'::text, 1401, 2, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1450, 'Agent 运行记录列表'::text, 1401, 3, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:run:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1451, 'Agent 运行记录查询'::text, 1401, 4, '#'::text, ''::text, 'F'::text, 'right-hand:runtimeAgent:run:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1452, 'Agent 版本查询'::text, 1403, 1, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1453, 'Agent 版本修改'::text, 1403, 2, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1454, 'Agent 版本发布'::text, 1403, 3, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:publish'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1455, 'Agent 版本启用'::text, 1403, 4, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:agent:activate'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1456, '助手运行记录列表'::text, 1403, 5, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:run:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1457, '助手运行记录查询'::text, 1403, 6, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:run:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1458, '工具目录查询'::text, 1403, 7, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:tool:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1459, '预算授权列表'::text, 1403, 8, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:budget:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1460, '预算授权查询'::text, 1403, 9, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:budget:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1461, '输入记录列表'::text, 1403, 10, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:input:list'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1462, '输入记录查询'::text, 1403, 11, '#'::text, ''::text, 'F'::text, 'right-hand:assistant:input:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1463, '业务分组修改'::text, 1404, 1, '#'::text, ''::text, 'F'::text, 'right-hand:businessGroup:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1464, '计算节点修改'::text, 1405, 1, '#'::text, ''::text, 'F'::text, 'right-hand:compute:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1465, '自由画布协作配置修改'::text, 1406, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:config:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1466, '自由画布权益修改'::text, 1407, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:entitlement:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1467, '错误处理管理'::text, 1408, 1, '#'::text, ''::text, 'F'::text, 'right-hand:diagnostics:manage'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1468, '错误报告提交'::text, 1408, 2, '#'::text, ''::text, 'F'::text, 'right-hand:diagnostics:send'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1469, '画布模型查询'::text, 1410, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1470, '画布模型新增'::text, 1410, 2, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1471, '画布模型修改'::text, 1410, 3, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1472, '画布模型删除'::text, 1410, 4, '#'::text, ''::text, 'F'::text, 'right-hand:canvasModel:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1473, '自由画布项目查询'::text, 1411, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:project:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1474, '流程审核查询'::text, 1412, 1, '#'::text, ''::text, 'F'::text, 'right-hand:audit:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1475, '流程审核处理'::text, 1412, 2, '#'::text, ''::text, 'F'::text, 'right-hand:audit:audit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1476, '画布审核查询'::text, 1413, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvasAudit:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1477, '画布审核处理'::text, 1413, 2, '#'::text, ''::text, 'F'::text, 'right-hand:canvasAudit:review'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1478, '画布审核下架'::text, 1413, 3, '#'::text, ''::text, 'F'::text, 'right-hand:canvasAudit:offline'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1479, '发布管理查询'::text, 1414, 1, '#'::text, ''::text, 'F'::text, 'right-hand:publish:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1480, '发布管理编辑'::text, 1414, 2, '#'::text, ''::text, 'F'::text, 'right-hand:publish:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1481, '发布白名单管理'::text, 1414, 3, '#'::text, ''::text, 'F'::text, 'right-hand:publish:whitelist'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1482, 'Banner 查询'::text, 1415, 1, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1483, 'Banner 新增'::text, 1415, 2, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1484, 'Banner 修改'::text, 1415, 3, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1485, 'Banner 删除'::text, 1415, 4, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1486, 'Banner 导出'::text, 1415, 5, '#'::text, ''::text, 'F'::text, 'right-hand:homebanner:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1487, 'SEO 页面查询'::text, 1416, 1, '#'::text, ''::text, 'F'::text, 'right-hand:seo:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1488, 'SEO 页面修改'::text, 1416, 2, '#'::text, ''::text, 'F'::text, 'right-hand:seo:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1489, 'SEO 提交'::text, 1416, 3, '#'::text, ''::text, 'F'::text, 'right-hand:seo:submit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1490, '配音记录查询'::text, 1417, 1, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1491, '配音记录新增'::text, 1417, 2, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:add'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1492, '配音记录修改'::text, 1417, 3, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1493, '配音记录删除'::text, 1417, 4, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:remove'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1494, '配音记录导出'::text, 1417, 5, '#'::text, ''::text, 'F'::text, 'right-hand:audiorecord:export'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1495, '供应商余额查询'::text, 1418, 1, '#'::text, ''::text, 'F'::text, 'right-hand:providerbalance:query'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1496, '供应商余额配置修改'::text, 1418, 2, '#'::text, ''::text, 'F'::text, 'right-hand:providerbalance:edit'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1497, '供应商余额测试'::text, 1418, 3, '#'::text, ''::text, 'F'::text, 'right-hand:providerbalance:test'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text),
      (1498, '自由画布协作会话终止'::text, 1419, 1, '#'::text, ''::text, 'F'::text, 'right-hand:canvas:session:terminate'::text, '#'::text, 'system'::text, TIMESTAMP '2026-12-29 00:00:00', ''::text)
    ) AS e(menu_id, menu_name, parent_id, order_num, path, component, menu_type, perms, icon, create_by, create_time, remark)
    JOIN sys_menu m ON m.menu_id = e.menu_id
    WHERE m.menu_name IS DISTINCT FROM e.menu_name
       OR m.parent_id IS DISTINCT FROM e.parent_id
       OR m.order_num IS DISTINCT FROM e.order_num
       OR COALESCE(m.path, '') IS DISTINCT FROM e.path
       OR COALESCE(m.component, '') IS DISTINCT FROM e.component
       OR COALESCE(m.menu_type, '') IS DISTINCT FROM e.menu_type
       OR COALESCE(m.perms, '') IS DISTINCT FROM e.perms
       OR COALESCE(m.icon, '') IS DISTINCT FROM e.icon
       OR COALESCE(m.remark, '') IS DISTINCT FROM e.remark
       OR COALESCE(m.status, '') IS DISTINCT FROM '0'
       OR COALESCE(m.visible, '') IS DISTINCT FROM '0'
       OR COALESCE(m.is_frame, '') IS DISTINCT FROM '1'
       OR COALESCE(m.is_cache, '') IS DISTINCT FROM '0'
       OR COALESCE(m.route_name, '') IS DISTINCT FROM ''
       OR m.parent_name IS NOT NULL
       OR m.query IS NOT NULL
       OR m.create_by IS DISTINCT FROM e.create_by
       OR m.create_time IS DISTINCT FROM e.create_time
       OR COALESCE(m.update_by, '') IS DISTINCT FROM ''
       OR m.update_time IS NOT NULL;

  IF v_bad_rows <> 0 THEN
    RAISE EXCEPTION 'aid02 gap fill postcheck failed: % new rows do not match expected content', v_bad_rows;
  END IF;
  IF v_target_perm_rows <> v_expected_perm_rows THEN
    RAISE EXCEPTION 'aid02 gap fill postcheck failed: expected % target permission rows in new rows, found %', v_expected_perm_rows, v_target_perm_rows;
  END IF;

  SELECT count(*) INTO v_missing_perms
  FROM unnest(v_target_perms) AS p
  WHERE NOT EXISTS (
    SELECT 1 FROM sys_menu m WHERE m.menu_id = ANY(v_ids) AND m.perms = p
  );
  IF v_missing_perms <> 0 THEN
    RAISE EXCEPTION 'aid02 gap fill postcheck failed: % target permissions have no new menu row', v_missing_perms;
  END IF;

  SELECT count(*) INTO v_duplicate_target_rows
  FROM unnest(v_target_perms) AS p
  WHERE (SELECT count(*) FROM sys_menu m WHERE m.perms = p AND m.menu_id = ANY(v_ids)) <> 1;
  IF v_duplicate_target_rows <> 0 THEN
    RAISE EXCEPTION 'aid02 gap fill postcheck failed: % target permissions are not carried by exactly one new row', v_duplicate_target_rows;
  END IF;

  SELECT count(*) INTO v_perm_collisions FROM sys_menu m WHERE m.menu_id <> ALL(v_ids) AND m.perms = ANY(v_target_perms);
  IF v_perm_collisions <> 0 THEN
    RAISE EXCEPTION 'aid02 gap fill postcheck failed: % target permission rows exist outside menu_id 1400-1498', v_perm_collisions;
  END IF;

  PERFORM set_config('aid02_gap_fill.inserted_rows', v_inserted::text, true);
  PERFORM set_config('aid02_gap_fill.already_present_before', v_present_before::text, true);
  PERFORM set_config('aid02_gap_fill.menu_total_before', v_menu_total_before::text, true);
  PERFORM set_config('aid02_gap_fill.menu_total_after', v_menu_total_after::text, true);
  PERFORM set_config('aid02_gap_fill.new_rows_present', v_new_rows_present::text, true);
  PERFORM set_config('aid02_gap_fill.target_perm_rows', v_target_perm_rows::text, true);
  RAISE NOTICE 'aid02_gap_fill_ok inserted=% already_present_before=% menu_before=% menu_after=% new_rows=% target_perm_rows=%',
    v_inserted, v_present_before, v_menu_total_before, v_menu_total_after, v_new_rows_present, v_target_perm_rows;
END
$aid02_gap_fill$;

SELECT
  'GAP_FILL_OK' AS result,
  current_setting('aid02_gap_fill.inserted_rows')::bigint AS inserted_rows,
  current_setting('aid02_gap_fill.already_present_before')::bigint AS already_present_before,
  current_setting('aid02_gap_fill.menu_total_before')::bigint AS menu_total_before,
  current_setting('aid02_gap_fill.menu_total_after')::bigint AS menu_total_after,
  current_setting('aid02_gap_fill.new_rows_present')::bigint AS new_rows_present,
  current_setting('aid02_gap_fill.target_perm_rows')::bigint AS target_perm_rows,
  (SELECT count(*) FROM sys_role_menu)::bigint AS role_menu_total,
  (SELECT max(menu_id) FROM sys_menu)::bigint AS max_menu_id;

COMMIT;
