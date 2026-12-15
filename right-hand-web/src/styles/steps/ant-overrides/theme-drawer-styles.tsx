import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
:where(html:not([data-canvas-free-theme])) .create-theme-drawer .ant-drawer-title {
  color: var(--ui-text, #fff) !important;
}
:where(html:not([data-canvas-free-theme])) .create-theme-drawer .ant-drawer-close {
  color: var(--ui-text, #ffffff) !important;
}
:where(html:not([data-canvas-free-theme])) .create-theme-drawer .ant-drawer-close:hover {
  color: var(--ui-brand, #4ae7fd) !important;
}
:where(html:not([data-canvas-free-theme])) .create-theme-drawer .ant-drawer-body {
  background: var(--create-surface-modal, var(--ui-raised, #1c2638)) !important;
  color: var(--ui-text, #e6edf3) !important;
}
:where(html:not([data-canvas-free-theme])) .create-theme-drawer .ant-drawer-body *:not(img):not(video):not(canvas):not(input):not(textarea):not(select) {
  color: var(--ui-text, #e6edf3) !important;
}
:where(html:not([data-canvas-free-theme])) .create-theme-drawer .ant-drawer-body input,
:where(html:not([data-canvas-free-theme])) .create-theme-drawer .ant-drawer-body textarea {
  color: var(--ui-text, #e6edf3) !important;
}
:where(html:not([data-canvas-free-theme])) .create-theme-drawer .ant-drawer-body *::placeholder {
  color: var(--ui-muted, #8e97a5) !important;
}
:where(html:not([data-canvas-free-theme])) .create-theme-drawer .ant-drawer-body .ant-btn-primary,
:where(html:not([data-canvas-free-theme])) .create-theme-drawer .ant-drawer-body .ant-btn-primary * {
  color: var(--ui-on-primary, #fff) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-drawer .ant-drawer-content {
  background: var(--create-surface-modal, var(--ui-raised, #1c2638)) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-drawer .ant-drawer-header {
  background: var(--create-surface-panel, var(--ui-hover, rgba(38, 50, 72, 0.95))) !important;
  border-bottom: 1px solid var(--ui-hair, rgba(74, 231, 253, 0.08)) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-drawer .ant-drawer-title {
  color: var(--ui-text, #fff) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-drawer .ant-drawer-close {
  color: var(--ui-text, #ffffff) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-drawer .ant-drawer-close:hover {
  color: var(--ui-brand, #4ae7fd) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-drawer .ant-drawer-close .anticon {
  color: inherit !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-drawer .ant-drawer-body {
  color: var(--ui-text, #e6edf3) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-drawer .ant-drawer-body *:not(img):not(video):not(canvas):not(input):not(textarea):not(select):not(button):not(a):not(:is(button *, a *)) {
  color: var(--ui-text, #e6edf3) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-drawer .ant-drawer-body input,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-drawer .ant-drawer-body textarea {
  color: var(--ui-text, #e6edf3) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-drawer .ant-drawer-body *::placeholder {
  color: var(--ui-muted, #8e97a5) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-drawer .ant-drawer-body .ant-btn-primary,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-drawer .ant-drawer-body .ant-btn-primary * {
  color: var(--ui-on-primary, #fff) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-drawer .ant-drawer-body .recharge-package__buy,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-drawer .ant-drawer-body .recharge-package__buy * {
  color: var(--recharge-action-ink, var(--ui-on-primary, #111215)) !important;
}
:where(html:not([data-canvas-free-theme])) .ql-container.ql-snow{
  border: none !important;
}
html.app-shell-create .create-modal-config-scroll {
  flex: 1 1 0;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}
html.app-shell-create .create-modal-config-body {
  flex: 1 1 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
html.app-shell-create .create-modal-tab-panel {
  flex: 1 1 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: calc(10px * var(--create-editor-scale, 1));
  overflow: hidden;
}
html.app-shell-create .create-modal-tab-chrome {
  flex-shrink: 0;
}
html.app-shell-create .create-modal-prompt-shell {
  flex: 1 1 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  border-radius: calc(10px * var(--create-editor-scale, 1));
}
html:where(:not([data-canvas-free-theme])).app-shell-create .create-modal-prompt-shell {
  border: none;
  background: var(--ui-bg, #121212) !important;
}
html.app-shell-create .create-modal-prompt-shell > .rich-text-editor {
  flex: 1 1 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  height: 100%;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .create-modal-prompt-shell > .rich-text-editor {
  background: var(--ui-bg, #121212) !important;
}
html.app-shell-create .create-modal-prompt-shell > .prompt-footer {
  flex-shrink: 0;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .create-modal-prompt-shell > .prompt-footer {
  background: var(--ui-bg, #121212);
}
html.app-shell-create .create-modal-prompt-shell .rich-text-editor__host,
html.app-shell-create .create-modal-prompt-shell .ql-container.ql-snow {
  flex: 1 1 0;
  min-height: 0;
  height: auto !important;
  max-height: none !important;
  display: flex;
  flex-direction: column;
  overflow-y: auto;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .create-modal-prompt-shell .rich-text-editor__host,
html:where(:not([data-canvas-free-theme])).app-shell-create .create-modal-prompt-shell .ql-container.ql-snow {
  border: none !important;
  background: var(--ui-bg, #121212) !important;
}
html.app-shell-create .create-modal-prompt-shell .ql-editor {
  flex: none !important;
  min-height: 100% !important;
  height: auto !important;
  max-height: none !important;
  resize: none !important;
  overflow: visible !important;
  font-size: calc(13px * var(--create-editor-scale, 1));
  line-height: calc(22px * var(--create-editor-scale, 1));
}
html:where(:not([data-canvas-free-theme])).app-shell-create .create-modal-prompt-shell .ql-editor {
  color: var(--ui-text, #d7e8ff);
  background: var(--ui-bg, #121212) !important;
  background-color: var(--ui-bg, #121212) !important;
  border: none !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .create-modal-prompt-shell .ql-editor *:not(.scp-prompt-asset-ref):not(.scp-prompt-param-ref):not(.scp-prompt-asset-ref__label):not(.scp-prompt-param-ref__label):not(.scp-prompt-asset-ref__thumb) {
  background: var(--ui-bg, #121212) !important;
  background-color: var(--ui-bg, #121212) !important;
}
html.app-shell-create .create-modal-prompt-shell .ql-editor .scp-prompt-asset-ref,
html.app-shell-create .create-modal-prompt-shell .ql-editor .scp-prompt-param-ref {
  display: inline-block !important;
  margin: 0 calc(2px * var(--create-editor-scale, 1)) !important;
  padding: calc(2px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1)) !important;
  border-radius: calc(4px * var(--create-editor-scale, 1)) !important;
  line-height: 1.5 !important;
  white-space: nowrap !important;
  vertical-align: baseline !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .create-modal-prompt-shell .ql-editor .scp-prompt-asset-ref__label,
html:where(:not([data-canvas-free-theme])).app-shell-create .create-modal-prompt-shell .ql-editor .scp-prompt-param-ref__label {
  background: transparent !important;
  background-color: transparent !important;
}
html.app-shell-create .create-modal-prompt-shell .ql-editor.ql-blank::before {
  font-style: normal;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .create-modal-prompt-shell .ql-editor.ql-blank::before {
  color: var(--ui-muted, rgba(188, 205, 228, 0.5));
}
html.app-shell-create .create-modal-config-body > .create-modal-tab-panel,
html.app-shell-create .create-modal-tab-panel > .storyboard-generate-panel,
html.app-shell-create .create-modal-config-body > .dialogue-draw-panel {
  flex: 1 1 0;
  min-height: 0;
  height: 100%;
}
html.app-shell-create .create-modal-tab-panel > .generate-model-config-block {
  flex-shrink: 0;
}
html.app-shell-create .storyboard-generate-panel.use-param-modal > .storyboard-slot-wrap {
  flex-shrink: 0;
}
html.app-shell-create .storyboard-generate-panel.use-param-modal {
  flex: 1 1 0;
  min-height: 0;
}
`

registerGlobalStyle('styles/steps/ant-overrides/theme-drawer-styles', OwnStyles)
