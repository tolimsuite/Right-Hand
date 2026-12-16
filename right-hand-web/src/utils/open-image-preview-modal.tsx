import {translate as translateGlobal} from '@/locales'
import ImagePreviewViewer from '@/components/share/media/image-preview-viewer'
import {Modal} from 'antd'
import {resolveStackedModalZIndex} from '@/utils/stacked-modal-z-index'

export interface OpenImagePreviewModalOptions {
    url: string
    title?: string
    width?: string | number
}

export function openImagePreviewModal(options: OpenImagePreviewModalOptions) {
    const url = String(options.url || '').trim()
    if (!url) return
    const title =
        options.title?.trim() || translateGlobal('components.supporting.utils.open.image.preview.modal.16a0a9b0')
    Modal.info({
        icon: null,
        width: options.width ?? '100%',
        centered: false,
        closable: true,
        mask: {closable: true},
        footer: null,
        zIndex: resolveStackedModalZIndex(),
        style: {top: 0, paddingBottom: 0, margin: 0},
        wrapClassName: 'image-preview-modal-wrap',
        content: (
            <div className="image-preview-modal-shell">
                <ImagePreviewViewer url={url} alt={title} headerTitle={title} fillStage stageFitRatio={1} />
            </div>
        )
    })
}
