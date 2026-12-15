import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.edit-scene-image-modal .ant-modal {
  max-width: 100vw;
  margin: 0;
  padding: 0;
  top: 0;
  height: 100vh;
}
.edit-scene-image-modal .ant-modal-content {
  height: 100vh !important;
  display: flex !important;
  flex-direction: column !important;
  border-radius: 0 !important;
}
.edit-scene-image-modal .ant-modal-container {
  padding: 0 !important;
}
.edit-scene-image-modal .ant-modal-body {
  flex: 1;
  padding: 0;
  overflow: hidden;
}
.edit-scene-image-container {
  display: flex;
  flex-direction: column;
  height: 99vh;
  max-height: 100vh;
  background: var(--ant-color-bg-layout);
  overflow: hidden;
  min-height: 0;
}
.modal-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: calc(4px * var(--create-editor-scale, 1)) calc(10px * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-container);
  border-bottom: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  flex-shrink: 0;
}
.back-btn {
  display: flex;
  align-items: center;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  font-size: calc(14px * var(--create-editor-scale, 1));
}
.scene-switcher {
  flex: 1;
  min-width: 0;
}
.scene-switcher-track {
  gap: calc(0.5rem * var(--create-editor-scale, 1));
}
.scene-image-tab {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: calc(6px * var(--create-editor-scale, 1));
  border: calc(1px * var(--create-editor-scale, 1)) solid transparent;
  border-radius: calc(8px * var(--create-editor-scale, 1));
  background: transparent;
  cursor: pointer;
  transition: border-color 0.2s ease, box-shadow 0.2s ease;
  width: calc(120px * var(--create-editor-scale, 1));
  min-width: calc(120px * var(--create-editor-scale, 1));
  max-width: calc(120px * var(--create-editor-scale, 1));
  box-shadow: none;
}
.scene-image-tab:hover:not(.active) {
  border-color: transparent;
  background: transparent;
}
.scene-image-tab.active {
  border-color: var(--ant-color-primary-border);
  background: transparent;
  box-shadow: none;
}
.scene-image-tab.selecting-mode.active {
  border-color: var(--ant-color-primary-border);
  box-shadow: none;
}
.scene-image-tab.scene-image-tab--generating .scene-image-thumbnail {
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
}
.scene-image-thumbnail {
  position: relative;
  width: 100%;
  height: calc(54px * var(--create-editor-scale, 1));
  border-radius: var(--ant-border-radius-sm);
  overflow: hidden;
  background: var(--ant-color-bg-layout);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.scene-image-thumbnail .shimmer-image {
  width: 100%;
  height: 100%;
}
.scene-image-thumbnail .thumbnail-image {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.thumbnail-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ant-color-text-tertiary);
  font-size: calc(1.25rem * var(--create-editor-scale, 1));
}
.scene-tab-generating-mask {
  position: absolute;
  inset: 0;
  z-index: 4;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--ant-color-bg-layout);
  backdrop-filter: blur(calc(3px * var(--create-editor-scale, 1)));
}
.scene-tab-generating-mask__icon {
  font-size: calc(18px * var(--create-editor-scale, 1));
  color: var(--ant-color-primary);
}
.scene-label {
  font-size: calc(12px * var(--create-editor-scale, 1));
  color: var(--ant-color-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 100%;
  text-align: center;
  padding: 0 calc(10px * var(--create-editor-scale, 1)) 0;
}
.scene-image-tab.active .scene-label {
  font-weight: 600;
}
.panel-skeleton {
  flex: 1;
  overflow: auto;
  padding: calc(1rem * var(--create-editor-scale, 1)) calc(1.25rem * var(--create-editor-scale, 1));
  min-height: calc(200px * var(--create-editor-scale, 1));
}
.left-panel-skeleton {
  border-bottom: none;
}
.right-panel-skeleton {
  display: flex;
  flex-direction: column;
  padding: 0 !important;
  overflow: hidden;
}
.skeleton-stage-layout {
  display: grid;
  grid-template-columns: calc(144px * var(--create-editor-scale, 1)) minmax(0, 1fr) calc(398px * var(--create-editor-scale, 1));
  height: 100%;
  background: var(--ant-color-bg-layout);
}
.skeleton-history-panel,
.skeleton-canvas-panel,
.skeleton-config-panel {
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
  min-width: 0;
  min-height: 0;
}
.skeleton-history-panel {
  display: flex;
  flex-direction: column;
  padding: calc(10px * var(--create-editor-scale, 1)) calc(7px * var(--create-editor-scale, 1));
}
.skeleton-panel-title {
  width: calc(64px * var(--create-editor-scale, 1));
  height: calc(12px * var(--create-editor-scale, 1));
  border-radius: calc(6px * var(--create-editor-scale, 1));
  margin-bottom: calc(10px * var(--create-editor-scale, 1));
}
.skeleton-history-list {
  display: flex;
  flex-direction: column;
  gap: calc(8px * var(--create-editor-scale, 1));
  flex: 1;
}
.skeleton-history-item {
  width: 100%;
  height: calc(60px * var(--create-editor-scale, 1));
  border-radius: calc(8px * var(--create-editor-scale, 1));
}
`

registerGlobalStyle('components/steps/edit-scene-image/edit-scene-image-base-styles', OwnStyles)
