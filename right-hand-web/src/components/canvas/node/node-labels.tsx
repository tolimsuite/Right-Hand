'use client'

import { CanvasPopover } from '../chrome/canvas-popover'
import { useRef, useState } from 'react'
import { message } from 'antd'
import { CheckOutlined, TagOutlined, DownloadOutlined, DeleteOutlined } from '@ant-design/icons'
import type { CanvasNode, NodeData } from '@/types'
import { useUiStore } from '@/stores/canvas/ui'
import { useLabels } from '@/stores/canvas/labels'
import { LABELS, findLabel, nodeHasLabelContent } from '@/utils/studio/node-labels'
import { downloadMediaFile } from '@/utils/media-file-download'
import { triggerBrowserBlobDownload } from '@/utils/business/compose'
import { NodeIcon } from './node-icon'
import { CanvasTooltip } from '../chrome/canvas-tooltip'
import { resolveScriptNodeText } from '@/utils/studio/script-node'
import './node-labels-styles'

const popover = { root: 'composer-popover composer-popover--canvas label-popover' }

export function NodeLabelPicker({ node }: { node: CanvasNode }) {
  const [open, setOpen] = useState(false)
  const setLabels = useUiStore((state) => state.setNodeLabels)
  const label = findLabel(node.data.labelColor)
  if (!nodeHasLabelContent(node.data) && !label) return null
  return <CanvasPopover trigger="click" placement="bottom" arrow={false} open={open} onOpenChange={setOpen} classNames={popover}
    content={<div className="label-palette" aria-label="节点标签颜色">
      {LABELS.map((item) => <button key={item.id} type="button" aria-label={item.name} aria-pressed={label?.id === item.id}
        style={{ backgroundColor: item.color }} onClick={() => { setLabels([node.id], item.id); setOpen(false) }}>
        {label?.id === item.id && <CheckOutlined />}
      </button>)}
      {label && <button className="label-clear" type="button" aria-label="移除标签" onClick={() => { setLabels([node.id]); setOpen(false) }}>×</button>}
    </div>}>
    <button type="button" className="canvas-glass-toolbar__btn canvas-glass-toolbar__btn--labeled" aria-label="标签" aria-expanded={open}>
      <span className="label-icon"><TagOutlined />{label && <i style={{ backgroundColor: label.color }} />}</span><span>标签</span>
    </button>
  </CanvasPopover>
}

export function NodeLabelDecoration({ data }: { data: NodeData }) {
  const scopeKey = useUiStore((state) => state.scopeKey)
  const mode = useUiStore((state) => state.canvasMode)
  const active = useLabels((state) => state.scopeKey === scopeKey ? state.active : null)
  const label = findLabel(data.labelColor)
  if (mode !== 'free' || data.flowBinding || !label) return null
  return <>
    <CanvasTooltip title={`${label.name}标签`}><span className="node-label-dot" style={{ backgroundColor: label.color }} /></CanvasTooltip>
    {active === label.id && <span className="node-label-outline" style={{ borderColor: label.color, boxShadow: `0 0 12px ${label.color}88, inset 0 0 5px ${label.color}55` }} />}
  </>
}

export function CanvasLabels() {
  const nodes = useUiStore((state) => state.nodes)
  const scopeKey = useUiStore((state) => state.scopeKey)
  const mode = useUiStore((state) => state.canvasMode)
  const active = useLabels((state) => state.scopeKey === scopeKey ? state.active : null)
  const activate = useLabels((state) => state.activate)
  const [opened, setOpened] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const downloading = useRef(false)
  const download = async (group: CanvasNode[]) => {
    if (downloading.current) return
    downloading.current = true
    setBusy(true)
    let failed = 0
    try {
      for (const [index, node] of group.entries()) {
        try {
          const name = `${index + 1}-${node.data.title}`.replace(/[<>:"/\\|?*\u0000-\u001f]/g, '_')
          if (node.data.mediaUrl) await downloadMediaFile(node.data.mediaUrl, name)
          else if (node.data.directorSceneId || node.data.gridStoryboard) {
            const scene = node.data.directorSceneId ? useUiStore.getState().directorScenes[node.data.directorSceneId] : undefined
            triggerBrowserBlobDownload(new Blob([JSON.stringify({ node: node.data, scene }, null, 2)], { type: 'application/json' }), `${name}.json`)
          } else triggerBrowserBlobDownload(new Blob([resolveScriptNodeText(node.data)], { type: 'text/plain;charset=utf-8' }), `${name}.txt`)
        } catch { failed++ }
      }
      if (failed) message.warning(`${failed} 项下载失败，其余已发起下载`)
      else message.success('已发起全部下载，请允许浏览器保存多个文件')
    } finally { downloading.current = false; setBusy(false) }
  }
  if (mode !== 'free') return null
  return <div className="canvas-labels nodrag nopan nowheel" aria-label="标签分组" onPointerDown={(event) => event.stopPropagation()}>
    {LABELS.map((label) => {
      const group = nodes.filter((node) => !node.data.flowBinding && node.data.labelColor === label.id)
      if (!group.length) return null
      return <CanvasPopover key={label.id} trigger="click" placement="top" arrow={false} classNames={popover}
        open={opened === `${scopeKey}:${label.id}`} onOpenChange={(open) => { setOpened(open ? `${scopeKey}:${label.id}` : null); if (open) activate(scopeKey, label.id) }}
        content={<div className="label-group">
          <header><i style={{ backgroundColor: label.color }} />{label.name}<span>{group.length} 个节点</span></header>
          <div className="label-group__list">
            {group.map((node) => <CanvasTooltip key={node.id} title={node.data.title}><button type="button" onClick={() => {
              useUiStore.getState().setNodeFilter('all')
              useUiStore.getState().selectNodes([node.id])
              window.dispatchEvent(new CustomEvent('canvas:focus-node', { detail: { nodeId: node.id } }))
            }}><NodeIcon kind={node.data.kind} /><span>{node.data.title}</span></button></CanvasTooltip>)}
          </div>
          <button type="button" disabled={busy} onClick={() => { void download(group) }}><DownloadOutlined />{busy ? '正在下载…' : '全部下载'}</button>
          <button type="button" className="is-danger" onClick={() => { useUiStore.getState().setNodeLabels(group.map((node) => node.id)); setOpened(null); activate(scopeKey, null) }}><DeleteOutlined />全部移除标签</button>
        </div>}>
        <button type="button" className="canvas-labels__color" style={{ backgroundColor: label.color }} aria-label={`${label.name}，${group.length} 个节点`} aria-pressed={active === label.id} />
      </CanvasPopover>
    })}
    {active && <button className="canvas-labels__close" type="button" aria-label="取消标签高亮" onClick={() => { activate(scopeKey, null); setOpened(null) }}>×</button>}
  </div>
}
