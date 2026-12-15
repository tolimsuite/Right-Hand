import type {
    ApiEnvelope,
    LayerMergeData,
    LayerMergeRequest,
    LayerSplitData,
    LayerSplitRequest,
    StoryboardGenerateGridVideoWithPromptData,
    StoryboardGenerateGridVideoWithPromptRequest,
    StoryboardGenerateImageData,
    StoryboardGenerateImagePromptData,
    StoryboardGenerateImagePromptRequest,
    StoryboardGenerateImagePromptResumeData,
    StoryboardGenerateImagePromptResumeRequest,
    StoryboardGenerateImageRequest,
    StoryboardGenerateImageResumeRequest,
    StoryboardGenerateImageWithPromptData,
    StoryboardGenerateImageWithPromptRequest,
    StoryboardGenerateMediaData,
    StoryboardGenerateMediaRequest,
    StoryboardGenerateScriptData,
    StoryboardGenerateScriptRequest,
    StoryboardGenerateScriptResumeData,
    StoryboardGenerateScriptResumeRequest,
    StoryboardGenerateVideoPromptData,
    StoryboardGenerateVideoPromptGridData,
    StoryboardGenerateVideoPromptGridRequest,
    StoryboardGenerateVideoPromptImageData,
    StoryboardGenerateVideoPromptImageRequest,
    StoryboardGenerateVideoPromptRequest,
    StoryboardGenerateVideoPromptResumeData,
    StoryboardGenerateVideoPromptResumeRequest,
    StoryboardGenerateVideoWithPromptData,
    StoryboardGenerateVideoWithPromptRequest,
    StoryboardVideoEdgeGenerateData,
    StoryboardVideoEdgeGenerateRequest,
    StoryboardVideoGenerateData,
    StoryboardVideoGenerateRequest,
    StoryboardVideoGridGenerateData,
    StoryboardVideoGridGenerateRequest,
    StoryboardVideoImageGenerateData,
    StoryboardVideoImageGenerateRequest,
    StoryboardVideoResumeRequest,
    TouchEditGenerateData,
    TouchEditGenerateRequest,
    TouchEditPointDetectData,
    TouchEditPointDetectRequest,
    UserStoryboardGenerateEditImageData,
    UserStoryboardGenerateEditImageRequest,
    UserStoryboardGenerateMultiViewGridImageData,
    UserStoryboardGenerateMultiViewGridImageRequest,
    UserStoryboardGenerateUpscaleData,
    UserStoryboardGenerateUpscaleRequest,
    UserTaskResumeData,
    VideoAudioOperationData,
    VideoAudioOperationRequest,
    VideoOperationData,
    VideoOperationRequest
} from '@/types/business-api'
import {request} from '@/utils/api'
import {unwrap} from '@/utils/business/shared'
import {userTaskResume} from '@/utils/business/task'

export async function userVideoOperation(
    body: VideoOperationRequest
): Promise<VideoOperationData> {
    const res = await request.post<ApiEnvelope<VideoOperationData>>(
        '/api/user/studio/video/operation',
        body
    )
    return unwrap(res)
}

export async function userVideoAudioOperation(
    body: VideoAudioOperationRequest
): Promise<VideoAudioOperationData> {
    const res = await request.post<ApiEnvelope<VideoAudioOperationData>>(
        '/api/user/studio/video/audio-operation',
        body
    )
    return unwrap(res)
}

export async function userStoryboardGenerateMultiViewGridImage(
    body: UserStoryboardGenerateMultiViewGridImageRequest
): Promise<UserStoryboardGenerateMultiViewGridImageData> {
    const res = await request.post<ApiEnvelope<UserStoryboardGenerateMultiViewGridImageData>>(
        '/api/user/storyboard/generate/multi-view-grid-image',
        body
    )
    return unwrap(res)
}

export async function userTouchEditPointDetect(
    body: TouchEditPointDetectRequest
): Promise<TouchEditPointDetectData> {
    const res = await request.post<ApiEnvelope<TouchEditPointDetectData>>('/api/user/media/touch/edit/point', body)
    return unwrap(res)
}

export async function userTouchEditGenerate(
    body: TouchEditGenerateRequest
): Promise<TouchEditGenerateData> {
    const res = await request.post<ApiEnvelope<TouchEditGenerateData>>(
        '/api/user/media/touch/edit/generate',
        body
    )
    return unwrap(res)
}

export async function userLayerSplit(body: LayerSplitRequest): Promise<LayerSplitData> {
    const res = await request.post<ApiEnvelope<LayerSplitData>>('/api/user/media/layer/split', body)
    return unwrap(res)
}

export async function userLayerMerge(body: LayerMergeRequest): Promise<LayerMergeData> {
    const res = await request.post<ApiEnvelope<LayerMergeData>>('/api/user/media/layer/merge', body)
    return unwrap(res)
}

export async function userStoryboardGenerateScript(
    body: StoryboardGenerateScriptRequest
): Promise<StoryboardGenerateScriptData> {
    const res = await request.post<ApiEnvelope<StoryboardGenerateScriptData>>(
        '/api/user/storyboard/generate/script',
        body
    )
    return unwrap(res)
}

export async function userStoryboardGenerateScriptResume(
    body: StoryboardGenerateScriptResumeRequest
): Promise<StoryboardGenerateScriptResumeData> {
    return userTaskResume(body)
}

export async function userStoryboardGenerateImagePrompt(
    body: StoryboardGenerateImagePromptRequest
): Promise<StoryboardGenerateImagePromptData> {
    const res = await request.post<ApiEnvelope<StoryboardGenerateImagePromptData>>(
        '/api/user/storyboard/generate/image-prompt',
        body
    )
    return unwrap(res)
}

export async function userStoryboardGenerateImagePromptResume(
    body: StoryboardGenerateImagePromptResumeRequest
): Promise<StoryboardGenerateImagePromptResumeData> {
    return userTaskResume(body)
}

export async function userStoryboardGenerateImageWithPrompt(
    body: StoryboardGenerateImageWithPromptRequest
): Promise<StoryboardGenerateImageWithPromptData> {
    const res = await request.post<ApiEnvelope<StoryboardGenerateImageWithPromptData>>(
        '/api/user/storyboard/generate/image-with-prompt',
        body
    )
    return unwrap(res)
}

export async function userStoryboardGenerateVideoPrompt(
    body: StoryboardGenerateVideoPromptRequest
): Promise<StoryboardGenerateVideoPromptData> {
    const res = await request.post<ApiEnvelope<StoryboardGenerateVideoPromptData>>(
        '/api/user/storyboard/generate/video-prompt',
        body
    )
    return unwrap(res)
}

export async function userStoryboardGenerateVideoPromptImage(
    body: StoryboardGenerateVideoPromptImageRequest
): Promise<StoryboardGenerateVideoPromptImageData> {
    const res = await request.post<ApiEnvelope<StoryboardGenerateVideoPromptImageData>>(
        '/api/user/storyboard/generate/video-prompt-image',
        body
    )
    return unwrap(res)
}

export async function userStoryboardGenerateVideoPromptGrid(
    body: StoryboardGenerateVideoPromptGridRequest
): Promise<StoryboardGenerateVideoPromptGridData> {
    const res = await request.post<ApiEnvelope<StoryboardGenerateVideoPromptGridData>>(
        '/api/user/storyboard/generate/video-prompt-grid',
        body
    )
    return unwrap(res)
}

export async function userStoryboardGenerateVideoPromptResume(
    body: StoryboardGenerateVideoPromptResumeRequest
): Promise<StoryboardGenerateVideoPromptResumeData> {
    return userTaskResume(body)
}

export async function userStoryboardGenerateVideoWithPrompt(
    body: StoryboardGenerateVideoWithPromptRequest
): Promise<StoryboardGenerateVideoWithPromptData> {
    const res = await request.post<ApiEnvelope<StoryboardGenerateVideoWithPromptData>>(
        '/api/user/storyboard/generate/video-with-prompt',
        body
    )
    return unwrap(res)
}

export async function userStoryboardGenerateGridVideoWithPrompt(
    body: StoryboardGenerateGridVideoWithPromptRequest
): Promise<StoryboardGenerateGridVideoWithPromptData> {
    const res = await request.post<ApiEnvelope<StoryboardGenerateGridVideoWithPromptData>>(
        '/api/user/storyboard/generate/grid-video-with-prompt',
        body
    )
    return unwrap(res)
}

export async function userStoryboardGenerateMedia(
    body: StoryboardGenerateMediaRequest
): Promise<StoryboardGenerateMediaData> {
    const res = await request.post<ApiEnvelope<StoryboardGenerateMediaData>>(
        '/api/user/storyboard/generate/media',
        body
    )
    return unwrap(res)
}

export async function userStoryboardGenerateVideo(
    body: StoryboardVideoGenerateRequest
): Promise<StoryboardVideoGenerateData> {
    const res = await request.post<ApiEnvelope<StoryboardVideoGenerateData>>(
        '/api/user/storyboard/generate/video',
        body
    )
    return unwrap(res)
}

export async function userStoryboardGenerateVideoImage(
    body: StoryboardVideoImageGenerateRequest
): Promise<StoryboardVideoImageGenerateData> {
    const res = await request.post<ApiEnvelope<StoryboardVideoImageGenerateData>>(
        '/api/user/storyboard/generate/video/image',
        body
    )
    return unwrap(res)
}

export async function userStoryboardGenerateVideoEdge(
    body: StoryboardVideoEdgeGenerateRequest
): Promise<StoryboardVideoEdgeGenerateData> {
    const res = await request.post<ApiEnvelope<StoryboardVideoEdgeGenerateData>>(
        '/api/user/storyboard/generate/video/edge',
        body
    )
    return unwrap(res)
}

export async function userStoryboardGenerateVideoGrid(
    body: StoryboardVideoGridGenerateRequest
): Promise<StoryboardVideoGridGenerateData> {
    const res = await request.post<ApiEnvelope<StoryboardVideoGridGenerateData>>(
        '/api/user/storyboard/generate/video/grid',
        body
    )
    return unwrap(res)
}

export async function userStoryboardGenerateVideoResume(
    body: StoryboardVideoResumeRequest
): Promise<StoryboardVideoGenerateData> {
    return userTaskResume(body) as Promise<StoryboardVideoGenerateData>
}

export async function userStoryboardGenerateImageResume(
    body: StoryboardGenerateImageResumeRequest
): Promise<UserTaskResumeData> {
    return userTaskResume(body)
}

export async function userStoryboardGenerateImage(
    body: StoryboardGenerateImageRequest
): Promise<StoryboardGenerateImageData> {
    const res = await request.post<ApiEnvelope<StoryboardGenerateImageData>>(
        '/api/user/storyboard/generate/image',
        body
    )
    return unwrap(res)
}

export async function userStoryboardGenerateEditImage(
    body: UserStoryboardGenerateEditImageRequest
): Promise<UserStoryboardGenerateEditImageData> {
    const res = await request.post<ApiEnvelope<UserStoryboardGenerateEditImageData>>(
        '/api/user/storyboard/generate/edit-image',
        body
    )
    return unwrap(res)
}

export async function userStoryboardGenerateUpscale(
    body: UserStoryboardGenerateUpscaleRequest
): Promise<UserStoryboardGenerateUpscaleData> {
    const res = await request.post<ApiEnvelope<UserStoryboardGenerateUpscaleData>>(
        '/api/user/storyboard/generate/upscale',
        body
    )
    return unwrap(res)
}
