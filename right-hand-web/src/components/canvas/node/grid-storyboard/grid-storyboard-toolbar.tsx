'use client'

import { CanvasPopover } from '../../chrome/canvas-popover'
import { forwardRef, memo, useCallback, useImperativeHandle, useMemo, useRef, useState } from 'react'
import {
  AppstoreOutlined,
  ColumnWidthOutlined,
  DeleteOutlined,
  GroupOutlined,
  NumberOutlined,
  ScissorOutlined,
  UngroupOutlined
} from '@ant-design/icons'
import { message } from 'antd'
import { StudioComposerChip } from '@/components/studio/composer/studio-composer-chip'
import { useCanvasProjectRuntime } from '@/components/studio/free/canvas-project-runtime-context'
import { useUiStore } from '@/stores/canvas/ui'
import type { CanvasNode } from '@/types'
import { uploadImageToOssWithToast } from '@/utils/oss-upload'
import {
  clearGridStoryboardMedia,
  filledGridStoryboardCells,
  resolveGridStoryboardReferenceSource,
  spawnGridStoryboardChildNodes,
  stitchGridStoryboardToFile
} from '@/utils/studio/image-grid-storyboard'
import { resizeGridStoryboard } from '@/utils/studio/image-grid-session'
import { placeNodeWithoutOverlap, toNodeRect } from '@/utils/studio/node-placement'
import { nodeDimensions } from '@/utils/studio/node-lod'
import { CROP_ASPECT_RATIOS } from '@/utils/studio/image-ai-tools'
import {
  placeNodeMediaToolbar,
  type MediaToolbarRect
} from '@/utils/studio/node-media-toolbar'
import { CanvasDropdownPopover } from '../../chrome/canvas-dropdown-menu'
import { CanvasToolbarButton } from '../../chrome/canvas-toolbar-button'
import { GridSplitMenu } from './grid-split-menu'
import '@/components/studio/composer/studio-image-ai-tools-styles'

export interface GridStoryboardToolbarHandle {
  reposition: (selectionRect: MediaToolbarRect, viewportRect: MediaToolbarRect) => void
}

export const GridStoryboardToolbar = memo(forwardRef<GridStoryboardToolbarHandle>(
  function GridStoryboardToolbar(_, ref) {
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

    useImperativeHandle(ref, () => ({
      reposition(selectionRect, viewportRect) {
        const element = elementRef.current
        if (!element) return
        const measured = element.getBoundingClientRect()
        const position = placeNodeMediaToolbar(
          selectionRect,
          viewportRect,
          { width: Math.max(measured.width, 220), height: Math.max(measured.height, 40) }
        )
        element.style.left = `${position.left}px`
        element.style.top = `${position.top}px`
      }
    }), [])

    const storyboard = node?.data.gridStoryboard
    const ratio = storyboard?.aspectRatio ?? 'original'
    const ratioLabel = CROP_ASPECT_RATIOS.find((item) => item.value === ratio)?.label ?? ratio

    const ratioItems = useMemo(() => CROP_ASPECT_RATIOS
      .filter((item) => item.value !== 'custom')
      .map((item) => ({ key: item.value, label: item.label })), [])

    const patchStoryboard = useCallback((patch: Partial<NonNullable<CanvasNode['data']['gridStoryboard']>>) => {
      if (!node || !storyboard) return
      if (canvasRuntime && !canvasRuntime.canMutate) { message.warning('画布协作连接尚未就绪'); return }
      const next = { ...storyboard, ...patch }
      updateNodeData(node.id, {
        gridStoryboard: next,
        canvasResourceIds: next.cells.flatMap((cell) => cell.resourceId ? [cell.resourceId] : [])
      })
    }, [canvasRuntime, node, storyboard, updateNodeData])

    const resizeGrid = useCallback((rows: number, columns: number) => {
      if (!node || !storyboard) return
      setGridMenuOpen(false)
      patchStoryboard(resizeGridStoryboard(storyboard, rows, columns))
    }, [node, patchStoryboard, storyboard])

    const toggleSerial = useCallback(() => {
      if (!storyboard) return
      patchStoryboard({ showSerial: !storyboard.showSerial })
    }, [patchStoryboard, storyboard])

    const clearCells = useCallback(() => {
      if (!storyboard) return
      patchStoryboard(clearGridStoryboardMedia(storyboard))
      message.success('已清空格槽')
    }, [patchStoryboard, storyboard])

    const stitch = useCallback(async () => {
      if (!node || !storyboard || stitchBusyRef.current) return
      if (canvasRuntime && !canvasRuntime.canMutate) { message.warning('画布协作连接尚未就绪'); return }
      if (!filledGridStoryboardCells(storyboard).length) {
        message.warning('请先填充至少一个格槽')
        return
      }
      stitchBusyRef.current = true
      setBusy(true)
      const scopeKey = useUiStore.getState().scopeKey
      const sourceGrid = JSON.stringify(storyboard)
      const size = nodeDimensions(node)
      const desired = { x: node.position.x + size.width + 48, y: node.position.y }
      const position = placeNodeWithoutOverlap(desired, { width: 240, height: 180 }, nodes.map(toNodeRect))
      const targetId = addNode('image', position, {
        title: `${node.data.title} · 拼接(2K)`,
        subtitle: `由 ${node.data.title} 拼接`,
        zoneId: node.data.zoneId,
        status: 'generating',
        mediaKind: 'image',
        imagePurpose: 'reference',
        prompt: node.data.prompt,
        storyboardId: node.data.storyboardId,
        composerHidden: true,
        canvasTransient: true,
        resultSummary: '正在拼接并上传图片'
      }, { nodeId: node.id, role: 'source', kind: 'reference' })
      let resultReady = false
      try {
        const file = await stitchGridStoryboardToFile(storyboard, node.data.title)
        const beforeUpload = useUiStore.getState()
        if (beforeUpload.scopeKey !== scopeKey || !beforeUpload.nodes.some((item) => item.id === targetId)) return
        if (JSON.stringify(beforeUpload.nodes.find((item) => item.id === node.id)?.data.gridStoryboard) !== sourceGrid) {
          throw new Error('宫格内容已变化，请重新拼接')
        }
        const resource = canvasRuntime ? await canvasRuntime.uploadResource(file, 'IMAGE') : null
        const mediaUrl = resource?.resourceUrl || (canvasRuntime ? null : await uploadImageToOssWithToast(file, () => undefined))
        if (!mediaUrl) throw new Error('拼接图片上传失败')
        const store = useUiStore.getState()
        if (store.scopeKey !== scopeKey || !store.nodes.some((item) => item.id === targetId)) return
        const source = store.nodes.find((item) => item.id === node.id)
        if (!source || JSON.stringify(source.data.gridStoryboard) !== sourceGrid) throw new Error('宫格内容已变化，请重新拼接')
        store.updateNodeData(targetId, {
          status: 'success',
          mediaUrl,
          canvasTransient: false,
          errorMessage: undefined,
          ...(resource ? { canvasResourceIds: [String(resource.resourceId)], canvasPrimaryResourceId: String(resource.resourceId) } : {}),
          resultSummary: `${storyboard.rows}×${storyboard.columns} 宫格拼接`
        })
        resultReady = true
        if (canvasRuntime) await canvasRuntime.saveNow()
        message.success('已生成拼接图片节点')
      } catch (error: unknown) {
        const errorMessage = (error as Error)?.message || '拼接失败，请重试'
        const store = useUiStore.getState()
        if (store.scopeKey !== scopeKey) return
        if (!resultReady && store.nodes.some((item) => item.id === targetId)) {
          store.updateNodeData(targetId, { status: 'failed', errorMessage, resultSummary: errorMessage })
        }
        message.error(resultReady ? `拼接已完成，但画布保存失败：${errorMessage}` : errorMessage)
      } finally {
        stitchBusyRef.current = false
        setBusy(false)
      }
    }, [addNode, canvasRuntime, node, nodes, storyboard])

    const ungroup = useCallback(() => {
      if (!node || !storyboard) return
      if (canvasRuntime && !canvasRuntime.canMutate) { message.warning('画布协作连接尚未就绪'); return }
      const spawns = spawnGridStoryboardChildNodes(node, nodes.filter((item) => item.id !== node.id))
      if (!spawns.length) {
        message.warning('没有可解组的媒体格')
        return
      }
      const childIds: string[] = []
      const source = resolveGridStoryboardReferenceSource(node, nodes)
      for (const spawn of spawns) {
        childIds.push(addNode(spawn.kind, spawn.position, spawn.data, source.id === node.id ? undefined : { nodeId: source.id, role: 'source', kind: 'reference' }))
      }
      deleteNodes([node.id])
      if (canvasRuntime) void canvasRuntime.saveNow().catch((error: unknown) => message.error((error as Error)?.message || '解组保存失败，请重试'))
      message.success(`已解组为 ${childIds.length} 个媒体节点`)
    }, [addNode, canvasRuntime, deleteNodes, node, nodes, storyboard])

    const convertToGroup = useCallback(() => {
      if (!node || !storyboard) return
      if (canvasRuntime && !canvasRuntime.canMutate) { message.warning('画布协作连接尚未就绪'); return }
      const spawns = spawnGridStoryboardChildNodes(node, nodes.filter((item) => item.id !== node.id))
      if (spawns.length < 2) {
        message.warning('至少需要 2 个有内容格槽才能转普通组')
        return
      }
      const childIds: string[] = []
      for (const spawn of spawns) {
        childIds.push(addNode(spawn.kind, spawn.position, spawn.data))
      }
      deleteNodes([node.id])
      groupNodes(childIds)
      if (canvasRuntime) void canvasRuntime.saveNow().catch((error: unknown) => message.error((error as Error)?.message || '转组保存失败，请重试'))
      message.success('已转为普通组合')
    }, [addNode, canvasRuntime, deleteNodes, groupNodes, node, nodes, storyboard])

    if (!node || !storyboard) return null

    return (
      <div
        ref={elementRef}
        className="grid-storyboard-toolbar canvas-glass-toolbar nodrag nowheel"
        role="toolbar"
        aria-label={`${node.data.title}分镜组工具栏`}
        style={{ left: -9999, top: 0 }}
        onPointerDown={(event) => event.stopPropagation()}
      >
        <CanvasDropdownPopover
          open={ratioOpen}
          onOpenChange={setRatioOpen}
          placement="bottom"
          ariaLabel="宽高比"
          activeKey={ratio}
          items={ratioItems}
          onSelect={(key) => patchStoryboard({ aspectRatio: key })}
          trigger={(
            <StudioComposerChip
              icon={<ColumnWidthOutlined />}
              label={ratioLabel}
              active={ratioOpen}
            />
          )}
        />
        <CanvasPopover
          open={gridMenuOpen}
          onOpenChange={setGridMenuOpen}
          trigger="click"
          placement="bottom"
          arrow={false}
          classNames={{ root: 'composer-popover composer-popover--canvas canvas-dropdown-popover' }}
          getPopupContainer={(trigger) => trigger.closest('.canvas') ?? document.body}
          content={<GridSplitMenu onSelect={resizeGrid} />}
        >
          <span className="node-media-toolbar__popover-anchor">
            <CanvasToolbarButton
              showLabel
              caret
              expanded={gridMenuOpen}
              label={`宫格 ${storyboard.rows}x${storyboard.columns}`}
              icon={<AppstoreOutlined aria-hidden />}
              onClick={() => setGridMenuOpen(true)}
            />
          </span>
        </CanvasPopover>
        <CanvasToolbarButton
          showLabel
          label="拼接(2K)"
          icon={<ScissorOutlined aria-hidden />}
          disabled={busy}
          onClick={() => { void stitch() }}
        />
        <CanvasToolbarButton
          showLabel
          label={storyboard.showSerial ? '隐藏序号' : '序号'}
          icon={<NumberOutlined aria-hidden />}
          active={storyboard.showSerial}
          onClick={toggleSerial}
        />
        <CanvasToolbarButton
          showLabel
          label="清空"
          icon={<DeleteOutlined aria-hidden />}
          onClick={clearCells}
        />
        <CanvasToolbarButton
          showLabel
          label="转普通组"
          icon={<GroupOutlined aria-hidden />}
          onClick={convertToGroup}
        />
        <span className="canvas-glass-toolbar__divider" aria-hidden />
        <CanvasToolbarButton
          showLabel
          label="解组"
          icon={<UngroupOutlined aria-hidden />}
          onClick={ungroup}
        />
      </div>
    )
  }
))
