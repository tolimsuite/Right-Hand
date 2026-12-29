BEGIN;

DO $$
DECLARE
  b record;
  a record;
  v_updated_right_hand_perm integer := 0;
  v_updated_right_hand_config_perm integer := 0;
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
    RAISE EXCEPTION 'aid02 rollback precheck failed: sys_role_menu contains % dangling rows', b.dangling_role_menu;
  END IF;
  IF (b.right_hand_perm_rows + b.right_hand_config_perm_rows + b.right_hand_component_rows + b.right_hand_config_component_rows) > 0 THEN
    IF (b.aid_perm_rows + b.aidconfig_perm_rows + b.aid_component_rows + b.aidconfig_component_rows) <> 0 THEN
      RAISE EXCEPTION 'aid02 rollback precheck failed: old aid or aidconfig rows already exist (aid_perm=%, aidconfig_perm=%, aid_comp=%, aidconfig_comp=%)',
        b.aid_perm_rows, b.aidconfig_perm_rows, b.aid_component_rows, b.aidconfig_component_rows;
    END IF;
  END IF;

  UPDATE sys_menu
  SET perms = CASE
    WHEN perms LIKE 'right-hand-config:right-hand-config:%' THEN 'aidconfig:aidconfig:' || substr(perms, length('right-hand-config:right-hand-config:') + 1)
    ELSE 'aidconfig:' || substr(perms, length('right-hand-config:') + 1)
  END
  WHERE perms LIKE 'right-hand-config:%';
  GET DIAGNOSTICS v_updated_right_hand_config_perm = ROW_COUNT;

  UPDATE sys_menu
  SET perms = CASE
    WHEN perms LIKE 'right-hand:right-hand-comicasset:%' THEN 'aid:aidcomicasset:' || substr(perms, length('right-hand:right-hand-comicasset:') + 1)
    WHEN perms LIKE 'right-hand:right-hand-comicepisode:%' THEN 'aid:aidcomicepisode:' || substr(perms, length('right-hand:right-hand-comicepisode:') + 1)
    WHEN perms LIKE 'right-hand:right-hand-model:%' THEN 'aid:aidmodel:' || substr(perms, length('right-hand:right-hand-model:') + 1)
    WHEN perms LIKE 'right-hand:right-hand-project:%' THEN 'aid:aidproject:' || substr(perms, length('right-hand:right-hand-project:') + 1)
    WHEN perms LIKE 'right-hand:right-hand-script:%' THEN 'aid:aidscript:' || substr(perms, length('right-hand:right-hand-script:') + 1)
    ELSE 'aid:' || substr(perms, length('right-hand:') + 1)
  END
  WHERE perms LIKE 'right-hand:%';
  GET DIAGNOSTICS v_updated_right_hand_perm = ROW_COUNT;

  UPDATE sys_menu
  SET component = CASE
    WHEN component LIKE 'right-hand/comic-asset/%' THEN 'aid/aidcomicasset/' || substr(component, length('right-hand/comic-asset/') + 1)
    WHEN component LIKE 'right-hand/comic-episode/%' THEN 'aid/aidcomicepisode/' || substr(component, length('right-hand/comic-episode/') + 1)
    WHEN component LIKE 'right-hand/script/%' THEN 'aid/aidscript/' || substr(component, length('right-hand/script/') + 1)
    WHEN component LIKE 'right-hand/project/%' THEN 'aid/aidproject/' || substr(component, length('right-hand/project/') + 1)
    WHEN component LIKE 'right-hand/%' THEN 'aid/' || substr(component, length('right-hand/') + 1)
    WHEN component LIKE 'right-hand-config/right-hand-config/%' THEN 'aidconfig/aidconfig/' || substr(component, length('right-hand-config/right-hand-config/') + 1)
    ELSE 'aidconfig/' || substr(component, length('right-hand-config/') + 1)
  END
  WHERE component LIKE 'right-hand/%' OR component LIKE 'right-hand-config/%';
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
    RAISE EXCEPTION 'aid02 rollback postcheck failed: sys_menu row count changed from % to %', b.menu_total, a.menu_total;
  END IF;
  IF a.role_menu_total <> b.role_menu_total THEN
    RAISE EXCEPTION 'aid02 rollback postcheck failed: sys_role_menu row count changed from % to %', b.role_menu_total, a.role_menu_total;
  END IF;
  IF a.dangling_role_menu <> 0 THEN
    RAISE EXCEPTION 'aid02 rollback postcheck failed: sys_role_menu contains % dangling rows', a.dangling_role_menu;
  END IF;
  IF a.right_hand_perm_rows <> 0 OR a.right_hand_config_perm_rows <> 0 THEN
    RAISE EXCEPTION 'aid02 rollback postcheck failed: right-hand or right-hand-config permission rows remain (rh=%, rhc=%)', a.right_hand_perm_rows, a.right_hand_config_perm_rows;
  END IF;
  IF a.right_hand_component_rows <> 0 OR a.right_hand_config_component_rows <> 0 THEN
    RAISE EXCEPTION 'aid02 rollback postcheck failed: right-hand or right-hand-config component rows remain (rh=%, rhc=%)', a.right_hand_component_rows, a.right_hand_config_component_rows;
  END IF;
  IF a.aid_perm_rows <> b.aid_perm_rows + b.right_hand_perm_rows THEN
    RAISE EXCEPTION 'aid02 rollback postcheck failed: aid permission row count mismatch (before_old=%, before_new=%, after=%)',
      b.aid_perm_rows, b.right_hand_perm_rows, a.aid_perm_rows;
  END IF;
  IF a.aidconfig_perm_rows <> b.aidconfig_perm_rows + b.right_hand_config_perm_rows THEN
    RAISE EXCEPTION 'aid02 rollback postcheck failed: aidconfig permission row count mismatch (before_old=%, before_new=%, after=%)',
      b.aidconfig_perm_rows, b.right_hand_config_perm_rows, a.aidconfig_perm_rows;
  END IF;
  IF a.aid_component_rows <> b.aid_component_rows + b.right_hand_component_rows THEN
    RAISE EXCEPTION 'aid02 rollback postcheck failed: aid component row count mismatch (before_old=%, before_new=%, after=%)',
      b.aid_component_rows, b.right_hand_component_rows, a.aid_component_rows;
  END IF;
  IF a.aidconfig_component_rows <> b.aidconfig_component_rows + b.right_hand_config_component_rows THEN
    RAISE EXCEPTION 'aid02 rollback postcheck failed: aidconfig component row count mismatch (before_old=%, before_new=%, after=%)',
      b.aidconfig_component_rows, b.right_hand_config_component_rows, a.aidconfig_component_rows;
  END IF;
  IF v_updated_right_hand_perm <> b.right_hand_perm_rows THEN
    RAISE EXCEPTION 'aid02 rollback postcheck failed: updated right-hand permission rows % does not match baseline %', v_updated_right_hand_perm, b.right_hand_perm_rows;
  END IF;
  IF v_updated_right_hand_config_perm <> b.right_hand_config_perm_rows THEN
    RAISE EXCEPTION 'aid02 rollback postcheck failed: updated right-hand-config permission rows % does not match baseline %', v_updated_right_hand_config_perm, b.right_hand_config_perm_rows;
  END IF;
  IF v_updated_component <> b.right_hand_component_rows + b.right_hand_config_component_rows THEN
    RAISE EXCEPTION 'aid02 rollback postcheck failed: updated component rows % does not match baseline %', v_updated_component, b.right_hand_component_rows + b.right_hand_config_component_rows;
  END IF;

  PERFORM set_config('aid02.updated_right_hand_perm_rows', v_updated_right_hand_perm::text, true);
  PERFORM set_config('aid02.updated_right_hand_config_perm_rows', v_updated_right_hand_config_perm::text, true);
  PERFORM set_config('aid02.updated_component_rows', v_updated_component::text, true);
  RAISE NOTICE 'aid02_rollback_ok updated_right_hand_perm=% updated_right_hand_config_perm=% updated_component=%',
    v_updated_right_hand_perm, v_updated_right_hand_config_perm, v_updated_component;
END $$;

SELECT
  'ROLLBACK_OK' AS result,
  current_setting('aid02.updated_right_hand_perm_rows')::bigint AS updated_right_hand_perm_rows,
  current_setting('aid02.updated_right_hand_config_perm_rows')::bigint AS updated_right_hand_config_perm_rows,
  current_setting('aid02.updated_component_rows')::bigint AS updated_component_rows,
  (SELECT count(*) FROM sys_menu) AS menu_total,
  (SELECT count(*) FROM sys_role_menu) AS role_menu_total,
  (SELECT count(*) FROM sys_menu WHERE perms LIKE 'aid:%') AS aid_perm_rows,
  (SELECT count(*) FROM sys_menu WHERE perms LIKE 'aidconfig:%') AS aidconfig_perm_rows,
  (SELECT count(*) FROM sys_menu WHERE component LIKE 'aid/%') AS aid_component_rows,
  (SELECT count(*) FROM sys_menu WHERE component LIKE 'aidconfig/%') AS aidconfig_component_rows,
  (SELECT count(*) FROM sys_menu WHERE perms LIKE 'right-hand:%' OR perms LIKE 'right-hand-config:%') AS remaining_new_perm_rows,
  (SELECT count(*) FROM sys_menu WHERE component LIKE 'right-hand/%' OR component LIKE 'right-hand-config/%') AS remaining_new_component_rows;

COMMIT;
