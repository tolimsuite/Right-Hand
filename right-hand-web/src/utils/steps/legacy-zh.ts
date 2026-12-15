import type {MessageParams} from '@/locales'

type Translate = (key: string, params?: MessageParams) => string

export const LEGACY_NO_VOICE_NAME = '\u65e0\u97f3\u8272'
export const LEGACY_NO_MUSIC_NAME = '\u65e0\u97f3\u4e50'
export const LEGACY_STORYBOARD_REFERENCE_IMAGE_NAME = '\u5206\u955c\u53c2\u8003\u56fe'

const STORYBOARD_GENERATING = '\u5206\u955c\u751f\u6210\u4e2d'
const STORYBOARD_UNSET = '\u672a\u8bbe\u7f6e\u5206\u955c'
const STORYBOARD_VIDEO = '\u5206\u955c\u89c6\u9891'
const STORYBOARD_SCRIPT = '\u5206\u955c\u811a\u672c'
const SCENE = '\u573a\u666f'
const CHARACTER = '\u89d2\u8272'
const PROP = '\u9053\u5177'
const DUBBING = '\u5206\u955c\u914d\u97f3'
const IMAGE_MENTION = '@\u56fe\u7247'
const STORYBOARD_IMAGE = '\u5206\u955c\u56fe'
const GRID_IMAGE = '\u4e5d\u5bab\u683c'
const UNSET_STORYBOARD = '\u672a\u8bbe\u7f6e\u5206\u955c'

const COLON = '[:\\uff1a]'
const PIPE = '[|\\uff5c]'

const GENERATING_SUFFIX_RE = new RegExp(`${COLON}\\s*${STORYBOARD_GENERATING}\\s*$`, 'u')
const GENERATING_TRAILING_RE = new RegExp(`\\s*${STORYBOARD_GENERATING}\\s*$`, 'u')
const GENERATING_GLOBAL_RE = new RegExp(STORYBOARD_GENERATING, 'g')
const UNSET_SUFFIX_RE = new RegExp(`${COLON}\\s*${STORYBOARD_UNSET}\\s*$`, 'u')
const TRAILING_COLON_RE = new RegExp(`${COLON}\\s*$`, 'u')
const VIDEO_PREFIX_RE = new RegExp(`^${STORYBOARD_VIDEO}\\d+${COLON}\\s*`, 'i')
const SCRIPT_PREFIX_RE = new RegExp(`^${STORYBOARD_SCRIPT}\\d+${COLON}\\s*`, 'i')
const DUBBING_TITLE_RE = new RegExp(`^${DUBBING}\\d*${COLON}\\s*(.+)$`)
const FULLWIDTH_COLON_RE = /\uff1a/g
const AUTO_TITLES = new Set([STORYBOARD_IMAGE, GRID_IMAGE])
const ASSET_TITLE_PREFIX_RE = {
    scene: new RegExp(`^(${SCENE}\\d+):`),
    character: new RegExp(`^(${CHARACTER}\\d+):`),
    prop: new RegExp(`^(${PROP}\\d+):`)
}
const ASSET_TITLE_SUFFIX_RE = {
    scene: new RegExp(`^${SCENE}\\d+:\\s*(.+)$`),
    character: new RegExp(`^${CHARACTER}\\d+:\\s*(.+)$`),
    prop: new RegExp(`^${PROP}\\d+:\\s*(.+)$`)
}
const ASSET_TITLE_START_RE = {
    scene: new RegExp(`^${SCENE}\\d*`),
    character: new RegExp(`^${CHARACTER}\\d*`),
    prop: new RegExp(`^${PROP}\\d*`)
}
const PROMPT_IMAGE_TOKEN_SOURCE = `${IMAGE_MENTION}(\\d+)\\[[^\\]]+\\]`
const PROMPT_IMAGE_PLACEHOLDER_RE = new RegExp(
    `${IMAGE_MENTION}\\d*(?:\\[[^\\]]+\\])?`
)
const CANCELLED_RE = /\u53d6\u6d88|cancel/i
const AI_SOURCE_LABEL_RE = /\u81ea\u52a8|\u5bf9\u8bdd|\u751f\u6210|\bAI\b|ai/i
const UPLOAD_SOURCE_LABEL_RE = /\u672c\u5730/

function escapeRegExp(value: string): string {
    return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

export const LEGACY_PROJECT_GEN_CONFIG_TAB_LABEL_KEYS: Record<string, string> = {
    '\u8d44\u4ea7\u63d0\u53d6\uff08\u6587\u5b57\uff09': 'components.steps.project.gen.config.modal.c22c13ba',
    '\u5f62\u6001\u6587\u6848\uff08\u6587\u5b57\uff09': 'components.steps.project.gen.config.modal.c13d3672',
    '\u5f62\u6001\u751f\u56fe\uff08\u56fe\u7247\uff09': 'components.steps.project.gen.config.modal.30a73815',
    '\u5206\u955c\uff08\u6587\u5b57\uff09': 'components.steps.project.gen.config.modal.c40dd4d6',
    '\u5206\u955c\u751f\u56fe\uff08\u56fe\u7247\uff09': 'components.steps.project.gen.config.modal.85257ef3'
}

export function isLegacyNoVoiceName(value: string | null | undefined): boolean {
    return String(value ?? '').trim() === LEGACY_NO_VOICE_NAME
}

export function isLegacyNoMusicName(value: string | null | undefined): boolean {
    return String(value ?? '').trim() === LEGACY_NO_MUSIC_NAME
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
    return title.includes(STORYBOARD_GENERATING)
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
    return title.includes(UNSET_STORYBOARD)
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
