import {translate as translateGlobal} from '@/locales'
import {userStoryboardUpload} from '@/utils/business-api'
import {uploadVideoToOssWithToast} from '@/utils/oss-upload'
import type {ReferenceMediaItem} from '@/utils/reference-media-item'
import {readVideoDurationSeconds} from '@/utils/video-duration'
import {MEDIA_SOURCE} from '@/utils/steps/media-source'

export interface ReferenceVideoImportContext {
    projectId: number
    episodeId: number
    storyboardId: number
}

type LibraryVideoItem = {
    id?: string | number
    name?: string
    title?: string
    url?: string
    thumbnail?: string
    type?: string
    raw?: {
        id?: string | number
        projectId?: string | number
        assetType?: string
    }
}

function assertContext(context: ReferenceVideoImportContext) {
    if (!Number.isFinite(context.projectId) || context.projectId <= 0) {
        throw new Error(translateGlobal('components.steps.select.asset.image.reference.video.import.91f8ef74'))
    }
    if (!Number.isFinite(context.storyboardId) || context.storyboardId <= 0) {
        throw new Error(translateGlobal('components.steps.select.asset.image.reference.video.import.ffa8b656'))
    }
}

function videoName(item: LibraryVideoItem, index = 0): string {
    return (
        String(item.name || item.title || '').trim() ||
        translateGlobal('components.steps.select.asset.image.reference.video.import.0167b776', {p0: index + 1})
    )
}

function toReferenceVideoItem(opts: {
    recordId: number
    url: string
    name: string
    durationSeconds?: number
    source: string
}): ReferenceMediaItem {
    return {
        kind: 'video',
        id: `reference-video-${opts.recordId}`,
        referenceVideoRecordId: opts.recordId,
        name: opts.name,
        title: opts.name,
        url: opts.url,
        thumbnail: opts.url,
        durationSeconds: opts.durationSeconds,
        source: opts.source
    }
}

async function registerReferenceVideo(
    item: LibraryVideoItem,
    context: ReferenceVideoImportContext,
    source: string
): Promise<ReferenceMediaItem> {
    assertContext(context)
    const url = String(item.url || item.thumbnail || '').trim()
    if (!url) throw new Error(translateGlobal('components.steps.select.asset.image.reference.video.import.9ea1f697'))
    const durationSeconds = await readVideoDurationSeconds(url)
    const record = await userStoryboardUpload({
        projectId: context.projectId,
        episodeId: Math.max(0, Number(context.episodeId) || 0),
        storyboardId: context.storyboardId,
        imageUrl: url,
        mediaType: 'video',
        videoDuration: durationSeconds
    })
    const recordId = Number(record?.id)
    if (!Number.isFinite(recordId) || recordId <= 0) {
        throw new Error(translateGlobal('components.steps.select.asset.image.reference.video.import.9e3d6d5e'))
    }
    return toReferenceVideoItem({
        recordId,
        url,
        name: videoName(item),
        durationSeconds,
        source
    })
}

export async function importLocalReferenceVideos(
    files: File[],
    context: ReferenceVideoImportContext
): Promise<ReferenceMediaItem[]> {
    assertContext(context)
    const result: ReferenceMediaItem[] = []
    for (let index = 0; index < files.length; index += 1) {
        const file = files[index]!
        if (!file.type.startsWith('video/')) continue
        const durationSeconds = await readVideoDurationSeconds(file)
        const url = await uploadVideoToOssWithToast(file)
        if (!url) continue
        const record = await userStoryboardUpload({
            projectId: context.projectId,
            episodeId: Math.max(0, Number(context.episodeId) || 0),
            storyboardId: context.storyboardId,
            imageUrl: url,
            mediaType: 'video',
            videoDuration: durationSeconds
        })
        const recordId = Number(record?.id)
        if (!Number.isFinite(recordId) || recordId <= 0) {
            throw new Error(
                translateGlobal('components.steps.select.asset.image.reference.video.import.6c7815b5', {
                    p0: file.name ?? ''
                })
            )
        }
        result.push(
            toReferenceVideoItem({
                recordId,
                url,
                name:
                    file.name.replace(/\.[^/.]+$/, '') ||
                    translateGlobal('components.steps.select.asset.image.reference.video.import.0167b776', {
                        p0: index + 1
                    }),
                durationSeconds,
                source: MEDIA_SOURCE.UPLOAD
            })
        )
    }
    return result
}

export async function importLibraryReferenceVideos(
    items: LibraryVideoItem[],
    context: ReferenceVideoImportContext
): Promise<ReferenceMediaItem[]> {
    assertContext(context)
    const result: ReferenceMediaItem[] = []
    for (let index = 0; index < items.length; index += 1) {
        const item = items[index]!
        const rawType = String(item.raw?.assetType || '').trim()
        const rawProjectId = Number(item.raw?.projectId)
        const recordId = Number(item.raw?.id ?? item.id)
        const url = String(item.url || item.thumbnail || '').trim()
        if (
            (rawType === 'storyboard_video' || rawType === 'storyboard-video') &&
            rawProjectId === context.projectId &&
            Number.isFinite(recordId) &&
            recordId > 0 &&
            url
        ) {
            result.push(
                toReferenceVideoItem({
                    recordId,
                    url,
                    name: videoName(item, index),
                    source: MEDIA_SOURCE.ASSET_LIBRARY
                })
            )
            continue
        }
        result.push(await registerReferenceVideo(item, context, MEDIA_SOURCE.ASSET_LIBRARY))
    }
    return result
}
