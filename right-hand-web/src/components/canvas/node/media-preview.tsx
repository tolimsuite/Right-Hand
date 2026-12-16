'use client'

import {useTranslation} from '@/locales'
import type {RefObject} from 'react'
import {PlayCircleOutlined} from '@ant-design/icons'
import type {MediaKind, NodeKind} from '@/types'
import {resolveMediaPlaybackUrl} from '@/utils/media-fetch'
import {openImagePreviewModal} from '@/utils/open-image-preview-modal'
import {openVideoPreviewModal} from '@/utils/open-video-preview-modal'

export interface MediaPreviewProps {
    kind: NodeKind
    mediaKind?: MediaKind
    mediaUrl: string
    title: string
    videoRef?: RefObject<HTMLVideoElement | null>
    onIntrinsicSize?: (width: number, height: number) => void
}

export function MediaPreview({kind, mediaKind, mediaUrl, title, videoRef, onIntrinsicSize}: MediaPreviewProps) {
    const translate = useTranslation()
    if (kind === 'video' || mediaKind === 'video') {
        if (isImagePreviewUrl(mediaUrl)) {
            return (
                <button
                    type="button"
                    className="node-card__preview node-card__preview--video-poster nodrag"
                    aria-label={translate('components.canvas.node.media.preview.d5a81ca7', {p0: title ?? ''})}
                    onClick={(event) => {
                        event.stopPropagation()
                        openImagePreviewModal({
                            url: mediaUrl,
                            title: translate('components.canvas.node.media.preview.922c1895', {p0: title ?? ''})
                        })
                    }}
                >
                    <img
                        src={mediaUrl}
                        alt={translate('components.canvas.node.media.preview.1cc56feb', {p0: title ?? ''})}
                        draggable={false}
                        onLoad={(event) =>
                            onIntrinsicSize?.(event.currentTarget.naturalWidth, event.currentTarget.naturalHeight)
                        }
                    />
                    <span className="node-card__video-placeholder">
                        <PlayCircleOutlined /> {translate('components.canvas.node.media.preview.b9496cca')}
                    </span>
                </button>
            )
        }
        const playbackUrl = resolveMediaPlaybackUrl(mediaUrl)
        return (
            <div className="node-card__preview nodrag nowheel">
                <video
                    ref={videoRef}
                    src={playbackUrl}
                    controls
                    preload="metadata"
                    playsInline
                    aria-label={translate('components.canvas.node.media.preview.1539864c', {p0: title ?? ''})}
                    onLoadedMetadata={(event) =>
                        onIntrinsicSize?.(event.currentTarget.videoWidth, event.currentTarget.videoHeight)
                    }
                    onDoubleClick={(event) => {
                        event.stopPropagation()
                        openVideoPreviewModal({url: playbackUrl, title})
                    }}
                >
                    {translate('components.canvas.node.media.preview.f14a595b')}
                </video>
            </div>
        )
    }
    if (mediaKind === 'image') {
        return (
            <button
                type="button"
                className="node-card__preview nodrag"
                aria-label={translate('components.canvas.node.media.preview.eea751ea', {p0: title ?? ''})}
                onClick={(event) => {
                    event.stopPropagation()
                    openImagePreviewModal({url: mediaUrl, title})
                }}
            >
                <img
                    data-source-image="true"
                    src={mediaUrl}
                    alt={translate('components.canvas.node.media.preview.9fcebed8', {p0: title ?? ''})}
                    draggable={false}
                    onLoad={(event) =>
                        onIntrinsicSize?.(event.currentTarget.naturalWidth, event.currentTarget.naturalHeight)
                    }
                />
            </button>
        )
    }
    if (mediaKind === 'audio') {
        return (
            <div className="node-card__audio nodrag nowheel">
                <audio controls src={resolveMediaPlaybackUrl(mediaUrl)} />
            </div>
        )
    }
    return null
}

export function isImagePreviewUrl(url: string): boolean {
    return /^data:image\//i.test(url) || /\.(?:avif|gif|jpe?g|png|svg|webp)(?:[?#]|$)/i.test(url)
}
