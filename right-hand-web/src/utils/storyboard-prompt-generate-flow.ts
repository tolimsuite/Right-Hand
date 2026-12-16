import {translate as translateGlobal} from '@/locales'
import {hasPromptAssetPlaceholder} from './storyboard-prompt-protocol'
import {fetchUserTaskDetailOnce, normalizeTaskStatus, waitUserTaskSseTerminal} from '@/hooks/use-task-sse-follow'
import {userStoryboardImagePromptResolve, userTaskResume} from '@/utils/business-api'
import {fetchUserStoryboardDetailOnce} from '@/utils/storyboard-detail-once'
import {formatPartialFailedMessage, parseTaskPartialFailedData} from '@/utils/task-partial-failed'
import type {StoryboardImagePromptResolveData, UserStoryboardListRow} from '@/types/business-api'
import {collectReferenceAudioIds} from '@/utils/reference-media-item'
import {buildPromptAssetsFromResolve, type PromptAssetItem} from '@/utils/storyboard-prompt-asset-ref'

export type StoryboardPromptDetailField = 'imagePrompt' | 'videoPrompt' | 'videoPromptImage'

const INVALID_STORYBOARD_PROMPT_MODEL_CODES = new Set(['image', 'video', 'text', 'audio'])

export function sanitizeStoryboardPromptModelCode(raw: string | null | undefined): string {
    const code = String(raw ?? '').trim()
    if (!code) return ''
    if (INVALID_STORYBOARD_PROMPT_MODEL_CODES.has(code.toLowerCase())) return ''
    return code
}

export interface StoryboardPromptGenerateSettingsSlice {
    agentId?: string | null
    modelCode?: string | null
}

export function resolveStoryboardPromptAgentCode(settings: StoryboardPromptGenerateSettingsSlice): string {
    return String(settings.agentId ?? '').trim()
}

export function resolveStoryboardPromptModelCode(settings: StoryboardPromptGenerateSettingsSlice): string {
    return sanitizeStoryboardPromptModelCode(settings.modelCode)
}

export function buildStoryboardPromptSubmitFields(agentCode: string, modelCode: string) {
    return {
        ...(agentCode ? {agentCode} : {}),
        ...(modelCode ? {modelCode} : {})
    }
}

export function buildStoryboardLlmSubmitFields(manualPick: boolean, agentCode: string, modelCode: string) {
    if (!manualPick) return {}
    return buildStoryboardPromptSubmitFields(agentCode, modelCode)
}

function sleep(ms: number): Promise<void> {
    return new Promise((resolve) => setTimeout(resolve, ms))
}

export function readStoryboardDetailPromptField(
    row: UserStoryboardListRow | null | undefined,
    field: StoryboardPromptDetailField
): string {
    if (!row) return ''
    const raw = row as unknown as Record<string, unknown>
    if (field === 'videoPromptImage') {
        return String(row.videoPromptImage ?? raw.video_prompt_image ?? '').trim()
    }
    if (field === 'videoPrompt') {
        return String(row.videoPrompt ?? raw.video_prompt ?? '').trim()
    }
    return String(row.imagePrompt ?? raw.image_prompt ?? '').trim()
}

export async function fetchStoryboardPromptPlainWithRetry(
    storyboardId: number,
    field: StoryboardPromptDetailField,
    options?: {maxAttempts?: number; intervalMs?: number}
): Promise<string> {
    const maxAttempts = options?.maxAttempts ?? 10
    const intervalMs = options?.intervalMs ?? 600

    for (let attempt = 0; attempt < maxAttempts; attempt++) {
        const row = await fetchUserStoryboardDetailOnce(storyboardId, {force: true})
        const text = readStoryboardDetailPromptField(row, field)
        if (text) return text
        if (attempt < maxAttempts - 1) await sleep(intervalMs)
    }
    return ''
}

const EMPTY_RESOLVE_DATA: StoryboardImagePromptResolveData = {
    referenceImageIds: [],
    referenceImageUrls: [],
    unresolvedNames: []
}

export async function resolveStoryboardPromptPlainForEditor(
    plain: string,
    ctx: {projectId: number; episodeId: number},
    options?: {referenceAudioIds?: number[] | null}
): Promise<StoryboardImagePromptResolveData> {
    const text = String(plain || '').trim()
    const referenceAudioIds = Array.isArray(options?.referenceAudioIds)
        ? options!.referenceAudioIds!.filter((id) => Number(id) > 0)
        : []
    if (!text || (!hasPromptAssetPlaceholder(text, ['image', 'audio']) && !referenceAudioIds.length)) {
        return {...EMPTY_RESOLVE_DATA}
    }
    try {
        return await userStoryboardImagePromptResolve({
            projectId: ctx.projectId,
            episodeId: ctx.episodeId,
            imagePrompt: text,
            ...(referenceAudioIds.length ? {referenceAudioIds} : {})
        })
    } catch {
        return {...EMPTY_RESOLVE_DATA}
    }
}

export interface StoryboardPromptImageResolveOutcome {
    resolvedAssets: PromptAssetItem[]
    unresolvedNames: string[]
    unresolvedReferenceAudioIds?: number[]
}

export async function resolveStoryboardImageAssetsFromPlain(
    plain: string,
    ctx: {projectId: number; episodeId: number} | null | undefined,
    options?: {referenceAudioIds?: number[] | null}
): Promise<StoryboardPromptImageResolveOutcome> {
    const text = String(plain || '').trim()
    const referenceAudioIds = Array.isArray(options?.referenceAudioIds) ? options!.referenceAudioIds! : []
    if (!hasPromptAssetPlaceholder(text, ['image', 'audio']) && !referenceAudioIds.length) {
        return {resolvedAssets: [], unresolvedNames: []}
    }
    const data = ctx
        ? await resolveStoryboardPromptPlainForEditor(text, ctx, {referenceAudioIds})
        : {...EMPTY_RESOLVE_DATA}
    return {
        resolvedAssets: buildPromptAssetsFromResolve(text, data),
        unresolvedNames: data.unresolvedNames || [],
        unresolvedReferenceAudioIds: Array.isArray(data.unresolvedReferenceAudioIds)
            ? data.unresolvedReferenceAudioIds
            : []
    }
}

export function referenceAudioIdsFromMedia(
    audios: Array<{kind?: string; audioSource?: string; referenceAudioId?: number}> | null | undefined
): number[] {
    return collectReferenceAudioIds(
        (audios || []).map((a) => ({
            kind: (a.kind as 'audio') || 'audio',
            name: '',
            audioSource: a.audioSource as 'upload' | 'voice_sample' | undefined,
            referenceAudioId: a.referenceAudioId
        }))
    )
}

export type StoryboardPromptKind = 'image' | 'video'

export type StoryboardPromptGenerateTaskOutcome =
    | {ok: true}
    | {ok: true; partial: true; taskId: number; partialWarning: string}
    | {ok: false; deferred: true; errorMessage: string}
    | {ok: false; errorMessage: string}

function safeParseResultData(raw: unknown): unknown {
    if (raw == null) return null
    if (typeof raw === 'object') return raw
    const s = String(raw).trim()
    if (!s) return null
    try {
        return JSON.parse(s)
    } catch {
        return null
    }
}

function outcomeFromPromptTaskDetail(
    taskId: number,
    detail: Awaited<ReturnType<typeof fetchUserTaskDetailOnce>>
): StoryboardPromptGenerateTaskOutcome {
    const status = normalizeTaskStatus(detail?.status ?? 'SUCCEEDED')
    if (status === 'FAILED') {
        return {
            ok: false as const,
            errorMessage: String(
                detail?.errorMessage ||
                    translateGlobal('components.supporting.utils.storyboard.prompt.generate.flow.c8c15ebe')
            )
        }
    }
    if (status === 'PARTIAL_FAILED') {
        const parsed = parseTaskPartialFailedData(detail?.resultData ? safeParseResultData(detail.resultData) : null)
        return {
            ok: true as const,
            partial: true as const,
            taskId,
            partialWarning: formatPartialFailedMessage(
                parsed,
                String(
                    detail?.errorMessage ||
                        translateGlobal('components.supporting.utils.storyboard.prompt.generate.flow.9a6df9bc')
                )
            )
        }
    }
    return {ok: true as const}
}

export async function awaitStoryboardPromptGenerateTask(taskId: number): Promise<StoryboardPromptGenerateTaskOutcome> {
    const terminal = await waitUserTaskSseTerminal({taskId})

    if (terminal.kind === 'timeout' || terminal.kind === 'superseded') {
        try {
            const detail = await fetchUserTaskDetailOnce(taskId)
            const status = normalizeTaskStatus(detail?.status)
            if (status === 'SUCCEEDED' || status === 'PARTIAL_FAILED') {
                return outcomeFromPromptTaskDetail(taskId, detail)
            }
            if (status === 'CANCELLED') {
                return {
                    ok: false as const,
                    errorMessage: translateGlobal(
                        'components.supporting.utils.storyboard.prompt.generate.flow.44e60ec3'
                    )
                }
            }
            if (status === 'FAILED') {
                return {
                    ok: false as const,
                    errorMessage: String(
                        detail?.errorMessage ||
                            translateGlobal('components.supporting.utils.storyboard.prompt.generate.flow.c8c15ebe')
                    )
                }
            }
        } catch {}
        return {
            ok: false as const,
            deferred: true as const,
            errorMessage: translateGlobal('components.supporting.utils.storyboard.prompt.generate.flow.505cf7ae')
        }
    }

    const res = terminal.event
    if (res.type === 'cancelled') {
        return {
            ok: false as const,
            errorMessage:
                res.message || translateGlobal('components.supporting.utils.storyboard.prompt.generate.flow.44e60ec3')
        }
    }
    if (res.type === 'error') {
        return {
            ok: false as const,
            errorMessage:
                res.errorMessage ||
                translateGlobal('components.supporting.utils.storyboard.prompt.generate.flow.c8c15ebe')
        }
    }
    if (res.type === 'partial_failed') {
        return {
            ok: true as const,
            partial: true as const,
            taskId,
            partialWarning: formatPartialFailedMessage(
                res.data,
                translateGlobal('components.supporting.utils.storyboard.prompt.generate.flow.9a6df9bc')
            )
        }
    }

    return {ok: true as const}
}

export async function resumeStoryboardPromptGenerateTask(
    taskId: number,
    _kind: StoryboardPromptKind
): Promise<StoryboardPromptGenerateTaskOutcome> {
    await userTaskResume({taskId})
    const outcome = await awaitStoryboardPromptGenerateTask(taskId)
    if (typeof window !== 'undefined') {
        window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
    }
    return outcome
}
