'use client'

import {useTranslation} from '@/locales'
import {useEffect} from 'react'
import {message} from 'antd'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {useUiStore} from '@/stores/canvas/ui'
import {canvasLayerSplitResult} from '@/utils/canvas/canvas-layer-split-result'
import {applyLayerSplitSuccess} from '@/utils/studio/layer-split-submit'

const inFlight = new Set<string>()

export function CanvasLayerSplitRecovery() {
    const translate = useTranslation()
    const runtime = useCanvasProjectRuntime()
    const tasks = useUiStore((state) => state.tasks)
    const scopeKey = useUiStore((state) => state.scopeKey)
    const workspaceId = String(runtime?.project?.workspace.workspaceId || '')
    const loadNodeHistory = runtime?.loadNodeHistory
    const saveNow = runtime?.saveNow

    useEffect(() => {
        if (!runtime?.canEdit || !workspaceId || !loadNodeHistory || !saveNow) return
        const candidates = useUiStore
            .getState()
            .nodes.filter(
                (node) =>
                    node.data.imagePurpose === 'layer_separation' &&
                    node.data.status === 'success' &&
                    node.data.canvasCurrentTaskId &&
                    !node.data.layerSeparation &&
                    node.data.imageToolOptions?.sourceNodeId
            )
            .map((node) => ({
                id: node.id,
                taskId: node.data.canvasCurrentTaskId!,
                sourceNodeId: node.data.imageToolOptions!.sourceNodeId!
            }))
        for (const candidate of candidates) {
            const key = `${workspaceId}:${candidate.id}:${candidate.taskId}`
            if (inFlight.has(key)) continue
            inFlight.add(key)
            void (async () => {
                try {
                    let data = null
                    for (let attempt = 0; attempt < 4; attempt++) {
                        const history = await loadNodeHistory(candidate.id)
                        data = canvasLayerSplitResult(history, candidate.taskId)
                        if (data) break
                        await new Promise((resolve) => window.setTimeout(resolve, 2000))
                    }
                    if (!data)
                        throw new Error(
                            translate('components.canvas.node.image.layer.split.canvas.layer.split.recovery.68d1d009')
                        )
                    const state = useUiStore.getState()
                    const node = state.nodes.find((item) => item.id === candidate.id)
                    if (
                        state.scopeKey !== scopeKey ||
                        !node ||
                        node.data.layerSeparation ||
                        node.data.canvasCurrentTaskId !== candidate.taskId
                    )
                        return
                    const {resultPatch} = applyLayerSplitSuccess({
                        sourceNodeId: candidate.sourceNodeId,
                        resultNodeId: candidate.id,
                        data
                    })
                    state.updateNodeData(candidate.id, resultPatch)
                    await saveNow()
                } catch (error: unknown) {
                    if (useUiStore.getState().scopeKey === scopeKey) {
                        message.error(
                            error instanceof Error
                                ? error.message
                                : translate(
                                      'components.canvas.node.image.layer.split.canvas.layer.split.recovery.7e8d8b55'
                                  )
                        )
                    }
                } finally {
                    inFlight.delete(key)
                }
            })()
        }
    }, [loadNodeHistory, runtime?.canEdit, saveNow, scopeKey, tasks, workspaceId])

    return null
}
