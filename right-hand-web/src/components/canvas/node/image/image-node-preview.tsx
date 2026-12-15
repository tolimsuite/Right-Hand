'use client'

import { DownloadOutlined, ExpandAltOutlined } from '@ant-design/icons'
import { useRef, useState } from 'react'
import { useMediaInView } from '@/hooks/studio/use-media-in-view'
import { NodeMediaPlaceholder } from '../node-media-placeholder'
import { CanvasTooltip } from '../../chrome/canvas-tooltip'

export function ImageNodePreview({
  mediaUrl,
  title,
  deferOffscreen = false,
  onIntrinsicSize,
  onPreview,
  onDownload
}: {
  mediaUrl: string
  title: string
  deferOffscreen?: boolean
  onIntrinsicSize?: (width: number, height: number) => void
  onPreview: () => void
  onDownload: () => void
}) {
  const host = useRef<HTMLDivElement>(null)
  const image = useRef<HTMLImageElement>(null)
  const [attempt, setAttempt] = useState(0)
  const [load, setLoad] = useState<{ key: string; failed: boolean } | null>(null)
  const loadKey = mediaUrl + ':' + attempt
  const settled = load?.key === loadKey
  const failed = settled && load?.failed === true
  const requested = useMediaInView(host, deferOffscreen)
  return (
    <div ref={host} className="image-node-preview">
      <img
        key={loadKey}
        ref={image}
        data-source-image="true"
        src={requested ? mediaUrl : undefined}
        decoding={deferOffscreen ? 'async' : 'auto'}
        alt={`${title}预览`}
        draggable={false}
        style={deferOffscreen && (!settled || failed) ? { visibility: 'hidden' } : undefined}
        onError={event => { if (deferOffscreen && event.currentTarget === image.current) setLoad({ key: loadKey, failed: true }) }}
        onLoad={(event) => {
          if (event.currentTarget !== image.current) return
          if (deferOffscreen) setLoad({ key: loadKey, failed: false })
          onIntrinsicSize?.(event.currentTarget.naturalWidth, event.currentTarget.naturalHeight)
        }}
      />
      {deferOffscreen && (!settled || failed)
        ? <NodeMediaPlaceholder kind="image" failed={failed} onRetry={() => setAttempt(value => value + 1)} />
        : null}
      <div className="image-node-preview__actions nodrag">
        <CanvasTooltip title="放大预览">
          <button
            type="button"
            className="image-node-preview__action"
            aria-label="放大预览"
            onClick={(event) => {
              event.stopPropagation()
              onPreview()
            }}
          >
            <ExpandAltOutlined />
          </button>
        </CanvasTooltip>
        <CanvasTooltip title="下载">
          <button
            type="button"
            className="image-node-preview__action"
            aria-label="下载图片"
            onClick={(event) => {
              event.stopPropagation()
              onDownload()
            }}
          >
            <DownloadOutlined />
          </button>
        </CanvasTooltip>
      </div>
    </div>
  )
}
