import {isComposeStoryboardVideoRecord, isStoryboardRecordSelected} from '@/utils/storyboard-record-row'

type VideoRecordLike = {
    isStoryboardVideo?: boolean
    isSelected?: boolean | number | null
    _serverRow?: {isSelected?: number | null; genType?: string | null; id?: number | null}
}

function rowIsSelected(v: VideoRecordLike | null | undefined): boolean {
    if (!v) return false
    if (v.isStoryboardVideo === true) return true
    if (v.isSelected === true || v.isSelected === 1) return true
    return isStoryboardRecordSelected(v._serverRow)
}

export function isStoryboardVideoSelected(v: VideoRecordLike | null | undefined): boolean {
    if (!v) return false
    const row = v._serverRow
    if (row && isComposeStoryboardVideoRecord(row)) return false
    return rowIsSelected(v)
}

type StoryboardVideoItem = VideoRecordLike & {
    id?: string
    url?: string
    title?: string
}

export function getPanelStoryboardVideo(
    panel:
        | {
              videos?: StoryboardVideoItem[] | null
          }
        | null
        | undefined
): StoryboardVideoItem | null {
    if (!panel?.videos?.length) return null
    return panel.videos.find((v) => isStoryboardVideoSelected(v)) ?? null
}

export function getPanelStoryboardVideoUrl(
    panel:
        | {
              videos?: StoryboardVideoItem[] | null
          }
        | null
        | undefined
): string {
    return String(getPanelStoryboardVideo(panel)?.url ?? '').trim()
}

export function pickSelectedStoryboardVideoRecord<
    T extends VideoRecordLike & {
        url?: string
    }
>(records: T[] | null | undefined): T | null {
    if (!records?.length) return null
    return (
        records.find((r) => {
            const row = r._serverRow
            if (row && isComposeStoryboardVideoRecord(row)) return false
            return rowIsSelected(r)
        }) ?? null
    )
}

export function pickSelectedComposeVideoRecord<
    T extends VideoRecordLike & {
        url?: string
    }
>(records: T[] | null | undefined): T | null {
    if (!records?.length) return null
    return (
        records.find((r) => {
            const row = r._serverRow
            if (!row || !isComposeStoryboardVideoRecord(row)) return false
            return isStoryboardRecordSelected(row)
        }) ?? null
    )
}

export function pickPreviewStoryboardVideoRecord<
    T extends VideoRecordLike & {
        url?: string
    }
>(records: T[] | null | undefined): T | null {
    return pickSelectedComposeVideoRecord(records) ?? pickSelectedStoryboardVideoRecord(records)
}

type PreviewVideoPanelLike = {
    finalVideoUrl?: string | null
    videos?: Array<{
        url?: string
        isStoryboardVideo?: boolean
        isSelected?: boolean | number | null
        _serverRow?: {isSelected?: number | null; genType?: string | null; id?: number | null}
    }> | null
}

type PreviewDubbingPanelLike = {
    dubbingLipSyncVideoUrl?: string | null
}

export function resolvePreviewTimelineVideoUrl(
    dub: PreviewDubbingPanelLike | null | undefined,
    videoPanel: PreviewVideoPanelLike | null | undefined
): string {
    const lip = String(dub?.dubbingLipSyncVideoUrl || '').trim()
    if (lip) return lip

    const fromPanelVideos = pickPreviewStoryboardVideoRecord(videoPanel?.videos || [])
    const fromVideos = String(fromPanelVideos?.url || '').trim()
    if (fromVideos) return fromVideos

    const original = String(videoPanel?.finalVideoUrl || '').trim()
    if (original) return original

    return getPanelStoryboardVideoUrl(videoPanel)
}

export function resolvePreviewSubtitleText(
    dub:
        | {
              subtitleText?: string | null
          }
        | null
        | undefined
): string {
    return String(dub?.subtitleText || '').trim()
}
