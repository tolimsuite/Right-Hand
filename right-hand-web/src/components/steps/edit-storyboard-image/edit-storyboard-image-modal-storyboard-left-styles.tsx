import {createGlobalStyle} from '@/styles/antd-style'
import {registerGlobalStyle} from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.edit-storyboard-image-modal .storyboard-left {
  display: flex;
  flex-direction: column;
  gap: calc(1rem * var(--create-editor-scale, 1));
  padding: calc(1rem * var(--create-editor-scale, 1));
  overflow: hidden;
  min-height: 0;
}
.edit-storyboard-image-modal .ant-modal {
  max-width: 100vw;
  margin: 0;
  padding: 0;
  top: 0;
  height: 100vh;
}
.edit-storyboard-image-modal .ant-modal-content {
  height: 100vh !important;
  display: flex !important;
  flex-direction: column !important;
  border-radius: 0 !important;
  background: var(--ant-color-bg-layout) !important;
  padding: 0 !important;
}
.edit-storyboard-image-modal .ant-modal-container {
  padding: 0 !important;
}
.edit-storyboard-image-modal .ant-modal-body {
  flex: 1;
  padding: 0;
  overflow: hidden;
}
.edit-storyboard-image-modal .edit-scene-image-container {
  display: flex;
  flex-direction: column;
  height: 99vh;
  max-height: 100vh;
  background: var(--ant-color-bg-layout);
  overflow: hidden;
  min-height: 0;
}
.edit-storyboard-image-modal .edit-scene-image-container .main-content-wrapper {
  flex: 1;
  min-height: 0;
}
.edit-storyboard-image-modal .modal-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: calc(4px * var(--create-editor-scale, 1)) calc(10px * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-container);
  border-bottom: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  flex-shrink: 0;
}
.edit-storyboard-image-modal .back-btn {
  display: flex;
  align-items: center;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text) !important;
  font-size: calc(14px * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .back-btn:hover {
  color: var(--ant-color-primary) !important;
  background: var(--ant-color-fill-secondary) !important;
}
.edit-storyboard-image-modal .scene-switcher {
  flex: 1;
  min-width: 0;
  padding: calc(0.25rem * var(--create-editor-scale, 1)) 0;
}
.edit-storyboard-image-modal .scene-switcher-track {
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  padding: 0 calc(6px * var(--create-editor-scale, 1)) calc(2px * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .scene-image-tab {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: calc(6px * var(--create-editor-scale, 1));
  width: calc(172px * var(--create-editor-scale, 1));
  min-width: calc(172px * var(--create-editor-scale, 1));
  max-width: calc(172px * var(--create-editor-scale, 1));
  border: calc(1px * var(--create-editor-scale, 1)) solid transparent;
  border-radius: calc(8px * var(--create-editor-scale, 1));
  background: transparent;
  cursor: pointer;
  transition: border-color 0.2s ease, box-shadow 0.2s ease;
  min-width: calc(80px * var(--create-editor-scale, 1));
  box-shadow: none;
}
.edit-storyboard-image-modal .scene-image-tab:hover:not(.active) {
  border-color: transparent;
  background: transparent;
}
.edit-storyboard-image-modal .scene-image-tab.active {
  border-color: var(--ant-color-primary-border);
  background: transparent;
  box-shadow: none;
}
.edit-storyboard-image-modal .scene-image-thumbnail {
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
.edit-storyboard-image-modal .scene-image-thumbnail .shimmer-image {
  width: 100%;
  height: 100%;
}
.edit-storyboard-image-modal .scene-image-thumbnail .thumbnail-image {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.edit-storyboard-image-modal .thumbnail-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ant-color-text-tertiary);
  font-size: calc(1.25rem * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .scene-label {
  font-size: calc(12px * var(--create-editor-scale, 1));
  color: var(--ant-color-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 100%;
  text-align: center;
  padding: 0 calc(10px * var(--create-editor-scale, 1)) 0;
}
.edit-storyboard-image-modal .scene-image-tab.active .scene-label {
  color: var(--ant-color-text);
  font-weight: 600;
}
.edit-storyboard-image-modal .scene-image-tab.scene-image-tab--generating .scene-image-thumbnail {
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
}
.edit-storyboard-image-modal .scene-tab-generating-mask {
  position: absolute;
  inset: 0;
  z-index: 4;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--ant-color-bg-layout);
  backdrop-filter: blur(calc(3px * var(--create-editor-scale, 1)));
}
.edit-storyboard-image-modal .scene-tab-generating-mask__icon {
  font-size: calc(18px * var(--create-editor-scale, 1));
  color: var(--ant-color-primary);
}
.edit-storyboard-image-modal .main-content-wrapper {
  display: flex;
  flex: 1;
  min-height: 0;
  overflow: hidden;
}
.edit-storyboard-image-modal .figma-stage-layout {
  display: grid;
  grid-template-columns: calc(144px * var(--create-editor-scale, 1)) minmax(0, 1fr) calc(398px * var(--create-editor-scale, 1));
  grid-template-rows: minmax(0, 1fr);
  height: 100%;
  min-height: 0;
  background: var(--ant-color-bg-layout);
}
.edit-storyboard-image-modal .figma-stage-layout > * {
  min-height: 0;
}
.edit-storyboard-image-modal .stage-history-panel,
.edit-storyboard-image-modal .stage-config-panel {
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
}
.edit-storyboard-image-modal .stage-history-panel {
  display: flex;
  flex-direction: column;
  padding: calc(10px * var(--create-editor-scale, 1)) calc(7px * var(--create-editor-scale, 1));
  height: 100%;
  min-height: 0;
  overflow: visible;
  box-sizing: border-box;
}
`

registerGlobalStyle(
    'components/steps/edit-storyboard-image/edit-storyboard-image-modal-storyboard-left-styles',
    OwnStyles
)
