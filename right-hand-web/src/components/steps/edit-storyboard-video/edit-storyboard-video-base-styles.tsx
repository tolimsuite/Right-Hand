import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.edit-storyboard-video-modal .ant-modal {
  max-width: 100vw;
  margin: 0;
  padding: 0;
  top: 0;
  height: 100vh;
}
.edit-storyboard-video-modal .ant-modal-content {
  height: 100vh !important;
  display: flex !important;
  flex-direction: column !important;
  border-radius: 0 !important;
  background: var(--ant-color-bg-layout) !important;
  padding: 0 !important;
}
.edit-storyboard-video-modal .ant-modal-container {
  padding: 0 !important;
}
.edit-storyboard-video-modal .ant-modal-body {
  flex: 1;
  padding: 0;
  overflow: hidden;
}
.edit-storyboard-video-modal .edit-scene-image-container {
  display: flex;
  flex-direction: column;
  height: 99vh;
  max-height: 100vh;
  background: var(--ant-color-bg-layout);
  overflow: hidden;
  min-height: 0;
}
.edit-storyboard-video-modal .edit-scene-image-container .main-content-wrapper {
  flex: 1;
  min-height: 0;
}
.edit-storyboard-video-modal .modal-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: calc(4px * var(--create-editor-scale, 1)) calc(10px * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-container);
  border-bottom: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  flex-shrink: 0;
}
.edit-storyboard-video-modal .back-btn {
  display: flex;
  align-items: center;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  font-weight: 600;
  color: var(--ant-color-text) !important;
  font-size: calc(14px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .back-btn:hover {
  color: var(--ant-color-primary) !important;
  background: var(--ant-color-fill-secondary) !important;
}
.edit-storyboard-video-modal .scene-switcher {
  flex: 1;
  min-width: 0;
  padding: calc(0.25rem * var(--create-editor-scale, 1)) 0;
}
.edit-storyboard-video-modal .scene-switcher-track {
  gap: calc(0.5rem * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .scene-image-tab {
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
  box-shadow: none;
}
.edit-storyboard-video-modal .scene-image-tab:hover:not(.active) {
  border-color: transparent;
  background: transparent;
}
.edit-storyboard-video-modal .scene-image-tab.active {
  border-color: var(--ant-color-primary-border);
  background: transparent;
  box-shadow: none;
}
.edit-storyboard-video-modal .scene-image-thumbnail {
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
.edit-storyboard-video-modal .thumbnail-video-wrap {
  width: 100%;
  height: 100%;
}
.edit-storyboard-video-modal .thumbnail-video-wrap .shimmer-video,
.edit-storyboard-video-modal .thumbnail-video-wrap .video-poster-thumb,
.edit-storyboard-video-modal .thumbnail-video-wrap .shimmer-image {
  width: 100%;
  height: 100%;
}
.edit-storyboard-video-modal .thumbnail-video {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.edit-storyboard-video-modal .thumbnail-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ant-color-text-tertiary);
  font-size: calc(1.25rem * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .thumbnail-loading-wrap {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--ant-color-bg-layout);
  color: var(--ant-color-primary);
}
.edit-storyboard-video-modal .thumbnail-loading-icon {
  font-size: calc(1.25rem * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .scene-label {
  font-size: calc(12px * var(--create-editor-scale, 1));
  color: var(--ant-color-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 100%;
  text-align: center;
  padding: 0 calc(10px * var(--create-editor-scale, 1)) 0;
}
.edit-storyboard-video-modal .scene-image-tab.active .scene-label {
  color: var(--ant-color-text);
  font-weight: 600;
}
.edit-storyboard-video-modal .main-content-wrapper {
  display: flex;
  flex: 1;
  min-height: 0;
  overflow: hidden;
  flex-direction: column;
}
.edit-storyboard-video-modal .figma-stage-layout.video-stage-layout {
  display: grid;
  grid-template-columns: calc(144px * var(--create-editor-scale, 1)) minmax(0, 1fr) calc(398px * var(--create-editor-scale, 1));
  grid-template-rows: minmax(0, 1fr);
  height: 100%;
  min-height: 0;
  flex: 1;
  background: var(--ant-color-bg-layout);
}
@media (max-width: 1440px) {
  .edit-storyboard-video-modal .figma-stage-layout.video-stage-layout {
    grid-template-columns: calc(128px * var(--create-editor-scale, 1)) minmax(0, 1fr) calc(340px * var(--create-editor-scale, 1));
  }
}
.edit-storyboard-video-modal .figma-stage-layout.video-stage-layout > * {
  min-height: 0;
}
.edit-storyboard-video-modal .stage-history-panel,
.edit-storyboard-video-modal .stage-config-panel.video-stage-config {
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
}
.edit-storyboard-video-modal .stage-history-panel {
  display: flex;
  flex-direction: column;
  padding: calc(10px * var(--create-editor-scale, 1)) calc(7px * var(--create-editor-scale, 1));
  height: 100%;
  min-height: 0;
  overflow: visible;
  box-sizing: border-box;
}
`

registerGlobalStyle('components/steps/edit-storyboard-video/edit-storyboard-video-base-styles', OwnStyles)
