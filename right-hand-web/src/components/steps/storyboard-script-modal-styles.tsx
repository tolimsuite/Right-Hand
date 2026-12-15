import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.storyboard-script-modal .setting-modal-shell {
  color: var(--ant-color-text);
  height: 698px;
  max-height: calc(100vh - 80px);
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.storyboard-script-modal .setting-modal-header {
  flex-shrink: 0;
  min-height: 56px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 0 16px;
}
.storyboard-script-modal .setting-modal-close {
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
.storyboard-script-modal .setting-modal-close:hover {
  color: var(--ant-color-primary);
}
.storyboard-script-modal .setting-modal-body {
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  padding: 0 16px 16px;
}
.storyboard-script-modal .modal-title-row {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}
.storyboard-script-modal .modal-title-prefix {
  font-size: 1.125rem;
  font-weight: 600;
  color: var(--ant-color-text);
  flex-shrink: 0;
}
.storyboard-script-modal .modal-title-input {
  width: 0;
  min-width: 120px;
  font-size: 1.125rem;
  font-weight: 600;
}
.storyboard-script-modal .modal-content {
  flex: 1 1 auto;
  min-height: 0;
  display: grid;
  grid-template-rows: auto minmax(0, 1fr);
  overflow: hidden;
}
.storyboard-script-modal .toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  height: 28px;
  flex-shrink: 0;
}
.storyboard-script-modal .toolbar-left {
  display: flex;
  gap: 0.5rem;
}
.storyboard-script-modal .toolbar-btn {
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
  height: 28px;
}
.storyboard-script-modal .toolbar-btn:hover:not(:disabled) {
  border-color: var(--ant-color-primary-border);
  color: var(--ant-color-primary);
  background: var(--ant-color-fill-secondary);
}
.storyboard-script-modal .toolbar-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.storyboard-script-modal .toolbar-right {
  display: flex;
  gap: 0.75rem;
}
.storyboard-script-modal .toolbar-right .ant-btn {
  border: 1px solid var(--ant-color-border-secondary) !important;
  border-radius: 8px;
  height: 28px;
  padding: 0 15px;
  background: transparent !important;
}
.storyboard-script-modal .editor-container {
  min-height: 0;
  margin-top: 0.75rem;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}
.storyboard-script-modal .script-editor {
  flex: 1 1 auto;
  min-height: 0;
  width: 100%;
  height: 100%;
  --rte-min-height: 0px;
  --rte-max-height: none;
}
.storyboard-script-modal .script-editor .rich-text-editor {
  height: 100%;
  min-height: 0;
}
.storyboard-script-modal .script-editor .rich-text-editor__host {
  height: 100%;
  min-height: 0;
}
.storyboard-script-modal .script-editor .ql-container.ql-snow {
  height: 100%;
  min-height: 0;
  border: none !important;
}
.storyboard-script-modal .script-editor .ql-editor {
  min-height: 0 !important;
  height: 100% !important;
  max-height: 100% !important;
  overflow-y: auto !important;
  border: none !important;
}
.storyboard-script-modal .modal-footer {
  display: flex;
  justify-content: flex-end;
  gap: 0.75rem;
  padding: 12px 0;
  flex-shrink: 0;
}
.storyboard-script-history-drawer .drawer-title {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}
.storyboard-script-history-drawer .empty-history {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 3rem 0;
  color: var(--ant-color-text-secondary);
}
.storyboard-script-history-drawer .empty-history .empty-icon {
  font-size: 3rem;
  margin-bottom: 1rem;
  opacity: 0.3;
}
.storyboard-script-history-drawer .history-list {
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
}
.storyboard-script-history-drawer .history-item {
  padding: 1rem;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: var(--ant-border-radius-lg);
  cursor: pointer;
  transition: all 0.2s ease;
}
.storyboard-script-history-drawer .history-item:hover {
  border-color: color-mix(in srgb, var(--ant-color-primary) 36%, transparent);
  background: var(--ant-color-fill-secondary);
}
.storyboard-script-history-drawer .history-item.active {
  border-color: var(--ant-color-primary);
  background: var(--ant-color-fill-tertiary);
}
.storyboard-script-history-drawer .history-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 0.5rem;
}
.storyboard-script-history-drawer .history-title {
  font-weight: 600;
  color: var(--ant-color-text);
}
.storyboard-script-history-drawer .history-time {
  font-size: 0.875rem;
  color: var(--ant-color-text-secondary);
}
.storyboard-script-history-drawer .history-preview {
  font-size: 0.875rem;
  color: var(--ant-color-text-secondary);
  margin-bottom: 0.75rem;
  line-height: 1.5;
}
.storyboard-script-history-drawer .history-actions {
  display: flex;
  gap: 0.5rem;
}
.ant-modal-wrap.storyboard-script-modal-wrap .ant-modal.storyboard-script-modal .ant-modal-content {
  padding: 0 !important;
  overflow: hidden;
}
.ant-modal-wrap.storyboard-script-modal-wrap .ant-modal.storyboard-script-modal .ant-modal-header {
  display: none !important;
}
.ant-modal-wrap.storyboard-script-modal-wrap .ant-modal.storyboard-script-modal .ant-modal-body {
  padding: 0 !important;
}
`

registerGlobalStyle('components/steps/storyboard-script-modal-styles', OwnStyles)
