import type {
    ApiEnvelope,
    ReferenceAudioDeleteRequest,
    ReferenceAudioUploadRequest,
    ReferenceAudioVO,
    StoryboardAudioBatchAcceptVO,
    StoryboardAudioBatchRequest,
    StoryboardAudioTaskVO,
    StoryboardDubbingTaskVO,
    StoryboardGenerateAudioRequest,
    StoryboardGenerateDubbingRequest,
    StoryboardLipSyncAcceptVO,
    StoryboardLipSyncBatchAcceptVO,
    StoryboardLipSyncBatchRequest,
    StoryboardLipSyncRequest,
    VoicePreviewRequest,
    VoicePreviewResult,
    VoiceTagBundleData
} from '@/types/business-api'
import {request} from '@/utils/api'
import {type ListBurstSlot, runListDedupe, unwrap} from '@/utils/business/shared'

export async function userReferenceAudioUpload(
    body: ReferenceAudioUploadRequest
): Promise<ReferenceAudioVO> {
    const res = await request.post<ApiEnvelope<ReferenceAudioVO>>(
        '/api/user/reference-audio/upload',
        body
    )
    return unwrap(res) as ReferenceAudioVO
}

export async function userReferenceAudioUploadFile(
    file: File, projectId: number, episodeId?: number
): Promise<ReferenceAudioVO> {
    const body = new FormData()
    body.append('file', file)
    body.append('projectId', String(projectId))
    if (episodeId && episodeId > 0) body.append('episodeId', String(episodeId))
    const res = await request.post<ApiEnvelope<ReferenceAudioVO>>(
        '/api/user/reference-audio/upload-file',
        body,
        {timeout: 180_000, headers: {'Content-Type': false} as unknown as Record<string, string>}
    )
    return unwrap(res)
}

export async function userReferenceAudioDelete(body: ReferenceAudioDeleteRequest): Promise<void> {
    await request.post<ApiEnvelope<unknown>>('/api/user/reference-audio/delete', body)
}

export async function userStoryboardGenerateAudio(
    body: StoryboardGenerateAudioRequest
): Promise<StoryboardAudioTaskVO> {
    const res = await request.post<ApiEnvelope<StoryboardAudioTaskVO>>(
        '/api/user/storyboard/generate/audio',
        body
    )
    return unwrap(res)
}

export async function userStoryboardAudioTask(taskId: number): Promise<StoryboardAudioTaskVO> {
    const res = await request.get<ApiEnvelope<StoryboardAudioTaskVO>>(`/api/user/storyboard/audio/${taskId}`)
    return unwrap(res)
}

export async function userStoryboardLipSync(
    body: StoryboardLipSyncRequest
): Promise<StoryboardLipSyncAcceptVO> {
    const res = await request.post<ApiEnvelope<StoryboardLipSyncAcceptVO>>(
        '/api/user/storyboard/lipSync',
        body
    )
    return unwrap(res)
}

export async function userStoryboardLipSyncBatch(
    body: StoryboardLipSyncBatchRequest
): Promise<StoryboardLipSyncBatchAcceptVO> {
    const res = await request.post<ApiEnvelope<StoryboardLipSyncBatchAcceptVO>>(
        '/api/user/storyboard/lipSync/batch',
        body
    )
    return unwrap(res)
}

export async function userStoryboardGenerateAudioBatch(
    body: StoryboardAudioBatchRequest
): Promise<StoryboardAudioBatchAcceptVO> {
    const res = await request.post<ApiEnvelope<StoryboardAudioBatchAcceptVO>>(
        '/api/user/storyboard/generate/audio/batch',
        body
    )
    return unwrap(res)
}

export async function userStoryboardGenerateDubbing(
    body: StoryboardGenerateDubbingRequest
): Promise<StoryboardDubbingTaskVO> {
    const res = await request.post<ApiEnvelope<StoryboardDubbingTaskVO>>(
        '/api/user/storyboard/generate/dubbing',
        body
    )
    return unwrap(res)
}

export async function userStoryboardDubbingTask(taskId: number): Promise<StoryboardDubbingTaskVO> {
    const res = await request.get<ApiEnvelope<StoryboardDubbingTaskVO>>(
        `/api/user/storyboard/dubbing/${taskId}`
    )
    return unwrap(res)
}

export async function userVoicePreview(body: VoicePreviewRequest): Promise<VoicePreviewResult> {
    const res = await request.post<ApiEnvelope<VoicePreviewResult>>('/api/user/voice/preview', body)
    return unwrap(res)
}

const voiceLibraryTagsInflight = new Map<string, Promise<VoiceTagBundleData>>()
const voiceLibraryTagsBurst: ListBurstSlot<VoiceTagBundleData> = {current: null}

export async function userVoiceLibraryTags(): Promise<VoiceTagBundleData> {
    return runListDedupe(
        'voice-library-tags',
        voiceLibraryTagsInflight,
        voiceLibraryTagsBurst,
        async () => {
            const res = await request.post<ApiEnvelope<VoiceTagBundleData>>(
                '/api/user/voice-library/tags',
                {}
            )
            return unwrap(res)
        },
        30_000
    )
}

export async function userVoiceLibraryList(body: {
    pageNum?: number
    pageSize?: number
    language?: string
    gender?: string
    ageRange?: string
    voiceName?: string
    characterType?: string
    voiceStyle?: string
    toneTag?: string
    emotionTag?: string
} = {}): Promise<{ data: any[]; total: number }> {
    const res = await request.post<{ code: number; msg: string; data: any[]; total: number }>(
        '/api/user/voice-library/list',
        body
    )
    return {data: Array.isArray(res.data) ? res.data : [], total: Number(res.total) || 0}
}
