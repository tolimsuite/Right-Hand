import {translate as translateGlobal} from '@/locales'
import {getStep4PlusMockGen} from '@/hooks/use-step4-plus-mock-gen'
import {followStoryboardLipSyncSseJob} from '@/hooks/use-storyboard-lip-sync-task'
import {TASK_SSE_TIMEOUT_MS} from '@/hooks/use-task-sse-follow'
import {getRouteLikeSnapshot} from '@/hooks/use-route-like'
import {
    userAssetCenterDetail,
    userComposeStatus,
    userComposeVoiceover,
    userStoryboardLipSync
} from '@/utils/business-api'
import {openRechargeModalFromInsufficientBalance} from '@/utils/api'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {htmlToPlainPreserveLineBreaks} from '@/utils/html-plain'
import {useCreationStore} from '@/stores/canvas/creation'
import type {ComposeStatusResult, StoryboardLipSyncRequest, VoiceoverParam} from '@/types/business-api'
import {
    normalizeComposeStatus,
    resolveComposeProgressMessage,
    resolveDubbingDetailStatus,
    resolveDubbingOutputUrl
} from './storyboard-dubbing-compose-status'

export interface StoryboardDubbingGenerateParams {
    storyboardId?: number
    referenceAudioId?: number
    dialogue: string
    voiceName: string
    voiceLibraryId?: number
    voiceModelId?: number
    timbreCode?: string
    emotionCode?: string
    emotion: string
    lipSync: boolean
    sourceVideoUrl: string
    projectId?: number
    episodeId?: number
}

export type StoryboardDubbingGenerateProgress = {
    message?: string
    percent?: number
    stepTitle?: string
    composeBatchId?: string
    audioRecordId?: number
    composeStatus?: string
    videoUrl?: string
    taskId?: number
    audioUrl?: string
    durationMs?: number
}

export type StoryboardDubbingGenerateResult =
    | {
          ok: true
          composeBatchId: string
          audioRecordId: number
          videoUrl: string
          taskId?: number
          lipSyncVideoRecordId?: number
      }
    | {ok: false; errorMessage: string; deferred?: boolean}

export type StoryboardDubbingComposeJob = {
    composeBatchId: string
    audioRecordId: number
    lipSync: boolean
    sourceVideoUrl: string
    taskId?: number
}

const COMPOSE_STATUS_POLL_INTERVAL_MS = 10_000

function resolveDubbingMockDelayMs(): number {
    const env = process.env.NEXT_PUBLIC_MOCK_STEP4_PLUS_GEN
    if (env === '0' || env === 'false') {
        return 8000 + Math.floor(Math.random() * 4200)
    }
    if (env === '1' || env === 'true') {
        return 900 + Math.floor(Math.random() * 500)
    }
    return process.env.NODE_ENV === 'development'
        ? 900 + Math.floor(Math.random() * 500)
        : 8000 + Math.floor(Math.random() * 4200)
}

async function mockDubbingVideo(params: StoryboardDubbingGenerateParams): Promise<string> {
    await new Promise((r) => setTimeout(r, resolveDubbingMockDelayMs()))
    return params.sourceVideoUrl
}

function sleep(ms: number): Promise<void> {
    return new Promise((resolve) => setTimeout(resolve, ms))
}

export async function fetchComposeDubbingResultOnce(payload: {
    audioRecordId: number
    lipSync: boolean
    sourceVideoUrl: string
}): Promise<string> {
    const audioRecordId = Number(payload.audioRecordId)
    if (!Number.isFinite(audioRecordId) || audioRecordId <= 0) {
        throw new Error(translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.a8678430'))
    }
    const detail = await userAssetCenterDetail({
        categoryCode: 'dubbing',
        id: audioRecordId
    })
    const status = resolveDubbingDetailStatus((detail.content as Record<string, unknown> | null | undefined) ?? null)
    if (status === 'FAILED') {
        throw new Error(translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.659acc9e'))
    }
    const url = resolveDubbingOutputUrl(detail, payload.lipSync)
    if (url) return url
    const fallback = String(payload.sourceVideoUrl || '').trim()
    if (fallback) return fallback
    throw new Error(translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.7cb80c82'))
}

async function pollComposeStatusUntilTerminal(payload: {
    composeBatchId: string
    audioRecordId: number
    onProgress?: (p: StoryboardDubbingGenerateProgress) => void
    timeoutMs?: number
}): Promise<ComposeStatusResult> {
    const composeBatchId = String(payload.composeBatchId || '').trim()
    const audioRecordId = Number(payload.audioRecordId)
    const deadline = Date.now() + (payload.timeoutMs ?? TASK_SSE_TIMEOUT_MS)

    while (Date.now() <= deadline) {
        const status = await userComposeStatus({composeBatchId})
        const st = normalizeComposeStatus(status.status)
        const message = resolveComposeProgressMessage(status)

        payload.onProgress?.({
            composeBatchId,
            audioRecordId,
            composeStatus: st,
            message,
            stepTitle: message,
            ...(st === 'SUCCEEDED' && status.videoUrl ? {videoUrl: String(status.videoUrl).trim()} : {})
        })

        if (st === 'SUCCEEDED') return status
        if (st === 'FAILED') {
            const msg = String(
                status.errorMessage ||
                    translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.659acc9e')
            )
            openRechargeModalFromInsufficientBalance(msg)
            throw new Error(msg)
        }

        if (Date.now() + COMPOSE_STATUS_POLL_INTERVAL_MS > deadline) break
        await sleep(COMPOSE_STATUS_POLL_INTERVAL_MS)
    }

    throw new Error(translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.09b1243d'))
}

function buildComposeVoiceoverParam(params: StoryboardDubbingGenerateParams, ttsText: string): VoiceoverParam {
    const voiceLibraryId = Number(params.voiceLibraryId)
    if (Number.isFinite(voiceLibraryId) && voiceLibraryId > 0) {
        return {
            voiceLibraryId,
            ttsTexts: [ttsText]
        }
    }

    const voiceModelId = Number(params.voiceModelId)
    const timbreCode = String(params.timbreCode || '').trim() || undefined
    if (Number.isFinite(voiceModelId) && voiceModelId > 0) {
        return {
            voiceModelId,
            ...(timbreCode ? {timbreCode} : {}),
            ttsTexts: [ttsText]
        }
    }

    throw new Error(translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.769d2712'))
}

export function buildLipSyncRequest(params: StoryboardDubbingGenerateParams): StoryboardLipSyncRequest {
    const storyboardId = Number(params.storyboardId)
    if (!Number.isFinite(storyboardId) || storyboardId <= 0) {
        throw new Error(translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.8a2b9d83'))
    }

    if (params.referenceAudioId) return {storyboardId, referenceAudioId: params.referenceAudioId}
    const body: StoryboardLipSyncRequest = {storyboardId}
    const voiceLibraryId = Number(params.voiceLibraryId)
    if (Number.isFinite(voiceLibraryId) && voiceLibraryId > 0) {
        body.voiceLibraryId = voiceLibraryId
    } else {
        const voiceModelId = Number(params.voiceModelId)
        const timbreCode = String(params.timbreCode || '').trim() || undefined
        if (Number.isFinite(voiceModelId) && voiceModelId > 0) {
            body.voiceModelId = voiceModelId
            if (timbreCode) body.timbreCode = timbreCode
        }
    }

    const emotionCode = String(params.emotionCode || '').trim()
    if (emotionCode && emotionCode !== 'neutral') {
        body.emotion = emotionCode
    }

    return body
}

export type SubmitStoryboardDubbingResult =
    | {mode: 'compose'; composeBatchId: string; audioRecordId: number}
    | {mode: 'lipSync'; taskId: number}
    | {mode: 'mock'}

async function submitLipSync(params: StoryboardDubbingGenerateParams): Promise<SubmitStoryboardDubbingResult> {
    const accepted = await userStoryboardLipSync(buildLipSyncRequest(params))
    const taskId = Number(accepted?.taskId)
    if (!Number.isFinite(taskId) || taskId <= 0)
        throw new Error(translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.ea958f00'))
    return {mode: 'lipSync', taskId}
}

export async function submitStoryboardDubbingGenerateTask(
    params: StoryboardDubbingGenerateParams
): Promise<SubmitStoryboardDubbingResult> {
    if (getStep4PlusMockGen().enabled) {
        return {mode: 'mock'}
    }

    const storyboardId = Number(params.storyboardId)
    if (!Number.isFinite(storyboardId) || storyboardId <= 0) {
        throw new Error(translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.8a2b9d83'))
    }

    if (params.referenceAudioId) return submitLipSync(params)

    const dialogue = htmlToPlainPreserveLineBreaks(params.dialogue).trim()
    if (!dialogue) {
        throw new Error(translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.5361a3bb'))
    }

    let projectId = params.projectId
    let episodeId = params.episodeId
    if (projectId == null || episodeId == null) {
        try {
            const store = useCreationStore.getState()
            const route = getRouteLikeSnapshot()
            const ctx = await resolveStoryScriptSaveContext(store, route)
            if (ctx) {
                projectId = projectId ?? ctx.projectId
                episodeId = episodeId ?? ctx.episodeId
            }
        } catch {}
    }

    if (params.lipSync) return submitLipSync(params)

    const voiceover = buildComposeVoiceoverParam(params, dialogue)

    const submitted = await userComposeVoiceover({
        storyboardIds: [storyboardId],
        voiceover,
        projectId,
        episodeId,
        resolution: 'FHD'
    })

    const composeBatchId = String(submitted?.composeBatchId || '').trim()
    const audioRecordId = Number(submitted?.audioRecordIds?.[0])
    if (!composeBatchId || !Number.isFinite(audioRecordId) || audioRecordId <= 0) {
        throw new Error(translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.9d47a3da'))
    }

    return {mode: 'compose', composeBatchId, audioRecordId}
}

export async function followStoryboardLipSyncOnlyJob(payload: {
    params?: StoryboardDubbingGenerateParams
    taskId: number
    audioRecordId?: number
    onProgress?: (p: StoryboardDubbingGenerateProgress) => void
}): Promise<StoryboardDubbingGenerateResult> {
    return followStoryboardLipSyncSseJob({
        taskId: payload.taskId,
        onProgress: payload.onProgress
    })
}

export async function followStoryboardDubbingComposeJob(payload: {
    composeBatchId: string
    audioRecordId: number
    lipSync: boolean
    sourceVideoUrl: string
    storyboardId?: number
    onProgress?: (p: StoryboardDubbingGenerateProgress) => void
    taskId?: number
}): Promise<StoryboardDubbingGenerateResult> {
    const composeBatchId = String(payload.composeBatchId || '').trim()
    const audioRecordId = Number(payload.audioRecordId)
    if (!composeBatchId || !Number.isFinite(audioRecordId) || audioRecordId <= 0) {
        return {
            ok: false,
            errorMessage: translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.74f37aa7')
        }
    }

    try {
        payload.onProgress?.({
            composeBatchId,
            audioRecordId,
            message: translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.7cea9aaa'),
            stepTitle: translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.7cea9aaa')
        })

        const terminal = await pollComposeStatusUntilTerminal({
            composeBatchId,
            audioRecordId,
            onProgress: payload.onProgress
        })

        const fromStatus = String(terminal.videoUrl || '').trim()
        const videoUrl =
            fromStatus ||
            (await fetchComposeDubbingResultOnce({
                audioRecordId,
                lipSync: false,
                sourceVideoUrl: payload.sourceVideoUrl
            }))

        return {ok: true, composeBatchId, audioRecordId, videoUrl}
    } catch (e: unknown) {
        const msg = String(
            (e as Error)?.message ||
                translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.659acc9e')
        )
        openRechargeModalFromInsufficientBalance(msg)
        return {ok: false, errorMessage: msg}
    }
}

export async function runStoryboardDubbingGenerateTask(opts: {
    params: StoryboardDubbingGenerateParams
    resumeComposeJob?: StoryboardDubbingComposeJob
    onProgress?: (p: StoryboardDubbingGenerateProgress) => void
    onSubmitted?: (p: {composeBatchId: string; audioRecordId: number; taskId?: number}) => void
}): Promise<StoryboardDubbingGenerateResult> {
    const {params, resumeComposeJob, onProgress, onSubmitted} = opts

    if (resumeComposeJob) {
        if (resumeComposeJob.lipSync && !resumeComposeJob.composeBatchId) {
            const taskId = Number(resumeComposeJob.taskId)
            if (!Number.isFinite(taskId) || taskId <= 0) {
                return {
                    ok: false,
                    errorMessage: translateGlobal(
                        'components.supporting.hooks.use.storyboard.dubbing.generate.eb31ec5a'
                    )
                }
            }
            return followStoryboardLipSyncOnlyJob({
                params,
                taskId,
                audioRecordId: resumeComposeJob.audioRecordId,
                onProgress
            })
        }
        return followStoryboardDubbingComposeJob({
            composeBatchId: resumeComposeJob.composeBatchId,
            audioRecordId: resumeComposeJob.audioRecordId,
            lipSync: false,
            sourceVideoUrl: resumeComposeJob.sourceVideoUrl || params.sourceVideoUrl,
            onProgress
        })
    }

    try {
        const submitted = await submitStoryboardDubbingGenerateTask(params)
        if (submitted.mode === 'mock') {
            const videoUrl = await mockDubbingVideo(params)
            return {ok: true, composeBatchId: '', audioRecordId: 0, videoUrl}
        }

        if (submitted.mode === 'lipSync') {
            onSubmitted?.({
                composeBatchId: '',
                audioRecordId: 0,
                taskId: submitted.taskId
            })
            if (typeof window !== 'undefined') {
                window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
            }
            return followStoryboardLipSyncOnlyJob({
                params,
                taskId: submitted.taskId,
                onProgress
            })
        }

        onSubmitted?.({
            composeBatchId: submitted.composeBatchId,
            audioRecordId: submitted.audioRecordId
        })

        if (typeof window !== 'undefined') {
            window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
        }

        onProgress?.({
            composeBatchId: submitted.composeBatchId,
            audioRecordId: submitted.audioRecordId,
            message: translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.7cea9aaa'),
            stepTitle: translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.7cea9aaa')
        })

        return followStoryboardDubbingComposeJob({
            composeBatchId: submitted.composeBatchId,
            audioRecordId: submitted.audioRecordId,
            lipSync: false,
            sourceVideoUrl: params.sourceVideoUrl,
            onProgress
        })
    } catch (e: unknown) {
        const err = e as {msg?: string; message?: string}
        const msg = String(
            err?.msg ||
                err?.message ||
                translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.60b48ec2')
        )
        openRechargeModalFromInsufficientBalance(msg)
        return {ok: false, errorMessage: msg}
    }
}

export async function requestStoryboardDubbingGenerate(
    params: StoryboardDubbingGenerateParams
): Promise<{videoUrl: string}> {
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
        message: translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.965e7a1b'),
        stepTitle: translateGlobal('components.supporting.hooks.use.storyboard.dubbing.generate.965e7a1b')
    })
    return fetchComposeDubbingResultOnce(payload)
}
