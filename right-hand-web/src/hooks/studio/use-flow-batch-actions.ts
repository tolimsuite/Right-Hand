'use client'

import {useTranslation} from '@/locales'
import {useCallback, useRef} from 'react'
import {message} from 'antd'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import {useStoryboardImageBatchGenerate} from '@/hooks/use-storyboard-image-batch-generate'
import {useStoryboardVideoBatchGenerate} from '@/hooks/use-storyboard-video-batch-generate'
import {useCreationStore} from '@/stores/canvas/creation'
import {createTask as createStudioTask, useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {userAssetExtractFormGenerateImage} from '@/utils/business-api'
import {extractSubmittedTaskId} from '@/utils/task-submission-id'
import type {FlowBatchIntent as StudioFlowBatchIntent} from '@/utils/studio/flow-batch-selection'
import {
    collectFormIdsForRpsFlowNodes,
    collectStoryboardIdsForFlowNodes,
    collectStoryboardPanelsForFlowNodes
} from '@/utils/studio/flow-batch-targets'
import {useStudioFlowRuntime} from '@/components/studio/flow/studio-flow-runtime-provider'
import {waitStudioFlowTaskStreamDone} from '@/utils/studio/flow-auto-pipeline-task'
import {sseTaskProgressPatch as studioSseTaskProgressPatch} from '@/utils/studio/sse-task-progress'

export function useStudioFlowBatchActions() {
    const translate = useTranslation()
    const runtime = useStudioFlowRuntime()
    const storyboardImageBatch = useStoryboardImageBatchGenerate()
    const storyboardVideoBatch = useStoryboardVideoBatchGenerate()
    const runningRef = useRef(false)

    const runBatch = useCallback(
        async (intent: StudioFlowBatchIntent, nodes: StudioCanvasNode[], prompt?: string) => {
            if (runningRef.current) {
                message.warning(translate('components.supporting.hooks.studio.use.flow.batch.actions.3aa2a227'))
                return false
            }
            runningRef.current = true
            try {
                const store = useCreationStore.getState()
                switch (intent) {
                    case 'batch-storyboard-image': {
                        const panels = collectStoryboardPanelsForFlowNodes(
                            nodes,
                            store.formData.storyboardScript?.panels ?? []
                        )
                        if (!panels.length) {
                            message.warning(
                                translate('components.supporting.hooks.studio.use.flow.batch.actions.e084a481')
                            )
                            return false
                        }
                        const result = await storyboardImageBatch.runBatchForPanels(panels, Boolean(prompt?.trim()), {
                            genScenario: prompt?.trim() || undefined
                        })
                        if (!result.ok) {
                            message.warning(
                                result.message ||
                                    translate('components.supporting.hooks.studio.use.flow.batch.actions.417e85f5')
                            )
                            return false
                        }
                        message.success(translate('components.supporting.hooks.studio.use.flow.batch.actions.20fa7df9'))
                        await runtime?.refresh({taskIntent: 'mutate'})
                        return true
                    }
                    case 'batch-storyboard-video': {
                        const scriptPanels = collectStoryboardPanelsForFlowNodes(
                            nodes,
                            store.formData.storyboardScript?.panels ?? []
                        )
                        if (!scriptPanels.length) {
                            message.warning(
                                translate('components.supporting.hooks.studio.use.flow.batch.actions.e084a481')
                            )
                            return false
                        }
                        const videoPanels = [...(store.formData.storyboardVideo?.panels ?? [])]
                        const selectedStoryboardIds = collectStoryboardIdsForFlowNodes(nodes)
                        const result = await storyboardVideoBatch.runBatchVideosOnly({
                            scriptPanels,
                            videoPanels,
                            selectedStoryboardIds,
                            overwrite: Boolean(prompt?.trim()),
                            onPanelsUpdate: (panels) => {
                                useCreationStore.getState().updateFormData({
                                    storyboardVideo: {
                                        ...useCreationStore.getState().formData.storyboardVideo,
                                        panels
                                    }
                                })
                            }
                        })
                        if (!result.ok) {
                            message.warning(
                                result.message ||
                                    translate('components.supporting.hooks.studio.use.flow.batch.actions.2f0f1bd2')
                            )
                            return false
                        }
                        message.success(translate('components.supporting.hooks.studio.use.flow.batch.actions.e4d920bb'))
                        await runtime?.refresh({taskIntent: 'mutate'})
                        return true
                    }
                    case 'batch-rps-image': {
                        const formIds = collectFormIdsForRpsFlowNodes(nodes, {missingImageOnly: true})
                        const fallbackFormIds = formIds.length ? formIds : collectFormIdsForRpsFlowNodes(nodes)
                        if (!fallbackFormIds.length) {
                            message.warning(
                                translate('components.supporting.hooks.studio.use.flow.batch.actions.80461591')
                            )
                            return false
                        }
                        const extractAgents = store.extractAgents
                        const agentCode = String(
                            extractAgents?.scene || extractAgents?.character || extractAgents?.prop || ''
                        ).trim()
                        if (!agentCode) {
                            message.warning(
                                translate('components.supporting.hooks.studio.use.flow.batch.actions.d0e00691')
                            )
                            return false
                        }
                        const submit = await userAssetExtractFormGenerateImage({
                            formIds: fallbackFormIds,
                            agentCode
                        })
                        const taskId = extractSubmittedTaskId(submit)
                        if (!taskId) {
                            message.error(
                                translate('components.supporting.hooks.studio.use.flow.batch.actions.082b155f')
                            )
                            return false
                        }
                        const projectId = Number(store.currentProjectId ?? 0)
                        const episodeId = Number(store.currentEpisodeId ?? 0)
                        if (projectId > 0) {
                            const {seedStudioFlowTaskFormIdTargets, markStudioFlowRpsNodesGeneratingByFormIds} =
                                await import('@/utils/studio/flow-project')
                            seedStudioFlowTaskFormIdTargets({
                                projectId,
                                projectType: store.currentProjectType === 'series' ? 'series' : 'movie',
                                episodeId,
                                taskId,
                                formIds: fallbackFormIds,
                                taskType: 'FORM_IMAGE_BATCH'
                            })
                            markStudioFlowRpsNodesGeneratingByFormIds(fallbackFormIds)
                        }
                        const formIdSet = new Set(fallbackFormIds.map(Number))
                        const targetNodeIds = nodes.flatMap((node) =>
                            (node.data.flowAssetForms ?? []).some((form) => formIdSet.has(Number(form.formId)))
                                ? [node.id]
                                : []
                        )
                        const studioTaskIds = targetNodeIds.map((nodeId) => {
                            const id = `studio-flow-${taskId}:${nodeId}`
                            useStudioUiStore.getState().upsertTask({
                                ...createStudioTask(
                                    translate('components.supporting.hooks.studio.use.flow.batch.actions.66f00be4'),
                                    {
                                        nodeId,
                                        remoteTaskId: taskId,
                                        stage: translate(
                                            'components.supporting.hooks.studio.use.flow.batch.actions.a1888caf'
                                        ),
                                        progress: 0,
                                        status: 'running'
                                    }
                                ),
                                id
                            })
                            return id
                        })
                        const outcome = await waitStudioFlowTaskStreamDone(taskId, (progress) => {
                            const patch = studioSseTaskProgressPatch(progress)
                            const studio = useStudioUiStore.getState()
                            studioTaskIds.forEach((id) => studio.patchTask(id, patch))
                        })
                        const studio = useStudioUiStore.getState()
                        studioTaskIds.forEach((id) =>
                            studio.patchTask(
                                id,
                                outcome.ok
                                    ? {
                                          status: 'succeeded',
                                          stage: translate(
                                              'components.supporting.hooks.studio.use.flow.batch.actions.5e7b376a'
                                          ),
                                          progress: 100
                                      }
                                    : {
                                          status: 'failed',
                                          stage:
                                              outcome.message ||
                                              translate(
                                                  'components.supporting.hooks.studio.use.flow.batch.actions.dff35996'
                                              )
                                      }
                            )
                        )
                        if (!outcome.ok) {
                            message.warning(
                                outcome.message ||
                                    translate('components.supporting.hooks.studio.use.flow.batch.actions.26029ecf')
                            )
                            return false
                        }
                        message.success(
                            translate('components.supporting.hooks.studio.use.flow.batch.actions.90e4d11e', {
                                p0: fallbackFormIds.length ?? ''
                            })
                        )
                        await runtime?.refresh({taskIntent: 'mutate'})
                        return true
                    }
                    case 'batch-dubbing':
                        message.info(translate('components.supporting.hooks.studio.use.flow.batch.actions.9242272f'))
                        return false
                    case 'batch-delete-storyboard':
                        message.info(translate('components.supporting.hooks.studio.use.flow.batch.actions.73e64986'))
                        return false
                    default:
                        return false
                }
            } catch (error) {
                message.error(
                    error instanceof Error
                        ? error.message
                        : translate('components.supporting.hooks.studio.use.flow.batch.actions.9ae8b0eb')
                )
                return false
            } finally {
                runningRef.current = false
            }
        },
        [runtime, storyboardImageBatch, storyboardVideoBatch, translate]
    )

    return {runBatch}
}
