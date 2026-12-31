'use client'

import { forwardRef, memo, useImperativeHandle, useMemo, useRef, useState } from 'react'
import { message } from 'antd'
import {
  AlignCenterOutlined,
  AppstoreOutlined,
  BorderOuterOutlined,
  CopyOutlined,
  GroupOutlined,
  RobotOutlined,
  SaveOutlined
} from '@ant-design/icons'
import { useCanvasProjectRuntime } from '@/components/studio/free/CanvasProjectRuntimeContext'
import { useStudioUiStore } from '@/stores/studioUi'
import type { SelectionScreenRect, StudioArrangement, StudioNodeAlignment } from '@/utils/studio/studioSelectionLayout'
import { placeStudioSelectionToolbar } from '@/utils/studio/studioSelectionLayout'
import {
  STUDIO_FLOW_BATCH_INTENT_LABELS,
  inferStudioFlowBatchIntent
} from '@/utils/studio/studioFlowBatchSelection'
import { canMergeNodesToGridStoryboard } from '@/utils/studio/studioGroupStoryboardBridge'
import { saveStudioGroupNodesToAssets } from '@/utils/studio/studioGroupActions'
import { StudioCanvasDropdownPopover } from './StudioCanvasDropdownMenu'
import { StudioCanvasToolbarButton } from './StudioCanvasToolbarButton'

export interface StudioSelectionToolbarHandle {
  reposition: (selectionRect: SelectionScreenRect, viewportRect: SelectionScreenRect) => void
}

export const StudioSelectionToolbar = memo(forwardRef<StudioSelectionToolbarHandle>(
  function StudioSelectionToolbar(_, ref) {
    const elementRef = useRef<HTMLDivElement>(null)
    const canvasRuntime = useCanvasProjectRuntime()
    const scopeKey = useStudioUiStore((state) => state.scopeKey)
    const selectedNodeIds = useStudioUiStore((state) => state.selectedNodeIds)
    const studioMode = useStudioUiStore((state) => state.studioMode)
    const setRightCollapsed = useStudioUiStore((state) => state.setRightCollapsed)
    const nodes = useStudioUiStore((state) => state.nodes)
    const selectedNodes = useMemo(() => {
      const selectedIdSet = new Set(selectedNodeIds)
      return nodes.filter((node) => selectedIdSet.has(node.id))
    }, [nodes, selectedNodeIds])
    const arrangeNodes = useStudioUiStore((state) => state.arrangeNodes)
    const alignNodes = useStudioUiStore((state) => state.alignNodes)
    const duplicateNodes = useStudioUiStore((state) => state.duplicateNodes)
    const groupNodes = useStudioUiStore((state) => state.groupNodes)
    const mergeNodesToGridStoryboard = useStudioUiStore((state) => state.mergeNodesToGridStoryboard)
    const saveNodesToAssets = useStudioUiStore((state) => state.saveNodesToAssets)
    const hasFlowBinding = selectedNodes.some((node) => Boolean(node.data.flowBinding))
    const mergeCheck = useMemo(() => canMergeNodesToGridStoryboard(selectedNodes), [selectedNodes])
    const mergeDisabledReason = mergeCheck.ok ? '' : mergeCheck.reason
    const batchIntent = useMemo(
      () => (studioMode === 'flow' ? inferStudioFlowBatchIntent(selectedNodes) : null),
      [selectedNodes, studioMode]
    )
    const [arrangeOpen, setArrangeOpen] = useState(false)
    const [alignOpen, setAlignOpen] = useState(false)
    const [groupOpen, setGroupOpen] = useState(false)
    const [savingAssets, setSavingAssets] = useState(false)

    const openAgentBatchPanel = () => {
      if (!batchIntent) {
        message.warning('当前选区不符合批量任务规则，请只选择同类型的流程实体节点')
        return
      }
      setRightCollapsed(false)
      message.info(`已在右侧 Agent 面板就绪：${STUDIO_FLOW_BATCH_INTENT_LABELS[batchIntent]}`)
    }

    useImperativeHandle(ref, () => ({
      reposition(selectionRect, viewportRect) {
        const element = elementRef.current
        if (!element) return
        const measured = element.getBoundingClientRect()
        const size = { width: Math.max(measured.width, 220), height: Math.max(measured.height, 40) }
        const position = placeStudioSelectionToolbar(selectionRect, viewportRect, size)
        element.style.left = `${position.left}px`
        element.style.top = `${position.top}px`
        element.dataset.placement = position.placement
      }
    }), [])

    const arrangementItems = useMemo(
      () => [
        { key: 'grid', label: '宫格排列' },
        { key: 'horizontal', label: '水平排列' },
        { key: 'vertical', label: '垂直排列' }
      ],
      []
    )
    const alignmentItems = useMemo(() => {
      const needsTwo = selectedNodeIds.length < 2
      const needsThree = selectedNodeIds.length < 3
      const alignHint = needsTwo ? '至少选择 2 个节点' : undefined
      const distributeHint = needsThree ? '至少选择 3 个节点' : undefined
      return [
        { key: 'left', label: '左对齐', disabled: needsTwo, disabledHint: alignHint },
        { key: 'center-x', label: '水平居中', disabled: needsTwo, disabledHint: alignHint },
        { key: 'right', label: '右对齐', disabled: needsTwo, disabledHint: alignHint },
        { key: 'top', label: '顶对齐', disabled: needsTwo, disabledHint: alignHint },
        { key: 'center-y', label: '垂直居中', disabled: needsTwo, disabledHint: alignHint },
        { key: 'bottom', label: '底对齐', disabled: needsTwo, disabledHint: alignHint },
        { key: 'distribute-x', label: '水平等距分布', disabled: needsThree, disabledHint: distributeHint },
        { key: 'distribute-y', label: '垂直等距分布', disabled: needsThree, disabledHint: distributeHint }
      ]
    }, [selectedNodeIds.length])

    const groupItems = useMemo(
      () => [
        {
          key: 'group',
          label: '打组',
          icon: <GroupOutlined aria-hidden />,
          disabled: selectedNodeIds.length < 2
        },
        {
          key: 'merge',
          label: '合并分镜组',
          icon: <BorderOuterOutlined aria-hidden />,
          disabled: !mergeCheck.ok,
          disabledHint: mergeDisabledReason || undefined
        }
      ],
      [mergeCheck.ok, mergeDisabledReason, selectedNodeIds.length]
    )

    const saveAssets = async () => {
      if (savingAssets) return
      const scopeKeyAtStart = scopeKey
      setSavingAssets(true)
      try {
        const result = await saveStudioGroupNodesToAssets({
          scopeKey: scopeKeyAtStart,
          getScopeKey: () => useStudioUiStore.getState().scopeKey,
          nodes,
          childIds: selectedNodeIds,
          runtime: canvasRuntime,
          saveLocal: saveNodesToAssets
        })
        if (result.aborted) return
        if (result.local) {
          if (result.saved) message.success(`已保存 ${result.saved} 项到资产`)
          else message.info('没有可保存的媒体')
          return
        }
        if (result.saved) message.success(`已保存 ${result.saved} 项到资产库`)
        if (result.failed.length) {
          const first = result.failed[0]!
          message.warning(`有 ${result.failed.length} 项未保存：${first.title}（${first.reason}）`)
        } else if (!result.saved && result.skipped.length) {
          message.info(result.skipped[0]!.reason)
        } else if (!result.saved) {
          message.info('没有可保存的媒体')
        }
      } finally {
        setSavingAssets(false)
      }
    }

    return (
      <div
        ref={elementRef}
        className="studio-selection-toolbar studio-canvas-glass-toolbar nodrag nowheel"
        role="toolbar"
        aria-label={`已选择 ${selectedNodeIds.length} 个节点`}
        onPointerDown={(event) => event.stopPropagation()}
      >
        <StudioCanvasDropdownPopover
          placement="bottom"
          open={arrangeOpen}
          onOpenChange={setArrangeOpen}
          ariaLabel="排列方式"
          items={arrangementItems}
          onSelect={(key) => arrangeNodes(selectedNodeIds, key as StudioArrangement)}
          trigger={
            <StudioCanvasToolbarButton
              showLabel
              caret
              expanded={arrangeOpen}
              label="排列"
              icon={<AppstoreOutlined aria-hidden />}
            />
          }
        />
        <StudioCanvasDropdownPopover
          placement="bottom"
          open={alignOpen}
          onOpenChange={setAlignOpen}
          ariaLabel="对齐方式"
          items={alignmentItems}
          onSelect={(key) => alignNodes(selectedNodeIds, key as StudioNodeAlignment)}
          trigger={
            <StudioCanvasToolbarButton
              showLabel
              caret
              expanded={alignOpen}
              label="对齐"
              icon={<AlignCenterOutlined aria-hidden />}
            />
          }
        />
        <StudioCanvasToolbarButton
          label={hasFlowBinding ? '流程实体请在原流程编辑器中操作' : '保存到资产'}
          icon={<SaveOutlined aria-hidden />}
          disabled={hasFlowBinding || savingAssets}
          onClick={() => { void saveAssets() }}
        />
        <StudioCanvasToolbarButton
          label={hasFlowBinding ? '流程实体不支持画布伪复制' : '创建副本'}
          icon={<CopyOutlined aria-hidden />}
          disabled={hasFlowBinding}
          onClick={() => duplicateNodes(selectedNodeIds)}
        />
        <StudioCanvasDropdownPopover
          placement="bottom"
          open={groupOpen}
          onOpenChange={setGroupOpen}
          ariaLabel="打组选项"
          items={groupItems}
          onSelect={(key) => {
            if (key === 'group') {
              groupNodes(selectedNodeIds)
              return
            }
            if (key === 'merge') {
              const id = mergeNodesToGridStoryboard(selectedNodeIds)
              if (!id) message.warning(mergeDisabledReason || '当前选区无法合并为分镜组')
            }
          }}
          trigger={
            <StudioCanvasToolbarButton
              showLabel
              caret
              expanded={groupOpen}
              label="打组"
              icon={<GroupOutlined aria-hidden />}
            />
          }
        />
        {studioMode === 'flow' && selectedNodeIds.length >= 2 ? (
          <StudioCanvasToolbarButton
            label={batchIntent ? `发送到 Agent：${STUDIO_FLOW_BATCH_INTENT_LABELS[batchIntent]}` : '选区类型不一致'}
            icon={<RobotOutlined aria-hidden />}
            disabled={!batchIntent}
            onClick={openAgentBatchPanel}
          />
        ) : null}
      </div>
    )
  }
))
