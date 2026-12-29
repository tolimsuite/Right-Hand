BEGIN;

DO $$
DECLARE
  b record;
  a record;
  v_updated_aid_perm integer := 0;
  v_updated_aidconfig_perm integer := 0;
  v_updated_component integer := 0;
BEGIN
  SELECT
    (SELECT count(*) FROM sys_menu)::bigint AS menu_total,
    (SELECT count(*) FROM sys_role_menu)::bigint AS role_menu_total,
    (SELECT count(*) FROM sys_role_menu rm LEFT JOIN sys_menu m ON m.menu_id = rm.menu_id WHERE m.menu_id IS NULL)::bigint AS dangling_role_menu,
    (SELECT count(*) FROM sys_menu WHERE perms LIKE 'aid:%')::bigint AS aid_perm_rows,
    (SELECT count(*) FROM sys_menu WHERE perms LIKE 'aidconfig:%')::bigint AS aidconfig_perm_rows,
    (SELECT count(*) FROM sys_menu WHERE component LIKE 'aid/%')::bigint AS aid_component_rows,
    (SELECT count(*) FROM sys_menu WHERE component LIKE 'aidconfig/%')::bigint AS aidconfig_component_rows,
    (SELECT count(*) FROM sys_menu WHERE perms LIKE 'right-hand:%')::bigint AS right_hand_perm_rows,
    (SELECT count(*) FROM sys_menu WHERE perms LIKE 'right-hand-config:%')::bigint AS right_hand_config_perm_rows,
    (SELECT count(*) FROM sys_menu WHERE component LIKE 'right-hand/%')::bigint AS right_hand_component_rows,
    (SELECT count(*) FROM sys_menu WHERE component LIKE 'right-hand-config/%')::bigint AS right_hand_config_component_rows
  INTO b;

  IF b.dangling_role_menu <> 0 THEN
    RAISE EXCEPTION 'aid02 migration precheck failed: sys_role_menu contains % dangling rows', b.dangling_role_menu;
  END IF;
  IF (b.aid_perm_rows + b.aidconfig_perm_rows + b.aid_component_rows + b.aidconfig_component_rows) > 0 THEN
    IF (b.right_hand_perm_rows + b.right_hand_config_perm_rows + b.right_hand_component_rows + b.right_hand_config_component_rows) <> 0 THEN
      RAISE EXCEPTION 'aid02 migration precheck failed: target right-hand or right-hand-config rows already exist (rh_perm=%, rhc_perm=%, rh_comp=%, rhc_comp=%)',
        b.right_hand_perm_rows, b.right_hand_config_perm_rows, b.right_hand_component_rows, b.right_hand_config_component_rows;
    END IF;
  END IF;

  UPDATE sys_menu
  SET perms = CASE
    WHEN perms LIKE 'aid:aidcomicasset:%' THEN 'right-hand:right-hand-comicasset:' || substr(perms, length('aid:aidcomicasset:') + 1)
    WHEN perms LIKE 'aid:aidcomicepisode:%' THEN 'right-hand:right-hand-comicepisode:' || substr(perms, length('aid:aidcomicepisode:') + 1)
    WHEN perms LIKE 'aid:aidmodel:%' THEN 'right-hand:right-hand-model:' || substr(perms, length('aid:aidmodel:') + 1)
    WHEN perms LIKE 'aid:aidproject:%' THEN 'right-hand:right-hand-project:' || substr(perms, length('aid:aidproject:') + 1)
    WHEN perms LIKE 'aid:aidscript:%' THEN 'right-hand:right-hand-script:' || substr(perms, length('aid:aidscript:') + 1)
    ELSE 'right-hand:' || substr(perms, 5)
  END
  WHERE perms LIKE 'aid:%';
  GET DIAGNOSTICS v_updated_aid_perm = ROW_COUNT;

  UPDATE sys_menu
  SET perms = CASE
    WHEN perms LIKE 'aidconfig:aidconfig:%' THEN 'right-hand-config:right-hand-config:' || substr(perms, length('aidconfig:aidconfig:') + 1)
    ELSE 'right-hand-config:' || substr(perms, 11)
  END
  WHERE perms LIKE 'aidconfig:%';
  GET DIAGNOSTICS v_updated_aidconfig_perm = ROW_COUNT;

  UPDATE sys_menu
  SET component = CASE
    WHEN component LIKE 'aid/aidcomicasset/%' THEN 'right-hand/comic-asset/' || substr(component, length('aid/aidcomicasset/') + 1)
    WHEN component LIKE 'aid/aidcomicepisode/%' THEN 'right-hand/comic-episode/' || substr(component, length('aid/aidcomicepisode/') + 1)
    WHEN component LIKE 'aid/aidscript/%' THEN 'right-hand/script/' || substr(component, length('aid/aidscript/') + 1)
    WHEN component LIKE 'aid/aidproject/%' THEN 'right-hand/project/' || substr(component, length('aid/aidproject/') + 1)
    WHEN component LIKE 'aid/%' THEN 'right-hand/' || substr(component, 5)
    WHEN component LIKE 'aidconfig/aidconfig/%' THEN 'right-hand-config/right-hand-config/' || substr(component, length('aidconfig/aidconfig/') + 1)
    ELSE 'right-hand-config/' || substr(component, 11)
  END
  WHERE component LIKE 'aid/%' OR component LIKE 'aidconfig/%';
  GET DIAGNOSTICS v_updated_component = ROW_COUNT;

  SELECT
    (SELECT count(*) FROM sys_menu)::bigint AS menu_total,
    (SELECT count(*) FROM sys_role_menu)::bigint AS role_menu_total,
    (SELECT count(*) FROM sys_role_menu rm LEFT JOIN sys_menu m ON m.menu_id = rm.menu_id WHERE m.menu_id IS NULL)::bigint AS dangling_role_menu,
    (SELECT count(*) FROM sys_menu WHERE perms LIKE 'aid:%')::bigint AS aid_perm_rows,
    (SELECT count(*) FROM sys_menu WHERE perms LIKE 'aidconfig:%')::bigint AS aidconfig_perm_rows,
    (SELECT count(*) FROM sys_menu WHERE component LIKE 'aid/%')::bigint AS aid_component_rows,
    (SELECT count(*) FROM sys_menu WHERE component LIKE 'aidconfig/%')::bigint AS aidconfig_component_rows,
    (SELECT count(*) FROM sys_menu WHERE perms LIKE 'right-hand:%')::bigint AS right_hand_perm_rows,
    (SELECT count(*) FROM sys_menu WHERE perms LIKE 'right-hand-config:%')::bigint AS right_hand_config_perm_rows,
    (SELECT count(*) FROM sys_menu WHERE component LIKE 'right-hand/%')::bigint AS right_hand_component_rows,
    (SELECT count(*) FROM sys_menu WHERE component LIKE 'right-hand-config/%')::bigint AS right_hand_config_component_rows
  INTO a;

  IF a.menu_total <> b.menu_total THEN
    RAISE EXCEPTION 'aid02 migration postcheck failed: sys_menu row count changed from % to %', b.menu_total, a.menu_total;
  END IF;
  IF a.role_menu_total <> b.role_menu_total THEN
    RAISE EXCEPTION 'aid02 migration postcheck failed: sys_role_menu row count changed from % to %', b.role_menu_total, a.role_menu_total;
  END IF;
  IF a.dangling_role_menu <> 0 THEN
    RAISE EXCEPTION 'aid02 migration postcheck failed: sys_role_menu contains % dangling rows', a.dangling_role_menu;
  END IF;
  IF a.aid_perm_rows <> 0 OR a.aidconfig_perm_rows <> 0 THEN
    RAISE EXCEPTION 'aid02 migration postcheck failed: old aid or aidconfig permission rows remain (aid=%, aidconfig=%)', a.aid_perm_rows, a.aidconfig_perm_rows;
  END IF;
  IF a.aid_component_rows <> 0 OR a.aidconfig_component_rows <> 0 THEN
    RAISE EXCEPTION 'aid02 migration postcheck failed: old aid or aidconfig component rows remain (aid=%, aidconfig=%)', a.aid_component_rows, a.aidconfig_component_rows;
  END IF;
  IF a.right_hand_perm_rows <> b.right_hand_perm_rows + b.aid_perm_rows THEN
    RAISE EXCEPTION 'aid02 migration postcheck failed: right-hand permission row count mismatch (before_new=%, before_old=%, after=%)',
      b.right_hand_perm_rows, b.aid_perm_rows, a.right_hand_perm_rows;
  END IF;
  IF a.right_hand_config_perm_rows <> b.right_hand_config_perm_rows + b.aidconfig_perm_rows THEN
    RAISE EXCEPTION 'aid02 migration postcheck failed: right-hand-config permission row count mismatch (before_new=%, before_old=%, after=%)',
      b.right_hand_config_perm_rows, b.aidconfig_perm_rows, a.right_hand_config_perm_rows;
  END IF;
  IF a.right_hand_component_rows <> b.right_hand_component_rows + b.aid_component_rows THEN
    RAISE EXCEPTION 'aid02 migration postcheck failed: right-hand component row count mismatch (before_new=%, before_old=%, after=%)',
      b.right_hand_component_rows, b.aid_component_rows, a.right_hand_component_rows;
  END IF;
  IF a.right_hand_config_component_rows <> b.right_hand_config_component_rows + b.aidconfig_component_rows THEN
    RAISE EXCEPTION 'aid02 migration postcheck failed: right-hand-config component row count mismatch (before_new=%, before_old=%, after=%)',
      b.right_hand_config_component_rows, b.aidconfig_component_rows, a.right_hand_config_component_rows;
  END IF;
  IF v_updated_aid_perm <> b.aid_perm_rows THEN
    RAISE EXCEPTION 'aid02 migration postcheck failed: updated aid permission rows % does not match baseline %', v_updated_aid_perm, b.aid_perm_rows;
  END IF;
  IF v_updated_aidconfig_perm <> b.aidconfig_perm_rows THEN
    RAISE EXCEPTION 'aid02 migration postcheck failed: updated aidconfig permission rows % does not match baseline %', v_updated_aidconfig_perm, b.aidconfig_perm_rows;
  END IF;
  IF v_updated_component <> b.aid_component_rows + b.aidconfig_component_rows THEN
    RAISE EXCEPTION 'aid02 migration postcheck failed: updated component rows % does not match baseline %', v_updated_component, b.aid_component_rows + b.aidconfig_component_rows;
  END IF;

  PERFORM set_config('aid02.updated_aid_perm_rows', v_updated_aid_perm::text, true);
  PERFORM set_config('aid02.updated_aidconfig_perm_rows', v_updated_aidconfig_perm::text, true);
  PERFORM set_config('aid02.updated_component_rows', v_updated_component::text, true);
  RAISE NOTICE 'aid02_migration_ok updated_aid_perm=% updated_aidconfig_perm=% updated_component=%',
    v_updated_aid_perm, v_updated_aidconfig_perm, v_updated_component;
END $$;

SELECT
  'MIGRATION_OK' AS result,
  current_setting('aid02.updated_aid_perm_rows')::bigint AS updated_aid_perm_rows,
  current_setting('aid02.updated_aidconfig_perm_rows')::bigint AS updated_aidconfig_perm_rows,
  current_setting('aid02.updated_component_rows')::bigint AS updated_component_rows,
  (SELECT count(*) FROM sys_menu) AS menu_total,
  (SELECT count(*) FROM sys_role_menu) AS role_menu_total,
  (SELECT count(*) FROM sys_menu WHERE perms LIKE 'right-hand:%') AS right_hand_perm_rows,
  (SELECT count(*) FROM sys_menu WHERE perms LIKE 'right-hand-config:%') AS right_hand_config_perm_rows,
  (SELECT count(*) FROM sys_menu WHERE component LIKE 'right-hand/%') AS right_hand_component_rows,
  (SELECT count(*) FROM sys_menu WHERE component LIKE 'right-hand-config/%') AS right_hand_config_component_rows,
  (SELECT count(*) FROM sys_menu WHERE perms LIKE 'aid:%' OR perms LIKE 'aidconfig:%') AS remaining_old_perm_rows,
  (SELECT count(*) FROM sys_menu WHERE component LIKE 'aid/%' OR component LIKE 'aidconfig/%') AS remaining_old_component_rows;

COMMIT;
