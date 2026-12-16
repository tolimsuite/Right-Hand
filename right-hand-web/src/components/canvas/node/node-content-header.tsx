'use client'

import {useTranslation} from '@/locales'
import {
    CameraOutlined,
    DownloadOutlined,
    EditOutlined,
    ExpandAltOutlined,
    FastBackwardOutlined,
    FastForwardOutlined
} from '@ant-design/icons'
import type {MediaKind, NodeStatus} from '@/types'
import {StudioChromeIcon} from '@/components/studio/theme/studio-chrome-icon'
import {StatusBadge} from './status-badge'
import {CanvasTooltip} from '../chrome/canvas-tooltip'
import {InlineNodeTitle} from './inline-node-title'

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
    const translate = useTranslation()
    const action = (label: string, icon: React.ReactNode, onClick?: () => void, disabled = false) => (
        <CanvasTooltip
            title={
                disabled ? translate('components.canvas.node.node.content.header.d4adabd6', {p0: label ?? ''}) : label
            }
        >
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
                {onOpenImageTools
                    ? action(
                          translate('components.canvas.node.node.content.header.bf37b9da'),
                          <StudioChromeIcon name="sparkle" fallback={<EditOutlined />} />,
                          onOpenImageTools
                      )
                    : null}
                {onPreview
                    ? action(
                          translate('components.canvas.node.node.content.header.ca25f1d1'),
                          <StudioChromeIcon name="expand" fallback={<ExpandAltOutlined />} />,
                          onPreview
                      )
                    : null}
                {onDownload
                    ? action(
                          translate('components.canvas.node.node.content.header.8bc55578'),
                          <StudioChromeIcon name="download" fallback={<DownloadOutlined />} />,
                          onDownload
                      )
                    : null}
                {mediaKind === 'video' && (onCaptureFirst || onCaptureCurrent || onCaptureLast) ? (
                    <>
                        {onCaptureFirst
                            ? action(
                                  translate('components.canvas.node.node.content.header.cb541a84'),
                                  <FastBackwardOutlined />,
                                  onCaptureFirst,
                                  !videoPlayable || captureBusy
                              )
                            : null}
                        {onCaptureCurrent
                            ? action(
                                  translate('components.canvas.node.node.content.header.83474218'),
                                  <CameraOutlined />,
                                  onCaptureCurrent,
                                  !videoPlayable || captureBusy
                              )
                            : null}
                        {onCaptureLast
                            ? action(
                                  translate('components.canvas.node.node.content.header.6bf0fda3'),
                                  <FastForwardOutlined />,
                                  onCaptureLast,
                                  !videoPlayable || captureBusy
                              )
                            : null}
                    </>
                ) : null}
            </div>
        </header>
    )
}
