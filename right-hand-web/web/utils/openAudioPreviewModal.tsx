import { Modal } from 'antd'
import AudioPreviewPlayer from '@/components/common/AudioPreviewPlayer'
import { resolveStackedModalZIndex } from '~/utils/stackedModalZIndex'

export interface OpenAudioPreviewModalOptions {
  url: string
  title?: string
  width?: string | number
}

/** 与图片/视频预览弹窗同全屏壳层；右上角关闭，音频可播放/暂停并显示时长与进度 */
export function openAudioPreviewModal(options: OpenAudioPreviewModalOptions) {
  const url = String(options.url || '').trim()
  if (!url) return
  const title = options.title?.trim() || '预览'
  Modal.info({
    icon: null,
    width: options.width ?? '100%',
    centered: false,
    closable: true,
    mask: { closable: true },
    footer: null,
    zIndex: resolveStackedModalZIndex(),
    style: { top: 0, paddingBottom: 0, margin: 0 },
    wrapClassName: 'video-preview-modal-wrap audio-preview-modal-wrap',
    content: (
      <div className="video-preview-modal-shell audio-preview-modal-shell">
        <div className="video-preview-modal-header">
          <div className="video-preview-modal-header__title" title={title}>
            {title}
          </div>
          <div className="video-preview-modal-header__trail" aria-hidden="true" />
        </div>
        <div className="video-preview-modal-stage audio-preview-modal-stage">
          <AudioPreviewPlayer url={url} title={title} />
        </div>
      </div>
    )
  })
}
