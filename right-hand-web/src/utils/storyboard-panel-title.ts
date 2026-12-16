import {translate as translateGlobal} from '@/locales'
import {localeMessageValues} from '@/locales/locale-values'

const SCRIPT_PREFIX_KEY = 'components.supporting.utils.storyboard.panel.title.e84170b9'
const VIDEO_PREFIX_KEY = 'components.supporting.utils.storyboard.panel.title.201273e6'
const DUBBING_PREFIX_KEY = 'components.supporting.utils.storyboard.panel.title.f8a87792'
const NUMBER_FORMAT_KEY = 'components.supporting.utils.storyboard.panel.title.ebf6e031'
const SEPARATOR_KEY = 'components.supporting.utils.storyboard.panel.title.09388f8c'
const LEGACY_PREFIXES = Array.from(
    new Set([
        ...localeMessageValues(SCRIPT_PREFIX_KEY),
        ...localeMessageValues(VIDEO_PREFIX_KEY),
        ...localeMessageValues(DUBBING_PREFIX_KEY)
    ])
)

function escapeRegExp(value: string): string {
    return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

function availablePrefixes(): string[] {
    return Array.from(
        new Set([
            translateGlobal(SCRIPT_PREFIX_KEY),
            translateGlobal(VIDEO_PREFIX_KEY),
            translateGlobal(DUBBING_PREFIX_KEY)
        ])
    )
}

function storyboardTitlePrefix(index: number, prefixKey: string): string {
    return translateGlobal(NUMBER_FORMAT_KEY, {
        p0: translateGlobal(prefixKey),
        p1: storyboardIndexLabel(index)
    })
}

function formatStoryboardTitle(index: number, prefixKey: string, suffix?: string | null): string {
    const prefix = storyboardTitlePrefix(index, prefixKey)
    const trimmedSuffix = (suffix ?? '').trim()
    return trimmedSuffix ? `${prefix}${translateGlobal(SEPARATOR_KEY)}${trimmedSuffix}` : prefix
}

export function storyboardIndexLabel(index: number): string {
    return String(Math.max(0, index) + 1).padStart(2, '0')
}

export function extractStoryboardTitleSuffix(title?: string | null): string {
    if (!title || !title.trim()) return ''
    const t = title.trim()
    const legacy = LEGACY_PREFIXES.map(escapeRegExp).join('|')
    const localized = availablePrefixes().map(escapeRegExp).join('|')
    const prefixPattern = `${legacy}|${localized}`
    const withSuffix = t.match(new RegExp(`^(?:${prefixPattern})\\s*\\d*[：:]\\s*(.+)$`, 'i'))
    if (withSuffix?.[1]) return withSuffix[1].trim()
    const pureNum = t.match(new RegExp(`^(?:${prefixPattern})\\s*\\d+$`, 'i'))
    if (pureNum) return ''
    return t
}

export function formatStoryboardScriptTitle(index: number, suffix?: string | null): string {
    return formatStoryboardTitle(index, SCRIPT_PREFIX_KEY, suffix)
}

export function formatStoryboardVideoTitle(index: number, suffix?: string | null): string {
    return formatStoryboardTitle(index, VIDEO_PREFIX_KEY, suffix)
}

export function formatStoryboardDubbingTitle(index: number, suffix?: string | null): string {
    const n = index + 1
    const s =
        (suffix ?? '').trim() ||
        translateGlobal('components.supporting.utils.storyboard.panel.title.3e28e0cd', {
            p0: n ?? '',
            p1: n ?? ''
        })
    return formatStoryboardTitle(index, DUBBING_PREFIX_KEY, s)
}

export function resolveStoryboardListDisplayTitle(
    panelTitle: string | undefined,
    index: number,
    kind: 'script' | 'video' | 'dubbing'
): string {
    const trimmed = (panelTitle ?? '').trim()
    if (trimmed) {
        const suffix = extractStoryboardTitleSuffix(trimmed)
        if (kind === 'script') return formatStoryboardScriptTitle(index, suffix)
        if (kind === 'video') return formatStoryboardVideoTitle(index, suffix)
        return formatStoryboardDubbingTitle(index, suffix)
    }
    if (kind === 'script') return formatStoryboardScriptTitle(index)
    if (kind === 'video') return formatStoryboardVideoTitle(index)
    return formatStoryboardDubbingTitle(index)
}
