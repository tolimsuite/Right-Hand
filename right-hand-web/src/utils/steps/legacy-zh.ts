import type {MessageParams} from '@/locales'
import {localeMessageValues} from '@/locales/locale-values'
import {promptPlaceholderPrefixes} from '@/utils/storyboard-prompt-protocol'

type Translate = (key: string, params?: MessageParams) => string

function escapeRegExp(value: string): string {
    return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

function alternation(values: string[]): string {
    return values.map(escapeRegExp).join('|')
}

const NO_VOICE_VALUES = localeMessageValues('components.steps.dubbing.edit.left.panel.65abf5eb')
const NO_MUSIC_VALUES = localeMessageValues('components.steps.music.picker.modal.932e720b')
export const LEGACY_NO_VOICE_NAME = NO_VOICE_VALUES[0]!
export const LEGACY_NO_MUSIC_NAME = NO_MUSIC_VALUES[0]!
export const LEGACY_STORYBOARD_REFERENCE_IMAGE_NAMES = localeMessageValues('components.utils.steps.legacy.storyboard_reference_image_name')
export const LEGACY_STORYBOARD_REFERENCE_IMAGE_NAME = LEGACY_STORYBOARD_REFERENCE_IMAGE_NAMES[0]!

const STORYBOARD_GENERATING_VALUES = localeMessageValues('components.utils.steps.legacy.storyboard_generating')
const STORYBOARD_UNSET_VALUES = localeMessageValues('components.steps.edit.storyboard.dubbing.helpers.unset-storyboard')
const STORYBOARD_VIDEO_VALUES = localeMessageValues('components.supporting.utils.storyboard.panel.title.201273e6')
const STORYBOARD_SCRIPT_VALUES = localeMessageValues('components.supporting.utils.storyboard.panel.title.e84170b9')
const SCENE_VALUES = localeMessageValues('components.supporting.utils.character.setting.profile.core.display_prefix_scene')
const CHARACTER_VALUES = localeMessageValues('components.supporting.utils.character.setting.profile.core.display_prefix_character')
const PROP_VALUES = localeMessageValues('components.supporting.utils.character.setting.profile.core.display_prefix_prop')
const DUBBING_VALUES = localeMessageValues('components.supporting.utils.storyboard.panel.title.f8a87792')
const STORYBOARD_IMAGE_VALUES = localeMessageValues('components.supporting.import_asset.label.storyboard_image')
const GRID_IMAGE_VALUES = localeMessageValues('components.steps.edit.storyboard.image.use.storyboard.modal.canvas.overlay.033303a1')
const IMAGE_MENTION_SOURCE = alternation(promptPlaceholderPrefixes('image'))

const COLON = '[:\\uff1a]'
const PIPE = '[|\\uff5c]'

const STORYBOARD_GENERATING_SOURCE = alternation(STORYBOARD_GENERATING_VALUES)
const STORYBOARD_UNSET_SOURCE = alternation(STORYBOARD_UNSET_VALUES)
const GENERATING_SUFFIX_RE = new RegExp(`${COLON}\\s*(?:${STORYBOARD_GENERATING_SOURCE})\\s*$`, 'u')
const GENERATING_TRAILING_RE = new RegExp(`\\s*(?:${STORYBOARD_GENERATING_SOURCE})\\s*$`, 'u')
const GENERATING_GLOBAL_RE = new RegExp(STORYBOARD_GENERATING_SOURCE, 'g')
const UNSET_SUFFIX_RE = new RegExp(`${COLON}\\s*(?:${STORYBOARD_UNSET_SOURCE})\\s*$`, 'u')
const TRAILING_COLON_RE = new RegExp(`${COLON}\\s*$`, 'u')
const VIDEO_PREFIX_RE = new RegExp(`^(?:${alternation(STORYBOARD_VIDEO_VALUES)})\\d+${COLON}\\s*`, 'i')
const SCRIPT_PREFIX_RE = new RegExp(`^(?:${alternation(STORYBOARD_SCRIPT_VALUES)})\\d+${COLON}\\s*`, 'i')
const DUBBING_TITLE_RE = new RegExp(`^(?:${alternation(DUBBING_VALUES)})\\d*${COLON}\\s*(.+)$`)
const FULLWIDTH_COLON_RE = /\uff1a/g
const AUTO_TITLES = new Set([...STORYBOARD_IMAGE_VALUES, ...GRID_IMAGE_VALUES])
const ASSET_TITLE_PREFIX_RE = {
    scene: new RegExp(`^((?:${alternation(SCENE_VALUES)})\\d+):`),
    character: new RegExp(`^((?:${alternation(CHARACTER_VALUES)})\\d+):`),
    prop: new RegExp(`^((?:${alternation(PROP_VALUES)})\\d+):`)
}
const ASSET_TITLE_SUFFIX_RE = {
    scene: new RegExp(`^(?:${alternation(SCENE_VALUES)})\\d+:\\s*(.+)$`),
    character: new RegExp(`^(?:${alternation(CHARACTER_VALUES)})\\d+:\\s*(.+)$`),
    prop: new RegExp(`^(?:${alternation(PROP_VALUES)})\\d+:\\s*(.+)$`)
}
const ASSET_TITLE_START_RE = {
    scene: new RegExp(`^(?:${alternation(SCENE_VALUES)})\\d*`),
    character: new RegExp(`^(?:${alternation(CHARACTER_VALUES)})\\d*`),
    prop: new RegExp(`^(?:${alternation(PROP_VALUES)})\\d*`)
}
const PROMPT_IMAGE_TOKEN_SOURCE = `(?:${IMAGE_MENTION_SOURCE})(\\d+)\\[[^\\]]+\\]`
const PROMPT_IMAGE_PLACEHOLDER_RE = new RegExp(
    `(?:${IMAGE_MENTION_SOURCE})\\d*(?:\\[[^\\]]+\\])?`
)
const CANCELLED_RE = new RegExp(alternation(localeMessageValues('components.utils.steps.legacy.cancel')), 'i')
const AI_SOURCE_LABEL_RE = new RegExp(
    `${alternation([
        ...localeMessageValues('components.utils.steps.legacy.ai_source_auto'),
        ...localeMessageValues('components.utils.steps.legacy.ai_source_dialogue'),
        ...localeMessageValues('components.utils.steps.legacy.ai_source_generate')
    ])}|\\bAI\\b`,
    'i'
)
const UPLOAD_SOURCE_LABEL_RE = new RegExp(alternation(localeMessageValues('components.utils.steps.legacy.upload_source_local')))

const PROJECT_GEN_CONFIG_TAB_LABEL_ALIAS_KEYS = [
    ['components.utils.steps.legacy.tab_asset_extract', 'components.steps.project.gen.config.modal.c22c13ba'],
    ['components.utils.steps.legacy.tab_form_copy', 'components.steps.project.gen.config.modal.c13d3672'],
    ['components.utils.steps.legacy.tab_form_image', 'components.steps.project.gen.config.modal.30a73815'],
    ['components.utils.steps.legacy.tab_storyboard_text', 'components.steps.project.gen.config.modal.c40dd4d6'],
    ['components.utils.steps.legacy.tab_storyboard_image', 'components.steps.project.gen.config.modal.85257ef3']
] as const

export const LEGACY_PROJECT_GEN_CONFIG_TAB_LABEL_KEYS: Record<string, string> = {}
for (const [aliasKey, targetKey] of PROJECT_GEN_CONFIG_TAB_LABEL_ALIAS_KEYS) {
    for (const value of [...localeMessageValues(aliasKey), ...localeMessageValues(targetKey)]) {
        LEGACY_PROJECT_GEN_CONFIG_TAB_LABEL_KEYS[value] = targetKey
    }
}

export function isLegacyNoVoiceName(value: string | null | undefined): boolean {
    return NO_VOICE_VALUES.includes(String(value ?? '').trim())
}

export function isLegacyNoMusicName(value: string | null | undefined): boolean {
    return NO_MUSIC_VALUES.includes(String(value ?? '').trim())
}

export function formatLegacyDubbingCardTitle(
    title: string,
    translate: Translate,
    matchedKey: string
): string {
    const match = title.match(DUBBING_TITLE_RE)
    if (match) return translate(matchedKey, {p0: match[1]})
    return title.replace(FULLWIDTH_COLON_RE, ':')
}

export function hasLegacyStoryboardGenerating(title: string): boolean {
    return STORYBOARD_GENERATING_VALUES.some((value) => title.includes(value))
}

export function replaceLegacyStoryboardGenerating(
    title: string,
    replacement: string
): string {
    return title.replace(GENERATING_GLOBAL_RE, replacement)
}

export function stripLegacyStoryboardGenerating(title: string): string {
    return title
        .replace(GENERATING_SUFFIX_RE, '')
        .replace(GENERATING_TRAILING_RE, '')
        .trim()
}

export function stripLegacyStoryboardVideoPrefix(title: string): string {
    return title.replace(VIDEO_PREFIX_RE, '')
}

export function stripLegacyStoryboardScriptPrefix(title: string): string {
    return title.replace(SCRIPT_PREFIX_RE, '')
}

export function stripLegacyTrailingColon(title: string): string {
    return title.replace(TRAILING_COLON_RE, '')
}

export function stripLegacyUnsetStoryboardSuffix(title: string): string {
    return title.replace(UNSET_SUFFIX_RE, '').trim()
}

export function stripStoryboardUnsetSuffix(title: string, unsetLabel: string): string {
    return title
        .replace(new RegExp(`${COLON}\\s*${escapeRegExp(unsetLabel)}\\s*$`, 'u'), '')
        .replace(UNSET_SUFFIX_RE, '')
        .trim()
}

export function hasLegacyUnsetStoryboardLabel(title: string): boolean {
    return STORYBOARD_UNSET_VALUES.some((value) => title.includes(value))
}

export function isLegacyAutoGeneratedStoryboardImageTitle(
    title: string,
    currentDefaultTitles: readonly string[] = []
): boolean {
    const trimmed = title.trim()
    const autoTitles = new Set(AUTO_TITLES)
    for (const value of currentDefaultTitles) {
        const candidate = value.trim()
        if (candidate) autoTitles.add(candidate)
    }
    if (!trimmed || autoTitles.has(trimmed)) return true
    return [...autoTitles].some((candidate) =>
        new RegExp(`^${escapeRegExp(candidate)}\\s*${PIPE}`).test(trimmed)
    )
}

export function replaceLegacyPromptImageTokens(
    text: string,
    replacer: (token: string, index: string) => string
): string {
    return text.replace(new RegExp(PROMPT_IMAGE_TOKEN_SOURCE, 'g'), replacer)
}

export function hasLegacyPromptImageAssetPlaceholder(plain: string): boolean {
    return PROMPT_IMAGE_PLACEHOLDER_RE.test(plain)
}

export function getLegacyAssetTitlePrefix(
    fullName: string,
    variant: 'scene' | 'character' | 'prop'
): string {
    const match = fullName.match(ASSET_TITLE_PREFIX_RE[variant])
    return match ? `${match[1]}:` : ''
}

export function getLegacyAssetTitleSuffix(
    fullName: string,
    variant: 'scene' | 'character' | 'prop'
): string {
    const match = fullName.match(ASSET_TITLE_SUFFIX_RE[variant])
    return match ? match[1]! : fullName
}

export function inferLegacyAssetTypeFromTitle(
    title: string
): 'scene' | 'character' | 'prop' | 'other' {
    if (ASSET_TITLE_START_RE.scene.test(title)) return 'scene'
    if (ASSET_TITLE_START_RE.character.test(title)) return 'character'
    if (ASSET_TITLE_START_RE.prop.test(title)) return 'prop'
    return 'other'
}

export function isLegacyCancelledTaskMessage(message: string): boolean {
    return CANCELLED_RE.test(message)
}

export function isLegacyAiSourceLabel(source: string): boolean {
    return AI_SOURCE_LABEL_RE.test(source)
}

export function isLegacyUploadSourceLabel(source: string): boolean {
    return UPLOAD_SOURCE_LABEL_RE.test(source)
}
