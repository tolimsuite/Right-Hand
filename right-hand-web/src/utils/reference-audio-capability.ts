import {translate as translateGlobal} from '@/locales'


export const MODEL_NO_REF_AUDIO_TIP_KEY =
    'components.supporting.utils.reference.audio.capability.no_reference_audio'

export interface ReferenceAudioCapability {
    supportsReferenceAudio: boolean
    maxReferenceAudios: number
    referenceAudioMinDurationSeconds: number
    referenceAudioMaxDurationSeconds: number
    referenceAudioMaxTotalDurationSeconds: number
    referenceAudioFormats: string[]
}

export interface ReferenceAudioDurationFormat {
    durationMs?: number | null
    audioFormat?: string | null
}

export type ValidateReferenceAudioResult =
    | { ok: true }
    | { ok: false; message: string }

function readNonNegInt(raw: unknown): number {
    const n = Number(raw)
    if (!Number.isFinite(n) || n < 0) return 0
    return Math.floor(n)
}

function normalizeFormat(raw: string): string {
    return String(raw || '')
        .trim()
        .replace(/^\./, '')
        .toLowerCase()
}

function resolveCapabilityRecord(item?: { capability?: unknown } | null): Record<string, unknown> {
    const raw = item?.capability as unknown
    if (!raw) return {}
    if (typeof raw === 'string') {
        try {
            const parsed = JSON.parse(raw) as unknown
            return parsed && typeof parsed === 'object' && !Array.isArray(parsed)
                ? (parsed as Record<string, unknown>)
                : {}
        } catch {
            return {}
        }
    }
    if (typeof raw === 'object' && !Array.isArray(raw)) {
        return raw as Record<string, unknown>
    }
    return {}
}

export function parseReferenceAudioCapability(
    item?: { capability?: unknown } | null
): ReferenceAudioCapability {
    const cap = resolveCapabilityRecord(item)
    const supports = cap.supportsReferenceAudio === true
    if (!supports) {
        return {
            supportsReferenceAudio: false,
            maxReferenceAudios: 0,
            referenceAudioMinDurationSeconds: 0,
            referenceAudioMaxDurationSeconds: 0,
            referenceAudioMaxTotalDurationSeconds: 0,
            referenceAudioFormats: []
        }
    }
    const formats = Array.isArray(cap.referenceAudioFormats)
        ? [
            ...new Set(
                (cap.referenceAudioFormats as unknown[])
                    .map((f) => normalizeFormat(String(f ?? '')))
                    .filter(Boolean)
            )
        ]
        : []
    return {
        supportsReferenceAudio: true,
        maxReferenceAudios: readNonNegInt(cap.maxReferenceAudios),
        referenceAudioMinDurationSeconds: readNonNegInt(cap.referenceAudioMinDurationSeconds),
        referenceAudioMaxDurationSeconds: readNonNegInt(cap.referenceAudioMaxDurationSeconds),
        referenceAudioMaxTotalDurationSeconds: readNonNegInt(cap.referenceAudioMaxTotalDurationSeconds),
        referenceAudioFormats: formats
    }
}

function durationSecondsOf(item: ReferenceAudioDurationFormat): number {
    const ms = Number(item.durationMs)
    if (!Number.isFinite(ms) || ms <= 0) return 0
    return ms / 1000
}

export function validateReferenceAudioAdd(opts: {
    capability: ReferenceAudioCapability
    existing: ReferenceAudioDurationFormat[]
    next: ReferenceAudioDurationFormat
}): ValidateReferenceAudioResult {
    const {capability, existing, next} = opts
    if (!capability.supportsReferenceAudio) {
        return {ok: false, message: translateGlobal(MODEL_NO_REF_AUDIO_TIP_KEY)}
    }

    const maxCount = capability.maxReferenceAudios
    if (maxCount > 0 && existing.length >= maxCount) {
        return {ok: false, message: translateGlobal('components.supporting.utils.reference.audio.capability.7745cc20')}
    }

    const fmt = normalizeFormat(String(next.audioFormat || ''))
    const allowed = capability.referenceAudioFormats
    if (allowed.length > 0) {
        if (!fmt || !allowed.includes(fmt)) {
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.reference.audio.capability.6538d69a', {
                    p0: allowed.join(translateGlobal('components.shared.bac0ba03'))
                })
            }
        }
    }

    const nextSec = durationSecondsOf(next)
    const minSec = capability.referenceAudioMinDurationSeconds
    const maxSec = capability.referenceAudioMaxDurationSeconds
    if (nextSec > 0) {
        if (minSec > 0 && nextSec < minSec) {
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.reference.audio.capability.83994985')
            }
        }
        if (maxSec > 0 && nextSec > maxSec) {
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.reference.audio.capability.83994985')
            }
        }
    }

    const totalMax = capability.referenceAudioMaxTotalDurationSeconds
    if (totalMax > 0) {
        const existingTotal = existing.reduce((sum, a) => sum + durationSecondsOf(a), 0)
        if (existingTotal + nextSec > totalMax) {
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.reference.audio.capability.83994985')
            }
        }
    }

    return {ok: true}
}

export function canSwitchModelWithReferenceAudio(
    target: ReferenceAudioCapability,
    hasAnyReferenceAudio: boolean
): ValidateReferenceAudioResult {
    if (hasAnyReferenceAudio && !target.supportsReferenceAudio) {
        return {ok: false, message: translateGlobal(MODEL_NO_REF_AUDIO_TIP_KEY)}
    }
    return {ok: true}
}
