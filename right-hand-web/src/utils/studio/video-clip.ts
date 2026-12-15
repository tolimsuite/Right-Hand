import type {VideoClipRange} from '@/types'

export const VIDEO_CLIP_MIN_SECONDS = 0.5

export function createVideoClipRange(
    durationSeconds = 10,
    preferredSeconds?: number
): VideoClipRange {
    const duration = Number.isFinite(durationSeconds) && durationSeconds > 0 ? durationSeconds : 10
    const span = Math.min(duration, Math.max(
        VIDEO_CLIP_MIN_SECONDS,
        preferredSeconds ?? duration
    ))
    return {startSeconds: 0, endSeconds: span, durationSeconds: duration}
}

export function normalizeVideoClipRange(
    range: VideoClipRange,
    durationSeconds = range.durationSeconds
): VideoClipRange {
    const duration = Number.isFinite(durationSeconds) && durationSeconds > 0
        ? durationSeconds
        : Math.max(range.endSeconds, 1)
    const start = Math.min(duration, Math.max(0, Number(range.startSeconds) || 0))
    const end = Math.min(duration, Math.max(start, Number(range.endSeconds) || start))
    if (end - start >= Math.min(VIDEO_CLIP_MIN_SECONDS, duration)) {
        return {startSeconds: start, endSeconds: end, durationSeconds: duration}
    }
    const minimum = Math.min(VIDEO_CLIP_MIN_SECONDS, duration)
    const nextEnd = Math.min(duration, start + minimum)
    return {
        startSeconds: Math.max(0, nextEnd - minimum),
        endSeconds: nextEnd,
        durationSeconds: duration
    }
}

export function moveVideoClipRange(
    range: VideoClipRange,
    startSeconds: number
): VideoClipRange {
    const normalized = normalizeVideoClipRange(range)
    const span = normalized.endSeconds - normalized.startSeconds
    const start = Math.min(Math.max(0, startSeconds), Math.max(0, normalized.durationSeconds - span))
    return {...normalized, startSeconds: start, endSeconds: start + span}
}

export function formatVideoTime(seconds: number, precision = 0): string {
    const total = Math.max(0, Number.isFinite(seconds) ? seconds : 0)
    const time = precision ? Number(total.toFixed(precision)) : Math.floor(total)
    const minutes = Math.floor(time / 60)
    const secondLength = precision ? 3 + precision : 2
    return String(minutes).padStart(2, '0') + ':' + (time % 60).toFixed(precision).padStart(secondLength, '0')
}

export function formatVideoClipRange(range: VideoClipRange): string {
    return `${formatVideoTime(range.startSeconds)}–${formatVideoTime(range.endSeconds)}`
}
