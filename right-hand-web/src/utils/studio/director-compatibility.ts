import {localeMessage, localeMessageValues} from '@/locales/locale-values'

function zhText(key: string): string {
    return localeMessage('zh-CN', key)
}

function escapeRegExp(value: string): string {
    return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

export const DIRECTOR_CURRENT_VIEW_PRESET_ID = zhText('components.studio.director.director.sidebar.dcb5dd8b')
export const DIRECTOR_FRONT_PANORAMA_PRESET_ID = zhText('components.studio.director.director.label.keys.0276ad4d')
export const DIRECTOR_CUSTOM_ACTOR_PRESET_ID = zhText('components.studio.director.director.sidebar.10e3ff26')
export const DIRECTOR_LEGACY_NODE_TITLE = zhText('components.studio.director.director.stage.2c6bdb8a')
const CROWD_NAME_TERMS = localeMessageValues('components.utils.studio.director.compatibility.crowd_alias').map(
    escapeRegExp
)
export const DIRECTOR_LEGACY_CROWD_NAME_PATTERN = new RegExp(
    `^(?:${CROWD_NAME_TERMS.join('|')}|(?:extras?|crowds?)\\b)`,
    'i'
)
const SHOT_SUFFIX_TERMS = localeMessageValues(
    'components.supporting.utils.storyboard.prompt.sections.composition_short'
).map(escapeRegExp)
export const DIRECTOR_LEGACY_SHOT_TITLE_SUFFIX_PATTERN = new RegExp(
    ` (?:${SHOT_SUFFIX_TERMS.join('|')}|composition|framing) \\d+$`,
    'i'
)

export const DIRECTOR_ACTOR_BODY_PRESET_IDS = {
    standard: zhText('components.studio.director.director.previz.inspector.0927fbe4'),
    stout: zhText('components.studio.director.director.previz.inspector.54f0640a'),
    slim: zhText('components.studio.director.director.previz.inspector.35f02e88')
} as const

export const DIRECTOR_LEGACY_ACTOR_PRESET_LABELS = {
    child: zhText('components.studio.director.director.sidebar.d3f38ea8'),
    youth: zhText('components.studio.director.director.sidebar.07958701'),
    stout: DIRECTOR_ACTOR_BODY_PRESET_IDS.stout,
    slim: DIRECTOR_ACTOR_BODY_PRESET_IDS.slim
} as const

export const DIRECTOR_LEGACY_OBLIQUE_PRESET_ID = zhText('components.studio.director.director.label.keys.8f4a7e38')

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
    ...localeMessageValues('components.utils.studio.director.compatibility.legacy_stage_title')
])
for (const key of DIRECTOR_DEFAULT_NODE_TITLE_KEYS) {
    for (const value of localeMessageValues(key)) {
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
    return String(value ?? '')
        .trim()
        .toLowerCase()
}

function registerActorPresetKind(kind: DirectorActorPresetKind, values: Array<string | undefined>): void {
    for (const value of values) {
        const normalized = normalizeActorPresetLabel(value)
        if (normalized && !DIRECTOR_ACTOR_PRESET_KIND_ALIASES.has(normalized)) {
            DIRECTOR_ACTOR_PRESET_KIND_ALIASES.set(normalized, kind)
        }
    }
}

registerActorPresetKind('child', [
    DIRECTOR_LEGACY_ACTOR_PRESET_LABELS.child,
    ...localeMessageValues('components.utils.studio.director-scene.d3f38ea8'),
    ...localeMessageValues('components.studio.director.director.sidebar.d3f38ea8'),
    'child'
])
registerActorPresetKind('youth', [
    DIRECTOR_LEGACY_ACTOR_PRESET_LABELS.youth,
    ...localeMessageValues('components.utils.studio.director-scene.07958701'),
    ...localeMessageValues('components.studio.director.director.sidebar.07958701'),
    'teen',
    'youth'
])
registerActorPresetKind('stout', [
    DIRECTOR_ACTOR_BODY_PRESET_IDS.stout,
    ...localeMessageValues('components.utils.studio.director-scene.54f0640a'),
    ...localeMessageValues('components.studio.director.director.previz.inspector.54f0640a'),
    ...localeMessageValues('components.studio.director.director.sidebar.54f0640a'),
    'stout',
    'thickness'
])
registerActorPresetKind('slim', [
    DIRECTOR_ACTOR_BODY_PRESET_IDS.slim,
    ...localeMessageValues('components.utils.studio.director-scene.35f02e88'),
    ...localeMessageValues('components.studio.director.director.previz.inspector.35f02e88'),
    ...localeMessageValues('components.studio.director.director.sidebar.35f02e88'),
    'slim'
])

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
