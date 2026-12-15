'use client'

import {
  CameraOutlined,
  DownloadOutlined,
  EditOutlined,
  ExpandAltOutlined,
  FastBackwardOutlined,
  FastForwardOutlined
} from '@ant-design/icons'
import type { MediaKind, NodeStatus } from '@/types'
import { StudioChromeIcon } from '@/components/studio/theme/studio-chrome-icon'
import { StatusBadge } from './status-badge'
import { CanvasTooltip } from '../chrome/canvas-tooltip'
import { InlineNodeTitle } from './inline-node-title'

export interface NodeContentHeaderProps {
  title: string
  status: NodeStatus
  mediaKind?: MediaKind
  videoPlayable?: boolean
  captureBusy?: boolean
  titleEditable?: boolean
  onSelect: () => void
  onTitleChange?: (title: string) => void
  onOpenImageTools?: () => void
  onPreview?: () => void
  onDownload?: () => void
  onCaptureFirst?: () => void
  onCaptureCurrent?: () => void
  onCaptureLast?: () => void
}

export function NodeContentHeader({
  title,
  status,
  mediaKind,
  videoPlayable,
  captureBusy,
  titleEditable,
  onSelect,
  onTitleChange,
  onOpenImageTools,
  onPreview,
  onDownload,
  onCaptureFirst,
  onCaptureCurrent,
  onCaptureLast
}: NodeContentHeaderProps) {
  const action = (label: string, icon: React.ReactNode, onClick?: () => void, disabled = false) => (
    <CanvasTooltip title={disabled ? `${label}暂不可用` : label}>
      <span className="node-content-header__action-tooltip nodrag">
        <button
          type="button"
          className="node-content-header__action nodrag"
          aria-label={label}
          disabled={disabled}
          onClick={(event) => {
            event.stopPropagation()
            onClick?.()
          }}
        >
          {icon}
        </button>
      </span>
    </CanvasTooltip>
  )

  return (
    <header className="node-card__header node-content-header">
      <div className="node-content-header__identity nodrag">
        <span className="node-card__heading">
          <InlineNodeTitle
            title={title}
            editable={titleEditable}
            onActivate={onSelect}
            onCommit={onTitleChange}
          />
        </span>
        <StatusBadge status={status} />
      </div>
      <div className="node-content-header__actions nodrag">
        {onOpenImageTools ? action('图片编辑工具', <StudioChromeIcon name="sparkle" fallback={<EditOutlined />} />, onOpenImageTools) : null}
        {onPreview ? action('全屏预览', <StudioChromeIcon name="expand" fallback={<ExpandAltOutlined />} />, onPreview) : null}
        {onDownload ? action('下载', <StudioChromeIcon name="download" fallback={<DownloadOutlined />} />, onDownload) : null}
        {mediaKind === 'video' && (onCaptureFirst || onCaptureCurrent || onCaptureLast) ? (
          <>
            {onCaptureFirst
              ? action('截取首帧', <FastBackwardOutlined />, onCaptureFirst, !videoPlayable || captureBusy)
              : null}
            {onCaptureCurrent
              ? action('截取当前帧', <CameraOutlined />, onCaptureCurrent, !videoPlayable || captureBusy)
              : null}
            {onCaptureLast
              ? action('截取尾帧', <FastForwardOutlined />, onCaptureLast, !videoPlayable || captureBusy)
              : null}
          </>
        ) : null}
      </div>
    </header>
  )
}
