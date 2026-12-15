'use client'

import { memo, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import { useStudioChromeTarget } from '@/components/studio/shell/studio-chrome-slot'
import { StudioChromeIcon } from '@/components/studio/theme/studio-chrome-icon'
import { Button, Dropdown, message, type MenuProps } from 'antd'
import {
  AppstoreAddOutlined,
  ApartmentOutlined,
  BorderOutlined,
  CheckOutlined,
  CompressOutlined,
  DeploymentUnitOutlined,
  DragOutlined,
  DatabaseOutlined,
  FilterOutlined,
  MoreOutlined,
  RedoOutlined,
  SafetyCertificateOutlined,
  UndoOutlined
} from '@ant-design/icons'
import { useReactFlow } from '@xyflow/react'
import { STUDIO_NODE_META } from '@/utils/studio/catalog'
import { useUiStore } from '@/stores/canvas/ui'
import type { EdgeKind, NodeData, NodeKind, SavedAsset } from '@/types'
import { useUserStore } from '@/stores/canvas/user'
import { hasSignedDisclaimer, signDisclaimer } from '@/utils/studio/disclaimer'
import { MaterialLibraryModal, type MaterialPick } from './material-library-modal'
import { StudioDisclaimerModal } from '@/components/studio/composer/studio-disclaimer-modal'
import { AddNodeMenuLabel } from './add-node-menu-label'
import { NODE_DEFAULT_DIMENSIONS, nodeDimensions } from '@/utils/studio/node-lod'
import { defaultZoneByKind } from '@/utils/studio/node-kind'
import { PANE_ADD_MENU } from '@/utils/studio/pane-menu'
import { requestFlowEditor } from '@/utils/studio/flow-events'
import { CanvasPopover } from './canvas-popover'
import { CanvasShortcutSheet } from './canvas-shortcut-sheet'
import { CanvasTooltip } from './canvas-tooltip'
import { useCanvasProjectRuntime } from '@/components/studio/free/canvas-project-runtime-context'
import { apiErrorMessage } from '@/utils/api-error'
import { resolveCatalogMaterial } from '@/utils/studio/material-library'

const EMPTY_LIBRARY_ASSETS: SavedAsset[] = []

const CANVAS_SUBMENU_CLASS =
  'canvas-menu-overlay canvas-menu-overlay--canvas canvas-menu-overlay--submenu'

function CanvasToolbarComponent() {
  const canvasRuntime = useCanvasProjectRuntime()
  const chromeTarget = useStudioChromeTarget()
  const addNode = useUiStore((state) => state.addNode)
  const addUserNode = useUiStore((state) => state.addUserNode)
  const nodes = useUiStore((state) => state.nodes)
  const zones = useUiStore((state) => state.zones)
  const historyPast = useUiStore((state) => state.historyPast)
  const historyFuture = useUiStore((state) => state.historyFuture)
  const undo = useUiStore((state) => state.undo)
  const redo = useUiStore((state) => state.redo)
  const dirtyRevision = useUiStore((state) => state.dirtyRevision)
  const [historyBusy, setHistoryBusy] = useState(false)
  const historyInFlight = useRef(false)
  const edgeKind = useUiStore((state) => state.edgeKind)
  const setEdgeKind = useUiStore((state) => state.setEdgeKind)
  const nodeFilter = useUiStore((state) => state.nodeFilter)
  const setNodeFilter = useUiStore((state) => state.setNodeFilter)
  const runDiagnostics = useUiStore((state) => state.runDiagnostics)
  const selectNodes = useUiStore((state) => state.selectNodes)
  const setRightCollapsed = useUiStore((state) => state.setRightCollapsed)
  const addMessage = useUiStore((state) => state.addMessage)
  const canvasTool = useUiStore((state) => state.canvasTool)
  const setCanvasTool = useUiStore((state) => state.setCanvasTool)
  const canvasMode = useUiStore((state) => state.canvasMode)
  const { fitView, fitBounds, screenToFlowPosition, setCenter, getViewport } = useReactFlow()
  const [shortcutsOpen, setShortcutsOpen] = useState(false)
  const [libraryOpen, setLibraryOpen] = useState(false)
  const [disclaimerOpen, setDisclaimerOpen] = useState(false)
  const assets = useUiStore((state) => libraryOpen ? state.savedAssets : EMPTY_LIBRARY_ASSETS)
  const userId = useUserStore((state) => state.user?.id)

  const undoReason = canvasRuntime
    ? !canvasRuntime.canMutate ? '当前画布不可编辑'
      : historyBusy ? '正在撤销'
      : dirtyRevision > 0 ? '请等待当前修改保存后撤销'
      : !canvasRuntime.undoAvailable ? '本页暂无可撤销的已保存操作'
      : ''
    : !historyPast.length ? '暂无可撤销的操作' : ''
  const redoReason = canvasRuntime ? '共享画布暂不支持重做已提交操作'
    : !historyFuture.length ? '暂无可重做的操作' : ''
  const undoFromToolbar = async () => {
    if (undoReason || historyInFlight.current) return
    if (!canvasRuntime) { undo(); return }
    historyInFlight.current = true
    setHistoryBusy(true)
    try { await canvasRuntime.undoLast() }
    catch (error) { message.error(apiErrorMessage(error, '撤销失败')) }
    finally { historyInFlight.current = false; setHistoryBusy(false) }
  }

  const fitAll = () => {
    if (!nodes.length) {
      void fitView({ padding: 0.14, duration: 220 })
      return
    }
    const left = Math.min(...nodes.map((node) => node.position.x))
    const top = Math.min(...nodes.map((node) => node.position.y))
    const right = Math.max(...nodes.map((node) => node.position.x + nodeDimensions(node).width))
    const bottom = Math.max(...nodes.map((node) => node.position.y + nodeDimensions(node).height))
    void fitBounds({ x: left, y: top, width: right - left, height: bottom - top }, { padding: 0.14, duration: 220 })
  }

  const addAtZone = (kind: NodeKind, data?: Partial<NodeData>) => {
    if (canvasMode === 'free') {
      const pane = document.querySelector<HTMLElement>('.canvas .react-flow__pane')
      const paneRect = pane?.getBoundingClientRect()
      const center = paneRect
        ? { x: paneRect.left + paneRect.width / 2, y: paneRect.top + paneRect.height / 2 }
        : { x: window.innerWidth / 2, y: window.innerHeight / 2 }
      const flowCenter = screenToFlowPosition(center)
      const size = NODE_DEFAULT_DIMENSIONS[kind]
      const current = useUiStore.getState()
      const position = current.nodes.length > 0 ? undefined
        : { x: flowCenter.x - size.width / 2, y: flowCenter.y - size.height / 2 }
      const nodeId = addUserNode(kind, position, {
        title: STUDIO_NODE_META[kind].label,
        zoneId: defaultZoneByKind(kind),
        ...data
      })
      const added = useUiStore.getState().nodes.find((node) => node.id === nodeId)
      if (added) {
        const actualSize = nodeDimensions(added)
        void setCenter(added.position.x + actualSize.width / 2,
          added.position.y + actualSize.height / 2,
          { zoom: getViewport().zoom, duration: 220 })
      }
      return nodeId
    }
    const zoneId = canvasMode === 'flow' ? defaultZoneByKind(kind) : undefined
    const zone = zones.find((item) => item.id === zoneId)
    const peers = zoneId
      ? nodes.filter((node) => node.data.zoneId === zoneId).length
      : nodes.length
    return addNode(kind, {
      x: (zone?.position.x ?? 80) + 32 + (peers % 2) * 250,
      y: (zone?.position.y ?? 80) + 72 + Math.floor(peers / 2) * 190
    }, {
      title: `${STUDIO_NODE_META[kind].label} ${peers + 1}`,
      zoneId,
      ...data
    })
  }

  const openLibrary = () => {
    if (hasSignedDisclaimer(window.localStorage, userId)) setLibraryOpen(true)
    else setDisclaimerOpen(true)
  }

  const placeLibraryPick = (pick: MaterialPick) => {
    if (pick.kind === 'node') {
      if (!canvasRuntime) { addAtZone(pick.nodeKind, pick.data); return }
      if (!canvasRuntime.canMutate) { message.warning('当前画布不可编辑'); return }
      const { scopeKey } = useUiStore.getState()
      const nodeId = addAtZone(pick.nodeKind, { ...pick.data, status: 'queued', canvasTransient: true })
      if (!nodeId) return
      const isCurrent = () => {
        const state = useUiStore.getState()
        return state.scopeKey === scopeKey && state.nodes.some(({ id, data }) =>
          id === nodeId && data.canvasTransient && data.status === 'queued'
            && data.kind === pick.nodeKind && data.mediaUrl === pick.data.mediaUrl
        )
      }
      void resolveCatalogMaterial(pick, canvasRuntime.resolveResourceReference, isCurrent)
        .then((data) => {
          if (isCurrent()) useUiStore.getState().updateNodeData(nodeId, data)
        })
        .catch((error) => {
          if (!isCurrent()) return
          useUiStore.getState().updateNodeData(nodeId, {
            status: 'failed',
            errorMessage: apiErrorMessage(error, '素材登记失败，请重新选择')
          })
        })
      return
    }
    const ref = pick.ref
    if (ref.nodeId && nodes.some((node) => node.id === ref.nodeId)) {
      selectNodes([ref.nodeId])
      window.dispatchEvent(new CustomEvent('canvas:focus-node', { detail: { nodeId: ref.nodeId } }))
      return
    }
    if (!ref.previewUrl) return
    const kind: NodeKind = ref.mediaKind === 'video' ? 'video' : ref.mediaKind === 'audio' ? 'voice' : 'image'
    addAtZone(kind, {
      title: ref.title,
      status: 'success',
      mediaUrl: ref.previewUrl,
      mediaKind: ref.mediaKind,
      ...(ref.assetId && /^\d+$/.test(ref.assetId) ? { canvasResourceIds: [ref.assetId] } : {})
    })
  }

  const addMenu: MenuProps = {
    className: 'add-menu add-menu--canvas',
    items: PANE_ADD_MENU.map(({ kind }) => ({
      key: kind,
      label: <AddNodeMenuLabel kind={kind} />,
      onClick: () => addAtZone(kind)
    }))
  }

  const flowAddMenu: MenuProps = {
    className: 'add-menu add-menu--canvas',
    items: [
      {
        key: 'project-config',
        icon: <DeploymentUnitOutlined />,
        label: '项目配置',
        onClick: () => requestFlowEditor('global-setting')
      },
      ...([
        ['story-script', '新建 / 编辑剧本'],
        ['scene-character', '新增 / 编辑素材'],
        ['storyboard-script', '新增 / 编辑分镜'],
        ['storyboard-video', '生成 / 编辑视频'],
        ['dubbing', '生成 / 编辑配音'],
        ['preview', '预览 / 导出成片']
      ] as const).map(([step, label]) => ({
        key: step,
        icon: <DeploymentUnitOutlined />,
        label,
        onClick: () => requestFlowEditor(step)
      }))
    ]
  }

  const moreMenu: MenuProps = {
    className: 'toolbar-more-menu toolbar-more-menu--canvas',
    selectable: false,
    items: [
      {
        key: 'edge',
        icon: <DeploymentUnitOutlined />,
        label: '连线类型',
        popupClassName: CANVAS_SUBMENU_CLASS,
        children: ([
          ['edge:flow', '流程连接（1）', edgeKind === 'flow'],
          ['edge:reference', '引用关系（2）', edgeKind === 'reference'],
          ['edge:sequence', '镜头顺序（3）', edgeKind === 'sequence']
        ] as const).map(([key, label, checked]) => ({
          key,
          label: (
            <span className="toolbar-more-option">
              <span>{label}</span>
              {checked ? <CheckOutlined aria-hidden /> : null}
            </span>
          )
        }))
      },
      {
        key: 'filter',
        icon: <FilterOutlined />,
        label: '节点筛选',
        popupClassName: CANVAS_SUBMENU_CLASS,
        children: ([
          ['filter:all', '显示全部节点', nodeFilter === 'all'],
          ['filter:rerun', '只看待处理节点', nodeFilter === 'rerun']
        ] as const).map(([key, label, checked]) => ({
          key,
          label: (
            <span className="toolbar-more-option">
              <span>{label}</span>
              {checked ? <CheckOutlined aria-hidden /> : null}
            </span>
          )
        }))
      },
      { type: 'divider' },
      ...(canvasMode === 'flow' ? [{ key: 'zones', icon: <ApartmentOutlined />, label: '流程分区已开启', disabled: true } as const] : []),
      { key: 'diagnostics', icon: <SafetyCertificateOutlined />, label: '画布体检' }
    ],
    onClick: ({ key }) => {
      if (key.startsWith('edge:')) setEdgeKind(key.slice(5) as EdgeKind)
      else if (key.startsWith('filter:')) setNodeFilter(key.slice(7) as 'all' | 'rerun')
      else if (key === 'diagnostics') {
        const result = runDiagnostics()
        const relatedNodeIds = [...new Set(result.map((item) => item.nodeId).filter(Boolean))] as string[]
        if (relatedNodeIds.length) selectNodes(relatedNodeIds)
        if (!result.length) {
          message.success('画布体检通过，暂无可改进项')
          return
        }
        message.warning(`画布体检：发现 ${result.length} 项可改进内容`)
        if (canvasMode === 'flow') {
          setRightCollapsed(false)
          addMessage({
            role: 'assistant',
            content: [
              `画布体检完成，发现 ${result.length} 项：`,
              ...result.map((item, index) =>
                `${index + 1}. [${item.severity}] ${item.title} — ${item.reason}${item.action ? `（建议：${item.action}）` : ''}`
              )
            ].join('\n')
          })
        }
      }
    }
  }

  const dropdownClassNames = { root: 'canvas-menu-overlay canvas-menu-overlay--canvas' }

  const addControl = (
    <CanvasTooltip title={canvasMode === 'flow' ? '打开流程步骤编辑器' : '添加节点'} key="add">
      <span className="canvas-tool-trigger"><Dropdown menu={canvasMode === 'flow' ? flowAddMenu : addMenu} trigger={['click']} placement="bottomLeft" classNames={dropdownClassNames}><Button className="canvas-tool canvas-tool--primary" type="text" icon={<StudioChromeIcon name="addNode" fallback={<AppstoreAddOutlined />} />} aria-label={canvasMode === 'flow' ? '流程步骤' : '添加节点'} /></Dropdown></span>
    </CanvasTooltip>
  )
  const addFirst = toolbarControlOrder(canvasMode)[0] === 'add'

  const toolbar = (
    <div className="canvas-toolbar" aria-label="画布工具栏">
      {addFirst ? addControl : null}
      {addFirst ? <span className="canvas-toolbar__divider" /> : null}
      <CanvasTooltip title="选择：空白拖拽框选">
        <Button className={`canvas-tool${canvasTool === 'select' ? ' is-active' : ''}`} type="text" icon={<StudioChromeIcon name="select" fallback={<BorderOutlined />} />} aria-label="选择工具" onClick={() => setCanvasTool('select')} />
      </CanvasTooltip>
      <CanvasTooltip title="抓手：拖动画布（Space 临时启用）">
        <Button className={`canvas-tool${canvasTool === 'pan' ? ' is-active' : ''}`} type="text" icon={<StudioChromeIcon name="hand" fallback={<DragOutlined />} />} aria-label="抓手工具" onClick={() => setCanvasTool('pan')} />
      </CanvasTooltip>
      <span className="canvas-toolbar__divider" />
      <CanvasTooltip title="素材库">
        <Button className={`canvas-tool${libraryOpen ? ' is-active' : ''}`} type="text" icon={<StudioChromeIcon name="library" fallback={<DatabaseOutlined />} />} aria-label="素材库" aria-expanded={libraryOpen} onClick={openLibrary} />
      </CanvasTooltip>
      <CanvasTooltip title={undoReason || '撤销 (Ctrl/⌘ Z)'}><Button className="canvas-tool" type="text" icon={<StudioChromeIcon name="undo" fallback={<UndoOutlined />} />} aria-label="撤销" disabled={Boolean(undoReason)} onClick={() => void undoFromToolbar()} /></CanvasTooltip>
      <CanvasTooltip title={redoReason || '重做 (Ctrl/⌘ Shift Z)'}><Button className="canvas-tool" type="text" icon={<StudioChromeIcon name="redo" fallback={<RedoOutlined />} />} aria-label="重做" disabled={Boolean(redoReason)} onClick={redo} /></CanvasTooltip>
      <CanvasTooltip title="适应全部内容"><Button className="canvas-tool" type="text" icon={<StudioChromeIcon name="fitView" fallback={<CompressOutlined />} />} aria-label="适应全部内容" onClick={fitAll} /></CanvasTooltip>
      <span className="canvas-toolbar__divider" />
      {!addFirst ? addControl : null}
      <CanvasPopover content={<CanvasShortcutSheet onClose={() => setShortcutsOpen(false)} />} open={shortcutsOpen} onOpenChange={setShortcutsOpen} trigger="click" placement="bottom" classNames={{ root: 'canvas-shortcuts-popover' }}>
        <span className="canvas-tool-trigger">
          <CanvasTooltip title="快捷键">
            <Button className={`canvas-tool${shortcutsOpen ? ' is-active' : ''}`} type="text" icon={<StudioChromeIcon name="shortcuts" fallback={<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" aria-hidden="true"><path d="M3 6h18a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2Zm2 3h2m2 0h2m2 0h2m2 0h2M6 12h2m2 0h2m2 0h2m2 0h2M8 15h8" /></svg>} />} aria-label="快捷键" aria-expanded={shortcutsOpen} />
          </CanvasTooltip>
        </span>
      </CanvasPopover>
      <CanvasTooltip title="更多"><span className="canvas-tool-trigger"><Dropdown menu={moreMenu} trigger={['click']} placement="bottomLeft" classNames={dropdownClassNames}><Button className="canvas-tool" type="text" icon={<MoreOutlined />} aria-label="更多画布设置" /></Dropdown></span></CanvasTooltip>
    </div>
  )
  return (
    <>
      {canvasMode === 'free' && chromeTarget ? createPortal(toolbar, chromeTarget) : toolbar}
      <StudioDisclaimerModal
        open={disclaimerOpen}
        variant={canvasMode}
        onCancel={() => setDisclaimerOpen(false)}
        onAgree={() => {
          signDisclaimer(window.localStorage, userId)
          setDisclaimerOpen(false)
          setLibraryOpen(true)
        }}
      />
      <MaterialLibraryModal
        open={libraryOpen}
        onOpenChange={setLibraryOpen}
        nodes={nodes}
        assets={assets}
        onPick={placeLibraryPick}
      />
    </>
  )
}

export const CanvasToolbar = memo(CanvasToolbarComponent)

export function toolbarControlOrder(mode: 'flow' | 'free'): string[] {
  const primary = ['select', 'pan', 'library', 'undo', 'redo', 'fit']
  return mode === 'flow' ? ['add', ...primary, 'shortcuts', 'more'] : [...primary, 'add', 'shortcuts', 'more']
}
