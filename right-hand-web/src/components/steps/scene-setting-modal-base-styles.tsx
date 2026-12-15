import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.setting-modal-shell {
  color: var(--ant-color-text);
  height: 698px;
  max-height: calc(100vh - 80px);
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.setting-modal-header {
  flex-shrink: 0;
  min-height: 56px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 0 16px;
}
.setting-modal-close {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  padding: 0;
  border: none;
  border-radius: 4px;
  background: transparent;
  color: var(--ant-color-text-secondary);
  cursor: pointer;
  font-size: 16px;
  flex-shrink: 0;
}
.setting-modal-close:hover {
  color: var(--ant-color-primary);
}
.setting-modal-body {
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  padding: 0 16px 16px;
}
.modal-title-row {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  flex-wrap: wrap;
  min-width: 0;
  padding-right: 2rem;
  font-size: 1.0625rem;
  line-height: 1.375;
  font-weight: 600;
  color: var(--ant-color-text);
}
.modal-title-prefix {
  font-size: inherit;
  font-weight: inherit;
  color: color-mix(in srgb, var(--ant-color-primary) 36%, transparent);
  flex-shrink: 0;
}
.modal-title-editable {
  font-size: inherit;
  font-weight: inherit;
  color: inherit;
  cursor: pointer;
  padding: 0.25rem 0.5rem;
  border-radius: var(--ant-border-radius);
  transition: all 0.2s ease;
  min-width: 0;
  max-width: 420px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.modal-title-editable:hover {
  color: inherit;
}
.modal-title-input {
  flex: 1;
  min-width: 120px;
  max-width: 420px;
  font-size: inherit;
}
.modal-title-input .ant-input {
  background: transparent !important;
  border: none !important;
  box-shadow: none !important;
  padding: 0.25rem 0.5rem !important;
  margin: 0 !important;
  color: inherit !important;
  font-size: inherit !important;
  font-weight: inherit !important;
  line-height: inherit !important;
  height: auto !important;
  min-height: 0 !important;
}
.modal-title-input .ant-input:focus,
.modal-title-input .ant-input-focused {
  border: none !important;
  box-shadow: none !important;
  outline: none;
}
.modal-title-input .ant-input::placeholder {
  color: var(--ant-color-text-secondary);
}
.scene-setting-modal .modal-content {
  flex: 1 1 auto;
  min-height: 0;
  display: grid;
  grid-template-rows: auto minmax(0, 1fr) auto;
  overflow: hidden;
}
.scene-setting-modal .toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 0.75rem 0;
  flex-shrink: 0;
}
.scene-setting-modal .toolbar-left {
  display: flex;
  gap: 0.5rem;
}
.scene-setting-modal .toolbar-btn {
  display: flex;
  align-items: center;
  gap: 0.25rem;
  padding: 0.5rem 0.75rem;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: var(--ant-border-radius);
  background: var(--ant-color-bg-container);
  cursor: pointer;
  transition: all 0.2s ease;
  color: var(--ant-color-text);
  font-size: 0.875rem;
}
.scene-setting-modal .toolbar-btn:hover:not(:disabled) {
  border-color: color-mix(in srgb, var(--ant-color-primary) 36%, transparent);
  color: color-mix(in srgb, var(--ant-color-primary) 36%, transparent);
  background: var(--ant-color-fill-secondary);
}
.scene-setting-modal .toolbar-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.scene-setting-modal .toolbar-right {
  display: flex;
  gap: 0.75rem;
}
.scene-setting-modal .toolbar-right .ant-btn {
  border: 1px solid var(--ant-color-border-secondary) !important;
  border-radius: 8px;
}
.scene-setting-modal .editor-container {
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}
.scene-setting-modal .script-editor {
  flex: 1 1 auto;
  min-height: 0;
  width: 100%;
  height: 100%;
  --rte-min-height: 0px;
  --rte-max-height: none;
}
.scene-setting-modal .script-editor .rich-text-editor {
  height: 100%;
  min-height: 0;
}
.scene-setting-modal .script-editor .rich-text-editor__host {
  height: 100%;
  min-height: 0;
}
.scene-setting-modal .script-editor .ql-container.ql-snow {
  height: 100%;
  min-height: 0;
}
.scene-setting-modal .script-editor .ql-editor {
  min-height: 0 !important;
  height: 100% !important;
  max-height: 100% !important;
  overflow-y: auto !important;
}
.scene-setting-modal--structured .script-editor--structured-setting .ql-editor strong {
  color: var(--ant-color-primary) !important;
}
`

registerGlobalStyle('components/steps/scene-setting-modal-base-styles', OwnStyles)
