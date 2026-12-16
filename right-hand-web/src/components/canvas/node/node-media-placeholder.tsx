'use client'

import {useTranslation} from '@/locales'
import {PictureOutlined, ReloadOutlined, VideoCameraOutlined} from '@ant-design/icons'
import {CanvasTooltip} from '../chrome/canvas-tooltip'

export function NodeMediaPlaceholder({
    kind,
    failed,
    onRetry
}: {
    kind: 'image' | 'video'
    failed: boolean
    onRetry?: () => void
}) {
    const translate = useTranslation()
    const label =
        kind === 'image'
            ? translate('components.canvas.node.node.media.placeholder.1f7ddfb7')
            : translate('components.canvas.node.node.media.placeholder.f0387568')
    return (
        <div className={`node-media-placeholder${failed ? ' is-failed nodrag' : ''}`} role="status">
            <span className="node-media-placeholder__icon" aria-hidden>
                {kind === 'image' ? <PictureOutlined /> : <VideoCameraOutlined />}
            </span>
            <span>
                {failed
                    ? translate('components.canvas.node.node.media.placeholder.b8c318ad', {p0: label ?? ''})
                    : translate('components.canvas.node.node.media.placeholder.6197fa76', {p0: label ?? ''})}
            </span>
            {failed && onRetry ? (
                <CanvasTooltip title={translate('components.canvas.node.node.media.placeholder.9fab2fcc')}>
                    <button
                        type="button"
                        onClick={(event) => {
                            event.stopPropagation()
                            onRetry()
                        }}
                    >
                        <ReloadOutlined aria-hidden />
                        {translate('components.canvas.node.node.media.placeholder.ca03b1cf')}
                    </button>
                </CanvasTooltip>
            ) : null}
        </div>
    )
}
