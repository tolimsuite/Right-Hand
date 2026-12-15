import {translate as translateGlobal, useTranslation} from '@/locales'
import {LeftOutlined, RightOutlined} from '@ant-design/icons'
import {Modal} from 'antd'
import {useState} from 'react'
import ImagePreviewViewer from '@/components/share/media/image-preview-viewer'

export interface ImageGalleryPreviewItem {
    url: string
    title?: string
}

function GalleryPreviewContent({
                                   list,
                                   initialIndex
                               }: {
    list: Array<{ url: string; title: string }>
    initialIndex: number
}) {
    const translate = useTranslation()
    const [index, setIndex] = useState(() =>
        Math.min(Math.max(initialIndex, 0), list.length - 1)
    )
    const current = list[index]!
    const hasMulti = list.length > 1

    const goPrev = () => setIndex((i) => (i - 1 + list.length) % list.length)
    const goNext = () => setIndex((i) => (i + 1) % list.length)

    return (
        <div className="image-gallery-preview-modal">
            <div className="image-gallery-preview-modal__stage-wrap">
                {hasMulti ? (
                    <button
                        className="image-gallery-preview-modal__nav image-gallery-preview-modal__nav--prev"
                        type="button"
                        aria-label={translate('components.supporting.utils.open.image.gallery.preview.modal.0d5bb5cd')}
                        onClick={goPrev}
                    >
                        <LeftOutlined/>
                    </button>
                ) : null}
                <ImagePreviewViewer
                    key={index}
                    url={current.url}
                    alt={current.title}
                    headerTitle={current.title}
                    fillStage
                    stageFitRatio={1}
                />
                {hasMulti ? (
                    <button
                        className="image-gallery-preview-modal__nav image-gallery-preview-modal__nav--next"
                        type="button"
                        aria-label={translate('components.supporting.utils.open.image.gallery.preview.modal.9f831ac9')}
                        onClick={goNext}
                    >
                        <RightOutlined/>
                    </button>
                ) : null}
            </div>
            {hasMulti ? (
                <div className="image-gallery-preview-modal__counter">
                    {index + 1} / {list.length}
                </div>
            ) : null}
        </div>
    )
}

export function openImageGalleryPreviewModal(
    images: ImageGalleryPreviewItem[],
    initialIndex = 0
) {
    const list = images
        .map((item) => ({
            url: String(item.url || '').trim(),
            title: String(item.title || '').trim() || translateGlobal('components.supporting.utils.open.image.gallery.preview.modal.044b17cd')
        }))
        .filter((item) => item.url)
    if (!list.length) return

    Modal.info({
        icon: null,
        width: '100%',
        centered: false,
        closable: true,
        mask: {closable: true},
        footer: null,
        style: {top: 0, paddingBottom: 0, margin: 0},
        wrapClassName: 'image-gallery-preview-modal-wrap',
        content: <GalleryPreviewContent list={list} initialIndex={initialIndex}/>
    })
}
