import {translate as translateGlobal} from '@/locales'
import type {AudioEdit, AudioOperation, AudioOutput} from '@/types/audio'

export const AUDIO_OPERATION_LABELS: Record<AudioOperation, string> = {
    get TRIM() {
        return translateGlobal('components.utils.studio.audio.edit.97e8368f')
    },
    get SPEED() {
        return translateGlobal('components.utils.studio.audio.edit.4187e4b0')
    },
    get CUSTOM_SPLIT() {
        return translateGlobal('components.utils.studio.audio.edit.b992ff64')
    }
}

export function audioEditProblem(edit: AudioEdit): string | null {
    if (!edit.sourceAudioUrl) return translateGlobal('components.utils.studio.audio.edit.e2055b9d')
    if (edit.operation === 'CUSTOM_SPLIT')
        return edit.instruction.trim() && edit.instruction.length <= 2000
            ? null
            : translateGlobal('components.utils.studio.audio.edit.0a781709')
    if (edit.operation === 'SPEED')
        return Number.isFinite(edit.speed) && edit.speed >= 0.2 && edit.speed <= 3
            ? null
            : translateGlobal('components.utils.studio.audio.edit.20a2d94a')
    if (
        ![edit.durationSeconds, edit.startSeconds, edit.endSeconds].every(Number.isFinite) ||
        edit.durationSeconds <= 0 ||
        edit.startSeconds < 0 ||
        edit.endSeconds > edit.durationSeconds ||
        edit.endSeconds - edit.startSeconds < 0.05
    )
        return translateGlobal('components.utils.studio.audio.edit.2a7fbd3e')
    return null
}

export function audioDerivedTitle(edit: AudioEdit): string {
    return `${edit.sourceTitle}-${edit.operation === 'SPEED' ? translateGlobal('components.utils.studio.audio.edit.52a07722', {p0: edit.speed.toFixed(2) ?? ''}) : AUDIO_OPERATION_LABELS[edit.operation]}`
}

export function audioTime(seconds: number): string {
    const value = Number.isFinite(seconds) ? Math.max(0, seconds) : 0
    return `${Math.floor(value / 60)
        .toString()
        .padStart(2, '0')}:${(value % 60).toFixed(2).padStart(5, '0')}`
}

export function parseAudioOutputs(raw: unknown): AudioOutput[] {
    if (typeof raw === 'string') {
        try {
            return parseAudioOutputs(JSON.parse(raw))
        } catch {
            return []
        }
    }
    if (!raw || typeof raw !== 'object') return []
    const value = raw as Record<string, unknown>
    if (Array.isArray(value.outputs)) {
        if (!value.outputs.length || value.outputs.length > 16) return []
        const outputs = value.outputs.map(parseAudioOutputs)
        return outputs.every((items) => items.length === 1) ? outputs.flat() : []
    }
    if (typeof value.audioUrl === 'string' && /^(https?:\/\/|\/)/.test(value.audioUrl)) {
        return [
            {
                audioUrl: value.audioUrl,
                ...(Number.isFinite(Number(value.durationSeconds)) && Number(value.durationSeconds) > 0
                    ? {durationSeconds: Number(value.durationSeconds)}
                    : {}),
                ...(Number.isFinite(Number(value.recordId)) && Number(value.recordId) > 0
                    ? {recordId: Number(value.recordId)}
                    : {})
            }
        ]
    }
    return parseAudioOutputs(value.data ?? value.result ?? value.output)
}
