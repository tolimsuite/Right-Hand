import type {StoryboardRecordRow} from '@/types/business-api'
import {MEDIA_SOURCE, normalizeMediaSource} from '@/utils/steps/media-source'

export const STORYBOARD_ORIGINAL_VIDEO_GEN_TYPES = ['i2v', 'multi', 'edge', 'upload_video'] as const

export function normalizeStoryboardRecordGenType(genType: unknown): string {
    return String(genType ?? '')
        .trim()
        .toLowerCase()
}

export function isComposeStoryboardVideoRecord(row: {genType?: string | null} | null | undefined): boolean {
    return normalizeStoryboardRecordGenType(row?.genType) === 'compose'
}

export function isOriginalStoryboardVideoRecord(row: {genType?: string | null} | null | undefined): boolean {
    const gt = normalizeStoryboardRecordGenType(row?.genType)
    return (STORYBOARD_ORIGINAL_VIDEO_GEN_TYPES as readonly string[]).includes(gt)
}

export function resolveStoryboardRecordDisplayName(
    row: Pick<StoryboardRecordRow, 'displayName'> | null | undefined,
    fallback?: string
): string {
    const fromServer = String(row?.displayName ?? '').trim()
    if (fromServer) return fromServer
    const fb = String(fallback ?? '').trim()
    return fb
}

export function isStoryboardRecordSelected(row: {isSelected?: number | boolean | null} | null | undefined): boolean {
    if (row?.isSelected === true || row?.isSelected === 1) return true
    return false
}

export function resolveStoryboardVideoSourceLabel(
    video:
        | {
              source?: string | null
              _fromServer?: boolean
              _serverRow?: {genType?: string | null} | null
              genType?: string | null
          }
        | null
        | undefined
): string {
    const existing = normalizeMediaSource(video?.source)
    if (existing) return existing

    const gt = normalizeStoryboardRecordGenType(video?._serverRow?.genType ?? video?.genType)
    if (gt === 'upload_video') return MEDIA_SOURCE.UPLOAD
    return MEDIA_SOURCE.GENERATED
}
