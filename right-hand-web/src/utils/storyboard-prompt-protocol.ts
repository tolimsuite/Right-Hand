import {localeMessageValues} from '@/locales/locale-values'
import {translate as translateGlobal} from '@/locales'

const PROMPT_TOKEN_KEYS = {
    image: 'components.supporting.utils.storyboard.prompt.protocol.image_prefix',
    audio: 'components.supporting.utils.storyboard.prompt.protocol.audio_prefix',
    video: 'components.supporting.utils.storyboard.prompt.protocol.video_prefix',
    audioName: 'components.supporting.utils.storyboard.prompt.protocol.audio_name_prefix'
} as const

export type PromptPlaceholderKind = 'image' | 'audio' | 'video'

export function promptPlaceholderPrefix(kind: PromptPlaceholderKind): string {
    return translateGlobal(PROMPT_TOKEN_KEYS[kind])
}

export function promptPlaceholderPrefixes(kind: PromptPlaceholderKind): string[] {
    return localeMessageValues(PROMPT_TOKEN_KEYS[kind])
}

export function promptAudioNamePrefix(): string {
    return translateGlobal(PROMPT_TOKEN_KEYS.audioName)
}

export function promptAudioNamePrefixes(): string[] {
    return localeMessageValues(PROMPT_TOKEN_KEYS.audioName)
}

export function hasPromptAssetPlaceholder(
    text: string,
    kinds: PromptPlaceholderKind[] = ['image', 'audio', 'video']
): boolean {
    return kinds.some((kind) => promptPlaceholderPrefixes(kind).some((prefix) => text.includes(prefix)))
}

function escapeRegExp(value: string): string {
    return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

export function promptPlaceholderRegex(kind: PromptPlaceholderKind): RegExp {
    const prefixes = promptPlaceholderPrefixes(kind).map(escapeRegExp).join('|')
    return new RegExp(`(?:${prefixes})(\\d+)\\[([^\\]]+)\\]`, 'g')
}

export function promptPlaceholderTokenRegex(kind: PromptPlaceholderKind): RegExp {
    const prefixes = promptPlaceholderPrefixes(kind).map(escapeRegExp).join('|')
    return new RegExp(`(?:${prefixes})\\d*\\[[^\\]]+\\]`, 'g')
}

export const PROMPT_IMAGE_PLACEHOLDER_PREFIX = localeMessageValues(PROMPT_TOKEN_KEYS.image)[0]!
export const PROMPT_AUDIO_PLACEHOLDER_PREFIX = localeMessageValues(PROMPT_TOKEN_KEYS.audio)[0]!
export const PROMPT_VIDEO_PLACEHOLDER_PREFIX = localeMessageValues(PROMPT_TOKEN_KEYS.video)[0]!
export const PROMPT_AUDIO_NAME_PREFIX = localeMessageValues(PROMPT_TOKEN_KEYS.audioName)[0]!
