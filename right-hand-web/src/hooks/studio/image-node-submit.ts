import {translate as translateGlobal} from '@/locales'
import {applyImageResults} from '@/utils/studio/image-results'
import {message} from 'antd'
import {runStoryboardEditImageTask} from '@/hooks/use-storyboard-edit-image-task'
import {runStoryboardImageGenerateTask} from '@/hooks/use-storyboard-image-generate-task'
import {createTask, useUiStore} from '@/stores/canvas/ui'
import {useCreationStore} from '@/stores/canvas/creation'
import type {UserModelListItem} from '@/types/business-api'
import type {CanvasNode, ImagePurpose} from '@/types'
import {openRechargeModalFromInsufficientBalance} from '@/utils/api'
import {AI_MODEL_FUNC_CODE, STORYBOARD_IMAGE_FUNC_CODE_FALLBACKS} from '@/utils/ai-model-func-codes'
import {userModelListByFuncCodes} from '@/utils/business-api'
import {
    modelsFromListByFuncGroups,
    pickFirstNonEmptyModelPool,
    uniqueTrimmedCodes
} from '@/utils/model-list-by-func-batch'
import {ensureFreeStoryboardBinding} from '@/utils/studio/ensure-free-storyboard-binding'
import {resolveComposerModelFromNode} from '@/utils/studio/composer-default-model'
import {buildStoryboardEditImageSubmission, buildStoryboardImageSubmission} from '@/utils/studio/composer-submission'
import {getStoryboardComposition} from '@/utils/studio/storyboard-composition'
import {planStoryboardCompositionSubmit} from '@/utils/studio/storyboard-composition-submit'
import {runRequestSingleFlight} from '@/utils/studio/request-single-flight'
import {sseTaskProgressPatch} from '@/utils/studio/sse-task-progress'
import type {TaskSseProgressInput} from '@/utils/task-sse-progress-text'
import {
    beginOperationRun,
    createOperationInputHash,
    isOperationInputCurrent,
    isOperationRunCurrent,
    settleOperationRun
} from '@/utils/studio/operation-run'
import {remoteMediaUrlProblem} from '@/utils/media-url-policy'

export type ImageSubmitPools = {
    edit: UserModelListItem[]
    storyboard: UserModelListItem[]
}

export async function loadImageSubmitPools(): Promise<ImageSubmitPools> {
    const projectId = Number(useCreationStore.getState().currentProjectId)
    const episodeId = Number(useCreationStore.getState().currentEpisodeId)
    const codes = uniqueTrimmedCodes([...STORYBOARD_IMAGE_FUNC_CODE_FALLBACKS, AI_MODEL_FUNC_CODE.IMAGE_EDIT])
    const groups = await userModelListByFuncCodes(
        codes,
        Number.isFinite(projectId) && projectId > 0
            ? {
                  projectId,
                  ...(Number.isFinite(episodeId) && episodeId >= 0 ? {episodeId} : {})
              }
            : undefined
    )
    return {
        edit: modelsFromListByFuncGroups(groups, AI_MODEL_FUNC_CODE.IMAGE_EDIT),
        storyboard: pickFirstNonEmptyModelPool(groups, STORYBOARD_IMAGE_FUNC_CODE_FALLBACKS)
    }
}

export function clearImageNodeSurfaceError(store: ReturnType<typeof useUiStore.getState>, nodeId: string) {
    const node = store.nodes.find((item) => item.id === nodeId)
    const hasMedia = Boolean(node?.data.mediaUrl?.trim())
    store.updateNodeData(nodeId, {
        status: hasMedia ? 'success' : 'empty',
        errorMessage: undefined
    })
}

export function safeImageTaskError(error: unknown, fallback: string): string {
    const raw = error instanceof Error ? error.message : ''
    const normalized = raw.replace(/\s+/g, ' ').trim()
    if (!normalized) return fallback
    if (/https?:\/\/|authorization|bearer|api[-_ ]?key|access[-_ ]?key|secret|token|signature/i.test(normalized)) {
        return fallback
    }
    return normalized.slice(0, 160)
}

type ExecuteResult = {
    ok: boolean
    errorMessage?: string
    deferred?: boolean
    imageUrl?: string | null
    recordId?: number | null
    items?: Array<{imageUrl?: string; recordId?: number; imageId?: number}>
}

export async function runImageActionTask(input: {
    sourceNodeId: string
    sourceTitle: string
    targetId: string
    label: string
    execute: (callbacks: {
        onSubmitted: (info: {taskId: number}) => void
        onProgress: (info: TaskSseProgressInput & {percent?: number}) => void
    }) => Promise<ExecuteResult>
}): Promise<boolean> {
    const scopeKey = useUiStore.getState().scopeKey
    const sourceMediaUrl = useUiStore.getState().nodes.find((node) => node.id === input.sourceNodeId)?.data.mediaUrl
    if (sourceMediaUrl) {
        const mediaProblem = remoteMediaUrlProblem(sourceMediaUrl)
        if (mediaProblem) {
            message.warning(mediaProblem)
            return false
        }
    }
    return runRequestSingleFlight(`${scopeKey}:${input.sourceNodeId}:image-action`, async () => {
        const operationRunId = beginOperationRun(scopeKey, [input.targetId])
        if (!operationRunId) return false
        const inputNodeIds = [input.sourceNodeId, input.targetId]
        const inputSnapshotHash = createOperationInputHash(scopeKey, inputNodeIds)
        const live = () =>
            isOperationRunCurrent(scopeKey, operationRunId, [input.targetId]) &&
            isOperationInputCurrent(scopeKey, inputSnapshotHash, inputNodeIds)
        let localTaskId = ''
        const discardStaleResult = () => {
            if (localTaskId && useUiStore.getState().scopeKey === scopeKey) {
                useUiStore.getState().patchTask(localTaskId, {
                    status: 'succeeded',
                    stage: translateGlobal('components.supporting.hooks.studio.image.node.submit.2d0e5514'),
                    progress: 100
                })
            }
            settleOperationRun(scopeKey, operationRunId, [input.targetId])
            return false
        }
        let result: ExecuteResult
        try {
            result = await input.execute({
                onSubmitted: ({taskId}) => {
                    localTaskId = `image-${taskId}`
                    const task = createTask(`${input.sourceTitle} · ${input.label}`, {
                        nodeId: input.targetId,
                        targetNodeIds: [input.targetId],
                        runId: operationRunId,
                        remoteTaskId: taskId,
                        resultKind: 'image',
                        inputSnapshotHash,
                        inputNodeIds,
                        stage: translateGlobal('components.supporting.hooks.studio.image.node.submit.a1888caf'),
                        progress: 0,
                        status: 'running'
                    })
                    if (!live()) return
                    useUiStore.getState().upsertTask({...task, id: localTaskId})
                    useUiStore.getState().updateNodeData(input.targetId, {status: 'generating'})
                },
                onProgress: (progress) => {
                    if (!localTaskId || !live()) return
                    useUiStore.getState().patchTask(localTaskId, sseTaskProgressPatch(progress))
                }
            })
        } catch (error: unknown) {
            const store = useUiStore.getState()
            if (!live()) return discardStaleResult()
            const errorMessage = safeImageTaskError(
                error,
                translateGlobal('components.supporting.hooks.studio.image.node.submit.367ddd32', {
                    p0: input.label ?? ''
                })
            )
            clearImageNodeSurfaceError(store, input.targetId)
            if (localTaskId) {
                store.patchTask(localTaskId, {
                    status: 'failed',
                    stage: translateGlobal('components.supporting.hooks.studio.image.node.submit.83accba1'),
                    errorMessage
                })
            }
            message.error(errorMessage)
            openRechargeModalFromInsufficientBalance(errorMessage)
            settleOperationRun(scopeKey, operationRunId, [input.targetId])
            return false
        }

        const store = useUiStore.getState()
        if (!live()) return discardStaleResult()
        if (!result.ok) {
            if (result.deferred) {
                store.updateNodeData(input.targetId, {
                    status: 'generating',
                    resultSummary: translateGlobal('components.supporting.hooks.studio.image.node.submit.b2ec53b7')
                })
                if (localTaskId)
                    store.patchTask(localTaskId, {
                        status: 'waiting',
                        stage: translateGlobal('components.supporting.hooks.studio.image.node.submit.56884456')
                    })
                return false
            }
            const errorMessage =
                result.errorMessage ||
                translateGlobal('components.supporting.hooks.studio.image.node.submit.e4124a8e', {
                    p0: input.label ?? ''
                })
            clearImageNodeSurfaceError(store, input.targetId)
            if (localTaskId)
                store.patchTask(localTaskId, {
                    status: 'failed',
                    stage: translateGlobal('components.supporting.hooks.studio.image.node.submit.dff35996'),
                    errorMessage
                })
            message.error(errorMessage)
            openRechargeModalFromInsufficientBalance(errorMessage)
            settleOperationRun(scopeKey, operationRunId, [input.targetId])
            return false
        }

        const item =
            result.items?.findLast?.((entry) => Boolean(entry.imageUrl)) ??
            [...(result.items ?? [])].reverse().find((entry) => Boolean(entry.imageUrl))
        const imageUrl = String(result.imageUrl || item?.imageUrl || '').trim()
        if (!imageUrl) {
            const errorMessage = translateGlobal('components.supporting.hooks.studio.image.node.submit.c08ba379')
            clearImageNodeSurfaceError(store, input.targetId)
            if (localTaskId)
                store.patchTask(localTaskId, {
                    status: 'failed',
                    stage: translateGlobal('components.supporting.hooks.studio.image.node.submit.536c74e5'),
                    errorMessage
                })
            message.warning(errorMessage)
            settleOperationRun(scopeKey, operationRunId, [input.targetId])
            return false
        }
        const resultMediaProblem = remoteMediaUrlProblem(imageUrl)
        if (resultMediaProblem) {
            clearImageNodeSurfaceError(store, input.targetId)
            if (localTaskId)
                store.patchTask(localTaskId, {
                    status: 'failed',
                    stage: translateGlobal('components.supporting.hooks.studio.image.node.submit.ab1e4f87'),
                    errorMessage: resultMediaProblem
                })
            message.warning(resultMediaProblem)
            settleOperationRun(scopeKey, operationRunId, [input.targetId])
            return false
        }
        applyImageResults(
            input.targetId,
            result.items?.length
                ? result.items
                : [
                      {
                          imageUrl,
                          recordId: result.recordId ?? undefined
                      }
                  ],
            translateGlobal('components.supporting.hooks.studio.image.node.submit.ef2212d9', {p0: input.label ?? ''})
        )
        if (localTaskId)
            store.patchTask(localTaskId, {
                status: 'succeeded',
                stage: translateGlobal('components.supporting.hooks.studio.image.node.submit.5e7b376a'),
                progress: 100
            })
        return true
    })
}

async function resolveStoryboardIdForNode(node: CanvasNode): Promise<number | null> {
    const existing = Number(node.data.storyboardId)
    if (Number.isFinite(existing) && existing > 0) return existing
    const canvasMode = useUiStore.getState().canvasMode
    if (canvasMode !== 'free') return null
    const ensured = await ensureFreeStoryboardBinding({
        nodeId: node.id,
        projectId: useCreationStore.getState().currentProjectId,
        episodeId: useCreationStore.getState().currentEpisodeId,
        title: node.data.title
    })
    if ('error' in ensured) return null
    return ensured.storyboardId
}

function resolveSubmitTarget(source: CanvasNode, label: string, prompt: string, purpose?: ImagePurpose): string | null {
    const store = useUiStore.getState()
    if (source.data.storyboardCompositionId && !String(source.data.mediaUrl || '').trim()) {
        store.updateNodeData(source.id, {
            status: 'queued',
            prompt: prompt.trim() || source.data.prompt,
            imagePurpose: purpose ?? source.data.imagePurpose ?? 'generic',
            resultSummary: undefined,
            errorMessage: undefined,
            mediaUrl: undefined
        })
        return source.id
    }
    return store.deriveImageNode(
        source.id,
        structuredClone(source.data.generationOptions ?? {}),
        purpose ?? source.data.imagePurpose ?? 'generic',
        label,
        prompt
    )
}

export async function submitImageNode(nodeId: string, pools: ImageSubmitPools): Promise<boolean> {
    const store = useUiStore.getState()
    const node = store.nodes.find((item) => item.id === nodeId)
    if (!node || node.data.kind !== 'image') return false

    const storyboardId = await resolveStoryboardIdForNode(node)
    if (!storyboardId) return false
    const latest = useUiStore.getState().nodes.find((item) => item.id === nodeId) ?? node
    const prompt = latest.data.prompt?.trim() || ''
    const projectId = Number(useCreationStore.getState().currentProjectId)
    const episodeId = Number(useCreationStore.getState().currentEpisodeId)

    if (latest.data.storyboardCompositionId) {
        const plan = planStoryboardCompositionSubmit({node: latest, userPrompt: prompt})
        if ('error' in plan) return false
        const composition = getStoryboardComposition(latest.data.storyboardCompositionId)
        const model = resolveComposerModelFromNode(pools.edit, latest) ?? pools.edit[0]
        if (!model) return false
        const label =
            plan.label ||
            composition?.label ||
            translateGlobal('components.supporting.hooks.studio.image.node.submit.9716ad94')
        const targetId = resolveSubmitTarget(latest, label, plan.finalPrompt, plan.purpose)
        if (!targetId) return false
        const targetNode = useUiStore.getState().nodes.find((item) => item.id === targetId) ?? latest
        const submission = buildStoryboardEditImageSubmission({
            node: targetNode,
            model,
            storyboardId,
            prompt: plan.finalPrompt,
            referenceImage: plan.referenceImage
        })
        if (!submission) return false
        return runImageActionTask({
            sourceNodeId: latest.id,
            sourceTitle: latest.data.title,
            targetId,
            label,
            execute: (callbacks) => runStoryboardEditImageTask({...submission.body, ...callbacks})
        })
    }

    if (latest.data.mediaUrl) {
        const model = resolveComposerModelFromNode(pools.edit, latest) ?? pools.edit[0]
        if (!model) return false
        const label = translateGlobal('components.supporting.hooks.studio.image.node.submit.8fe324b6')
        const targetId = resolveSubmitTarget(latest, label, prompt || latest.data.prompt)
        if (!targetId) return false
        const targetNode = useUiStore.getState().nodes.find((item) => item.id === targetId) ?? latest
        const submission = buildStoryboardEditImageSubmission({
            node: {...targetNode, data: {...targetNode.data, mediaUrl: latest.data.mediaUrl}},
            model,
            storyboardId,
            prompt: prompt || latest.data.prompt
        })
        if (!submission) return false
        return runImageActionTask({
            sourceNodeId: latest.id,
            sourceTitle: latest.data.title,
            targetId,
            label,
            execute: (callbacks) => runStoryboardEditImageTask({...submission.body, ...callbacks})
        })
    }

    if (!prompt) return false
    const model = resolveComposerModelFromNode(pools.storyboard, latest) ?? pools.storyboard[0]
    if (!model) return false
    const label = translateGlobal('components.supporting.hooks.studio.image.node.submit.68a267f5')
    const targetId = resolveSubmitTarget(latest, label, prompt)
    if (!targetId) return false
    const targetNode = useUiStore.getState().nodes.find((item) => item.id === targetId) ?? latest
    const submission = buildStoryboardImageSubmission({
        node: targetNode,
        model,
        storyboardId,
        prompt
    })
    return runImageActionTask({
        sourceNodeId: latest.id,
        sourceTitle: latest.data.title,
        targetId,
        label,
        execute: (callbacks) =>
            runStoryboardImageGenerateTask({
                body: submission.body,
                projectEpisode:
                    Number.isFinite(projectId) && projectId > 0 && Number.isFinite(episodeId) && episodeId >= 0
                        ? {projectId, episodeId}
                        : null,
                ...callbacks
            })
    })
}
