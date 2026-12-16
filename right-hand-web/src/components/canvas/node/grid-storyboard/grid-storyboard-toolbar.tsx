'use client'

import {useTranslation} from '@/locales'
import {CanvasPopover} from '../../chrome/canvas-popover'
import {forwardRef, memo, useCallback, useImperativeHandle, useMemo, useRef, useState} from 'react'
import {
    AppstoreOutlined,
    ColumnWidthOutlined,
    DeleteOutlined,
    GroupOutlined,
    NumberOutlined,
    ScissorOutlined,
    UngroupOutlined
} from '@ant-design/icons'
import {message} from 'antd'
import {StudioComposerChip} from '@/components/studio/composer/studio-composer-chip'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {useUiStore} from '@/stores/canvas/ui'
import type {CanvasNode} from '@/types'
import {uploadImageToOssWithToast} from '@/utils/oss-upload'
import {
    clearGridStoryboardMedia,
    filledGridStoryboardCells,
    resolveGridStoryboardReferenceSource,
    spawnGridStoryboardChildNodes,
    stitchGridStoryboardToFile
} from '@/utils/studio/image-grid-storyboard'
import {resizeGridStoryboard} from '@/utils/studio/image-grid-session'
import {placeNodeWithoutOverlap, toNodeRect} from '@/utils/studio/node-placement'
import {nodeDimensions} from '@/utils/studio/node-lod'
import {CROP_ASPECT_RATIOS} from '@/utils/studio/image-ai-tools'
import {type MediaToolbarRect, placeNodeMediaToolbar} from '@/utils/studio/node-media-toolbar'
import {CanvasDropdownPopover} from '../../chrome/canvas-dropdown-menu'
import {CanvasToolbarButton} from '../../chrome/canvas-toolbar-button'
import {GridSplitMenu} from './grid-split-menu'
import '@/components/studio/composer/studio-image-ai-tools-styles'

export interface GridStoryboardToolbarHandle {
    reposition: (selectionRect: MediaToolbarRect, viewportRect: MediaToolbarRect) => void
}

export const GridStoryboardToolbar = memo(
    forwardRef<GridStoryboardToolbarHandle>(function GridStoryboardToolbar(_, ref) {
        const translate = useTranslation()
        const elementRef = useRef<HTMLDivElement>(null)
        const selectedNodeIds = useUiStore((state) => state.selectedNodeIds)
        const canvasRuntime = useCanvasProjectRuntime()
        const nodes = useUiStore((state) => state.nodes)
        const updateNodeData = useUiStore((state) => state.updateNodeData)
        const addNode = useUiStore((state) => state.addNode)
        const deleteNodes = useUiStore((state) => state.deleteNodes)
        const groupNodes = useUiStore((state) => state.groupNodes)
        const [gridMenuOpen, setGridMenuOpen] = useState(false)
        const [ratioOpen, setRatioOpen] = useState(false)
        const [busy, setBusy] = useState(false)
        const stitchBusyRef = useRef(false)

        const node = useMemo(() => {
            if (selectedNodeIds.length !== 1) return undefined
            const hit = nodes.find((item) => item.id === selectedNodeIds[0])
            if (!hit || hit.data.imagePurpose !== 'grid_storyboard' || !hit.data.gridStoryboard) return undefined
            return hit
        }, [nodes, selectedNodeIds])

        useImperativeHandle(
            ref,
            () => ({
                reposition(selectionRect, viewportRect) {
                    const element = elementRef.current
                    if (!element) return
                    const measured = element.getBoundingClientRect()
                    const position = placeNodeMediaToolbar(selectionRect, viewportRect, {
                        width: Math.max(measured.width, 220),
                        height: Math.max(measured.height, 40)
                    })
                    element.style.left = `${position.left}px`
                    element.style.top = `${position.top}px`
                }
            }),
            []
        )

        const storyboard = node?.data.gridStoryboard
        const ratio = storyboard?.aspectRatio ?? 'original'
        const ratioLabel = CROP_ASPECT_RATIOS.find((item) => item.value === ratio)?.label ?? ratio

        const ratioItems = useMemo(
            () =>
                CROP_ASPECT_RATIOS.filter((item) => item.value !== 'custom').map((item) => ({
                    key: item.value,
                    label: item.label
                })),
            []
        )

        const patchStoryboard = useCallback(
            (patch: Partial<NonNullable<CanvasNode['data']['gridStoryboard']>>) => {
                if (!node || !storyboard) return
                if (canvasRuntime && !canvasRuntime.canMutate) {
                    message.warning(
                        translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.e82418fd')
                    )
                    return
                }
                const next = {...storyboard, ...patch}
                updateNodeData(node.id, {
                    gridStoryboard: next,
                    canvasResourceIds: next.cells.flatMap((cell) => (cell.resourceId ? [cell.resourceId] : []))
                })
            },
            [canvasRuntime, node, storyboard, updateNodeData, translate]
        )

        const resizeGrid = useCallback(
            (rows: number, columns: number) => {
                if (!node || !storyboard) return
                setGridMenuOpen(false)
                patchStoryboard(resizeGridStoryboard(storyboard, rows, columns))
            },
            [node, patchStoryboard, storyboard]
        )

        const toggleSerial = useCallback(() => {
            if (!storyboard) return
            patchStoryboard({showSerial: !storyboard.showSerial})
        }, [patchStoryboard, storyboard])

        const clearCells = useCallback(() => {
            if (!storyboard) return
            patchStoryboard(clearGridStoryboardMedia(storyboard))
            message.success(translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.e5d49be2'))
        }, [patchStoryboard, storyboard, translate])

        const stitch = useCallback(async () => {
            if (!node || !storyboard || stitchBusyRef.current) return
            if (canvasRuntime && !canvasRuntime.canMutate) {
                message.warning(translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.e82418fd'))
                return
            }
            if (!filledGridStoryboardCells(storyboard).length) {
                message.warning(translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.eb234847'))
                return
            }
            stitchBusyRef.current = true
            setBusy(true)
            const scopeKey = useUiStore.getState().scopeKey
            const sourceGrid = JSON.stringify(storyboard)
            const size = nodeDimensions(node)
            const desired = {x: node.position.x + size.width + 48, y: node.position.y}
            const position = placeNodeWithoutOverlap(desired, {width: 240, height: 180}, nodes.map(toNodeRect))
            const targetId = addNode(
                'image',
                position,
                {
                    title: translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.1844c0b1', {
                        p0: node.data.title ?? ''
                    }),
                    subtitle: translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.123a664b', {
                        p0: node.data.title ?? ''
                    }),
                    zoneId: node.data.zoneId,
                    status: 'generating',
                    mediaKind: 'image',
                    imagePurpose: 'reference',
                    prompt: node.data.prompt,
                    storyboardId: node.data.storyboardId,
                    composerHidden: true,
                    canvasTransient: true,
                    resultSummary: translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.76a9c406')
                },
                {nodeId: node.id, role: 'source', kind: 'reference'}
            )
            let resultReady = false
            try {
                const file = await stitchGridStoryboardToFile(storyboard, node.data.title)
                const beforeUpload = useUiStore.getState()
                if (beforeUpload.scopeKey !== scopeKey || !beforeUpload.nodes.some((item) => item.id === targetId))
                    return
                if (
                    JSON.stringify(beforeUpload.nodes.find((item) => item.id === node.id)?.data.gridStoryboard) !==
                    sourceGrid
                ) {
                    throw new Error(
                        translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.238b0084')
                    )
                }
                const resource = canvasRuntime ? await canvasRuntime.uploadResource(file, 'IMAGE') : null
                const mediaUrl =
                    resource?.resourceUrl ||
                    (canvasRuntime ? null : await uploadImageToOssWithToast(file, () => undefined))
                if (!mediaUrl)
                    throw new Error(
                        translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.53ce3c10')
                    )
                const store = useUiStore.getState()
                if (store.scopeKey !== scopeKey || !store.nodes.some((item) => item.id === targetId)) return
                const source = store.nodes.find((item) => item.id === node.id)
                if (!source || JSON.stringify(source.data.gridStoryboard) !== sourceGrid)
                    throw new Error(
                        translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.238b0084')
                    )
                store.updateNodeData(targetId, {
                    status: 'success',
                    mediaUrl,
                    canvasTransient: false,
                    errorMessage: undefined,
                    ...(resource
                        ? {
                              canvasResourceIds: [String(resource.resourceId)],
                              canvasPrimaryResourceId: String(resource.resourceId)
                          }
                        : {}),
                    resultSummary: translate(
                        'components.canvas.node.grid.storyboard.grid.storyboard.toolbar.6368f7a5',
                        {
                            p0: storyboard.rows ?? '',
                            p1: storyboard.columns ?? ''
                        }
                    )
                })
                resultReady = true
                if (canvasRuntime) await canvasRuntime.saveNow()
                message.success(translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.fd8bcd4f'))
            } catch (error: unknown) {
                const errorMessage =
                    (error as Error)?.message ||
                    translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.905d1cf2')
                const store = useUiStore.getState()
                if (store.scopeKey !== scopeKey) return
                if (!resultReady && store.nodes.some((item) => item.id === targetId)) {
                    store.updateNodeData(targetId, {status: 'failed', errorMessage, resultSummary: errorMessage})
                }
                message.error(
                    resultReady
                        ? translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.20278edc', {
                              p0: errorMessage ?? ''
                          })
                        : errorMessage
                )
            } finally {
                stitchBusyRef.current = false
                setBusy(false)
            }
        }, [addNode, canvasRuntime, node, nodes, storyboard, translate])

        const ungroup = useCallback(() => {
            if (!node || !storyboard) return
            if (canvasRuntime && !canvasRuntime.canMutate) {
                message.warning(translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.e82418fd'))
                return
            }
            const spawns = spawnGridStoryboardChildNodes(
                node,
                nodes.filter((item) => item.id !== node.id)
            )
            if (!spawns.length) {
                message.warning(translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.91830c90'))
                return
            }
            const childIds: string[] = []
            const source = resolveGridStoryboardReferenceSource(node, nodes)
            for (const spawn of spawns) {
                childIds.push(
                    addNode(
                        spawn.kind,
                        spawn.position,
                        spawn.data,
                        source.id === node.id
                            ? undefined
                            : {
                                  nodeId: source.id,
                                  role: 'source',
                                  kind: 'reference'
                              }
                    )
                )
            }
            deleteNodes([node.id])
            if (canvasRuntime)
                void canvasRuntime
                    .saveNow()
                    .catch((error: unknown) =>
                        message.error(
                            (error as Error)?.message ||
                                translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.d8c2fedc')
                        )
                    )
            message.success(
                translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.e1f91045', {
                    p0: childIds.length ?? ''
                })
            )
        }, [addNode, canvasRuntime, deleteNodes, node, nodes, storyboard, translate])

        const convertToGroup = useCallback(() => {
            if (!node || !storyboard) return
            if (canvasRuntime && !canvasRuntime.canMutate) {
                message.warning(translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.e82418fd'))
                return
            }
            const spawns = spawnGridStoryboardChildNodes(
                node,
                nodes.filter((item) => item.id !== node.id)
            )
            if (spawns.length < 2) {
                message.warning(translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.28a116aa'))
                return
            }
            const childIds: string[] = []
            for (const spawn of spawns) {
                childIds.push(addNode(spawn.kind, spawn.position, spawn.data))
            }
            deleteNodes([node.id])
            groupNodes(childIds)
            if (canvasRuntime)
                void canvasRuntime
                    .saveNow()
                    .catch((error: unknown) =>
                        message.error(
                            (error as Error)?.message ||
                                translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.ef6780e1')
                        )
                    )
            message.success(translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.113e6c5b'))
        }, [addNode, canvasRuntime, deleteNodes, groupNodes, node, nodes, storyboard, translate])

        if (!node || !storyboard) return null

        return (
            <div
                ref={elementRef}
                className="grid-storyboard-toolbar canvas-glass-toolbar nodrag nowheel"
                role="toolbar"
                aria-label={translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.8571ff8d', {
                    p0: node.data.title ?? ''
                })}
                style={{left: -9999, top: 0}}
                onPointerDown={(event) => event.stopPropagation()}
            >
                <CanvasDropdownPopover
                    open={ratioOpen}
                    onOpenChange={setRatioOpen}
                    placement="bottom"
                    ariaLabel={translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.1f5ddb3c')}
                    activeKey={ratio}
                    items={ratioItems}
                    onSelect={(key) => patchStoryboard({aspectRatio: key})}
                    trigger={
                        <StudioComposerChip icon={<ColumnWidthOutlined />} label={ratioLabel} active={ratioOpen} />
                    }
                />
                <CanvasPopover
                    open={gridMenuOpen}
                    onOpenChange={setGridMenuOpen}
                    trigger="click"
                    placement="bottom"
                    arrow={false}
                    classNames={{root: 'composer-popover composer-popover--canvas canvas-dropdown-popover'}}
                    getPopupContainer={(trigger) => trigger.closest('.canvas') ?? document.body}
                    content={<GridSplitMenu onSelect={resizeGrid} />}
                >
                    <span className="node-media-toolbar__popover-anchor">
                        <CanvasToolbarButton
                            showLabel
                            caret
                            expanded={gridMenuOpen}
                            label={translate(
                                'components.canvas.node.grid.storyboard.grid.storyboard.toolbar.d7cbdf61',
                                {
                                    p0: storyboard.rows ?? '',
                                    p1: storyboard.columns ?? ''
                                }
                            )}
                            icon={<AppstoreOutlined aria-hidden />}
                            onClick={() => setGridMenuOpen(true)}
                        />
                    </span>
                </CanvasPopover>
                <CanvasToolbarButton
                    showLabel
                    label={translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.d40f34ae')}
                    icon={<ScissorOutlined aria-hidden />}
                    disabled={busy}
                    onClick={() => {
                        void stitch()
                    }}
                />
                <CanvasToolbarButton
                    showLabel
                    label={
                        storyboard.showSerial
                            ? translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.84f88e3c')
                            : translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.2dc89384')
                    }
                    icon={<NumberOutlined aria-hidden />}
                    active={storyboard.showSerial}
                    onClick={toggleSerial}
                />
                <CanvasToolbarButton
                    showLabel
                    label={translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.289268fd')}
                    icon={<DeleteOutlined aria-hidden />}
                    onClick={clearCells}
                />
                <CanvasToolbarButton
                    showLabel
                    label={translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.d9967805')}
                    icon={<GroupOutlined aria-hidden />}
                    onClick={convertToGroup}
                />
                <span className="canvas-glass-toolbar__divider" aria-hidden />
                <CanvasToolbarButton
                    showLabel
                    label={translate('components.canvas.node.grid.storyboard.grid.storyboard.toolbar.da2f0090')}
                    icon={<UngroupOutlined aria-hidden />}
                    onClick={ungroup}
                />
            </div>
        )
    })
)
