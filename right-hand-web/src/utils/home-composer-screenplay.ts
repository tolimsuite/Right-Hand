import {i18n, translate as translateGlobal} from '@/locales'
import {localeMessageValues} from '@/locales/locale-values'
import type {AuthPublicConfigData} from '@/types/business-api'
import {assistantCommandId} from '@/utils/assistant/assistant-request-coordinator'
import {plainPureTextCharCount} from '@/utils/html-plain'
import {assertScriptPlainTextFile, validateScriptUploadFile} from '@/utils/script-file-upload'

const REQUEST_PREFIX = 'right_hand:home_screenplay_request:'
const MAX_SCRIPT_BYTES = 10 * 1024 * 1024
const DIRECT_SCREENPLAY_MIN_CHARS = 500
const EPISODE_HEADING_KEY = 'components.supporting.utils.home.composer.screenplay.0381c96a'

function escapeRegExp(value: string): string {
    return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

function episodeHeadingPattern(template: string): RegExp {
    const [prefix, rest] = template.split('{p0}')
    const [suffix] = rest.split('{p1}')
    const prefixPattern = escapeRegExp(prefix.trim()).replaceAll(' ', '\\s+')
    const suffixPattern = escapeRegExp(suffix)
    const ordinal = suffixPattern ? '(.+?)' : '(\\d+)'
    return new RegExp(
        `^\\s*(?:#{1,6}\\s+)?${prefixPattern}\\s*${ordinal}\\s*${suffixPattern}(?:[\\s:：—–\\-、.。]+(.*?))?\\s*$`,
        'i'
    )
}

const EPISODE_HEADING_PATTERNS = Array.from(new Set(localeMessageValues(EPISODE_HEADING_KEY))).map(
    episodeHeadingPattern
)

function matchEpisodeHeading(line: string): [string, string, string | undefined] | null {
    for (const pattern of EPISODE_HEADING_PATTERNS) {
        const match = pattern.exec(line)
        if (match) return [match[0], match[1]!, match[2]]
    }
    return null
}

export type HomeScreenplayInput =
    {kind: 'request'; text: string} | {kind: 'single-script'; text: string} | {kind: 'series-script'; text: string}

export interface HomeScreenplayRequest {
    id: string
    text: string
    attempted: boolean
}

export function resolveHomeScreenplayText(
    input: string,
    limits: AuthPublicConfigData['scriptLimits']
): Extract<HomeScreenplayInput, {kind: 'request' | 'single-script'}> {
    const text = input.trim()
    const length = plainPureTextCharCount(text)
    if (!text) throw new Error(translateGlobal('components.supporting.utils.home.composer.screenplay.8b696ba4'))
    if (length < DIRECT_SCREENPLAY_MIN_CHARS) return {kind: 'request', text}
    if (!limits) throw new Error(translateGlobal('components.supporting.utils.home.composer.screenplay.9c3fc224'))
    if (length > limits.movieMaxChars) {
        throw new Error(
            translateGlobal('components.supporting.utils.home.composer.screenplay.fc152e0d', {
                p0: i18n.formatNumber(limits.movieMaxChars)
            })
        )
    }
    return {kind: 'single-script', text}
}

export async function readHomeScreenplayFile(
    file: File,
    limits: NonNullable<AuthPublicConfigData['scriptLimits']>
): Promise<Exclude<HomeScreenplayInput, {kind: 'request'}>> {
    const formatError = validateScriptUploadFile(file)
    if (formatError) throw new Error(formatError)
    if (file.size > MAX_SCRIPT_BYTES)
        throw new Error(translateGlobal('components.supporting.utils.home.composer.screenplay.1bba93b8'))
    await assertScriptPlainTextFile(file)
    let text: string
    try {
        text = new TextDecoder('utf-8', {fatal: true}).decode(await file.arrayBuffer()).trim()
    } catch {
        throw new Error(translateGlobal('components.supporting.utils.home.composer.screenplay.5584907c'))
    }
    if (!text) throw new Error(translateGlobal('components.supporting.utils.home.composer.screenplay.023a6d8d'))

    const lines = text.split(/\r?\n/)
    const headings = lines.map(matchEpisodeHeading)
    const isSeries = headings.filter(Boolean).length > 1
    const limit = isSeries ? limits.seriesMaxChars : limits.movieMaxChars
    if (plainPureTextCharCount(text) > limit)
        throw new Error(
            translateGlobal('components.supporting.utils.home.composer.screenplay.fc152e0d', {
                p0: i18n.formatNumber(limit)
            })
        )
    if (!isSeries) return {kind: 'single-script', text}

    const normalized = lines
        .map((line, index) => {
            const heading = headings[index]
            if (!heading) return line
            const [, ordinal, title] = heading
            return translateGlobal(EPISODE_HEADING_KEY, {
                p0: ordinal,
                p1: title ? `${translateGlobal('components.shared.5badf6b4')}${title}` : ''
            })
        })
        .join('\n')
    return {kind: 'series-script', text: normalized}
}

export function storeHomeScreenplayRequest(projectId: number, text: string) {
    const request: HomeScreenplayRequest = {id: assistantCommandId(), text, attempted: false}
    sessionStorage.setItem(REQUEST_PREFIX + projectId, JSON.stringify(request))
}

export function readHomeScreenplayRequest(projectId: number): HomeScreenplayRequest | null {
    try {
        const raw = sessionStorage.getItem(REQUEST_PREFIX + projectId)
        if (!raw) return null
        const request = JSON.parse(raw) as HomeScreenplayRequest
        return typeof request?.id === 'string' &&
            typeof request.text === 'string' &&
            typeof request.attempted === 'boolean'
            ? request
            : null
    } catch {
        return null
    }
}

export function claimHomeScreenplayRequest(projectId: number, id: string): boolean {
    const request = readHomeScreenplayRequest(projectId)
    if (!request || request.id !== id || request.attempted) return false
    sessionStorage.setItem(REQUEST_PREFIX + projectId, JSON.stringify({...request, attempted: true}))
    return true
}

export function clearHomeScreenplayRequest(projectId: number, id: string) {
    if (readHomeScreenplayRequest(projectId)?.id === id) sessionStorage.removeItem(REQUEST_PREFIX + projectId)
}
