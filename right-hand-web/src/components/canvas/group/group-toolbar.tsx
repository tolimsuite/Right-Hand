'use client'

import {useTranslation} from '@/locales'
import {CanvasPopover} from '../chrome/canvas-popover'
import {forwardRef, memo, useCallback, useImperativeHandle, useMemo, useRef, useState} from 'react'
import {
    AppstoreOutlined,
    BorderOutlined,
    DownloadOutlined,
    FolderOutlined,
    OrderedListOutlined,
    PlayCircleOutlined,
    UngroupOutlined
} from '@ant-design/icons'
import {message} from 'antd'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {
    executeGroupImages,
    executeLegacyGroupImages,
    type GroupImageExecution
} from '@/hooks/studio/execute-group-images'
import {useUiStore} from '@/stores/canvas/ui'
import {downloadMediaFileWithToast} from '@/utils/media-file-download'
import {canMergeNodesToGridStoryboard, gridStoryboardMergeTooltip} from '@/utils/studio/group-storyboard-bridge'
import {isNodeBatchExecutable, listGroupDownloadableMedia} from '@/utils/studio/group-actions'
import type {Arrangement, SelectionScreenRect} from '@/utils/studio/selection-layout'
import {placeSelectionToolbar} from '@/utils/studio/selection-layout'
import {nodeMediaDownloadType} from '@/utils/studio/node-media'
import {CanvasDropdownPopover} from '../chrome/canvas-dropdown-menu'
import {CanvasToolbarButton} from '../chrome/canvas-toolbar-button'
import {CanvasTooltip} from '../chrome/canvas-tooltip'
import {GroupColorPicker} from './group-color-picker'
import {GroupExecutionDialog} from './group-execution-dialog'

export interface GroupToolbarHandle {
    reposition: (selectionRect: SelectionScreenRect, viewportRect: SelectionScreenRect) => void
}

function sameIdSet(a: string[], b: string[]): boolean {
    if (a.length !== b.length) return false
    const set = new Set(a)
    return b.every((id) => set.has(id))
}

type GroupExecution = {
    scopeKey: string
    groupId: string
    groupTitle: string
    rows: GroupImageExecution[]
    running: boolean
}

export const GroupToolbar = memo(
    forwardRef<GroupToolbarHandle, {visible: boolean}>(function GroupToolbar({visible}, ref) {
        const translate = useTranslation()
        const elementRef = useRef<HTMLDivElement>(null)
        const canvasRuntime = useCanvasProjectRuntime()
        const scopeKey = useUiStore((state) => state.scopeKey)
        const canvasMode = useUiStore((state) => state.canvasMode)
        const selectedNodeIds = useUiStore((state) => state.selectedNodeIds)
        const nodes = useUiStore((state) => state.nodes)
        const groups = useUiStore((state) => state.groups)
        const arrangeNodes = useUiStore((state) => state.arrangeNodes)
        const ungroupNodes = useUiStore((state) => state.ungroupNodes)
        const convertGroupToGridStoryboard = useUiStore((state) => state.convertGroupToGridStoryboard)
        const setGroupColor = useUiStore((state) => state.setGroupColor)
        const saveNodesToAssets = useUiStore((state) => state.saveNodesToAssets)
        const [colorOpen, setColorOpen] = useState(false)
        const [arrangeOpen, setArrangeOpen] = useState(false)
        const [busy, setBusy] = useState(false)
        const [execution, setExecution] = useState<GroupExecution | null>(null)
        const [reportOpen, setReportOpen] = useState(false)
        const activeExecution = useRef<GroupExecution | null>(null)

        const group = useMemo(
            () => (visible ? groups.find((item) => sameIdSet(item.childIds, selectedNodeIds)) : undefined),
            [groups, selectedNodeIds, visible]
        )
        const childNodes = useMemo(() => {
            if (!group) return []
            const idSet = new Set(group.childIds)
            return nodes.filter((node) => idSet.has(node.id))
        }, [group, nodes])
        const mergeCheck = useMemo(() => canMergeNodesToGridStoryboard(childNodes), [childNodes])
        const executableNodes = useMemo(() => childNodes.filter(isNodeBatchExecutable), [childNodes])
        const report = execution?.scopeKey === scopeKey ? execution : null
        const executeDisabledReason = !executableNodes.length
            ? translate('components.canvas.group.group.toolbar.35d0b1dc')
            : canvasMode === 'free' && !canvasRuntime
              ? translate('components.canvas.group.group.toolbar.44363a84')
              : canvasRuntime && (!canvasRuntime.canEdit || !canvasRuntime.canUseFeature('canvas.generate'))
                ? translate('components.canvas.group.group.toolbar.ee5e93f1')
                : canvasRuntime && !canvasRuntime.canMutate
                  ? translate('components.canvas.group.group.toolbar.396a4714')
                  : busy || report?.running
                    ? translate('components.canvas.group.group.toolbar.e1975946')
                    : ''

        useImperativeHandle(
            ref,
            () => ({
                reposition(selectionRect, viewportRect) {
                    const element = elementRef.current
                    if (!element) return
                    const measured = element.getBoundingClientRect()
                    const position = placeSelectionToolbar(selectionRect, viewportRect, {
                        width: Math.max(measured.width, 280),
                        height: Math.max(measured.height, 40)
                    })
                    element.style.left = `${position.left}px`
                    element.style.top = `${position.top}px`
                    element.dataset.placement = position.placement
                }
            }),
            []
        )

        const arrangementItems = useMemo(
            () => [
                {key: 'grid', label: translate('components.canvas.group.group.toolbar.71e7130b')},
                {key: 'horizontal', label: translate('components.canvas.group.group.toolbar.bbc299d4')},
                {key: 'vertical', label: translate('components.canvas.group.group.toolbar.fa1f20ee')}
            ],
            [translate]
        )

        const executeGroup = useCallback(async () => {
            if (!group || executeDisabledReason || activeExecution.current?.scopeKey === scopeKey) return
            if (!canvasRuntime) {
                setBusy(true)
                try {
                    await executeLegacyGroupImages(group.childIds)
                } finally {
                    setBusy(false)
                }
                return
            }
            const byId = new Map(executableNodes.map((node) => [node.id, node]))
            const rows: GroupImageExecution[] = [...new Set(group.childIds)].flatMap((id) => {
                const node = byId.get(id)
                return node
                    ? [
                          {
                              id,
                              title:
                                  node.data.title?.trim() ||
                                  translate('components.canvas.group.group.toolbar.8fbee908'),
                              status: 'pending' as const
                          }
                      ]
                    : []
            })
            const run = {scopeKey, groupId: group.id, groupTitle: group.title, rows, running: true}
            activeExecution.current = run
            setExecution(run)
            setReportOpen(true)
            try {
                await executeGroupImages({
                    scopeKey,
                    groupId: group.id,
                    nodes: rows,
                    runtime: canvasRuntime,
                    onUpdate: (row) => {
                        if (activeExecution.current !== run) return
                        setExecution(
                            (current) =>
                                current && {
                                    ...current,
                                    rows: current.rows.map((item) => (item.id === row.id ? row : item))
                                }
                        )
                    }
                })
            } finally {
                if (activeExecution.current === run) {
                    activeExecution.current = null
                    setExecution((current) => current && {...current, running: false})
                }
            }
        }, [canvasRuntime, executableNodes, executeDisabledReason, group, scopeKey, translate])

        const downloadGroup = useCallback(async () => {
            if (!group) return
            const items = listGroupDownloadableMedia(nodes, group.childIds)
            if (!items.length) {
                message.info(translate('components.canvas.group.group.toolbar.c2251bbd'))
                return
            }
            for (const item of items) {
                await downloadMediaFileWithToast(item.url, item.title, nodeMediaDownloadType(item.kind, undefined))
            }
        }, [group, nodes, translate])

        const saveToToolbox = useCallback(() => {
            if (!group) return
            const count = saveNodesToAssets(group.childIds)
            if (count) message.success(translate('components.canvas.group.group.toolbar.9d0806b3', {p0: count ?? ''}))
            else message.info(translate('components.canvas.group.group.toolbar.daa12979'))
        }, [group, saveNodesToAssets, translate])

        const resultDialog = report ? (
            <GroupExecutionDialog
                open={reportOpen}
                groupTitle={report.groupTitle}
                rows={report.rows}
                running={report.running}
                onClose={() => setReportOpen(false)}
                onLocate={(nodeId) => {
                    if (!useUiStore.getState().nodes.some((node) => node.id === nodeId)) {
                        message.info(translate('components.canvas.group.group.toolbar.97ce2822'))
                        return
                    }
                    setReportOpen(false)
                    useUiStore.getState().selectNodes([nodeId])
                    window.dispatchEvent(new CustomEvent('canvas:focus-node', {detail: {nodeId}}))
                }}
            />
        ) : null

        const color = group?.colorTag ?? null

        return (
            <>
                {group ? (
                    <div
                        ref={elementRef}
                        className="group-toolbar canvas-glass-toolbar nodrag nowheel"
                        role="toolbar"
                        aria-label={
                            group.title ||
                            translate('components.canvas.group.group.toolbar.b3380db8', {
                                p0: group.childIds.length ?? ''
                            })
                        }
                        style={{left: -9999, top: 0}}
                        onPointerDown={(event) => event.stopPropagation()}
                    >
                        <CanvasPopover
                            open={colorOpen}
                            onOpenChange={setColorOpen}
                            trigger="click"
                            placement="bottom"
                            arrow={false}
                            classNames={{root: 'composer-popover composer-popover--canvas canvas-dropdown-popover'}}
                            getPopupContainer={(trigger) => trigger.closest('.canvas') ?? document.body}
                            content={
                                <GroupColorPicker
                                    value={color}
                                    onChange={(next) => {
                                        setGroupColor(group.id, next)
                                        setColorOpen(false)
                                    }}
                                />
                            }
                        >
                            <span className="node-media-toolbar__popover-anchor">
                                <CanvasTooltip title={translate('components.canvas.group.group.toolbar.9f2e6df7')}>
                                    <button
                                        type="button"
                                        className="canvas-glass-toolbar__btn group-toolbar__color-btn"
                                        aria-label={translate('components.canvas.group.group.toolbar.9f2e6df7')}
                                        onClick={() => setColorOpen(true)}
                                    >
                                        <i
                                            className={`group-toolbar__color-dot${color ? '' : ' is-none'}`}
                                            style={color ? {background: color} : undefined}
                                        />
                                    </button>
                                </CanvasTooltip>
                            </span>
                        </CanvasPopover>

                        <CanvasDropdownPopover
                            placement="bottom"
                            open={arrangeOpen}
                            onOpenChange={setArrangeOpen}
                            ariaLabel={translate('components.canvas.group.group.toolbar.419e4c71')}
                            items={arrangementItems}
                            onSelect={(key) => arrangeNodes(group.childIds, key as Arrangement)}
                            trigger={
                                <CanvasToolbarButton
                                    caret
                                    expanded={arrangeOpen}
                                    label={translate('components.canvas.group.group.toolbar.273e1e59')}
                                    icon={<AppstoreOutlined aria-hidden />}
                                />
                            }
                        />

                        <span className="canvas-glass-toolbar__divider" aria-hidden />

                        <CanvasTooltip title={executeDisabledReason || undefined}>
                            <span>
                                <CanvasToolbarButton
                                    showLabel
                                    label={translate('components.canvas.group.group.toolbar.fbd624f8')}
                                    icon={<PlayCircleOutlined aria-hidden />}
                                    disabled={Boolean(executeDisabledReason)}
                                    onClick={() => {
                                        void executeGroup()
                                    }}
                                />
                            </span>
                        </CanvasTooltip>

                        {report?.groupId === group.id ? (
                            <CanvasToolbarButton
                                label={translate('components.canvas.group.group.toolbar.f156f99a')}
                                icon={<OrderedListOutlined aria-hidden />}
                                onClick={() => setReportOpen(true)}
                            />
                        ) : null}

                        <CanvasToolbarButton
                            showLabel
                            label={translate('components.canvas.group.group.toolbar.0afa343f')}
                            icon={<FolderOutlined aria-hidden />}
                            onClick={saveToToolbox}
                        />

                        {mergeCheck.ok ? (
                            <CanvasToolbarButton
                                showLabel
                                label={translate('components.canvas.group.group.toolbar.7126135e')}
                                icon={<BorderOutlined aria-hidden />}
                                onClick={() => {
                                    const id = convertGroupToGridStoryboard(group.id)
                                    if (!id) message.warning(gridStoryboardMergeTooltip())
                                }}
                            />
                        ) : (
                            <CanvasTooltip title={gridStoryboardMergeTooltip()}>
                                <span>
                                    <CanvasToolbarButton
                                        showLabel
                                        label={translate('components.canvas.group.group.toolbar.7126135e')}
                                        icon={<BorderOutlined aria-hidden />}
                                        disabled
                                    />
                                </span>
                            </CanvasTooltip>
                        )}

                        <CanvasToolbarButton
                            showLabel
                            label={translate('components.canvas.group.group.toolbar.da2f0090')}
                            icon={<UngroupOutlined aria-hidden />}
                            onClick={() => ungroupNodes(group.childIds)}
                        />

                        <CanvasToolbarButton
                            showLabel
                            label={translate('components.canvas.group.group.toolbar.1d7f9933')}
                            icon={<DownloadOutlined aria-hidden />}
                            onClick={() => {
                                void downloadGroup()
                            }}
                        />
                    </div>
                ) : null}
                {resultDialog}
            </>
        )
    })
)
