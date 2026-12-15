import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-radio-checked .ant-radio-inner {
  border-color: var(--ui-ring, #00abd8) !important;
  background-color: var(--ui-raised, #00abd8) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-radio:hover .ant-radio-inner {
  border-color: var(--ui-ring, #4ae7fd) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-checkbox-checked .ant-checkbox-inner {
  background-color: var(--ui-raised, #00abd8) !important;
  border-color: var(--ui-ring, #00abd8) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-checkbox:hover .ant-checkbox-inner {
  border-color: var(--ui-ring, #4ae7fd) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-switch-checked {
  background: var(--ui-raised, #00abd8) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create  .ant-modal-wrap  {
  background: var(--ui-bg, rgba(18,18,18, 0.7));
}
html.app-shell-create:not(.app-shell-studio) .ant-modal .ant-modal-header {
  padding: var(--app-modal-header-padding, 0) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-header {
  background: transparent !important;
  border-bottom-color: transparent !important;
}
.ant-modal-close-x{
  font-size: 26px !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-title {
  color: var(--ui-text, #fff) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-close {
  color: var(--ui-muted, #8e97a5) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-close:hover {
  color: var(--ui-brand, #4ae7fd) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body {
  color: var(--ui-text, #e6edf3) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-content {
  color: var(--ui-text, #e6edf3) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body *:not(img):not(video):not(canvas):not(input):not(textarea):not(select):not(button):not(a):not(:is(button *, a *)) {
  color: var(--ui-text, #e6edf3);
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body input,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body textarea {
  color: var(--ui-text, #e6edf3) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body *::placeholder {
  color: var(--ui-muted, #8e97a5) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body .ant-btn-primary,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body .ant-btn-primary * {
  color: var(--ui-on-primary, #fff);
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body .recharge-package__buy,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body .recharge-package__buy * {
  color: var(--recharge-action-ink, var(--ui-on-primary, #111215));
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body .recharge-package__buy:disabled:not([aria-busy='true']),
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body .recharge-package__buy:disabled:not([aria-busy='true']) * {
  color: var(--recharge-muted, var(--ui-muted, #8e97a5));
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body .ant-btn-link,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body .ant-btn-link * {
  color: var(--ui-brand, #4ae7fd) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body .ant-btn-default,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body .ant-btn-default * {
  color: var(--ui-text, #e6edf3) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body .ant-form-item-extra,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body .ant-input-data-count,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body .ant-select-selection-placeholder {
  color: var(--ui-muted, #8e97a5) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body .ant-typography-danger,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body .ant-form-item-explain-error {
  color: var(--ui-danger, #ff7875) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body .ant-typography-secondary {
  color: var(--ui-muted, #8e97a5) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body .ant-alert-message {
  color: var(--ui-text, #e6edf3) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-body .ant-alert-description {
  color: var(--ui-muted, #a8b0ba) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-footer,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-footer * {
  color: var(--ui-text, #e6edf3) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-footer .ant-btn-primary,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-footer .ant-btn-primary * {
  color: var(--ui-on-primary, #fff) !important;
}
html.app-shell-create .create-flow-modal .ant-btn[class*='btn-cancel'],
html.app-shell-create .create-flow-modal .ant-btn[class*='btn-ok'],
html.app-shell-create .create-flow-modal .ant-btn[class*='__btn-cancel'],
html.app-shell-create .create-flow-modal .ant-btn[class*='__btn-ok'],
html.app-shell-create .create-flow-modal .footer-right .ant-btn,
html.app-shell-create .create-flow-modal .modal-footer .ant-btn,
html.app-shell-create .create-flow-modal .modal-actions .ant-btn,
html.app-shell-create .create-flow-modal .bgam-actions .ant-btn,
html.app-shell-create .create-flow-modal .bgsm-actions .ant-btn,
html.app-shell-create .create-flow-modal .picker-footer .ant-btn,
html.app-shell-create .create-flow-modal .spsm-footer .ant-btn,
html.app-shell-create .create-flow-modal .brdm-footer .ant-btn,
html.app-shell-create .create-flow-modal .ant-modal-footer .ant-btn {
  font-size: 14px !important;
  font-weight: 500 !important;
}
html.app-shell-create .create-flow-modal .ant-btn[class*='btn-cancel'] .text-gradient,
html.app-shell-create .create-flow-modal .ant-btn[class*='btn-ok'] .text-gradient,
html.app-shell-create .create-flow-modal .ant-btn[class*='__btn-cancel'] .text-gradient,
html.app-shell-create .create-flow-modal .ant-btn[class*='__btn-ok'] .text-gradient,
html.app-shell-create .create-flow-modal .footer-right .ant-btn .text-gradient,
html.app-shell-create .create-flow-modal .modal-footer .ant-btn .text-gradient,
html.app-shell-create .create-flow-modal .modal-actions .ant-btn .text-gradient,
html.app-shell-create .create-flow-modal .bgam-actions .ant-btn .text-gradient,
html.app-shell-create .create-flow-modal .bgsm-actions .ant-btn .text-gradient,
html.app-shell-create .create-flow-modal .picker-footer .ant-btn .text-gradient,
html.app-shell-create .create-flow-modal .ant-modal-footer .ant-btn .text-gradient,
html.app-shell-create .create-flow-modal .ant-btn[class*='btn-cancel'] > span,
html.app-shell-create .create-flow-modal .ant-btn[class*='btn-ok'] > span,
html.app-shell-create .create-flow-modal .ant-btn[class*='__btn-cancel'] > span,
html.app-shell-create .create-flow-modal .ant-btn[class*='__btn-ok'] > span,
html.app-shell-create .create-flow-modal .bgam-actions .ant-btn > span,
html.app-shell-create .create-flow-modal .bgsm-actions .ant-btn > span,
html.app-shell-create .create-flow-modal .footer-right .ant-btn > span,
html.app-shell-create .create-flow-modal .ant-modal-footer .ant-btn > span {
  font-size: inherit !important;
  font-weight: inherit !important;
  line-height: 1 !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-header .ant-modal-title,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-header .ant-modal-title * {
  color: var(--ui-text, #fff) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-confirm .ant-modal-confirm-body,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-confirm .ant-modal-confirm-body *:not(.anticon) {
  color: var(--ui-text, #e6edf3) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-confirm .ant-modal-confirm-title {
  color: var(--ui-text, #fff) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-confirm .ant-modal-confirm-btns .ant-btn-primary.ant-btn-dangerous {
  background: var(--ui-primary, linear-gradient(90deg, #c62828 0%, #ff4d4f 100%)) !important;
  border: none !important;
  color: var(--ui-on-primary, #fff) !important;
  box-shadow: var(--ui-shadow, 0 8px 20px rgba(198, 40, 40, 0.3)) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-confirm .ant-modal-confirm-btns .ant-btn-primary.ant-btn-dangerous:hover,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-confirm .ant-modal-confirm-btns .ant-btn-primary.ant-btn-dangerous:focus {
  background: var(--ui-primary, linear-gradient(270deg, #d32f2f 0%, #ff6b6b 100%)) !important;
  color: var(--ui-on-primary, #fff) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .create-flow-modal .ant-modal-content > * {
  color: var(--ui-text, #e6edf3) !important;
}
html.app-shell-create .publish-case-plaza-modal-wrap .ant-modal-footer {
  display: flex !important;
  flex-direction: row !important;
  flex-wrap: nowrap !important;
  justify-content: flex-end !important;
  align-items: center !important;
  gap: 8px !important;
}
html.app-shell-create .publish-case-plaza-modal-wrap .ant-modal-footer .ant-btn {
  display: inline-flex !important;
  width: auto !important;
  min-width: 88px !important;
  flex: 0 0 auto !important;
  margin-inline-start: 0 !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-mask {
  background: var(--ui-surface, rgba(14, 20, 34, 0.58)) !important;
}
html.app-shell-create .ant-modal-wrap.create-flow-modal .ant-modal-content,
html.app-shell-create .create-flow-modal .ant-modal-content,
html.app-shell-create .ant-modal .ant-modal-content {
  border-radius: 8px !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-wrap.create-flow-modal .ant-modal-content,
html:where(:not([data-canvas-free-theme])).app-shell-create .create-flow-modal .ant-modal-content,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal .ant-modal-content {
  background: var(--create-surface-modal, var(--ui-raised, rgba(34, 44, 64, 0.985))) !important;
}
`

registerGlobalStyle('styles/steps/ant-overrides/radio-styles', OwnStyles)
