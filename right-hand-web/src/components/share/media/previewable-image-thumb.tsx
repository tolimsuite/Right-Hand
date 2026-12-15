'use client'

import {useTranslation} from '@/locales'
import {ShimmerImage} from '@/components/share/media/shimmer-image'
import {ZoomInOutlined} from '@ant-design/icons'
import {openImagePreviewModal} from '@/utils/open-image-preview-modal'
import './previewable-image-thumb-styles'

export interface PreviewableImageThumbProps {
    src?: string
    alt?: string
    title?: string
    objectFit?: 'cover' | 'contain' | 'fill' | 'none' | 'scale-down'
}

export function PreviewableImageThumb({
                                          src = '',
                                          alt = '',
                                          title = '',
                                          objectFit = 'contain'
                                      }: PreviewableImageThumbProps) {
    const translate = useTranslation()
    const resolvedSrc = String(src || '').trim()

    function handlePreview(event: React.MouseEvent) {
        event.stopPropagation()
        if (!resolvedSrc) return
        openImagePreviewModal({
            url: resolvedSrc,
            title: title || alt || translate('components.share.media.previewable.image.thumb.16a0a9b0')
        })
    }

    return (
        <div
            className={`previewable-image-thumb${resolvedSrc ? '' : ' previewable-image-thumb--disabled'}`}
            onClick={handlePreview}
        >
            {resolvedSrc ? (
                <ShimmerImage
                    src={resolvedSrc}
                    alt={alt}
                    imgClass="previewable-image-thumb__img"
                    wrapperClass="previewable-image-thumb__shimmer"
                    objectFit={objectFit}
                    revealDirection="fade"
                />
            ) : null}
            {resolvedSrc ? (
                <div className="previewable-image-thumb__overlay" aria-hidden="true">
                    <ZoomInOutlined className="previewable-image-thumb__zoom"/>
                </div>
            ) : null}
        </div>
    )
}

export default PreviewableImageThumb
