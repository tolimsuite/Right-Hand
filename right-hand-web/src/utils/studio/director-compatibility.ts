import enUS from '@/locales/en-US/en-US'
import zhCN from '@/locales/zh-CN/zh-CN'

export const DIRECTOR_CURRENT_VIEW_PRESET_ID = '\u5f53\u524d\u89c6\u89d2'
export const DIRECTOR_FRONT_PANORAMA_PRESET_ID = '\u6b63\u9762\u5168\u666f'
export const DIRECTOR_CUSTOM_ACTOR_PRESET_ID = '\u81ea\u5b9a\u4e49\u89d2\u8272'
export const DIRECTOR_LEGACY_NODE_TITLE = '3D\u9884\u6f14'
export const DIRECTOR_LEGACY_CROWD_NAME_PATTERN = /^(?:\u7fa4\u6f14|(?:extras?|crowds?)\b)/i
export const DIRECTOR_LEGACY_SHOT_TITLE_SUFFIX_PATTERN = / (?:\u6784\u56fe|composition|framing) \d+$/i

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

const DIRECTOR_DEFAULT_NODE_TITLE_KEYS = [
    'components.supporting.stores.canvas.ui.2c6bdb8a',
    'components.studio.director.director.stage.2c6bdb8a',
    'components.utils.studio.catalog.2c6bdb8a',
    'components.utils.studio.desktop.notification.2c6bdb8a',
    'components.utils.studio.director-canvas-bridge.2c6bdb8a',
    'components.utils.studio.three-previz-document.2c6bdb8a',
    'components.utils.studio.three-previz-project-io.2c6bdb8a'
] as const

const KNOWN_DIRECTOR_DEFAULT_NODE_TITLES = new Set<string>([
    '\u9884\u6f14\u53f0',
    '3D\u9884\u6f14',
    '3D Previz'
])
for (const dictionary of [enUS, zhCN]) {
    for (const key of DIRECTOR_DEFAULT_NODE_TITLE_KEYS) {
        const value = dictionary[key]
        if (value) KNOWN_DIRECTOR_DEFAULT_NODE_TITLES.add(value.trim())
    }
}

export function isDirectorDefaultNodeTitle(title: string | null | undefined): boolean {
    const value = String(title ?? '').trim()
    return Boolean(value) && KNOWN_DIRECTOR_DEFAULT_NODE_TITLES.has(value)
}

type DirectorActorPresetKind = 'child' | 'youth' | 'stout' | 'slim'

const DIRECTOR_ACTOR_PRESET_KIND_ALIASES = new Map<string, DirectorActorPresetKind>()

function normalizeActorPresetLabel(value: string | null | undefined): string {
    return String(value ?? '').trim().toLowerCase()
}

function registerActorPresetKind(kind: DirectorActorPresetKind, values: Array<string | undefined>): void {
    for (const value of values) {
        const normalized = normalizeActorPresetLabel(value)
        if (normalized && !DIRECTOR_ACTOR_PRESET_KIND_ALIASES.has(normalized)) {
            DIRECTOR_ACTOR_PRESET_KIND_ALIASES.set(normalized, kind)
        }
    }
}

for (const dictionary of [zhCN, enUS]) {
    registerActorPresetKind('child', [
        DIRECTOR_LEGACY_ACTOR_PRESET_LABELS.child,
        dictionary['components.utils.studio.director-scene.d3f38ea8'],
        dictionary['components.studio.director.director.sidebar.d3f38ea8'],
        'child'
    ])
    registerActorPresetKind('youth', [
        DIRECTOR_LEGACY_ACTOR_PRESET_LABELS.youth,
        dictionary['components.utils.studio.director-scene.07958701'],
        dictionary['components.studio.director.director.sidebar.07958701'],
        'teen',
        'youth'
    ])
    registerActorPresetKind('stout', [
        DIRECTOR_ACTOR_BODY_PRESET_IDS.stout,
        dictionary['components.utils.studio.director-scene.54f0640a'],
        dictionary['components.studio.director.director.previz.inspector.54f0640a'],
        dictionary['components.studio.director.director.sidebar.54f0640a'],
        'stout',
        'thickness'
    ])
    registerActorPresetKind('slim', [
        DIRECTOR_ACTOR_BODY_PRESET_IDS.slim,
        dictionary['components.utils.studio.director-scene.35f02e88'],
        dictionary['components.studio.director.director.previz.inspector.35f02e88'],
        dictionary['components.studio.director.director.sidebar.35f02e88'],
        'slim'
    ])
}

export function directorActorPresetScale(preset: string | null | undefined): number {
    switch (DIRECTOR_ACTOR_PRESET_KIND_ALIASES.get(normalizeActorPresetLabel(preset))) {
        case 'child':
            return 0.72
        case 'youth':
            return 0.86
        case 'stout':
            return 1.15
        case 'slim':
            return 0.9
        default:
            return 1
    }
}

export function directorActorBodyPresetWidth(preset: string | null | undefined): number {
    switch (DIRECTOR_ACTOR_PRESET_KIND_ALIASES.get(normalizeActorPresetLabel(preset))) {
        case 'stout':
            return 1.15
        case 'slim':
            return 0.9
        default:
            return 1
    }
}
