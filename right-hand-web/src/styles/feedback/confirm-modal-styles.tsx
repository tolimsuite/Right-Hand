import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.ant-modal-wrap.app-confirm-wrap:not(.image-preview-modal-wrap):not(.image-gallery-preview-modal-wrap):not(.video-preview-modal-wrap)
  .ant-modal,
.ant-modal-wrap.home-confirm-wrap .ant-modal,
.ant-modal-wrap.recharge-confirm-wrap .ant-modal {
  width: min(420px, calc(100vw - 32px)) !important;
  max-width: min(420px, calc(100vw - 32px)) !important;
  margin: 0 auto;
}
.ant-modal-wrap.app-confirm-wrap:not(.image-preview-modal-wrap):not(.image-gallery-preview-modal-wrap):not(.video-preview-modal-wrap)
  .ant-modal-content,
.ant-modal-wrap.home-confirm-wrap .ant-modal-content,
.ant-modal-wrap.recharge-confirm-wrap .ant-modal-content {
  display: block !important;
  overflow: visible !important;
  max-height: none !important;
}
.ant-modal-wrap.app-confirm-wrap:not(.image-preview-modal-wrap):not(.image-gallery-preview-modal-wrap):not(.video-preview-modal-wrap)
  .ant-modal-body,
.ant-modal-wrap.home-confirm-wrap .ant-modal-body,
.ant-modal-wrap.recharge-confirm-wrap .ant-modal-body {
  display: block !important;
  overflow: visible !important;
  flex: none !important;
  min-height: auto !important;
  padding: 0 !important;
}
.ant-modal-wrap.app-confirm-wrap:not(.image-preview-modal-wrap):not(.image-gallery-preview-modal-wrap):not(.video-preview-modal-wrap)
  .ant-modal-confirm-body,
.ant-modal-wrap.home-confirm-wrap .ant-modal-confirm-body,
.ant-modal-wrap.recharge-confirm-wrap .ant-modal-confirm-body,
.app-confirm-modal .ant-modal-confirm-body,
.home-confirm-modal .ant-modal-confirm-body,
.recharge-confirm-modal .ant-modal-confirm-body {
  display: flex !important;
  flex-direction: row !important;
  flex-wrap: nowrap !important;
  align-items: flex-start !important;
}
.ant-modal-wrap.app-confirm-wrap:not(.image-preview-modal-wrap):not(.image-gallery-preview-modal-wrap):not(.video-preview-modal-wrap)
  .ant-modal-confirm-btns,
.ant-modal-wrap.home-confirm-wrap .ant-modal-confirm-btns,
.ant-modal-wrap.recharge-confirm-wrap .ant-modal-confirm-btns,
.app-confirm-modal .ant-modal-confirm-btns,
.home-confirm-modal .ant-modal-confirm-btns,
.recharge-confirm-modal .ant-modal-confirm-btns {
  display: flex !important;
  flex-direction: row !important;
  flex-wrap: nowrap !important;
  justify-content: flex-end !important;
  align-items: center !important;
  gap: 8px !important;
  width: 100% !important;
  margin-top: 20px !important;
  float: none !important;
}
.app-confirm-wrap:not(.image-preview-modal-wrap):not(.image-gallery-preview-modal-wrap):not(
    .video-preview-modal-wrap
  )
  .ant-modal-content,
.app-confirm-modal.ant-modal .ant-modal-content,
.home-confirm-wrap .ant-modal-content,
.home-confirm-modal.ant-modal .ant-modal-content,
.recharge-confirm-wrap .ant-modal-content,
.recharge-confirm-modal.ant-modal .ant-modal-content {
  border-radius: 8px !important;
}
:where(html:not([data-canvas-free-theme])) .app-confirm-wrap:not(.image-preview-modal-wrap):not(.image-gallery-preview-modal-wrap):not(
    .video-preview-modal-wrap
  )
  .ant-modal-content,
:where(html:not([data-canvas-free-theme])) .app-confirm-modal.ant-modal .ant-modal-content,
:where(html:not([data-canvas-free-theme])) .home-confirm-wrap .ant-modal-content,
:where(html:not([data-canvas-free-theme])) .home-confirm-modal.ant-modal .ant-modal-content,
:where(html:not([data-canvas-free-theme])) .recharge-confirm-wrap .ant-modal-content,
:where(html:not([data-canvas-free-theme])) .recharge-confirm-modal.ant-modal .ant-modal-content {
  background: var(--create-surface-modal, var(--ui-surface, rgba(25, 26, 29, 1))) !important;
  box-shadow: var(--ui-shadow, 0 24px 56px rgba(8, 12, 24, 0.45)) !important;
}
.ant-modal-wrap.image-preview-modal-wrap .ant-modal.app-confirm-modal .ant-modal-content,
.ant-modal-wrap.image-preview-modal-wrap .ant-modal.app-confirm-modal .ant-modal-container,
.ant-modal-wrap.image-gallery-preview-modal-wrap .ant-modal.app-confirm-modal .ant-modal-content,
.ant-modal-wrap.image-gallery-preview-modal-wrap .ant-modal.app-confirm-modal .ant-modal-container,
.ant-modal-wrap.video-preview-modal-wrap .ant-modal.app-confirm-modal .ant-modal-content,
.ant-modal-wrap.video-preview-modal-wrap .ant-modal.app-confirm-modal .ant-modal-container {
  border-radius: 0 !important;
  padding: 0 !important;
}
:where(html:not([data-canvas-free-theme])) .ant-modal-wrap.image-preview-modal-wrap .ant-modal.app-confirm-modal .ant-modal-content,
:where(html:not([data-canvas-free-theme])) .ant-modal-wrap.image-preview-modal-wrap .ant-modal.app-confirm-modal .ant-modal-container,
:where(html:not([data-canvas-free-theme])) .ant-modal-wrap.image-gallery-preview-modal-wrap .ant-modal.app-confirm-modal .ant-modal-content,
:where(html:not([data-canvas-free-theme])) .ant-modal-wrap.image-gallery-preview-modal-wrap .ant-modal.app-confirm-modal .ant-modal-container,
:where(html:not([data-canvas-free-theme])) .ant-modal-wrap.video-preview-modal-wrap .ant-modal.app-confirm-modal .ant-modal-content,
:where(html:not([data-canvas-free-theme])) .ant-modal-wrap.video-preview-modal-wrap .ant-modal.app-confirm-modal .ant-modal-container {
  box-shadow: none !important;
}
:where(html:not([data-canvas-free-theme])) .app-confirm-wrap .ant-modal-confirm-body,
:where(html:not([data-canvas-free-theme])) .app-confirm-modal .ant-modal-confirm-body {
  color: var(--ui-text, #e6edf3) !important;
}
.app-confirm-wrap .ant-modal-confirm-title,
.app-confirm-modal .ant-modal-confirm-title {
  font-weight: 600;
}
:where(html:not([data-canvas-free-theme])) .app-confirm-wrap .ant-modal-confirm-title,
:where(html:not([data-canvas-free-theme])) .app-confirm-modal .ant-modal-confirm-title {
  color: var(--ui-text, #fff) !important;
}
:where(html:not([data-canvas-free-theme])) .app-confirm-wrap .ant-modal-confirm-content,
:where(html:not([data-canvas-free-theme])) .app-confirm-modal .ant-modal-confirm-content {
  color: var(--ui-muted, #a8b4c4) !important;
}
.app-confirm-wrap .ant-modal-confirm-body > .app-confirm-icon,
.app-confirm-modal .ant-modal-confirm-body > .app-confirm-icon,
.home-confirm-wrap .ant-modal-confirm-body > .app-confirm-icon,
.home-confirm-modal .ant-modal-confirm-body > .app-confirm-icon,
.recharge-confirm-wrap .ant-modal-confirm-body > .app-confirm-icon,
.recharge-confirm-modal .ant-modal-confirm-body > .app-confirm-icon,
html.app-shell-create .ant-modal-confirm .ant-modal-confirm-body > .app-confirm-icon {
  flex: none;
  margin-inline-end: 12px;
  align-self: flex-start;
  margin-top: 2px;
}
.app-confirm-wrap .ant-modal-confirm-body > .ant-modal-confirm-paragraph,
.app-confirm-modal .ant-modal-confirm-body > .ant-modal-confirm-paragraph,
.home-confirm-wrap .ant-modal-confirm-body > .ant-modal-confirm-paragraph,
.home-confirm-modal .ant-modal-confirm-body > .ant-modal-confirm-paragraph,
.recharge-confirm-wrap .ant-modal-confirm-body > .ant-modal-confirm-paragraph,
.recharge-confirm-modal .ant-modal-confirm-body > .ant-modal-confirm-paragraph,
html.app-shell-create .ant-modal-confirm .ant-modal-confirm-body > .ant-modal-confirm-paragraph,
.app-confirm-wrap .ant-modal-confirm-body > .app-confirm-icon + .ant-modal-confirm-paragraph,
.app-confirm-modal .ant-modal-confirm-body > .app-confirm-icon + .ant-modal-confirm-paragraph,
.home-confirm-wrap .ant-modal-confirm-body > .app-confirm-icon + .ant-modal-confirm-paragraph,
.home-confirm-modal .ant-modal-confirm-body > .app-confirm-icon + .ant-modal-confirm-paragraph,
.recharge-confirm-wrap .ant-modal-confirm-body > .app-confirm-icon + .ant-modal-confirm-paragraph,
.recharge-confirm-modal .ant-modal-confirm-body > .app-confirm-icon + .ant-modal-confirm-paragraph,
html.app-shell-create .ant-modal-confirm .ant-modal-confirm-body > .app-confirm-icon + .ant-modal-confirm-paragraph {
  flex: 1 1 auto !important;
  min-width: 0 !important;
  max-width: none !important;
}
.app-confirm-wrap .ant-modal-confirm-btns .ant-btn,
.app-confirm-modal .ant-modal-confirm-btns .ant-btn {
  border-radius: 8px;
  min-width: 72px;
}
:where(html:not([data-canvas-free-theme])) .app-confirm-wrap .ant-modal-confirm-btns .ant-btn-primary:not(.ant-btn-dangerous),
:where(html:not([data-canvas-free-theme])) .app-confirm-modal .ant-modal-confirm-btns .ant-btn-primary:not(.ant-btn-dangerous) {
  background: var(--ui-primary, var(--home-grad-btn, linear-gradient(90deg, #0e59fa 0%, #00abd8 100%))) !important;
  border: none !important;
  color: var(--ui-on-primary, #fff) !important;
}
:where(html:not([data-canvas-free-theme])) .app-confirm-wrap .ant-modal-confirm-btns .ant-btn-primary.ant-btn-dangerous,
:where(html:not([data-canvas-free-theme])) .app-confirm-modal .ant-modal-confirm-btns .ant-btn-primary.ant-btn-dangerous {
  background: var(--ui-primary, linear-gradient(90deg, #c62828 0%, #ff4d4f 100%)) !important;
  border: none !important;
  color: var(--ui-on-primary, #fff) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-confirm .ant-modal-confirm-body > .anticon {
  color: var(--ui-brand, #4ae7fd) !important;
}
`

registerGlobalStyle('styles/feedback/confirm-modal-styles', OwnStyles)
