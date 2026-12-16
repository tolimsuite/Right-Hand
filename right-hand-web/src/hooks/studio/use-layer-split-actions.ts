'use client'

import {useTranslation} from '@/locales'
import {requestNodeToolFocus} from '@/utils/studio/canvas-focus'

import {useCallback} from 'react'
import {message} from 'antd'
import {useCreationStore} from '@/stores/canvas/creation'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {createTask, useUiStore} from '@/stores/canvas/ui'
import type {CanvasNode} from '@/types'
import {userLayerMerge, userLayerSplit} from '@/utils/business/media'
import {placeNodeWithoutOverlap, toNodeRect} from '@/utils/studio/node-placement'
import {nodeToComposerRef} from '@/utils/studio/reference-picker'
import {buildLayerExtractNodeData} from '@/utils/studio/layer-separation'
import {buildLayerSplitRequest} from '@/utils/studio/layer-split'
import {applyLayerSplitSuccess} from '@/utils/studio/layer-split-submit'
import {createId} from '@/utils/studio/graph'
import {recoverRemoteTask} from '@/utils/studio/remote-task-recovery'
import {remoteMediaUrlProblem, requireSafeMediaUrl} from '@/utils/media-url-policy'
import {fetchMediaBlob} from '@/utils/media-fetch'
import {loadCanvasImage} from '@/utils/studio/canvas-image-load'
import {createOperationInputHash, isOperationInputCurrent} from '@/utils/studio/operation-run'
import {runRequestSingleFlight} from '@/utils/studio/request-single-flight'

async function mapWithConcurrency<T, R>(
    items: T[],
    concurrency: number,
    mapper: (item: T, index: number) => Promise<R>
): Promise<R[]> {
    const result = new Array<R>(items.length)
    let cursor = 0
    await Promise.all(
        Array.from({length: Math.min(concurrency, items.length)}, async () => {
            while (cursor < items.length) {
                const index = cursor++
                result[index] = await mapper(items[index]!, index)
            }
        })
    )
    return result
}

export function useLayerSplitActions(sourceNode: CanvasNode) {
    const translate = useTranslation()
    const canvasRuntime = useCanvasProjectRuntime()
    const projectId = useCreationStore((state) => state.currentProjectId)
    const addNode = useUiStore((state) => state.addNode)
    const addConnection = useUiStore((state) => state.addConnection)
    const selectNodes = useUiStore((state) => state.selectNodes)
    const updateNodeData = useUiStore((state) => state.updateNodeData)
    const closeLayerSplitSession = useUiStore((state) => state.closeLayerSplitSession)

    const focusNode = useCallback((nodeId: string) => {
        requestNodeToolFocus(nodeId)
    }, [])

    const startSplit = useCallback(async () => {
        if (!sourceNode.data.mediaUrl) {
            message.warning(translate('components.supporting.hooks.studio.use.layer.split.actions.9657b90a'))
            return
        }
        const mediaProblem = remoteMediaUrlProblem(sourceNode.data.mediaUrl)
        if (mediaProblem) {
            message.warning(mediaProblem)
            return
        }
        const session = useUiStore.getState().layerSplitSession
        if (!session || session.nodeId !== sourceNode.id) {
            message.warning(translate('components.supporting.hooks.studio.use.layer.split.actions.a7a52d98'))
            return
        }

        const body = buildLayerSplitRequest({
            image: sourceNode.data.mediaUrl,
            projectId: projectId && projectId > 0 ? projectId : undefined,
            regions: session.regions,
            draftPrompt: session.draftPrompt
        })

        const occupied = useUiStore.getState().nodes.map((item) => toNodeRect(item))
        const desired = {x: sourceNode.position.x + 310, y: sourceNode.position.y}
        const position = placeNodeWithoutOverlap(desired, {width: 240, height: 180}, occupied)
        const resultId = addNode('image', position, {
            title: translate('components.supporting.hooks.studio.use.layer.split.actions.b24494e8'),
            subtitle: translate('components.supporting.hooks.studio.use.layer.split.actions.2ab4dc16', {
                p0: sourceNode.data.title ?? ''
            }),
            zoneId: sourceNode.data.zoneId,
            status: 'generating',
            mediaKind: 'image',
            imagePurpose: 'layer_separation',
            prompt: sourceNode.data.prompt,
            storyboardId: sourceNode.data.storyboardId,
            composerHidden: true,
            composerRefs: [nodeToComposerRef(sourceNode)],
            imageToolOptions: {sourceNodeId: sourceNode.id},
            resultSummary: translate('components.supporting.hooks.studio.use.layer.split.actions.5ed3480b')
        })
        addConnection({source: sourceNode.id, target: resultId, sourceHandle: null, targetHandle: null}, 'reference')
        selectNodes([resultId])
        closeLayerSplitSession()
        window.requestAnimationFrame(() => focusNode(resultId))

        const scopeKey = useUiStore.getState().scopeKey
        const operationRunId = createId('layer-split-run')
        useUiStore.getState().updateNodeData(resultId, {operationRunId}, false)
        useUiStore.getState().updateNodeData(sourceNode.id, {operationRunId}, false)
        const inputNodeIds = [sourceNode.id, resultId]
        const inputSnapshotHash = createOperationInputHash(scopeKey, inputNodeIds)
        try {
            const data = await userLayerSplit(body)
            const store = useUiStore.getState()
            if (
                store.scopeKey !== scopeKey ||
                !store.nodes.some((item) => item.id === resultId && item.data.operationRunId === operationRunId) ||
                !store.nodes.some((item) => item.id === sourceNode.id && item.data.operationRunId === operationRunId) ||
                !isOperationInputCurrent(scopeKey, inputSnapshotHash, inputNodeIds)
            ) {
                const currentResult = store.nodes.find((item) => item.id === resultId)
                if (currentResult?.data.operationRunId === operationRunId) {
                    store.updateNodeData(
                        resultId,
                        {
                            operationRunId: undefined,
                            status: currentResult.data.mediaUrl ? 'success' : 'empty',
                            resultSummary: translate(
                                'components.supporting.hooks.studio.use.layer.split.actions.ab65c2ab'
                            )
                        },
                        false
                    )
                }
                const currentSource = store.nodes.find((item) => item.id === sourceNode.id)
                if (currentSource?.data.operationRunId === operationRunId) {
                    store.updateNodeData(sourceNode.id, {operationRunId: undefined}, false)
                }
                return
            }

            if (!data.backgroundUrl || !Array.isArray(data.layers) || data.layers.length === 0) {
                if (data.taskId) {
                    const remoteTaskId = Number(data.taskId)
                    const localTaskId = `layer-split-${remoteTaskId}`
                    const task = createTask(
                        translate('components.supporting.hooks.studio.use.layer.split.actions.8bc74bac', {
                            p0: sourceNode.data.title ?? ''
                        }),
                        {
                            id: localTaskId,
                            nodeId: resultId,
                            targetNodeIds: [sourceNode.id, resultId],
                            runId: operationRunId,
                            remoteTaskId,
                            resultKind: 'layer_split',
                            inputSnapshotHash,
                            inputNodeIds,
                            stage: translate('components.supporting.hooks.studio.use.layer.split.actions.a1888caf'),
                            progress: 0,
                            status: 'running'
                        }
                    )
                    store.upsertTask(task)
                    store.updateNodeData(resultId, {
                        status: 'generating',
                        resultSummary: translate('components.supporting.hooks.studio.use.layer.split.actions.5ed3480b'),
                        imageToolOptions: {
                            ...(store.nodes.find((item) => item.id === resultId)?.data.imageToolOptions ?? {}),
                            sourceNodeId: sourceNode.id
                        }
                    })
                    message.info(translate('components.supporting.hooks.studio.use.layer.split.actions.3ce6b0c8'))
                    void recoverRemoteTask(task).catch(() => {
                        if (useUiStore.getState().scopeKey === scopeKey) {
                            useUiStore.getState().patchTask(localTaskId, {
                                status: 'waiting',
                                stage: translate('components.supporting.hooks.studio.use.layer.split.actions.7482f740')
                            })
                        }
                    })
                    return
                }
                store.updateNodeData(resultId, {
                    status: 'failed',
                    errorMessage: translate('components.supporting.hooks.studio.use.layer.split.actions.4e0041cc'),
                    resultSummary: translate('components.supporting.hooks.studio.use.layer.split.actions.fdf9d391')
                })
                message.error(translate('components.supporting.hooks.studio.use.layer.split.actions.4e0041cc'))
                return
            }

            let normalizedData = {
                ...data,
                backgroundUrl: requireSafeMediaUrl(data.backgroundUrl),
                layers: data.layers.map((layer) => ({
                    ...layer,
                    mediaUrl: requireSafeMediaUrl(layer.mediaUrl)
                }))
            }
            if (canvasRuntime) {
                const register = async (url: string, name: string) => {
                    const blob = await fetchMediaBlob(url)
                    if (!blob)
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.layer.split.actions.3b7c870c')
                        )
                    const file = new File([blob], name + '.png', {type: blob.type || 'image/png'})
                    return canvasRuntime.uploadResource(file, 'IMAGE')
                }
                const background = normalizedData.backgroundResourceId
                    ? null
                    : await register(normalizedData.backgroundUrl, 'layer-background')
                const layers = await mapWithConcurrency(normalizedData.layers, 3, async (layer, index) => {
                    if (layer.resourceId) return layer
                    const resource = await register(layer.mediaUrl, 'layer-' + index)
                    return {...layer, resourceId: String(resource.resourceId), mediaUrl: resource.resourceUrl}
                })
                let canvasWidth = normalizedData.canvasWidth
                let canvasHeight = normalizedData.canvasHeight
                if (!canvasWidth || !canvasHeight) {
                    const image = await loadCanvasImage(background?.resourceUrl || normalizedData.backgroundUrl)
                    try {
                        canvasWidth = image.width
                        canvasHeight = image.height
                    } finally {
                        image.dispose()
                    }
                }
                normalizedData = {
                    ...normalizedData,
                    backgroundResourceId: normalizedData.backgroundResourceId || String(background?.resourceId || ''),
                    backgroundUrl: background?.resourceUrl || normalizedData.backgroundUrl,
                    canvasWidth,
                    canvasHeight,
                    layers
                }
            }
            const {sourcePatch, resultPatch} = applyLayerSplitSuccess({
                sourceNodeId: sourceNode.id,
                resultNodeId: resultId,
                data: normalizedData
            })
            store.updateNodeData(sourceNode.id, {...sourcePatch, operationRunId: undefined})
            store.updateNodeData(resultId, {...resultPatch, operationRunId: undefined})
            store.selectNodes([resultId])
            if (canvasRuntime) await canvasRuntime.saveNow()
            message.success(translate('components.supporting.hooks.studio.use.layer.split.actions.44dbceb3'))
        } catch (error: unknown) {
            const store = useUiStore.getState()
            if (
                store.scopeKey !== scopeKey ||
                !store.nodes.some((item) => item.id === resultId && item.data.operationRunId === operationRunId)
            )
                return
            const errorMessage =
                (error as Error)?.message ||
                translate('components.supporting.hooks.studio.use.layer.split.actions.25587b33')
            store.updateNodeData(resultId, {
                status: 'failed',
                operationRunId: undefined,
                errorMessage,
                resultSummary: translate('components.supporting.hooks.studio.use.layer.split.actions.fdf9d391')
            })
            const latestSource = store.nodes.find((item) => item.id === sourceNode.id)
            if (latestSource?.data.operationRunId === operationRunId) {
                store.updateNodeData(sourceNode.id, {operationRunId: undefined}, false)
            }
            message.error(errorMessage)
        }
    }, [
        addConnection,
        addNode,
        canvasRuntime,
        closeLayerSplitSession,
        focusNode,
        projectId,
        selectNodes,
        sourceNode,
        translate
    ])

    const cancelSplit = useCallback(
        (resultNodeId: string) => {
            updateNodeData(resultNodeId, {
                status: 'failed',
                errorMessage: translate('components.supporting.hooks.studio.use.layer.split.actions.212e800b'),
                resultSummary: translate('components.supporting.hooks.studio.use.layer.split.actions.212e800b')
            })
        },
        [updateNodeData, translate]
    )

    const mergeLayers = useCallback(
        async (resultNode: CanvasNode) => {
            const state = resultNode.data.layerSeparation
            if (!state || state.layers.length === 0) {
                message.warning(translate('components.supporting.hooks.studio.use.layer.split.actions.c8c8989d'))
                return false
            }
            const operationKey = `${useUiStore.getState().scopeKey}:${resultNode.id}:layer-merge`
            return runRequestSingleFlight(operationKey, async () => {
                try {
                    if (canvasRuntime) {
                        if (!canvasRuntime.canMutate)
                            throw new Error(
                                translate('components.supporting.hooks.studio.use.layer.split.actions.66017b87')
                            )
                        const data = await canvasRuntime.mergeImageLayers(resultNode.id)
                        const current = useUiStore.getState().nodes.find((item) => item.id === resultNode.id)
                        if (!current?.data.layerSeparation)
                            throw new Error(
                                translate('components.supporting.hooks.studio.use.layer.split.actions.9ebc39d1')
                            )
                        const occupied = useUiStore.getState().nodes.map((item) => toNodeRect(item))
                        const desired = {x: current.position.x + 310, y: current.position.y}
                        const position = placeNodeWithoutOverlap(desired, {width: 240, height: 180}, occupied)
                        const newId = addNode('image', position, {
                            title:
                                current.data.title +
                                translate('components.supporting.hooks.studio.use.layer.split.actions.6915a5c6'),
                            subtitle:
                                translate('components.supporting.hooks.studio.use.layer.split.actions.0eb3832e') +
                                current.data.title +
                                translate('components.supporting.hooks.studio.use.layer.split.actions.5655e53e'),
                            zoneId: current.data.zoneId,
                            storyboardId: current.data.storyboardId,
                            status: 'success',
                            mediaKind: 'image',
                            imagePurpose: 'generic',
                            prompt: current.data.prompt,
                            composerHidden: true,
                            mediaUrl: data.resourceUrl,
                            canvasResourceIds: [String(data.resourceId)],
                            canvasPrimaryResourceId: String(data.resourceId),
                            resultSummary: translate(
                                'components.supporting.hooks.studio.use.layer.split.actions.bb9478de'
                            )
                        })
                        addConnection(
                            {
                                source: current.id,
                                target: newId,
                                sourceHandle: null,
                                targetHandle: null
                            },
                            'reference'
                        )
                        selectNodes([newId])
                        window.requestAnimationFrame(() => focusNode(newId))
                        await canvasRuntime.saveNow()
                        message.success(
                            translate('components.supporting.hooks.studio.use.layer.split.actions.a12d3cb9')
                        )
                        return true
                    }
                    const data = await userLayerMerge({
                        backgroundUrl: state.backgroundUrl,
                        layers: state.layers.map((layer) => ({
                            id: layer.id,
                            mediaUrl: layer.mediaUrl,
                            transform: {
                                rect: {...layer.transform.rect},
                                rotationDeg: layer.transform.rotationDeg,
                                flipX: layer.transform.flipX,
                                flipY: layer.transform.flipY
                            }
                        }))
                    })
                    if (!data.mediaUrl)
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.layer.split.actions.a858e69a')
                        )
                    updateNodeData(resultNode.id, {
                        mediaUrl: data.mediaUrl,
                        mediaKind: 'image',
                        status: 'success',
                        layerSeparation: undefined,
                        imagePurpose: 'generic',
                        composerHidden: true,
                        resultSummary: translate('components.supporting.hooks.studio.use.layer.split.actions.bb9478de'),
                        errorMessage: undefined
                    })
                    message.success(translate('components.supporting.hooks.studio.use.layer.split.actions.a12d3cb9'))
                    return true
                } catch (error: unknown) {
                    message.error(
                        (error as Error)?.message ||
                            translate('components.supporting.hooks.studio.use.layer.split.actions.349883db')
                    )
                    return false
                }
            })
        },
        [addConnection, addNode, canvasRuntime, focusNode, selectNodes, updateNodeData, translate]
    )

    const extractLayerToNode = useCallback(
        async (resultNode: CanvasNode, layerId: string) => {
            const layer = resultNode.data.layerSeparation?.layers.find((item) => item.id === layerId)
            if (!layer?.mediaUrl) return null
            if (canvasRuntime && !layer.resourceId) {
                message.error(translate('components.supporting.hooks.studio.use.layer.split.actions.a995f04b'))
                return null
            }
            const operationKey = `${useUiStore.getState().scopeKey}:${resultNode.id}:${layerId}:layer-extract`
            return runRequestSingleFlight(operationKey, async () => {
                try {
                    if (canvasRuntime && !canvasRuntime.canMutate)
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.layer.split.actions.66017b87')
                        )
                    const occupied = useUiStore.getState().nodes.map((item) => toNodeRect(item))
                    const desired = {x: resultNode.position.x + 310, y: resultNode.position.y}
                    const position = placeNodeWithoutOverlap(desired, {width: 240, height: 180}, occupied)
                    const newId = addNode('image', position, {
                        ...buildLayerExtractNodeData(layer),
                        zoneId: resultNode.data.zoneId,
                        storyboardId: resultNode.data.storyboardId,
                        subtitle:
                            translate('components.supporting.hooks.studio.use.layer.split.actions.0eb3832e') +
                            resultNode.data.title +
                            translate('components.supporting.hooks.studio.use.layer.split.actions.39164493')
                    })
                    addConnection(
                        {
                            source: resultNode.id,
                            target: newId,
                            sourceHandle: null,
                            targetHandle: null
                        },
                        'reference'
                    )
                    selectNodes([newId])
                    window.requestAnimationFrame(() => focusNode(newId))
                    if (canvasRuntime) await canvasRuntime.saveNow()
                    return newId
                } catch (error: unknown) {
                    message.error(
                        (error as Error)?.message ||
                            translate('components.supporting.hooks.studio.use.layer.split.actions.1fd65731')
                    )
                    return null
                }
            })
        },
        [addConnection, addNode, canvasRuntime, focusNode, selectNodes, translate]
    )

    return {
        startSplit,
        cancelSplit,
        mergeLayers,
        extractLayerToNode
    }
}
