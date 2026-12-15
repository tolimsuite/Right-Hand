import type {
    ApiEnvelope,
    StoryboardAudioReferenceItem,
    StoryboardImagePromptReferenceItem,
    StoryboardImagePromptResolveData,
    StoryboardImagePromptResolveRequest,
    StoryboardRecordDeleteRequest,
    StoryboardRecordListByStoryboardRequest,
    StoryboardRecordRow,
    StoryboardSaveVideoPromptRequest,
    StoryboardSetFinalImageBatchData,
    StoryboardSetFinalImageRequest,
    StoryboardSetFinalRequest,
    StoryboardSetFinalVideoRequest,
    StoryboardUnSetFinalAudioRequest,
    StoryboardUnSetFinalImageRequest,
    StoryboardUnSetFinalVideoRequest,
    StoryboardUploadData,
    StoryboardUploadImageData,
    StoryboardUploadImageRequest,
    StoryboardUploadRequest,
    StoryboardUploadVideoData,
    StoryboardUploadVideoRequest,
    UserStoryboardCreateData,
    UserStoryboardCreateRequest,
    UserStoryboardDeleteRequest,
    UserStoryboardDetailRequest,
    UserStoryboardListRequest,
    UserStoryboardListRow,
    UserStoryboardSortRequest,
    UserStoryboardUpdateRequest
} from '@/types/business-api'
import {request} from '@/utils/api'
import {type ListBurstSlot, runListDedupe, stableRequestKey, unwrap} from '@/utils/business/shared'

const storyboardListInflight = new Map<string, Promise<UserStoryboardListRow[]>>()
const storyboardListBurst: ListBurstSlot<UserStoryboardListRow[]> = {current: null}
type StoryboardListRead = Promise<UserStoryboardListRow[]>
const storyboardListReads = new WeakMap<StoryboardListRead, {
    result: StoryboardListRead
    replaceWith: (replacement: StoryboardListRead) => void
}>()

export function invalidateStoryboardListCache(): void {
    storyboardListInflight.clear()
    storyboardListBurst.current = null
}

const imagePromptResolveInflight = new Map<string, Promise<StoryboardImagePromptResolveData>>()
const imagePromptResolveBurst: ListBurstSlot<StoryboardImagePromptResolveData> = {current: null}

function observeStoryboardListRead(read: StoryboardListRead) {
    const existing = storyboardListReads.get(read)
    if (existing) return existing

    let replacement: StoryboardListRead | undefined
    let resolveReplacement!: (next: StoryboardListRead) => void
    const redirected = new Promise<UserStoryboardListRow[]>(resolve => {
        resolveReplacement = resolve
    })
    const observer = {
        result: Promise.race([read, redirected]).then(
            rows => replacement ?? rows,
            error => {
                if (replacement) return replacement
                throw error
            }
        ),
        replaceWith: (next: StoryboardListRead) => {
            replacement = next
            resolveReplacement(next)
        }
    }
    storyboardListReads.set(read, observer)
    return observer
}

export async function userStoryboardList(
    body: UserStoryboardListRequest,
    options?: { refresh?: boolean }
): Promise<UserStoryboardListRow[]> {
    const key = stableRequestKey(body)
    let previousRead: StoryboardListRead | undefined
    if (options?.refresh) {
        previousRead = storyboardListInflight.get(key)
        storyboardListInflight.delete(key)
        storyboardListBurst.entries?.delete(key)
        if (storyboardListBurst.current?.key === key) storyboardListBurst.current = null
    }
    const read = runListDedupe(key, storyboardListInflight, storyboardListBurst, async () => {
        const res = await request.post<ApiEnvelope<UserStoryboardListRow[]>>(
            '/api/user/storyboard/list',
            body
        )
        const data = unwrap(res)
        return Array.isArray(data) ? data : []
    })
    const {result} = observeStoryboardListRead(read)
    if (previousRead) observeStoryboardListRead(previousRead).replaceWith(result)
    return result
}

export async function userStoryboardDetail(body: UserStoryboardDetailRequest): Promise<UserStoryboardListRow> {
    const res = await request.post<ApiEnvelope<UserStoryboardListRow>>('/api/user/storyboard/detail', body)
    return unwrap(res)
}

export async function userStoryboardCreate(body: UserStoryboardCreateRequest): Promise<UserStoryboardCreateData> {
    const res = await request.post<ApiEnvelope<UserStoryboardCreateData>>('/api/user/storyboard/create', body)
    const data = unwrap(res)
    invalidateStoryboardListCache()
    return data
}

export async function userStoryboardDelete(body: UserStoryboardDeleteRequest): Promise<number> {
    const res = await request.post<ApiEnvelope<number>>('/api/user/storyboard/delete', body)
    const data = unwrap(res)
    invalidateStoryboardListCache()
    return data
}

export async function userStoryboardUpdate(body: UserStoryboardUpdateRequest): Promise<void> {
    await request.post<ApiEnvelope<unknown>>('/api/user/storyboard/update', body)
    invalidateStoryboardListCache()
}

export async function userStoryboardSave(body: UserStoryboardUpdateRequest): Promise<void> {
    return userStoryboardUpdate(body)
}

export async function userStoryboardSort(body: UserStoryboardSortRequest): Promise<void> {
    await request.post<ApiEnvelope<unknown>>('/api/user/storyboard/sort', body)
    invalidateStoryboardListCache()
}

export async function userStoryboardSaveVideoPrompt(body: StoryboardSaveVideoPromptRequest): Promise<void> {
    await request.post<ApiEnvelope<unknown>>('/api/user/storyboard/save/video-prompt', body)
}

export async function userStoryboardSetFinal(body: StoryboardSetFinalRequest): Promise<void> {
    await request.post<ApiEnvelope<unknown>>('/api/user/storyboard/setFinal', body)
}

export async function userStoryboardImagePromptResolve(
    body: StoryboardImagePromptResolveRequest
): Promise<StoryboardImagePromptResolveData> {
    const key = stableRequestKey(body)
    return runListDedupe(key, imagePromptResolveInflight, imagePromptResolveBurst, async () => {
        const res = await request.post<ApiEnvelope<StoryboardImagePromptResolveData>>(
            '/api/user/storyboard/image-prompt/resolve',
            body
        )
        const data = unwrap(res)
        const references: StoryboardImagePromptReferenceItem[] = Array.isArray(data?.references)
            ? data.references
            : []
        const referenceImageIds = Array.isArray(data?.referenceImageIds)
            ? data.referenceImageIds
            : references
                .map((r) => Number(r?.imageId))
                .filter((id) => Number.isFinite(id) && id > 0)
        const referenceImageUrls = Array.isArray(data?.referenceImageUrls)
            ? data.referenceImageUrls
            : references.map((r) => String(r?.url || '').trim()).filter(Boolean)
        const audioReferences: StoryboardAudioReferenceItem[] = Array.isArray(data?.audioReferences)
            ? data.audioReferences
            : []
        return {
            referenceImageIds,
            referenceImageUrls,
            unresolvedNames: Array.isArray(data?.unresolvedNames) ? data.unresolvedNames : [],
            references,
            referenceAudioUrls: Array.isArray(data?.referenceAudioUrls) ? data.referenceAudioUrls : [],
            audioReferences,
            unresolvedAudioNames: Array.isArray(data?.unresolvedAudioNames) ? data.unresolvedAudioNames : [],
            unresolvedAudioRecordIds: Array.isArray(data?.unresolvedAudioRecordIds)
                ? data.unresolvedAudioRecordIds
                : [],
            unresolvedReferenceAudioIds: Array.isArray(data?.unresolvedReferenceAudioIds)
                ? data.unresolvedReferenceAudioIds
                : []
        }
    })
}

export async function userStoryboardRecordListByStoryboard(
    body: StoryboardRecordListByStoryboardRequest
): Promise<StoryboardRecordRow[]> {
    const res = await request.post<ApiEnvelope<StoryboardRecordRow[]>>(
        '/api/user/storyboard/record/list-by-storyboard',
        body
    )
    const data = unwrap(res)
    return Array.isArray(data) ? data : []
}

export async function userStoryboardRecordDelete(body: StoryboardRecordDeleteRequest): Promise<void> {
    await request.post<ApiEnvelope<unknown>>('/api/user/storyboard/record/delete', body)
}

export async function userStoryboardSetFinalImage(
    body: StoryboardSetFinalImageRequest
): Promise<StoryboardSetFinalImageBatchData | null> {
    const res = await request.post<ApiEnvelope<StoryboardSetFinalImageBatchData>>(
        '/api/user/storyboard/setFinalImage',
        body
    )
    return unwrap(res) ?? null
}

export async function userStoryboardUnSetFinalImage(
    body: StoryboardUnSetFinalImageRequest
): Promise<StoryboardSetFinalImageBatchData | null> {
    const res = await request.post<ApiEnvelope<StoryboardSetFinalImageBatchData>>(
        '/api/user/storyboard/unSetFinalImage',
        body
    )
    return unwrap(res) ?? null
}

export async function userStoryboardSetFinalVideo(
    body: StoryboardSetFinalVideoRequest
): Promise<StoryboardSetFinalImageBatchData | null> {
    const res = await request.post<ApiEnvelope<StoryboardSetFinalImageBatchData>>(
        '/api/user/storyboard/setFinalVideo',
        body
    )
    return unwrap(res) ?? null
}

export async function userStoryboardUnSetFinalVideo(
    body: StoryboardUnSetFinalVideoRequest
): Promise<StoryboardSetFinalImageBatchData | null> {
    const res = await request.post<ApiEnvelope<StoryboardSetFinalImageBatchData>>(
        '/api/user/storyboard/unSetFinalVideo',
        body
    )
    return unwrap(res) ?? null
}

export async function userStoryboardUnSetFinalAudio(body: StoryboardUnSetFinalAudioRequest): Promise<void> {
    await request.post<ApiEnvelope<unknown>>('/api/user/storyboard/unSetFinalAudio', body)
}

export async function userStoryboardUpload(
    body: StoryboardUploadRequest
): Promise<StoryboardUploadData> {
    const res = await request.post<ApiEnvelope<StoryboardUploadData>>(
        '/api/user/storyboard/upload',
        body
    )
    return unwrap(res)
}

export async function userStoryboardUploadImage(
    body: StoryboardUploadImageRequest
): Promise<StoryboardUploadImageData> {
    return userStoryboardUpload({
        projectId: body.projectId,
        episodeId: body.episodeId,
        storyboardId: body.storyboardId,
        imageUrl: body.imageUrl,
        mediaType: 'image'
    })
}

export async function userStoryboardUploadVideo(
    body: StoryboardUploadVideoRequest
): Promise<StoryboardUploadVideoData> {
    return userStoryboardUpload({
        projectId: body.projectId,
        episodeId: body.episodeId,
        storyboardId: body.storyboardId,
        imageUrl: String(body.imageUrl || body.videoUrl || ''),
        mediaType: 'video',
        ...(body.videoDuration != null ? {videoDuration: body.videoDuration} : {})
    })
}
