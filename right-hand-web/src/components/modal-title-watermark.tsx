import './modal-title-watermark.css'

export interface ModalTitleWatermarkProps {
  title: string
  watermark?: string
}

export function ModalTitleWatermark({ title, watermark = 'CHOICE' }: ModalTitleWatermarkProps) {
  return (
    <div className="modal-title-watermark">
      <span className="modal-title-watermark__bg" aria-hidden="true">
        {watermark}
      </span>
      <span className="modal-title-watermark__text">{title}</span>
    </div>
  )
}

export default ModalTitleWatermark
