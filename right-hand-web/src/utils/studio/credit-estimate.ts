import {i18n, translate as translateGlobal} from '@/locales'
import type {MediaKind} from '@/types'

const FALLBACK_COST: Record<MediaKind, number> = {
    image: 6,
    video: 8,
    audio: 4,
    text: 2
}

export function estimateCredits(input: {
    costCredits?: number | null
    count?: number
    durationSeconds?: number
    mediaKind?: MediaKind
}): number {
    const mediaKind = input.mediaKind ?? 'image'
    const base = Math.max(0, input.costCredits ?? FALLBACK_COST[mediaKind])
    const count = Math.max(1, Math.floor(input.count ?? 1))
    const duration = mediaKind === 'video' ? Math.max(1, input.durationSeconds ?? 1) : 1
    return Math.round(base * count * duration * 10_000) / 10_000
}

export function creditPresentation(
    credits: number,
    options?: { isFree?: boolean; authoritative?: boolean }
): { visible: string; ariaLabel: string } {
    if (options?.isFree) {
        return {
            visible: translateGlobal('components.utils.studio.credit.estimate.1cbbbe94'),
            ariaLabel: translateGlobal('components.utils.studio.credit.estimate.3933927d')
        }
    }
    const amount = i18n.formatNumber(Math.max(0, credits), {
        useGrouping: false,
        maximumFractionDigits: 4
    })
    if (options?.authoritative) {
        return {
            visible: String(amount),
            ariaLabel: translateGlobal('components.utils.studio.credit.estimate.17befbea', {p0: (amount) ?? ''})
        }
    }
    return {
        visible: translateGlobal('components.utils.studio.credit.estimate.b1b0970e', {p0: (amount) ?? ''}),
        ariaLabel: translateGlobal('components.utils.studio.credit.estimate.7169bd78', {p0: (amount) ?? ''})
    }
}
