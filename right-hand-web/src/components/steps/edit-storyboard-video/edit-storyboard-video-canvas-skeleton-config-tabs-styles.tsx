import {createGlobalStyle} from '@/styles/antd-style'
import {registerGlobalStyle} from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.edit-storyboard-video-modal .skeleton-config-tabs {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: calc(6px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .skeleton-tab {
  height: calc(32px * var(--create-editor-scale, 1));
  border-radius: calc(8px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .skeleton-file-row {
  height: calc(52px * var(--create-editor-scale, 1));
  border-radius: calc(10px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .skeleton-textarea {
  height: calc(140px * var(--create-editor-scale, 1));
  border-radius: calc(10px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .skeleton-select-row {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: calc(8px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .skeleton-select {
  height: calc(44px * var(--create-editor-scale, 1));
  border-radius: calc(10px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .skeleton-primary-btn {
  margin-top: auto;
  height: calc(42px * var(--create-editor-scale, 1));
  border-radius: calc(10px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .skeleton-panel-title,
.edit-storyboard-video-modal .skeleton-history-item,
.edit-storyboard-video-modal .skeleton-btn,
.edit-storyboard-video-modal .skeleton-chip,
.edit-storyboard-video-modal .skeleton-canvas-main,
.edit-storyboard-video-modal .skeleton-tab,
.edit-storyboard-video-modal .skeleton-file-row,
.edit-storyboard-video-modal .skeleton-textarea,
.edit-storyboard-video-modal .skeleton-select,
.edit-storyboard-video-modal .skeleton-primary-btn {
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
.edit-storyboard-video-modal .view-switcher {
  display: flex;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .view-btn {
  display: flex;
  align-items: center;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  padding: calc(0.5rem * var(--create-editor-scale, 1)) calc(1rem * var(--create-editor-scale, 1));
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
  border-radius: var(--ant-border-radius);
  cursor: pointer;
  font-size: calc(0.875rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text);
  transition: all 0.2s ease;
}
.edit-storyboard-video-modal .view-btn:hover {
  border-color: var(--ant-color-primary-border);
  background: var(--ant-color-fill-secondary);
}
.edit-storyboard-video-modal .view-btn.active {
  border-color: var(--ant-color-primary-border);
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-primary);
  font-weight: 600;
  box-shadow: var(--ant-box-shadow);
}
.edit-storyboard-video-modal .view-btn-icon {
  font-size: calc(1rem * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .videos-list {
  display: flex;
  flex-direction: column;
  gap: calc(1rem * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .videos-list-card {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(calc(220px * var(--create-editor-scale, 1)), 1fr));
  gap: calc(1rem * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .video-card,
.edit-storyboard-dubbing-modal .video-card {
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  border-radius: var(--ant-border-radius);
  padding: calc(0.75rem * var(--create-editor-scale, 1));
  display: flex;
  flex-direction: column;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-container);
  transition: border-color 0.2s ease, box-shadow 0.2s ease;
}
.edit-storyboard-video-modal .video-card-view {
  max-width: calc(320px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .video-card-header {
  display: flex;
  align-items: center;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  font-size: calc(0.75rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
}
.edit-storyboard-video-modal .video-source {
  padding: calc(0.125rem * var(--create-editor-scale, 1)) calc(0.5rem * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-layout);
  border-radius: var(--ant-border-radius-sm);
  color: var(--ant-color-text-secondary);
}
.edit-storyboard-video-modal .video-date {
  color: var(--ant-color-text-secondary);
}
.edit-storyboard-video-modal .video-preview-wrap,
.edit-storyboard-dubbing-modal .video-preview-wrap {
  --video-preview-max-h: clamp(calc(240px * var(--create-editor-scale, 1)), 68vh, calc(560px * var(--create-editor-scale, 1)));
  position: relative;
  width: 100%;
  max-width: 100%;
  margin-inline: auto;
  border-radius: var(--ant-border-radius-sm);
  overflow: hidden;
  background: var(--ant-color-bg-layout);
  aspect-ratio: 16 / 9;
  height: auto;
}
.edit-storyboard-video-modal .video-card-view .video-preview-wrap {
  width: 100%;
}
.edit-storyboard-video-modal .video-preview-wrap .shimmer-video,
.edit-storyboard-dubbing-modal .video-preview-wrap .shimmer-video {
  width: 100%;
  height: 100%;
}
.edit-storyboard-video-modal .video-preview-wrap .video-preview,
.edit-storyboard-dubbing-modal .video-preview-wrap .video-preview {
  width: 100%;
  height: 100%;
  object-fit: contain;
  display: block;
}
.edit-storyboard-video-modal .video-top-actions,
.edit-storyboard-dubbing-modal .video-top-actions {
  position: absolute;
  top: calc(0.5rem * var(--create-editor-scale, 1));
  right: calc(0.5rem * var(--create-editor-scale, 1));
  z-index: 4;
  display: flex;
  gap: calc(0.25rem * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .video-action-btn,
.edit-storyboard-dubbing-modal .video-action-btn {
  color: var(--ant-color-text) !important;
  background: var(--ant-color-bg-layout) !important;
}
.edit-storyboard-video-modal .video-action-btn:hover,
.edit-storyboard-dubbing-modal .video-action-btn:hover {
  color: var(--ant-color-text) !important;
  background: var(--ant-color-bg-layout) !important;
}
.edit-storyboard-video-modal .btn-set-storyboard-done,
.edit-storyboard-dubbing-modal .btn-set-storyboard-done {
  flex-shrink: 0;
  font-size: calc(14px * var(--create-editor-scale, 1));
  color: var(--ant-color-success) !important;
  background: color-mix(in srgb, var(--ant-color-success) 12%, transparent) !important;
  border-color: color-mix(in srgb, var(--ant-color-success) 40%, transparent) !important;
}
.edit-storyboard-video-modal .btn-set-storyboard-done:hover,
.edit-storyboard-video-modal .btn-set-storyboard-done:focus,
.edit-storyboard-dubbing-modal .btn-set-storyboard-done:hover,
.edit-storyboard-dubbing-modal .btn-set-storyboard-done:focus {
  color: var(--ant-color-success) !important;
  background: color-mix(in srgb, var(--ant-color-success) 20%, transparent) !important;
  border-color: color-mix(in srgb, var(--ant-color-success) 55%, transparent) !important;
}
`

registerGlobalStyle(
    'components/steps/edit-storyboard-video/edit-storyboard-video-canvas-skeleton-config-tabs-styles',
    OwnStyles
)
