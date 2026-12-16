import {createGlobalStyle} from '@/styles/antd-style'
import {registerGlobalStyle} from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.edit-storyboard-image-modal .right-panel-skeleton {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
  padding: 0 !important;
  overflow: hidden;
}
.edit-storyboard-image-modal .skeleton-stage-layout {
  display: grid;
  grid-template-columns: calc(144px * var(--create-editor-scale, 1)) minmax(0, 1fr) calc(398px * var(--create-editor-scale, 1));
  height: 100%;
  min-height: 0;
  background: var(--ant-color-bg-layout);
}
.edit-storyboard-image-modal .skeleton-history-panel,
.edit-storyboard-image-modal .skeleton-canvas-panel,
.edit-storyboard-image-modal .skeleton-config-panel {
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
  min-width: 0;
  min-height: 0;
}
.edit-storyboard-image-modal .skeleton-history-panel {
  display: flex;
  flex-direction: column;
  padding: calc(10px * var(--create-editor-scale, 1)) calc(7px * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .skeleton-panel-title {
  width: calc(64px * var(--create-editor-scale, 1));
  height: calc(12px * var(--create-editor-scale, 1));
  border-radius: calc(6px * var(--create-editor-scale, 1));
  margin-bottom: calc(10px * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .skeleton-history-list {
  display: flex;
  flex-direction: column;
  gap: calc(8px * var(--create-editor-scale, 1));
  flex: 1;
}
.edit-storyboard-image-modal .skeleton-history-item {
  width: 100%;
  height: calc(60px * var(--create-editor-scale, 1));
  border-radius: calc(8px * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .skeleton-history-actions {
  margin-top: auto;
  padding-top: calc(8px * var(--create-editor-scale, 1));
  display: grid;
  gap: calc(6px * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .skeleton-btn {
  width: 100%;
  height: calc(28px * var(--create-editor-scale, 1));
  border-radius: calc(8px * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .skeleton-canvas-panel {
  display: flex;
  flex-direction: column;
  padding: calc(14px * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-container);
}
.edit-storyboard-image-modal .skeleton-canvas-toolbar {
  width: calc(492px * var(--create-editor-scale, 1));
  max-width: 100%;
  margin: 0 auto calc(10px * var(--create-editor-scale, 1));
  padding: calc(6px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1));
  border-radius: calc(8px * var(--create-editor-scale, 1));
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
  display: flex;
  gap: calc(4px * var(--create-editor-scale, 1));
  box-sizing: border-box;
}
.edit-storyboard-image-modal .skeleton-canvas-toolbar .skeleton-chip {
  flex: 1 1 0;
  min-width: 0;
  width: auto;
  height: calc(26px * var(--create-editor-scale, 1));
  border-radius: calc(6px * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .skeleton-canvas-main {
  flex: 1;
  min-height: 0;
  border-radius: calc(12px * var(--create-editor-scale, 1));
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
}
.edit-storyboard-image-modal .skeleton-config-panel {
  display: flex;
  flex-direction: column;
  padding: calc(12px * var(--create-editor-scale, 1));
  gap: calc(10px * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .skeleton-config-tabs {
  display: flex;
  gap: calc(6px * var(--create-editor-scale, 1));
  padding: calc(3px * var(--create-editor-scale, 1));
  background: var(--ant-color-fill-tertiary);
  border-radius: calc(8px * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .skeleton-tab {
  flex: 1;
  height: calc(32px * var(--create-editor-scale, 1));
  border-radius: calc(6px * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .skeleton-file-row {
  height: calc(42px * var(--create-editor-scale, 1));
  border-radius: calc(10px * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .skeleton-textarea {
  height: calc(200px * var(--create-editor-scale, 1));
  border-radius: calc(10px * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .skeleton-select-row {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: calc(8px * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .skeleton-select {
  height: calc(36px * var(--create-editor-scale, 1));
  border-radius: calc(8px * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .skeleton-primary-btn {
  margin-top: auto;
  height: calc(40px * var(--create-editor-scale, 1));
  border-radius: calc(10px * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .skeleton-panel-title,
.edit-storyboard-image-modal .skeleton-history-item,
.edit-storyboard-image-modal .skeleton-btn,
.edit-storyboard-image-modal .skeleton-chip,
.edit-storyboard-image-modal .skeleton-canvas-main,
.edit-storyboard-image-modal .skeleton-tab,
.edit-storyboard-image-modal .skeleton-file-row,
.edit-storyboard-image-modal .skeleton-textarea,
.edit-storyboard-image-modal .skeleton-select,
.edit-storyboard-image-modal .skeleton-primary-btn {
  background: var(--ant-color-primary);
  background-size: 300% 100%;
  animation: storyboard-skeleton-shimmer 1.4s linear infinite;
}
@keyframes storyboard-skeleton-shimmer {
  0% {
    background-position: 100% 0;
  }
  100% {
    background-position: 0 0;
  }
}
.edit-storyboard-image-modal .view-switcher {
  display: flex;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .view-btn {
  display: flex;
  align-items: center;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  padding: calc(0.5rem * var(--create-editor-scale, 1)) calc(1rem * var(--create-editor-scale, 1));
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-layout);
  color: var(--ant-color-text);
  border-radius: calc(8px * var(--create-editor-scale, 1));
  cursor: pointer;
  transition: all 0.2s ease;
}
.edit-storyboard-image-modal .view-btn-icon {
  font-size: calc(1rem * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .view-btn.active {
  border-color: var(--ant-color-primary-border);
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-primary);
}
.edit-storyboard-image-modal .right-actions {
  display: flex;
  gap: calc(0.75rem * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .right-actions .ant-btn {
  height: calc(36px * var(--create-editor-scale, 1));
  border-radius: calc(8px * var(--create-editor-scale, 1));
  font-size: calc(13px * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .right-actions .ant-btn-default {
  background: var(--ant-color-bg-layout) !important;
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary) !important;
  color: var(--ant-color-text) !important;
}
.edit-storyboard-image-modal .right-actions .ant-btn-default:hover {
  border-color: var(--ant-color-primary-border) !important;
  color: var(--ant-color-primary) !important;
}
.edit-storyboard-image-modal .right-actions .ant-btn-primary {
  background: var(--ant-color-primary) !important;
  border: none !important;
  box-shadow: var(--ant-box-shadow);
}
`

registerGlobalStyle(
    'components/steps/edit-storyboard-image/edit-storyboard-image-modal-right-panel-skeleton-styles',
    OwnStyles
)
