'use client'

import { StudioCanvasPopover } from '@/components/studio/canvas/StudioCanvasPopover'
import { StudioComposerReferenceMentionButton } from './StudioComposerReferenceMentionButton'
import { useEffect, useState } from 'react'
import {
  CloseOutlined,
  EditOutlined,
  FileImageOutlined,
  FileTextOutlined,
  PlayCircleOutlined
} from '@ant-design/icons'
import { useStudioUiStore } from '@/stores/studioUi'
import type { StudioComposerRef, StudioMediaKind } from '@/types/studio'
import { isComposerRefStripVisible } from '@/utils/studio/studioComposerRefs'
import { resolveStudioScriptNodeText } from '@/utils/studio/studioScriptNode'
import { getStudioComposerPopupContainer } from '@/utils/studio/studioComposerPopupContainer'

function iconFor(mediaKind: StudioMediaKind | undefined) {
  if (mediaKind === 'video') return <PlayCircleOutlined />
  if (mediaKind === 'image') return <FileImageOutlined />
  return <FileTextOutlined />
}

export function StudioComposerReferenceCard({
  refItem,
  title,
  summary,
  mediaKind,
  index,
  onInsert,
  onRemove,
  onRename
}: {
  refItem: StudioComposerRef
  title: string
  summary: string
  mediaKind: StudioMediaKind | undefined
  index?: number
  onInsert?: (ref: StudioComposerRef) => void
  onRemove?: (ref: StudioComposerRef) => void
  onRename?: (ref: StudioComposerRef, title: string) => void
}) {
  const audio = mediaKind === 'audio'
  const [editingTitle, setEditingTitle] = useState(false)
  const [titleDraft, setTitleDraft] = useState(title)
  useEffect(() => { if (!editingTitle) setTitleDraft(title) }, [editingTitle, title])
  const commitTitle = () => {
    const next = titleDraft.trim()
    setEditingTitle(false)
    if (next && next !== title) onRename?.(refItem, next)
    else setTitleDraft(title)
  }
  return (
    <span className="studio-composer-reference-card">
      <StudioCanvasPopover
        trigger="click"
        nodePlacement
        arrow={false}
        getPopupContainer={getStudioComposerPopupContainer}
        content={(
          <article className="studio-composer-reference-detail studio-canvas-popover-scroll">
            <strong>{title}</strong>
            {summary || !audio ? <p>{summary || '暂无文本内容'}</p> : null}
          </article>
        )}
        classNames={{ root: 'studio-composer-popover studio-composer-popover--canvas' }}
      >
        <button
          type="button"
          className="studio-composer-reference-card__hit"
          aria-label={`查看引用：${title}`}
        >
          {index != null ? <b>{index}</b> : null}
          {audio ? (
            // The cover is presentation only. The reference keeps its original audio URL.
            // eslint-disable-next-line @next/next/no-img-element
            <img className="studio-composer-reference-card__cover" src="/studio/audio-reference-cover.webp"
              alt="" width={44} height={44} draggable={false} />
          ) : <i aria-hidden>{iconFor(mediaKind)}</i>}
        </button>
      </StudioCanvasPopover>
      {onInsert ? (
        <StudioComposerReferenceMentionButton title={title} onInsert={() => onInsert(refItem)} />
      ) : null}
      {onRemove ? (
        <button
          type="button"
          className="studio-composer-reference-card__remove"
          aria-label={`移除引用：${title}`}
          onClick={(event) => {
            event.stopPropagation()
            onRemove(refItem)
          }}
        >
          <CloseOutlined />
        </button>
      ) : null}
      {onRename && !editingTitle ? (
        <button
          type="button"
          className="studio-composer-reference-card__rename"
          aria-label={`重命名引用：${title}`}
          onClick={(event) => { event.stopPropagation(); setEditingTitle(true) }}
        ><EditOutlined /></button>
      ) : null}
      {editingTitle ? (
        <input
          className="studio-composer-reference-card__rename-input"
          aria-label={`引用名称：${title}`}
          value={titleDraft}
          autoFocus
          onChange={(event) => setTitleDraft(event.target.value)}
          onClick={(event) => event.stopPropagation()}
          onBlur={commitTitle}
          onKeyDown={(event) => {
            if (event.key === 'Enter') { event.preventDefault(); commitTitle() }
            if (event.key === 'Escape') { setEditingTitle(false); setTitleDraft(title) }
          }}
        />
      ) : null}
    </span>
  )
}

export function listStudioComposerReferenceCards(
  refs: StudioComposerRef[] | undefined
): Array<{
  ref: StudioComposerRef
  mediaKind: StudioMediaKind | undefined
  title: string
  summary: string
  index: number
}> {
  const nodes = useStudioUiStore.getState().nodes
  const byId = new Map(nodes.map((node) => [node.id, node]))
  return (refs ?? [])
    .filter((ref) => isComposerRefStripVisible(ref))
    .flatMap((ref, index) => {
      const source = ref.nodeId ? byId.get(ref.nodeId) : undefined
      const mediaKind = source?.data.mediaKind ?? ref.mediaKind
      const previewUrl = source?.data.mediaUrl ?? ref.previewUrl
      if (previewUrl && (mediaKind === 'image' || mediaKind === 'video')) return []
      const summary = source ? resolveStudioScriptNodeText(source.data) : ref.textContent || ''
      return [{
        ref,
        mediaKind,
        title: source?.data.title ?? ref.title,
        summary,
        index: index + 1
      }]
    })
}

export function StudioComposerReferenceCards({
  refs,
  onRemove
}: {
  refs: StudioComposerRef[] | undefined
  onRemove?: (ref: StudioComposerRef) => void
}) {
  const nodeIds = new Set((refs ?? []).flatMap((ref) => ref.nodeId ? [ref.nodeId] : []))
  const sourceSignature = useStudioUiStore((state) => state.nodes
    .filter((node) => nodeIds.has(node.id))
    .map((node) => `${node.id}\0${node.data.title}\0${node.data.mediaKind ?? ''}\0${node.data.mediaUrl ?? ''}\0${resolveStudioScriptNodeText(node.data)}\0${node.data.prompt}`)
    .join('\n'))
  void sourceSignature
  const cards = listStudioComposerReferenceCards(refs)
  if (!cards.length) return null

  return (
    <div className="studio-composer-reference-cards studio-canvas-popover-scroll" aria-label="上游引用内容">
      {cards.map(({ ref, mediaKind, title, summary, index }) => (
        <StudioComposerReferenceCard
          key={ref.id}
          refItem={ref}
          title={title}
          summary={summary}
          mediaKind={mediaKind}
          index={index}
          onRemove={onRemove}
        />
      ))}
    </div>
  )
}
