'use client'

import {translate as translateGlobal, useTranslation} from '@/locales'
import {useCallback, useEffect, useRef, useState} from 'react'
import {message} from 'antd'
import {useStoryboardImageBatchGenerate} from '@/hooks/use-storyboard-image-batch-generate'
import {useStoryboardScriptBatchGenerate} from '@/hooks/use-storyboard-script-batch-generate'
import {useStoryboardVideoBatchGenerate} from '@/hooks/use-storyboard-video-batch-generate'
import {useStoryboardAudioBatchGenerate} from '@/hooks/use-storyboard-audio-batch-generate'
import {useCreationStore} from '@/stores/canvas/creation'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {useStudioFlowRuntime} from '@/components/studio/flow/studio-flow-runtime-provider'
import {
    runStudioFlowAutoPipeline,
    type StudioFlowAutoPipelineProgress,
    type StudioFlowAutoPipelineStage,
    studioFlowAutoPipelineStageTitle
} from '@/utils/studio/flow-auto-pipeline-runner'
import {maybeOpenStudioFlowRechargeFromMessage} from '@/utils/studio/flow-auto-pipeline-task'
import {
    clearStudioFlowAutoPipelinePending,
    clearStudioFlowAutoPipelineResume,
    dispatchStudioFlowAutoPipelineStart,
    readStudioFlowAutoPipelinePending,
    readStudioFlowAutoPipelineResume,
    STUDIO_FLOW_AUTO_PIPELINE_PREPARE_EVENT,
    STUDIO_FLOW_AUTO_PIPELINE_START_EVENT,
    type StudioFlowAutoPipelineStartDetail,
    writeStudioFlowAutoPipelineResume
} from '@/utils/studio/flow-auto-pipeline-events'
import {reconcileStudioFlowAutoPipelineResume} from '@/utils/studio/flow-auto-pipeline-progress'

export interface StudioFlowAutoPipelineState {
    running: boolean
    awaitingConfirmation: boolean
    progress: StudioFlowAutoPipelineProgress | null
    failedStage: StudioFlowAutoPipelineStage | null
    errorMessage: string | null
    canResume: boolean
    dismissed: boolean
}

const idleState: StudioFlowAutoPipelineState = {
    running: false,
    awaitingConfirmation: false,
    progress: null,
    failedStage: null,
    errorMessage: null,
    canResume: false,
    dismissed: false
}

function doneState(): StudioFlowAutoPipelineState {
    return {
        running: false,
        awaitingConfirmation: false,
        progress: {
            stage: 'done',
            title: translateGlobal('components.supporting.hooks.studio.use.flow.auto.pipeline.72834965'),
            message: translateGlobal('components.supporting.hooks.studio.use.flow.auto.pipeline.efa0d50f')
        },
        failedStage: null,
        errorMessage: null,
        canResume: false,
        dismissed: false
    }
}

export function useStudioFlowAutoPipeline(projectId: number | null, episodeId: number | null) {
    const translate = useTranslation()
    const runtime = useStudioFlowRuntime()
    const nodes = useStudioUiStore((state) => state.nodes)
    const creationMode = useCreationStore((state) => state.formData.globalSetting.creationMode)
    const storyboardScriptBatch = useStoryboardScriptBatchGenerate()
    const storyboardImageBatch = useStoryboardImageBatchGenerate()
    const storyboardVideoBatch = useStoryboardVideoBatchGenerate()
    const storyboardAudioBatch = useStoryboardAudioBatchGenerate()
    const cancelRef = useRef(false)
    const runningRef = useRef(false)
    const [state, setState] = useState<StudioFlowAutoPipelineState>(idleState)

    const applyReconciledResume = useCallback(
        (stored: StudioFlowAutoPipelineStage | null, options?: {preferKeepMessage?: boolean}) => {
            if (!projectId || !stored) return
            const eid = episodeId ?? 0
            const canvasNodes = useStudioUiStore.getState().nodes
            const mode = useCreationStore.getState().formData.globalSetting.creationMode
            const reconciled = reconcileStudioFlowAutoPipelineResume(stored, {
                nodes: canvasNodes,
                creationMode: mode
            })

            if (reconciled === stored) {
                setState((current) => ({
                    ...current,
                    awaitingConfirmation: false,
                    failedStage: stored,
                    canResume: true,
                    dismissed: false,
                    errorMessage: options?.preferKeepMessage
                        ? current.errorMessage ||
                          translate('components.supporting.hooks.studio.use.flow.auto.pipeline.2afecb57')
                        : current.errorMessage
                }))
                return
            }

            if (!reconciled) {
                clearStudioFlowAutoPipelineResume(projectId, eid)
                setState(doneState())
                return
            }

            writeStudioFlowAutoPipelineResume(projectId, eid, reconciled)
            setState((current) => ({
                ...current,
                running: false,
                awaitingConfirmation: false,
                progress: null,
                failedStage: reconciled,
                canResume: true,
                dismissed: current.dismissed,
                errorMessage:
                    reconciled === stored
                        ? current.errorMessage ||
                          translate('components.supporting.hooks.studio.use.flow.auto.pipeline.2afecb57')
                        : translate('components.supporting.hooks.studio.use.flow.auto.pipeline.901c1fb7', {
                              p0: studioFlowAutoPipelineStageTitle(reconciled) ?? ''
                          })
            }))
        },
        [episodeId, projectId, translate]
    )

    useEffect(() => {
        const timer = window.setTimeout(() => {
            if (!projectId) {
                setState(idleState)
                return
            }
            const eid = episodeId ?? 0
            const failedStage = readStudioFlowAutoPipelineResume(projectId, eid)
            if (failedStage) {
                applyReconciledResume(failedStage, {preferKeepMessage: true})
                return
            }
            if (readStudioFlowAutoPipelinePending(projectId, eid)) {
                setState({...idleState, awaitingConfirmation: true})
                return
            }
            setState(idleState)
        }, 0)
        return () => window.clearTimeout(timer)
    }, [applyReconciledResume, episodeId, projectId])

    useEffect(() => {
        if (!projectId || runningRef.current) return
        const timer = window.setTimeout(() => {
            const eid = episodeId ?? 0
            const stored = state.failedStage || readStudioFlowAutoPipelineResume(projectId, eid)
            if (!stored) return

            const reconciled = reconcileStudioFlowAutoPipelineResume(stored, {
                nodes,
                creationMode
            })
            if (reconciled === stored) return

            if (!reconciled) {
                clearStudioFlowAutoPipelineResume(projectId, eid)
                setState(doneState())
                return
            }

            writeStudioFlowAutoPipelineResume(projectId, eid, reconciled)
            setState((current) => ({
                ...current,
                awaitingConfirmation: false,
                failedStage: reconciled,
                canResume: true,
                errorMessage: translate('components.supporting.hooks.studio.use.flow.auto.pipeline.901c1fb7', {
                    p0: studioFlowAutoPipelineStageTitle(reconciled) ?? ''
                })
            }))
        }, 0)
        return () => window.clearTimeout(timer)
    }, [creationMode, episodeId, nodes, projectId, state.failedStage])

    const start = useCallback(
        async (scope: {projectId: number; episodeId: number; fromStage?: StudioFlowAutoPipelineStage}) => {
            if (runningRef.current) {
                message.warning(translate('components.supporting.hooks.studio.use.flow.auto.pipeline.1eea46b3'))
                return false
            }
            runningRef.current = true
            cancelRef.current = false
            clearStudioFlowAutoPipelinePending(scope.projectId, scope.episodeId)

            const canvasNodes = useStudioUiStore.getState().nodes
            const mode = useCreationStore.getState().formData.globalSetting.creationMode
            const fromStage = scope.fromStage
                ? (reconcileStudioFlowAutoPipelineResume(scope.fromStage, {
                      nodes: canvasNodes,
                      creationMode: mode
                  }) ?? undefined)
                : undefined
            if (scope.fromStage && !fromStage) {
                runningRef.current = false
                clearStudioFlowAutoPipelineResume(scope.projectId, scope.episodeId)
                setState(doneState())
                message.success(translate('components.supporting.hooks.studio.use.flow.auto.pipeline.59edc848'))
                return true
            }

            const startStage = fromStage || 'extract'
            setState({
                running: true,
                awaitingConfirmation: false,
                progress: {
                    stage: startStage,
                    title: fromStage
                        ? translate('components.supporting.hooks.studio.use.flow.auto.pipeline.1fcb50bf')
                        : studioFlowAutoPipelineStageTitle(startStage),
                    message: fromStage
                        ? translate('components.supporting.hooks.studio.use.flow.auto.pipeline.f1b01ba9', {
                              p0: studioFlowAutoPipelineStageTitle(fromStage) ?? ''
                          })
                        : translate('components.supporting.hooks.studio.use.flow.auto.pipeline.3411e688')
                },
                failedStage: null,
                errorMessage: null,
                canResume: false,
                dismissed: false
            })

            try {
                const result = await runStudioFlowAutoPipeline({
                    projectId: scope.projectId,
                    episodeId: scope.episodeId,
                    fromStage,
                    onProgress: (progress) => {
                        setState((current) => ({
                            ...current,
                            running: true,
                            progress,
                            dismissed: false
                        }))
                    },
                    shouldCancel: () => cancelRef.current,
                    onStageComplete: async () => {
                        await runtime?.refresh({taskIntent: 'mutate'})
                    },
                    onTaskSubmitted: async () => undefined,
                    runStoryboardScriptBatch: (panels) =>
                        storyboardScriptBatch.runBatchGenerate(panels, {overwrite: false}),
                    runStoryboardImageBatch: (panels) => storyboardImageBatch.runBatchForPanels(panels, false),
                    runStoryboardVideoBatch: ({scriptPanels, videoPanels}) =>
                        storyboardVideoBatch.runBatchVideosOnly({
                            scriptPanels,
                            videoPanels,
                            overwrite: false,
                            onPanelsUpdate: (panels) => {
                                useCreationStore.getState().updateFormData({
                                    storyboardVideo: {
                                        ...useCreationStore.getState().formData.storyboardVideo,
                                        panels
                                    }
                                })
                            }
                        }),
                    runDubbingBatch: ({scriptPanels, dubbingPanels, panelIndices}) =>
                        storyboardAudioBatch.runBatchForIndices({
                            panelIndices,
                            scriptPanels,
                            panels: dubbingPanels,
                            overwrite: false,
                            onPanelsUpdate: (panels) => {
                                useCreationStore.getState().updateFormData({
                                    dubbing: {
                                        ...useCreationStore.getState().formData.dubbing,
                                        panels
                                    }
                                })
                            }
                        })
                })

                if (result.ok) {
                    clearStudioFlowAutoPipelineResume(scope.projectId, scope.episodeId)
                    setState(doneState())
                    message.success(translate('components.supporting.hooks.studio.use.flow.auto.pipeline.e462ea50'))
                    return true
                }

                maybeOpenStudioFlowRechargeFromMessage(result.message)
                if (result.failedStage && result.failedStage !== 'done') {
                    const reconciled = reconcileStudioFlowAutoPipelineResume(result.failedStage, {
                        nodes: useStudioUiStore.getState().nodes,
                        creationMode: useCreationStore.getState().formData.globalSetting.creationMode
                    })
                    if (!reconciled) {
                        clearStudioFlowAutoPipelineResume(scope.projectId, scope.episodeId)
                        setState(doneState())
                        return true
                    }
                    writeStudioFlowAutoPipelineResume(scope.projectId, scope.episodeId, reconciled)
                    setState({
                        running: false,
                        awaitingConfirmation: false,
                        progress: null,
                        failedStage: reconciled,
                        errorMessage:
                            result.message ??
                            translate('components.supporting.hooks.studio.use.flow.auto.pipeline.e397574d'),
                        canResume: true,
                        dismissed: false
                    })
                } else {
                    setState({
                        running: false,
                        awaitingConfirmation: false,
                        progress: null,
                        failedStage: null,
                        errorMessage:
                            result.message ??
                            translate('components.supporting.hooks.studio.use.flow.auto.pipeline.e397574d'),
                        canResume: false,
                        dismissed: false
                    })
                }
                message.warning(
                    result.message || translate('components.supporting.hooks.studio.use.flow.auto.pipeline.bd745258')
                )
                return false
            } catch (error) {
                const errorMessage =
                    error instanceof Error
                        ? error.message
                        : translate('components.supporting.hooks.studio.use.flow.auto.pipeline.a6b600b0')
                maybeOpenStudioFlowRechargeFromMessage(errorMessage)
                setState({
                    running: false,
                    awaitingConfirmation: false,
                    progress: null,
                    failedStage: null,
                    errorMessage,
                    canResume: false,
                    dismissed: false
                })
                message.error(errorMessage)
                return false
            } finally {
                runningRef.current = false
                cancelRef.current = false
            }
        },
        [runtime, storyboardAudioBatch, storyboardImageBatch, storyboardScriptBatch, storyboardVideoBatch, translate]
    )

    const resume = useCallback(() => {
        if (!projectId) return
        const eid = episodeId ?? 0
        const stored = state.failedStage || readStudioFlowAutoPipelineResume(projectId, eid)
        if (!stored) {
            message.info(translate('components.supporting.hooks.studio.use.flow.auto.pipeline.320fdb09'))
            return
        }
        const reconciled = reconcileStudioFlowAutoPipelineResume(stored, {
            nodes: useStudioUiStore.getState().nodes,
            creationMode: useCreationStore.getState().formData.globalSetting.creationMode
        })
        if (!reconciled) {
            clearStudioFlowAutoPipelineResume(projectId, eid)
            setState(doneState())
            message.success(translate('components.supporting.hooks.studio.use.flow.auto.pipeline.59edc848'))
            return
        }
        void start({projectId, episodeId: eid, fromStage: reconciled})
    }, [episodeId, projectId, start, state.failedStage, translate])

    const confirmStart = useCallback(() => {
        if (!projectId || runningRef.current) return
        void start({projectId, episodeId: episodeId ?? 0})
    }, [episodeId, projectId, start])

    const cancel = useCallback(() => {
        if (!runningRef.current) return
        cancelRef.current = true
        setState((current) => ({
            ...current,
            progress: current.progress
                ? {
                      ...current.progress,
                      message: translate('components.supporting.hooks.studio.use.flow.auto.pipeline.ba487860')
                  }
                : current.progress
        }))
    }, [translate])

    const dismiss = useCallback(() => {
        if (runningRef.current) return
        if (projectId != null && state.awaitingConfirmation) {
            clearStudioFlowAutoPipelinePending(projectId, episodeId ?? 0)
        }
        setState((current) => {
            if (current.canResume && current.failedStage) {
                return {...current, dismissed: true}
            }
            return idleState
        })
    }, [episodeId, projectId, state.awaitingConfirmation])

    const expand = useCallback(() => {
        setState((current) => ({...current, dismissed: false}))
    }, [])

    const abandon = useCallback(() => {
        if (runningRef.current) return
        if (projectId != null) {
            clearStudioFlowAutoPipelineResume(projectId, episodeId ?? 0)
            clearStudioFlowAutoPipelinePending(projectId, episodeId ?? 0)
        }
        setState(idleState)
    }, [episodeId, projectId])

    useEffect(() => {
        const handlePrepare = (event: Event) => {
            const detail = (event as CustomEvent<StudioFlowAutoPipelineStartDetail>).detail
            if (!detail?.projectId) return
            if (projectId && detail.projectId !== projectId) return
            if (episodeId != null && detail.episodeId !== episodeId) return
            setState({...idleState, awaitingConfirmation: true})
        }
        window.addEventListener(STUDIO_FLOW_AUTO_PIPELINE_PREPARE_EVENT, handlePrepare)
        return () => window.removeEventListener(STUDIO_FLOW_AUTO_PIPELINE_PREPARE_EVENT, handlePrepare)
    }, [episodeId, projectId])

    useEffect(() => {
        const handleStart = (event: Event) => {
            const detail = (event as CustomEvent<StudioFlowAutoPipelineStartDetail>).detail
            if (!detail?.projectId) return
            if (projectId && detail.projectId !== projectId) return
            if (episodeId != null && detail.episodeId !== episodeId) return
            void start(detail)
        }
        window.addEventListener(STUDIO_FLOW_AUTO_PIPELINE_START_EVENT, handleStart)
        return () => window.removeEventListener(STUDIO_FLOW_AUTO_PIPELINE_START_EVENT, handleStart)
    }, [episodeId, projectId, start])

    return {
        state,
        start,
        confirmStart,
        resume,
        cancel,
        dismiss,
        expand,
        abandon,
        dispatchStart: dispatchStudioFlowAutoPipelineStart
    }
}
