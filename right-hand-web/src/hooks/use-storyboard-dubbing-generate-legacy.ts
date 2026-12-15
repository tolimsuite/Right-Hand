import {translate as translateGlobal} from '@/locales'
import {
    fetchComposeDubbingResultOnce,
    followStoryboardDubbingComposeJob,
    runStoryboardDubbingGenerateTask,
    type StoryboardDubbingGenerateParams,
    type StoryboardDubbingGenerateProgress,
    type StoryboardDubbingGenerateResult
} from '@/hooks/use-storyboard-dubbing-generate'

export async function requestStoryboardDubbingGenerate(
    params: StoryboardDubbingGenerateParams
): Promise<{ videoUrl: string }> {
    const result = await runStoryboardDubbingGenerateTask({params})
    if (result.ok === false) throw new Error(result.errorMessage)
    return {videoUrl: result.videoUrl}
}

export async function followStoryboardDubbingGenerateTask(payload: {
    taskId: number
    sourceVideoUrl: string
    lipSync?: boolean
    storyboardId?: number
    onProgress?: (p: StoryboardDubbingGenerateProgress) => void
}): Promise<StoryboardDubbingGenerateResult> {
    return followStoryboardDubbingComposeJob({
        composeBatchId: '',
        audioRecordId: payload.taskId,
        lipSync: payload.lipSync ?? true,
        sourceVideoUrl: payload.sourceVideoUrl,
        storyboardId: payload.storyboardId,
        onProgress: payload.onProgress
    })
}

export async function pollComposeVoiceoverResult(payload: {
    audioRecordId: number
    lipSync: boolean
    sourceVideoUrl: string
    onProgress?: (p: StoryboardDubbingGenerateProgress) => void
}): Promise<string> {
    payload.onProgress?.({
        audioRecordId: payload.audioRecordId,
        message: translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.legacy.965e7a1b'),
        stepTitle: translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.legacy.965e7a1b')
    })
    return fetchComposeDubbingResultOnce(payload)
}
