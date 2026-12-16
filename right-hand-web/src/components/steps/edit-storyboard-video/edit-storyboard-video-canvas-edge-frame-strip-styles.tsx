import {createGlobalStyle} from '@/styles/antd-style'
import {registerGlobalStyle} from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.edit-storyboard-video-modal .edge-frame-strip {
  display: flex;
  align-items: center;
  gap: calc(10px * var(--create-editor-scale, 1));
  padding: calc(8px * var(--create-editor-scale, 1)) calc(10px * var(--create-editor-scale, 1)) calc(4px * var(--create-editor-scale, 1));
  flex-shrink: 0;
}
.edit-storyboard-video-modal .edge-frame-card {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: calc(6px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .edge-frame-label {
  font-size: calc(12px * var(--create-editor-scale, 1));
  color: var(--ant-color-text);
  line-height: 1;
}
.edit-storyboard-video-modal .edge-frame-thumb {
  position: relative;
  width: 100%;
  aspect-ratio: 16 / 10;
  border: calc(1px * var(--create-editor-scale, 1)) dashed var(--ant-color-border-secondary);
  border-radius: calc(8px * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-layout);
  overflow: hidden;
  cursor: pointer;
  padding: 0;
}
.edit-storyboard-video-modal .edge-frame-thumb .shimmer-image {
  width: 100%;
  height: 100%;
}
.edit-storyboard-video-modal .edge-frame-thumb img,
.edit-storyboard-video-modal .edge-frame-thumb .edge-frame-thumb__media {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.edit-storyboard-video-modal .edge-frame-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: calc(6px * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
  font-size: calc(12px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .edge-frame-remove {
  position: absolute;
  top: calc(4px * var(--create-editor-scale, 1));
  right: calc(4px * var(--create-editor-scale, 1));
  width: calc(20px * var(--create-editor-scale, 1));
  height: calc(20px * var(--create-editor-scale, 1));
  border: 0;
  border-radius: 50%;
  background: var(--ant-color-error);
  color: var(--ant-color-text);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  font-size: calc(10px * var(--create-editor-scale, 1));
  line-height: 1;
  opacity: 0;
  transform: scale(0.9);
  transition: opacity 0.2s ease, transform 0.2s ease;
  z-index: 2;
}
.edit-storyboard-video-modal .edge-frame-thumb:hover .edge-frame-remove {
  opacity: 1;
  transform: scale(1);
}
.edit-storyboard-video-modal .edge-frame-swap {
  position: relative;
  z-index: 2;
  flex-shrink: 0;
  width: calc(32px * var(--create-editor-scale, 1));
  height: calc(32px * var(--create-editor-scale, 1));
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  border-radius: calc(8px * var(--create-editor-scale, 1));
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-primary);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: all 0.2s ease;
}
.edit-storyboard-video-modal .edge-frame-swap:hover {
  background: var(--ant-color-fill-secondary);
  border-color: var(--ant-color-primary-border);
}
.edit-storyboard-video-modal .tab-placeholder {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ant-color-text-secondary);
  font-size: calc(0.9rem * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .panel-skeleton {
  flex: 1;
  overflow: auto;
  padding: calc(1rem * var(--create-editor-scale, 1)) calc(1.25rem * var(--create-editor-scale, 1));
  min-height: calc(200px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .panel-skeleton .ant-skeleton-content .ant-skeleton-title,
.edit-storyboard-video-modal .panel-skeleton .ant-skeleton-content .ant-skeleton-paragraph > li {
  background: var(--ant-color-bg-container);
  background-size: 300% 100%;
  animation: storyboard-skeleton-shimmer 1.4s linear infinite;
}
.edit-storyboard-video-modal .right-panel-skeleton {
  flex: 1;
  min-height: 0;
  padding: 0;
}
.edit-storyboard-video-modal .skeleton-stage-layout {
  display: grid;
  grid-template-columns: calc(144px * var(--create-editor-scale, 1)) minmax(0, 1fr) calc(398px * var(--create-editor-scale, 1));
  gap: 0;
  width: 100%;
  height: 100%;
}
.edit-storyboard-video-modal .skeleton-history-panel,
.edit-storyboard-video-modal .skeleton-canvas-panel,
.edit-storyboard-video-modal .skeleton-config-panel {
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
  min-height: 0;
}
.edit-storyboard-video-modal .skeleton-history-panel {
  display: flex;
  flex-direction: column;
  padding: calc(10px * var(--create-editor-scale, 1)) calc(7px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .skeleton-panel-title {
  height: calc(14px * var(--create-editor-scale, 1));
  border-radius: calc(4px * var(--create-editor-scale, 1));
  margin: 0 calc(4px * var(--create-editor-scale, 1)) calc(10px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .skeleton-history-list {
  display: flex;
  flex-direction: column;
  gap: calc(8px * var(--create-editor-scale, 1));
  flex: 1;
  min-height: 0;
  overflow: hidden;
  padding: 0 calc(12px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .skeleton-history-item {
  width: calc(88px * var(--create-editor-scale, 1));
  height: calc(88px * var(--create-editor-scale, 1));
  border-radius: calc(8px * var(--create-editor-scale, 1));
  flex-shrink: 0;
}
.edit-storyboard-video-modal .skeleton-history-actions {
  margin-top: auto;
  padding: 0 calc(4px * var(--create-editor-scale, 1));
  display: grid;
  gap: calc(6px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .skeleton-btn {
  height: calc(32px * var(--create-editor-scale, 1));
  border-radius: calc(6px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .skeleton-canvas-panel {
  padding: calc(14px * var(--create-editor-scale, 1));
  display: flex;
  flex-direction: column;
  gap: calc(12px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .skeleton-canvas-toolbar {
  display: grid;
  grid-template-columns: repeat(5, minmax(calc(60px * var(--create-editor-scale, 1)), 1fr));
  gap: calc(8px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .skeleton-chip {
  height: calc(28px * var(--create-editor-scale, 1));
  border-radius: calc(7px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .skeleton-canvas-main {
  flex: 1;
  min-height: calc(280px * var(--create-editor-scale, 1));
  border-radius: calc(12px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .skeleton-config-panel {
  padding: calc(12px * var(--create-editor-scale, 1));
  display: flex;
  flex-direction: column;
  gap: calc(10px * var(--create-editor-scale, 1));
}
`

registerGlobalStyle(
    'components/steps/edit-storyboard-video/edit-storyboard-video-canvas-edge-frame-strip-styles',
    OwnStyles
)
