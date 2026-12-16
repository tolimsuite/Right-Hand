'use client'

import {useTranslation} from '@/locales'
import {useCallback, useEffect, useMemo, useRef, useState} from 'react'
import {AppstoreOutlined, CloseOutlined} from '@ant-design/icons'
import {message} from 'antd'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {useUiStore} from '@/stores/canvas/ui'
import type {CanvasNode, ImageEditSession} from '@/types'
import {
    buildGridStoryboardPayload,
    resolveGridStoryboardNodePosition,
    uniqueGridCells,
    uploadSelectedGridCells
} from '@/utils/studio/image-grid-storyboard'
import {runRequestSingleFlight} from '@/utils/studio/request-single-flight'
import {loadCanvasImage} from '@/utils/studio/canvas-image-load'
import {placeNodeWithoutOverlap, toNodeRect} from '@/utils/studio/node-placement'
import '@/components/studio/composer/studio-image-ai-tools-styles'

export function ImageGridBottomToolbar({nodeId}: {nodeId: string}) {
    const session = useUiStore((state) => state.imageEditSession)
    const node = useUiStore((state) => state.nodes.find((item) => item.id === nodeId))
    if (!session || session.mode !== 'grid' || session.nodeId !== nodeId || !node) return null
    return <ImageGridBottomToolbarInner node={node} session={session} />
}

function ImageGridBottomToolbarInner({node, session}: {node: CanvasNode; session: ImageEditSession}) {
    const translate = useTranslation()
    const closeImageEditSession = useUiStore((state) => state.closeImageEditSession)
    const addNode = useUiStore((state) => state.addNode)
    const canvasRuntime = useCanvasProjectRuntime()
    const [busy, setBusy] = useState(false)
    const busyRef = useRef(false)
    const [sourceSize, setSourceSize] = useState<{width: number; height: number} | null>(null)
    const regionMode = canvasRuntime && session.splitMode === 'REGIONS'

    useEffect(() => {
        if (!regionMode || !node.data.mediaUrl) return
        let active = true
        void loadCanvasImage(node.data.mediaUrl)
            .then((image) => {
                if (active) setSourceSize({width: image.width, height: image.height})
                image.dispose()
            })
            .catch(() => {
                if (active) setSourceSize(null)
            })
        return () => {
            active = false
        }
    }, [regionMode, node.data.mediaUrl])

    const rows = Math.max(1, session.gridRows ?? 1)
    const columns = Math.max(1, session.gridColumns ?? 1)
    const selected = useMemo(() => uniqueGridCells(session.selectedCells ?? []), [session.selectedCells])
    const gridLabel = selected.length
        ? `${rows}×${columns}`
        : translate('components.canvas.node.image.image.grid.chrome.0729e8b7')

    const createStoryboard = useCallback(async () => {
        if (busyRef.current) return
        if (!node.data.mediaUrl) {
            message.warning(translate('components.canvas.node.image.image.grid.chrome.9657b90a'))
            return
        }
        if (!regionMode && !selected.length) {
            message.warning(translate('components.canvas.node.image.image.grid.chrome.f380f51f'))
            return
        }
        if (canvasRuntime && !canvasRuntime.canMutate) {
            message.warning(translate('components.canvas.node.image.image.grid.chrome.b8361986'))
            return
        }
        busyRef.current = true
        setBusy(true)
        const scopeKey = useUiStore.getState().scopeKey
        let targetId: string | null = null
        let resultReady = false
        try {
            if (regionMode) {
                if (!session.regionSelected || !sourceSize || !canvasRuntime)
                    throw new Error(translate('components.canvas.node.image.image.grid.chrome.bb356922'))
                const left = Math.round(session.rect.x * sourceSize.width)
                const top = Math.round(session.rect.y * sourceSize.height)
                const right = Math.round((session.rect.x + session.rect.w) * sourceSize.width)
                const bottom = Math.round((session.rect.y + session.rect.h) * sourceSize.height)
                const region = {x: left, y: top, width: right - left, height: bottom - top}
                if (
                    region.width < 1 ||
                    region.height < 1 ||
                    left < 0 ||
                    top < 0 ||
                    right > sourceSize.width ||
                    bottom > sourceSize.height
                ) {
                    throw new Error(translate('components.canvas.node.image.image.grid.chrome.31c5a68a'))
                }
                await runRequestSingleFlight(
                    `image-region:${useUiStore.getState().scopeKey}:${node.id}:${JSON.stringify(region)}`,
                    async () => {
                        const position = placeNodeWithoutOverlap(
                            {x: node.position.x + 310, y: node.position.y},
                            {width: 240, height: 180},
                            useUiStore.getState().nodes.map(toNodeRect)
                        )
                        targetId = addNode(
                            'image',
                            position,
                            {
                                title: translate('components.canvas.node.image.image.grid.chrome.8eb2b7b0', {
                                    p0: node.data.title ?? ''
                                }),
                                subtitle: translate('components.canvas.node.image.image.grid.chrome.3c645341', {
                                    p0: node.data.title ?? ''
                                }),
                                zoneId: node.data.zoneId,
                                status: 'generating',
                                mediaKind: 'image',
                                imagePurpose: 'crop',
                                prompt: node.data.prompt,
                                composerHidden: true,
                                canvasTransient: true,
                                resultSummary: translate('components.canvas.node.image.image.grid.chrome.f1c123c5')
                            },
                            {nodeId: node.id, role: 'source', kind: 'reference'}
                        )
                        closeImageEditSession(session)
                        const result = await canvasRuntime.splitImageRegion(node.id, region)
                        const output = result.outputs[0]
                        if (!output?.resourceId || result.outputs.length !== 1)
                            throw new Error(translate('components.canvas.node.image.image.grid.chrome.36aaf398'))
                        const store = useUiStore.getState()
                        if (store.scopeKey !== scopeKey || !store.nodes.some((item) => item.id === targetId)) return
                        const source = store.nodes.find((item) => item.id === node.id)
                        if (!source || source.data.mediaUrl !== node.data.mediaUrl)
                            throw new Error(translate('components.canvas.node.image.image.grid.chrome.865e523d'))
                        const sourceResourceId = canvasRuntime
                            .nodeResources(node.id)
                            .find(
                                (item) => item.mediaType === 'IMAGE' && item.resourceUrl === source.data.mediaUrl
                            )?.resourceId
                        if (!sourceResourceId)
                            throw new Error(translate('components.canvas.node.image.image.grid.chrome.1b2ffaee'))
                        store.updateNodeData(targetId!, {
                            status: 'success',
                            canvasTransient: false,
                            errorMessage: undefined,
                            mediaUrl: output.resourceUrl,
                            mediaAspectRatio: output.width / output.height,
                            canvasResourceIds: [String(output.resourceId)],
                            canvasPrimaryResourceId: String(output.resourceId),
                            imageSplitOrigin: {
                                sourceNodeId: source.id,
                                sourceResourceId: String(sourceResourceId),
                                x: output.x,
                                y: output.y,
                                width: output.width,
                                height: output.height
                            },
                            resultSummary: translate('components.canvas.node.image.image.grid.chrome.dbaef63d')
                        })
                        resultReady = true
                        await canvasRuntime.saveNow()
                    }
                )
                if (resultReady) message.success(translate('components.canvas.node.image.image.grid.chrome.c39dd07a'))
                closeImageEditSession(session)
                return
            }
            await runRequestSingleFlight(
                `image-grid-group:${useUiStore.getState().scopeKey}:${node.id}:${rows}x${columns}:${JSON.stringify(selected)}`,
                async () => {
                    const position = resolveGridStoryboardNodePosition(node)
                    targetId = addNode(
                        'image',
                        position,
                        {
                            title: translate('components.canvas.node.image.image.grid.chrome.8ffffc74', {
                                p0: node.data.title ?? ''
                            }),
                            subtitle: translate('components.canvas.node.image.image.grid.chrome.b890638c', {
                                p0: node.data.title ?? ''
                            }),
                            zoneId: node.data.zoneId,
                            status: 'generating',
                            mediaKind: 'image',
                            imagePurpose: 'grid_storyboard',
                            prompt: node.data.prompt,
                            storyboardId: node.data.storyboardId,
                            generationOptions: node.data.generationOptions,
                            composerHidden: true,
                            canvasTransient: true,
                            resultSummary: translate('components.canvas.node.image.image.grid.chrome.2433f32b')
                        },
                        {nodeId: node.id, role: 'source', kind: 'reference'}
                    )
                    closeImageEditSession(session)
                    const uploads = canvasRuntime
                        ? (await canvasRuntime.splitImage(node.id, rows, columns, selected)).outputs.map((item) => ({
                              row: item.row!,
                              col: item.col!,
                              mediaUrl: item.resourceUrl,
                              resourceId: String(item.resourceId),
                              mediaAspectRatio: item.width / item.height,
                              title: `${item.row! + 1}-${item.col! + 1}`
                          }))
                        : await uploadSelectedGridCells(node.data.mediaUrl!, rows, columns, selected, node.data.title)
                    if (uploads.length !== selected.length)
                        throw new Error(translate('components.canvas.node.image.image.grid.chrome.c25af329'))
                    const store = useUiStore.getState()
                    if (store.scopeKey !== scopeKey || !store.nodes.some((item) => item.id === targetId)) return
                    const source = store.nodes.find((item) => item.id === node.id)
                    if (!source) throw new Error(translate('components.canvas.node.image.image.grid.chrome.b3c8d4cf'))
                    if (source.data.mediaUrl !== node.data.mediaUrl)
                        throw new Error(translate('components.canvas.node.image.image.grid.chrome.9cf99c2c'))
                    const payload = buildGridStoryboardPayload({
                        rows,
                        columns,
                        sourceNode: source,
                        filled: uploads
                    })
                    store.updateNodeData(targetId!, {
                        title: payload.title,
                        subtitle: payload.subtitle,
                        status: 'success',
                        canvasTransient: false,
                        errorMessage: undefined,
                        mediaAspectRatio: source.data.mediaAspectRatio,
                        canvasResourceIds: uploads.flatMap((item) => (item.resourceId ? [item.resourceId] : [])),
                        gridStoryboard: payload.gridStoryboard,
                        resultSummary: payload.subtitle
                    })
                    resultReady = true
                    if (canvasRuntime) await canvasRuntime.saveNow()
                }
            )
            if (resultReady) message.success(translate('components.canvas.node.image.image.grid.chrome.870bff92'))
            closeImageEditSession(session)
        } catch (error: unknown) {
            const errorMessage =
                (error as Error)?.message || translate('components.canvas.node.image.image.grid.chrome.c0bd18da')
            const store = useUiStore.getState()
            if (store.scopeKey !== scopeKey) return
            if (!resultReady && targetId && store.nodes.some((item) => item.id === targetId)) {
                store.updateNodeData(targetId, {status: 'failed', errorMessage, resultSummary: errorMessage})
            }
            message.error(
                resultReady
                    ? translate('components.canvas.node.image.image.grid.chrome.4029ff2f', {p0: errorMessage ?? ''})
                    : errorMessage
            )
        } finally {
            busyRef.current = false
            setBusy(false)
        }
    }, [
        addNode,
        canvasRuntime,
        closeImageEditSession,
        columns,
        node,
        rows,
        selected,
        regionMode,
        session.regionSelected,
        session.rect,
        sourceSize,
        translate
    ])

    return (
        <div className="image-tool-bar image-tool-bar--grid image-tool-bar--chrome">
            <button
                type="button"
                aria-label={translate('components.canvas.node.image.image.grid.chrome.178c3e48')}
                onClick={() => closeImageEditSession()}
            >
                <CloseOutlined />
            </button>
            <span className="image-tool-bar__divider" />
            <span className="image-tool-bar__ghost-label">
                <AppstoreOutlined aria-hidden />
                {regionMode ? translate('components.canvas.node.image.image.grid.chrome.4f0684e8') : gridLabel}
            </span>
            <button
                type="button"
                className="image-tool-bar__chip is-primary"
                disabled={
                    busy ||
                    (regionMode ? !session.regionSelected || !sourceSize : !selected.length) ||
                    Boolean(canvasRuntime && !canvasRuntime.canMutate)
                }
                onClick={() => {
                    void createStoryboard()
                }}
            >
                {regionMode
                    ? translate('components.canvas.node.image.image.grid.chrome.1a12c7e0')
                    : translate('components.canvas.node.image.image.grid.chrome.5c3fe56f')}
            </button>
        </div>
    )
}
