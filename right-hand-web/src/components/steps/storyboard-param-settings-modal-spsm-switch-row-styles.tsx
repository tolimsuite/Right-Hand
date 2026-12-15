import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.spsm-switch-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.spsm-readonly-hint {
  margin-bottom: 12px;
  padding: 10px 12px;
  border-radius: 8px;
  background: var(--ant-color-fill-tertiary);
  border: 1px solid var(--ant-color-border-secondary);
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  line-height: 1.5;
}
.spsm-readonly-block {
  pointer-events: none;
  opacity: 0.72;
}
.spsm-section-title {
  margin: 4px 0 12px;
  color: var(--ant-color-text);
  font-size: 13px;
  font-weight: 600;
}
.spsm-section-title--multi {
  margin-top: 18px;
  padding-top: 14px;
  border-top: 1px solid var(--ant-color-border-secondary);
}
.spsm-switch-label {
  display: flex;
  align-items: center;
  color: var(--ant-color-text-secondary);
  font-size: 13px;
  font-weight: 600;
}
.spsm-dot {
  display: inline-block;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--ant-color-primary);
  margin-right: 6px;
}
.spsm-switch-row .ant-switch {
  background: var(--ant-color-fill-tertiary) !important;
  border: 1px solid var(--ant-color-border-secondary);
}
.spsm-switch-row .ant-switch.ant-switch-checked {
  background: var(--ant-color-bg-container) !important;
}
.spsm-right {
  display: flex;
  flex-direction: column;
  min-height: 0;
  padding: 16px 20px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
}
.spsm-settings-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.spsm-field {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.spsm-field-title {
  color: var(--ant-color-text-secondary) !important;
  font-weight: 600;
  font-size: 13px;
}
.spsm-textarea-wrap {
  position: relative;
}
.spsm-textarea-wrap--rich {
  height: 238px;
  border-radius: 8px;
  overflow: hidden;
}
.spsm-textarea-wrap--rich .rich-text-editor,
.spsm-textarea-wrap--rich .rich-text-editor__host,
.spsm-textarea-wrap--rich .ql-container.ql-snow {
  height: 100%;
  background: var(--ant-color-bg-layout) !important;
  border: none !important;
  box-shadow: none !important;
  border-radius: 8px;
}
.spsm-textarea-wrap--rich .ql-container.ql-snow:hover,
.spsm-textarea-wrap--rich .ql-container.ql-snow:focus-within {
  border-color: transparent !important;
}
.spsm-textarea-wrap--rich .ql-container.ql-snow {
  overflow-y: auto;
}
.spsm-textarea-wrap--rich .ql-editor {
  min-height: 238px !important;
  height: auto;
  background: var(--ant-color-bg-layout) !important;
  border: none !important;
  border-radius: 8px;
  color: var(--ant-color-text);
  padding-bottom: 28px;
  overflow: visible;
}
.spsm-textarea-actions {
  position: absolute;
  right: 4px;
  bottom: 4px;
  display: flex;
  gap: 4px;
  z-index: 1;
}
.spsm-textarea-actions .ant-btn {
  color: var(--ant-color-text-secondary) !important;
}
.spsm-input-actions {
  width: 100%;
}
.spsm-input-action {
  margin-left: 6px;
  cursor: pointer;
  color: var(--ant-color-text-secondary) !important;
}
.spsm-footer {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
  padding: 14px 20px;
  flex-shrink: 0;
}
.spsm-btn-cancel {
  min-width: 80px;
  height: 36px;
  border-radius: 8px;
  border: 1px solid var(--ant-color-border-secondary) !important;
  background: var(--ant-color-bg-layout) !important;
  color: var(--ant-color-text) !important;
}
.spsm-btn-ok {
  min-width: 80px;
  height: 36px;
  border-radius: 8px;
  border: none !important;
  background: var(--ant-color-bg-container) !important;
  color: var(--ant-color-text) !important;
  box-shadow: none;
}
.ant-modal-wrap.storyboard-param-settings-modal-wrap .ant-modal.storyboard-param-settings-modal .ant-modal-content {
  padding: 0 !important;
  overflow: hidden;
  border-radius: 12px !important;
  background: var(--ant-color-bg-container) !important;
}
.ant-modal-wrap.storyboard-param-settings-modal-wrap .ant-modal.storyboard-param-settings-modal .ant-modal-body {
  padding: 0 !important;
}
`

registerGlobalStyle('components/steps/storyboard-param-settings-modal-spsm-switch-row-styles', OwnStyles)
