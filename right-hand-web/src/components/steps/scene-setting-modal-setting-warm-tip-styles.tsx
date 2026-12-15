import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.setting-warm-tip {
  margin: 10px 0 0;
  padding: 10px 12px;
  border-radius: 8px;
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-primary);
  font-size: 13px;
  line-height: 1.55;
  font-weight: 500;
  flex-shrink: 0;
}
.modal-footer {
  display: flex;
  justify-content: flex-end;
  gap: 0.75rem;
  padding: 12px 0;
  flex-shrink: 0;
}
.setting-save-disabled-tooltip {
  display: inline-flex;
}
.drawer-title {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}
.empty-history {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 3rem 0;
  color: var(--ant-color-text-secondary);
}
.empty-icon {
  font-size: 3rem;
  margin-bottom: 1rem;
  opacity: 0.3;
}
.scene-setting-history-drawer .history-list {
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
}
.scene-setting-history-drawer .history-item {
  padding: 1rem;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: var(--ant-border-radius-lg);
  cursor: pointer;
  transition: all 0.2s ease;
}
.scene-setting-history-drawer .history-item:hover {
  border-color: color-mix(in srgb, var(--ant-color-primary) 36%, transparent);
  background: var(--ant-color-fill-secondary);
}
.scene-setting-history-drawer .history-item.active {
  border-color: var(--ant-color-primary);
  background: var(--ant-color-fill-tertiary);
}
.history-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 0.5rem;
}
.history-title {
  font-weight: 600;
  color: var(--ant-color-text);
}
.history-time {
  font-size: 0.875rem;
  color: var(--ant-color-text-secondary);
}
.history-preview {
  font-size: 0.875rem;
  color: var(--ant-color-text-secondary);
  margin-bottom: 0.75rem;
  line-height: 1.5;
}
.history-actions {
  display: flex;
  gap: 0.5rem;
}
.ant-modal-wrap.scene-setting-modal-wrap .ant-modal.scene-setting-modal .ant-modal-content {
  padding: 0 !important;
  overflow: hidden;
}
.ant-modal-wrap.scene-setting-modal-wrap .ant-modal.scene-setting-modal .ant-modal-header {
  display: none !important;
}
.ant-modal-wrap.scene-setting-modal-wrap .ant-modal.scene-setting-modal .ant-modal-body {
  padding: 0 !important;
}
`

registerGlobalStyle('components/steps/scene-setting-modal-setting-warm-tip-styles', OwnStyles)
