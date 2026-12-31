'use client'

import { StudioCanvasPopover } from '@/components/studio/canvas/StudioCanvasPopover'
import { forwardRef, memo, useCallback, useImperativeHandle, useMemo, useRef, useState } from 'react'
import {
  AlignCenterOutlined,
  AppstoreOutlined,
  BorderOutlined,
  DownloadOutlined,
  FolderOutlined,
  OrderedListOutlined,
  PlayCircleOutlined,
  UngroupOutlined
} from '@ant-design/icons'
import { message } from 'antd'
import { useCanvasProjectRuntime } from '@/components/studio/free/CanvasProjectRuntimeContext'
import { executeLegacyStudioGroupImages, executeStudioGroupImages, type StudioGroupImageExecution } from '@/hooks/studio/executeStudioGroupImages'
import { useStudioUiStore } from '@/stores/studioUi'
import { downloadMediaFileWithToast } from '@/utils/mediaFileDownload'
import { canMergeNodesToGridStoryboard } from '@/utils/studio/studioGroupStoryboardBridge'
import {
  describeStudioGroupExecution,
  listGroupDownloadableMedia,
  saveStudioGroupNodesToAssets
} from '@/utils/studio/studioGroupActions'
import type { SelectionScreenRect, StudioArrangement, StudioNodeAlignment } from '@/utils/studio/studioSelectionLayout'
import { placeStudioSelectionToolbar } from '@/utils/studio/studioSelectionLayout'
import { studioNodeMediaDownloadType } from '@/utils/studio/studioNodeMedia'
import { StudioCanvasDropdownPopover } from './StudioCanvasDropdownMenu'
import { StudioCanvasToolbarButton } from './StudioCanvasToolbarButton'
import { StudioCanvasTooltip } from './StudioCanvasTooltip'
import { StudioGroupColorPicker } from './StudioGroupColorPicker'
import { StudioGroupExecutionDialog } from './StudioGroupExecutionDialog'

export interface StudioGroupToolbarHandle {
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
  rows: StudioGroupImageExecution[]
  running: boolean
}

export const StudioGroupToolbar = memo(forwardRef<StudioGroupToolbarHandle, { visible: boolean }>(
  function StudioGroupToolbar({ visible }, ref) {
    const elementRef = useRef<HTMLDivElement>(null)
    const canvasRuntime = useCanvasProjectRuntime()
    const scopeKey = useStudioUiStore((state) => state.scopeKey)
    const studioMode = useStudioUiStore((state) => state.studioMode)
    const selectedNodeIds = useStudioUiStore((state) => state.selectedNodeIds)
    const nodes = useStudioUiStore((state) => state.nodes)
    const groups = useStudioUiStore((state) => state.groups)
    const arrangeNodes = useStudioUiStore((state) => state.arrangeNodes)
    const alignNodes = useStudioUiStore((state) => state.alignNodes)
    const ungroupNodes = useStudioUiStore((state) => state.ungroupNodes)
    const convertGroupToGridStoryboard = useStudioUiStore((state) => state.convertGroupToGridStoryboard)
    const setGroupColor = useStudioUiStore((state) => state.setGroupColor)
    const saveNodesToAssets = useStudioUiStore((state) => state.saveNodesToAssets)
    const [colorOpen, setColorOpen] = useState(false)
    const [arrangeOpen, setArrangeOpen] = useState(false)
    const [alignOpen, setAlignOpen] = useState(false)
    const [busy, setBusy] = useState(false)
    const [savingAssets, setSavingAssets] = useState(false)
    const [downloading, setDownloading] = useState(false)
    const [execution, setExecution] = useState<GroupExecution | null>(null)
    const [reportOpen, setReportOpen] = useState(false)
    const activeExecution = useRef<GroupExecution | null>(null)

    const group = useMemo(
      () => visible ? groups.find((item) => sameIdSet(item.childIds, selectedNodeIds)) : undefined,
      [groups, selectedNodeIds, visible]
    )
    const childNodes = useMemo(() => {
      if (!group) return []
      const idSet = new Set(group.childIds)
      return nodes.filter((node) => idSet.has(node.id))
    }, [group, nodes])
    const mergeCheck = useMemo(() => canMergeNodesToGridStoryboard(childNodes), [childNodes])
    const mergeDisabledReason = mergeCheck.ok ? '' : mergeCheck.reason
    const executionAvailability = useMemo(
      () => describeStudioGroupExecution(nodes, group?.childIds ?? []),
      [group, nodes]
    )
    const executableNodes = executionAvailability.executableNodes
    const report = execution?.scopeKey === scopeKey ? execution : null
    const executeDisabledReason = !executableNodes.length
      ? executionAvailability.reason
      : studioMode === 'free' && !canvasRuntime
        ? '画布生成尚未就绪，请稍后重试'
        : canvasRuntime && (!canvasRuntime.canEdit || !canvasRuntime.canUseFeature('canvas.generate'))
          ? '当前账号没有画布生成权限'
          : canvasRuntime && !canvasRuntime.canMutate
            ? '画布协作连接尚未就绪，请稍后重试'
            : busy || report?.running ? '已有整组任务正在执行' : ''

    useImperativeHandle(ref, () => ({
      reposition(selectionRect, viewportRect) {
        const element = elementRef.current
        if (!element) return
        const measured = element.getBoundingClientRect()
        const position = placeStudioSelectionToolbar(
          selectionRect,
          viewportRect,
          { width: Math.max(measured.width, 280), height: Math.max(measured.height, 40) }
        )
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
      const count = group?.childIds.length ?? 0
      const needsTwo = count < 2
      const needsThree = count < 3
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
    }, [group])

    const executeGroup = useCallback(async () => {
      if (!group || executeDisabledReason || activeExecution.current?.scopeKey === scopeKey) return
      if (!canvasRuntime) {
        setBusy(true)
        try {
          await executeLegacyStudioGroupImages(group.childIds)
        } finally {
          setBusy(false)
        }
        return
      }
      const byId = new Map(executableNodes.map(node => [node.id, node]))
      const rows: StudioGroupImageExecution[] = [...new Set(group.childIds)].flatMap(id => {
        const node = byId.get(id)
        return node ? [{ id, title: node.data.title?.trim() || '图片节点', status: 'pending' as const }] : []
      })
      const run = { scopeKey, groupId: group.id, groupTitle: group.title, rows, running: true }
      activeExecution.current = run
      setExecution(run)
      setReportOpen(true)
      try {
        await executeStudioGroupImages({
          scopeKey, groupId: group.id, nodes: rows, runtime: canvasRuntime,
          onUpdate: (row) => {
            if (activeExecution.current !== run) return
            setExecution(current => current && { ...current, rows: current.rows.map(item => item.id === row.id ? row : item) })
          }
        })
      } finally {
        if (activeExecution.current === run) {
          activeExecution.current = null
          setExecution(current => current && { ...current, running: false })
        }
      }
    }, [canvasRuntime, executableNodes, executeDisabledReason, group, scopeKey])

    const downloadGroup = useCallback(async () => {
      if (!group || downloading) return
      const items = listGroupDownloadableMedia(nodes, group.childIds)
      if (!items.length) {
        message.info('没有可下载的媒体')
        return
      }
      setDownloading(true)
      let failed = 0
      try {
        for (const item of items) {
          const ok = await downloadMediaFileWithToast(
            item.url,
            item.title,
            studioNodeMediaDownloadType(item.kind, item.mediaKind)
          )
          if (!ok) failed += 1
        }
        if (failed) message.warning(`批量下载完成：成功 ${items.length - failed} 项，失败 ${failed} 项`)
      } finally {
        setDownloading(false)
      }
    }, [downloading, group, nodes])

    const saveToToolbox = useCallback(async () => {
      if (!group || savingAssets) return
      const scopeKeyAtStart = scopeKey
      setSavingAssets(true)
      try {
        const result = await saveStudioGroupNodesToAssets({
          scopeKey: scopeKeyAtStart,
          getScopeKey: () => useStudioUiStore.getState().scopeKey,
          nodes,
          childIds: group.childIds,
          runtime: canvasRuntime,
          saveLocal: saveNodesToAssets
        })
        if (result.aborted) return
        if (result.local) {
          if (result.saved) message.success(`已添加 ${result.saved} 项到工具箱`)
          else message.info('没有可保存的媒体')
          return
        }
        if (result.saved) message.success(`已添加 ${result.saved} 项到资产库（工具箱）`)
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
    }, [canvasRuntime, group, nodes, saveNodesToAssets, savingAssets, scopeKey])

    const resultDialog = report ? (
      <StudioGroupExecutionDialog
        open={reportOpen}
        groupTitle={report.groupTitle}
        rows={report.rows}
        running={report.running}
        onClose={() => setReportOpen(false)}
        onLocate={(nodeId) => {
          if (!useStudioUiStore.getState().nodes.some(node => node.id === nodeId)) {
            message.info('节点已删除')
            return
          }
          setReportOpen(false)
          useStudioUiStore.getState().selectNodes([nodeId])
          window.dispatchEvent(new CustomEvent('studio:focus-node', { detail: { nodeId } }))
        }}
      />
    ) : null

    const color = group?.colorTag ?? null

    return (
      <>
      {group ? <div
        ref={elementRef}
        className="studio-group-toolbar studio-canvas-glass-toolbar nodrag nowheel"
        role="toolbar"
        aria-label={group.title || `分组 ${group.childIds.length} 个节点`}
        style={{ left: -9999, top: 0 }}
        onPointerDown={(event) => event.stopPropagation()}
      >
        <StudioCanvasPopover
          open={colorOpen}
          onOpenChange={setColorOpen}
          trigger="click"
          placement="bottom"
          arrow={false}
          classNames={{ root: 'studio-composer-popover studio-composer-popover--canvas studio-canvas-dropdown-popover' }}
          getPopupContainer={(trigger) => trigger.closest('.studio-canvas') ?? document.body}
          content={(
            <StudioGroupColorPicker
              value={color}
              onChange={(next) => {
                setGroupColor(group.id, next)
                setColorOpen(false)
              }}
            />
          )}
        >
          <span className="studio-node-media-toolbar__popover-anchor">
            <StudioCanvasTooltip title="标签">
              <button
                type="button"
                className="studio-canvas-glass-toolbar__btn studio-group-toolbar__color-btn"
                aria-label="标签"
                onClick={() => setColorOpen(true)}
              >
                <i
                  className={`studio-group-toolbar__color-dot${color ? '' : ' is-none'}`}
                  style={color ? { background: color } : undefined}
                />
              </button>
            </StudioCanvasTooltip>
          </span>
        </StudioCanvasPopover>

        <StudioCanvasDropdownPopover
          placement="bottom"
          open={arrangeOpen}
          onOpenChange={setArrangeOpen}
          ariaLabel="组内排列"
          items={arrangementItems}
          onSelect={(key) => arrangeNodes(group.childIds, key as StudioArrangement)}
          trigger={
            <StudioCanvasToolbarButton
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
          ariaLabel="组内对齐"
          items={alignmentItems}
          onSelect={(key) => alignNodes(group.childIds, key as StudioNodeAlignment)}
          trigger={
            <StudioCanvasToolbarButton
              caret
              expanded={alignOpen}
              label="对齐"
              icon={<AlignCenterOutlined aria-hidden />}
            />
          }
        />

        <span className="studio-canvas-glass-toolbar__divider" aria-hidden />

        <StudioCanvasTooltip title={executeDisabledReason || undefined}>
          <span>
            <StudioCanvasToolbarButton
              showLabel
              label="整组执行"
              icon={<PlayCircleOutlined aria-hidden />}
              disabled={Boolean(executeDisabledReason)}
              onClick={() => { void executeGroup() }}
            />
          </span>
        </StudioCanvasTooltip>

        {report?.groupId === group.id ? (
          <StudioCanvasToolbarButton
            label="查看整组执行结果"
            icon={<OrderedListOutlined aria-hidden />}
            onClick={() => setReportOpen(true)}
          />
        ) : null}

        <StudioCanvasToolbarButton
          showLabel
          label="添加到工具箱"
          icon={<FolderOutlined aria-hidden />}
          disabled={savingAssets}
          onClick={() => { void saveToToolbox() }}
        />

        {mergeCheck.ok ? (
          <StudioCanvasToolbarButton
            showLabel
            label="转分镜组"
            icon={<BorderOutlined aria-hidden />}
            onClick={() => {
              const id = convertGroupToGridStoryboard(group.id)
              if (!id) message.warning(mergeDisabledReason || '当前分组无法转为分镜组')
            }}
          />
        ) : (
          <StudioCanvasTooltip title={mergeDisabledReason}>
            <span>
              <StudioCanvasToolbarButton
                showLabel
                label="转分镜组"
                icon={<BorderOutlined aria-hidden />}
                disabled
              />
            </span>
          </StudioCanvasTooltip>
        )}

        <StudioCanvasToolbarButton
          showLabel
          label="解组"
          icon={<UngroupOutlined aria-hidden />}
          onClick={() => ungroupNodes(group.childIds)}
        />

        <StudioCanvasToolbarButton
          showLabel
          label="批量下载"
          icon={<DownloadOutlined aria-hidden />}
          disabled={downloading}
          onClick={() => { void downloadGroup() }}
        />
      </div> : null}
      {resultDialog}
      </>
    )
  }
))
