'use client'

import {useTranslation} from '@/locales'
import {forwardRef, memo, useImperativeHandle, useMemo, useRef, useState} from 'react'
import {message} from 'antd'
import {
    AppstoreOutlined,
    BorderOuterOutlined,
    CopyOutlined,
    GroupOutlined,
    RobotOutlined,
    SaveOutlined
} from '@ant-design/icons'
import {useUiStore} from '@/stores/canvas/ui'
import type {Arrangement, SelectionScreenRect} from '@/utils/studio/selection-layout'
import {placeSelectionToolbar} from '@/utils/studio/selection-layout'
import {FLOW_BATCH_INTENT_LABELS, inferFlowBatchIntent} from '@/utils/studio/flow-batch-selection'
import {canMergeNodesToGridStoryboard, gridStoryboardMergeTooltip} from '@/utils/studio/group-storyboard-bridge'
import {CanvasDropdownPopover} from './canvas-dropdown-menu'
import {CanvasToolbarButton} from './canvas-toolbar-button'

export interface SelectionToolbarHandle {
    reposition: (selectionRect: SelectionScreenRect, viewportRect: SelectionScreenRect) => void
}

export const SelectionToolbar = memo(
    forwardRef<SelectionToolbarHandle>(function SelectionToolbar(_, ref) {
        const translate = useTranslation()
        const elementRef = useRef<HTMLDivElement>(null)
        const selectedNodeIds = useUiStore((state) => state.selectedNodeIds)
        const canvasMode = useUiStore((state) => state.canvasMode)
        const setRightCollapsed = useUiStore((state) => state.setRightCollapsed)
        const nodes = useUiStore((state) => state.nodes)
        const selectedNodes = useMemo(() => {
            const selectedIdSet = new Set(selectedNodeIds)
            return nodes.filter((node) => selectedIdSet.has(node.id))
        }, [nodes, selectedNodeIds])
        const arrangeNodes = useUiStore((state) => state.arrangeNodes)
        const duplicateNodes = useUiStore((state) => state.duplicateNodes)
        const groupNodes = useUiStore((state) => state.groupNodes)
        const mergeNodesToGridStoryboard = useUiStore((state) => state.mergeNodesToGridStoryboard)
        const saveNodesToAssets = useUiStore((state) => state.saveNodesToAssets)
        const hasFlowBinding = selectedNodes.some((node) => Boolean(node.data.flowBinding))
        const mergeCheck = useMemo(() => canMergeNodesToGridStoryboard(selectedNodes), [selectedNodes])
        const batchIntent = useMemo(
            () => (canvasMode === 'flow' ? inferFlowBatchIntent(selectedNodes) : null),
            [selectedNodes, canvasMode]
        )
        const [arrangeOpen, setArrangeOpen] = useState(false)
        const [groupOpen, setGroupOpen] = useState(false)

        const openAgentBatchPanel = () => {
            if (!batchIntent) {
                message.warning(translate('components.canvas.chrome.selection.toolbar.94afe595'))
                return
            }
            setRightCollapsed(false)
            message.info(
                translate('components.canvas.chrome.selection.toolbar.7ed1db17', {
                    p0: FLOW_BATCH_INTENT_LABELS[batchIntent] ?? ''
                })
            )
        }

        useImperativeHandle(
            ref,
            () => ({
                reposition(selectionRect, viewportRect) {
                    const element = elementRef.current
                    if (!element) return
                    const measured = element.getBoundingClientRect()
                    const size = {width: Math.max(measured.width, 220), height: Math.max(measured.height, 40)}
                    const position = placeSelectionToolbar(selectionRect, viewportRect, size)
                    element.style.left = `${position.left}px`
                    element.style.top = `${position.top}px`
                    element.dataset.placement = position.placement
                }
            }),
            []
        )

        const arrangementItems = useMemo(
            () => [
                {key: 'grid', label: translate('components.canvas.chrome.selection.toolbar.71e7130b')},
                {key: 'horizontal', label: translate('components.canvas.chrome.selection.toolbar.bbc299d4')},
                {key: 'vertical', label: translate('components.canvas.chrome.selection.toolbar.fa1f20ee')}
            ],
            [translate]
        )

        const groupItems = useMemo(
            () => [
                {
                    key: 'group',
                    label: translate('components.canvas.chrome.selection.toolbar.080617b9'),
                    icon: <GroupOutlined aria-hidden />,
                    disabled: selectedNodeIds.length < 2
                },
                {
                    key: 'merge',
                    label: translate('components.canvas.chrome.selection.toolbar.f02335c0'),
                    icon: <BorderOuterOutlined aria-hidden />,
                    disabled: !mergeCheck.ok,
                    disabledHint: mergeCheck.ok ? undefined : gridStoryboardMergeTooltip()
                }
            ],
            [mergeCheck.ok, selectedNodeIds.length, translate]
        )

        const saveAssets = () => {
            const count = saveNodesToAssets(selectedNodeIds)
            if (count)
                message.success(translate('components.canvas.chrome.selection.toolbar.4e811092', {p0: count ?? ''}))
            else message.info(translate('components.canvas.chrome.selection.toolbar.daa12979'))
        }

        return (
            <div
                ref={elementRef}
                className="selection-toolbar canvas-glass-toolbar nodrag nowheel"
                role="toolbar"
                aria-label={translate('components.canvas.chrome.selection.toolbar.e53b0889', {
                    p0: selectedNodeIds.length ?? ''
                })}
                onPointerDown={(event) => event.stopPropagation()}
            >
                <CanvasDropdownPopover
                    placement="bottom"
                    open={arrangeOpen}
                    onOpenChange={setArrangeOpen}
                    ariaLabel={translate('components.canvas.chrome.selection.toolbar.b2ef1a6b')}
                    items={arrangementItems}
                    onSelect={(key) => arrangeNodes(selectedNodeIds, key as Arrangement)}
                    trigger={
                        <CanvasToolbarButton
                            showLabel
                            caret
                            expanded={arrangeOpen}
                            label={translate('components.canvas.chrome.selection.toolbar.273e1e59')}
                            icon={<AppstoreOutlined aria-hidden />}
                        />
                    }
                />
                <CanvasToolbarButton
                    label={
                        hasFlowBinding
                            ? translate('components.canvas.chrome.selection.toolbar.98510963')
                            : translate('components.canvas.chrome.selection.toolbar.97bbfe2d')
                    }
                    icon={<SaveOutlined aria-hidden />}
                    disabled={hasFlowBinding}
                    onClick={saveAssets}
                />
                <CanvasToolbarButton
                    label={
                        hasFlowBinding
                            ? translate('components.canvas.chrome.selection.toolbar.44b30347')
                            : translate('components.canvas.chrome.selection.toolbar.eb62bb5a')
                    }
                    icon={<CopyOutlined aria-hidden />}
                    disabled={hasFlowBinding}
                    onClick={() => duplicateNodes(selectedNodeIds)}
                />
                <CanvasDropdownPopover
                    placement="bottom"
                    open={groupOpen}
                    onOpenChange={setGroupOpen}
                    ariaLabel={translate('components.canvas.chrome.selection.toolbar.f96c820b')}
                    items={groupItems}
                    onSelect={(key) => {
                        if (key === 'group') {
                            groupNodes(selectedNodeIds)
                            return
                        }
                        if (key === 'merge') {
                            const id = mergeNodesToGridStoryboard(selectedNodeIds)
                            if (!id) message.warning(gridStoryboardMergeTooltip())
                        }
                    }}
                    trigger={
                        <CanvasToolbarButton
                            showLabel
                            caret
                            expanded={groupOpen}
                            label={translate('components.canvas.chrome.selection.toolbar.080617b9')}
                            icon={<GroupOutlined aria-hidden />}
                        />
                    }
                />
                {canvasMode === 'flow' && selectedNodeIds.length >= 2 ? (
                    <CanvasToolbarButton
                        label={
                            batchIntent
                                ? translate('components.canvas.chrome.selection.toolbar.4a224cef', {
                                      p0: FLOW_BATCH_INTENT_LABELS[batchIntent] ?? ''
                                  })
                                : translate('components.canvas.chrome.selection.toolbar.eb301343')
                        }
                        icon={<RobotOutlined aria-hidden />}
                        disabled={!batchIntent}
                        onClick={openAgentBatchPanel}
                    />
                ) : null}
            </div>
        )
    })
)
