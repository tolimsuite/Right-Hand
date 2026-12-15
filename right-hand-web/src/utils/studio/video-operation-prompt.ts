import {translate as translateGlobal} from '@/locales'
import type {VideoClipRange} from '@/types'
import {formatVideoClipRange} from './video-clip'

export function videoOperationPromptLead(
    purpose: 'reshoot' | 'continuation',
    sourceTitle: string,
    range?: VideoClipRange
): string {
    const source = `@${sourceTitle}`
    if (purpose === 'continuation') return translateGlobal('components.utils.studio.video.operation.prompt.35553e4d', {p0: (source) ?? ''})
    return range
        ? translateGlobal('components.utils.studio.video.operation.prompt.ba4681e0', {
            p0: (source) ?? '',
            p1: (formatVideoClipRange(range)) ?? ''
        })
        : translateGlobal('components.utils.studio.video.operation.prompt.1f821382', {p0: (source) ?? ''})
}

export function replaceVideoOperationPromptLead(
    prompt: string,
    previous: string | undefined,
    next: string
): string {
    if (previous && prompt.startsWith(previous)) return next + prompt.slice(previous.length)
    if (previous) return prompt
    return prompt.trim() ? `${next} ${prompt}` : next
}

export function videoOperationUserPrompt(prompt: string, lead?: string): string {
    return lead && prompt.startsWith(lead) ? prompt.slice(lead.length).trim() : prompt.trim()
}
