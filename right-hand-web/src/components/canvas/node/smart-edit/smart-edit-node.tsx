'use client'

import { ScissorOutlined } from '@ant-design/icons'
import { useUiStore } from '@/stores/canvas/ui'
import { dispatchSmartEdit, openSmartEditEditor, useSmartEdit } from '@/stores/canvas/smart-edit'
import { SmartEditPreview, SmartEditSourcePreview } from './smart-edit-preview'
import { useCanvasProjectRuntime } from '@/components/studio/free/canvas-project-runtime-context'
import { StudioComposerChip } from '@/components/studio/composer/studio-composer-chip'
import type { NodeData } from '@/types'
import { defaultSmartEditState, SMART_EDIT_PLAYBOOKS, smartEditSources } from '@/utils/studio/smart-edit'
import './smart-edit-editor-styles'

export function SmartEditNode({ nodeId, data }: { nodeId: string; data: NodeData }) {
  const runtime = useCanvasProjectRuntime()
  const current = useUiStore((state) => state.nodes.find((node) => node.id === nodeId)?.data) ?? data
  const source = useUiStore((state) => smartEditSources(nodeId, state.nodes, state.edges).find((item) => item.data.kind === 'video'))
  const hasSources = useUiStore((state) => smartEditSources(nodeId, state.nodes, state.edges).length > 0)
  const scopeKey = useUiStore((state) => state.scopeKey)
  const editorOpen = useSmartEdit((state) => state.scopeKey === scopeKey && state.nodeId === nodeId)
  const chrome = useSmartEdit((state) => state.chrome)
  const draft = useSmartEdit((state) => state.scopeKey === scopeKey && state.nodeId === nodeId ? state.previewTimeline : null)
  const edit = current.smartEdit ?? defaultSmartEditState()
  const previewEdit = draft && !edit.timelineInitialized ? { ...edit, timeline: draft } : edit
  const docked = editorOpen && chrome === 'docked'
  const exporting = useSmartEdit((state) => state.exportProgress[`${scopeKey}:${nodeId}`] !== undefined)
  const owner = runtime?.nodeEditLockOwner(nodeId)
  const readOnly = exporting || Boolean(runtime && (!runtime.canEdit || !runtime.canMutate || owner))
  const hasTimeline = Object.values(previewEdit.timeline).some((items) => Array.isArray(items) && items.length > 0)
  return <section className={`smart-edit-node nowheel${docked ? ' is-preview' : ''}`} aria-label={docked ? '剪辑视频' : '剪辑成片配置'}>
    {!docked ? <div className="smart-edit-node__playbooks" role="tablist" aria-label="剪辑玩法">
      {SMART_EDIT_PLAYBOOKS.map((item, index) => <StudioComposerChip
        key={item.id} label={item.label} arrow={false} role="tab" aria-selected={edit.playbook === item.id}
        active={edit.playbook === item.id} tabIndex={edit.playbook === item.id ? 0 : -1}
        className="nodrag" disabled={readOnly || current.status === 'generating'}
        onClick={() => dispatchSmartEdit(nodeId, { type: 'setPlaybook', playbook: item.id })}
        onKeyDown={(event) => {
          const next = event.key === 'ArrowRight' ? (index + 1) % 3 : event.key === 'ArrowLeft' ? (index + 2) % 3 : event.key === 'Home' ? 0 : event.key === 'End' ? 2 : -1
          if (next < 0) return
          event.preventDefault(); event.stopPropagation()
          dispatchSmartEdit(nodeId, { type: 'setPlaybook', playbook: SMART_EDIT_PLAYBOOKS[next].id })
          ;(event.currentTarget.parentElement?.children[next] as HTMLElement)?.focus()
        }} />)}
    </div> : null}
    {hasSources || hasTimeline || current.mediaUrl ? <div className="smart-edit-node__preview nodrag">
      {editorOpen && chrome === 'expanded' ? <span className="smart-edit-node__hint">正在全屏精修</span> : hasTimeline ? <SmartEditPreview nodeId={nodeId} edit={previewEdit} aspectRatio={current.generationOptions?.aspectRatio} active={docked} />
        : source?.data.mediaUrl || current.mediaUrl ? <SmartEditSourcePreview url={source?.data.mediaUrl || current.mediaUrl!} />
          : <span className="smart-edit-node__hint">打开剪辑台整理已连接的素材</span>}
      {!editorOpen ? <button type="button" data-smart-edit-open={nodeId} className="smart-edit-node__open-label" aria-label="打开剪辑成片" onClick={() => openSmartEditEditor(nodeId)}><ScissorOutlined /> 打开剪辑成片</button> : null}
    </div> : <div className="smart-edit-node__empty"><ScissorOutlined /><p>空空如也，请连接视频、图片或音频节点后操作</p></div>}
    {!docked && current.errorMessage ? <small role="alert">{current.errorMessage}</small> : null}
    {!docked && owner ? <small>{owner} 正在剪辑</small> : null}
  </section>
}
