export const DIRECTOR_CURRENT_VIEW_PRESET_ID = '\u5f53\u524d\u89c6\u89d2'
export const DIRECTOR_FRONT_PANORAMA_PRESET_ID = '\u6b63\u9762\u5168\u666f'
export const DIRECTOR_CUSTOM_ACTOR_PRESET_ID = '\u81ea\u5b9a\u4e49\u89d2\u8272'
export const DIRECTOR_LEGACY_NODE_TITLE = '3D\u9884\u6f14'
export const DIRECTOR_LEGACY_CROWD_NAME_PATTERN = /^\u7fa4\u6f14/
export const DIRECTOR_LEGACY_SHOT_TITLE_SUFFIX_PATTERN = / \u6784\u56fe \d+$/

export const DIRECTOR_ACTOR_BODY_PRESET_IDS = {
  standard: '\u6807\u51c6\u89d2\u8272',
  stout: '\u5bbd\u539a',
  slim: '\u7ea4\u7ec6'
} as const

export const DIRECTOR_LEGACY_ACTOR_PRESET_LABELS = {
  child: '\u513f\u7ae5',
  youth: '\u5c11\u5e74',
  stout: DIRECTOR_ACTOR_BODY_PRESET_IDS.stout,
  slim: DIRECTOR_ACTOR_BODY_PRESET_IDS.slim
} as const

export const DIRECTOR_LEGACY_OBLIQUE_PRESET_ID = '45\u00b0 \u659c\u62cd'
