'use client'

import {useTranslation} from '@/locales'
import {useCallback} from 'react'
import {message} from 'antd'
import {useUiStore} from '@/stores/canvas/ui'
import {useCreationStore} from '@/stores/canvas/creation'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {useStudioFlowRuntime} from '@/components/studio/flow/studio-flow-runtime-provider'
import {saveStoryScriptAsNewVersion} from '@/utils/story-script-version-save'
import {scriptApiTextToEditorHtml} from '@/utils/html-plain'
import type {FlowBinding} from '@/types'
import {resolveScriptNodeText, resolveScriptScopeFromBinding} from '@/utils/studio/script-node'
import {runRequestSingleFlight} from '@/utils/studio/request-single-flight'

export function useScriptNodeSave(nodeId: string, flowBinding?: FlowBinding, plainText = false) {
    const translate = useTranslation()
    const updateNodeData = useUiStore((state) => state.updateNodeData)
    const runtime = useStudioFlowRuntime()
    const canvasRuntime = useCanvasProjectRuntime()

    return useCallback(
        async (originalText: string) => {
            const trimmed = originalText.trim()
            if (!trimmed && !plainText) {
                message.warning(translate('components.supporting.hooks.studio.use.script.node.save.25da4afa'))
                return false
            }

            const scopeKey = useUiStore.getState().scopeKey
            return runRequestSingleFlight(`${scopeKey}:${nodeId}:save-script`, async () => {
                const currentNode = useUiStore.getState().nodes.find((node) => node.id === nodeId)
                if (
                    !currentNode ||
                    (canvasRuntime &&
                        !flowBinding &&
                        (!canvasRuntime.canEdit || !canvasRuntime.canMutate || canvasRuntime.isNodeBusy(nodeId)))
                ) {
                    message.error(translate('components.supporting.hooks.studio.use.script.node.save.1c964945'))
                    return false
                }
                updateNodeData(
                    nodeId,
                    {
                        ...(flowBinding
                            ? {prompt: trimmed, resultSummary: trimmed.slice(0, 180)}
                            : {documentContent: trimmed}),
                        mediaKind: 'text',
                        status: trimmed ? 'success' : 'empty'
                    },
                    true
                )

                const scope = resolveScriptScopeFromBinding(flowBinding)
                const projectId = scope.projectId ?? useCreationStore.getState().currentProjectId
                const isFlowScript = flowBinding?.entityType === 'story_script' || flowBinding?.step === 'story-script'

                if (projectId && isFlowScript) {
                    const store = useCreationStore.getState()
                    const episodeId =
                        store.currentProjectType === 'movie'
                            ? 0
                            : Number(scope.episodeId ?? store.currentEpisodeId ?? 0)
                    try {
                        await saveStoryScriptAsNewVersion({projectId, episodeId}, trimmed, (row) => {
                            if (row?.originalText) {
                                store.updateFormData({
                                    storyScript: {
                                        content: scriptApiTextToEditorHtml(String(row.originalText))
                                    }
                                })
                            } else {
                                store.updateFormData({
                                    storyScript: {content: scriptApiTextToEditorHtml(trimmed)}
                                })
                            }
                        })
                        await runtime?.refresh({taskIntent: 'read'})
                    } catch (error) {
                        message.error(
                            error instanceof Error
                                ? error.message
                                : translate('components.supporting.hooks.studio.use.script.node.save.9eac4215')
                        )
                        return false
                    }
                }

                if (canvasRuntime && !flowBinding) {
                    try {
                        await canvasRuntime.saveNow()
                        const savedState = useUiStore.getState()
                        const savedNode = savedState.nodes.find((node) => node.id === nodeId)
                        if (
                            savedState.scopeKey !== scopeKey ||
                            savedState.dirtyRevision > 0 ||
                            !savedNode ||
                            resolveScriptNodeText(savedNode.data) !== trimmed
                        )
                            throw new Error(
                                translate('components.supporting.hooks.studio.use.script.node.save.d5a8a12c')
                            )
                    } catch (error) {
                        message.error(
                            error instanceof Error
                                ? error.message
                                : translate('components.supporting.hooks.studio.use.script.node.save.f0157b59')
                        )
                        return false
                    }
                }
                message.success(
                    plainText
                        ? translate('components.supporting.hooks.studio.use.script.node.save.5f9145e7')
                        : translate('components.supporting.hooks.studio.use.script.node.save.1dd6f9f2')
                )
                return true
            })
        },
        [canvasRuntime, flowBinding, nodeId, plainText, runtime, updateNodeData, translate]
    )
}
