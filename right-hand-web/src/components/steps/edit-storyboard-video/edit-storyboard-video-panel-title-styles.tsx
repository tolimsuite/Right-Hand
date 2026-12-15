import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.edit-storyboard-video-modal .stage-history-panel .panel-title {
  margin: 0 0 calc(10px * var(--create-editor-scale, 1));
  font-size: calc(12px * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
  flex-shrink: 0;
}
.edit-storyboard-video-modal .panel-title--skeleton {
  height: calc(14px * var(--create-editor-scale, 1));
  border-radius: calc(4px * var(--create-editor-scale, 1));
  background: var(--ant-color-fill-tertiary);
  margin-bottom: calc(10px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .history-list {
  display: flex;
  flex-direction: column;
  gap: calc(8px * var(--create-editor-scale, 1));
  overflow-y: auto;
  overflow-x: visible;
  min-height: 0;
  flex: 1;
  padding: 0 calc(12px * var(--create-editor-scale, 1)) calc(10px * var(--create-editor-scale, 1));
  scrollbar-gutter: stable;
}
.edit-storyboard-video-modal .history-list--skeleton {
  gap: calc(8px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .history-item--skeleton {
  width: calc(88px * var(--create-editor-scale, 1));
  height: calc(88px * var(--create-editor-scale, 1));
  border-radius: calc(8px * var(--create-editor-scale, 1));
  background: var(--ant-color-fill-tertiary);
  flex-shrink: 0;
}
.edit-storyboard-video-modal .history-actions--skeleton {
  padding: 0 calc(4px * var(--create-editor-scale, 1));
  display: grid;
  gap: calc(6px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .skeleton-btn-bar {
  height: calc(32px * var(--create-editor-scale, 1));
  border-radius: calc(6px * var(--create-editor-scale, 1));
  background: var(--ant-color-fill-tertiary);
}
.edit-storyboard-video-modal .history-empty-msg {
  padding: calc(12px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1));
  font-size: calc(12px * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
  text-align: center;
  line-height: 1.4;
}
.edit-storyboard-video-modal .stage-history-panel .history-item {
  position: relative;
  width: calc(88px * var(--create-editor-scale, 1));
  height: calc(88px * var(--create-editor-scale, 1));
  flex: 0 0 calc(88px * var(--create-editor-scale, 1));
  padding: 0;
  border-radius: calc(8px * var(--create-editor-scale, 1));
  border: calc(2px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  overflow: hidden;
  background: var(--ant-color-bg-container);
  cursor: pointer;
}
.edit-storyboard-video-modal .history-delete-icon {
  position: absolute;
  top: calc(4px * var(--create-editor-scale, 1));
  right: calc(4px * var(--create-editor-scale, 1));
  z-index: 5;
  width: calc(18px * var(--create-editor-scale, 1));
  height: calc(18px * var(--create-editor-scale, 1));
  border-radius: calc(999px * var(--create-editor-scale, 1));
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}
.edit-storyboard-video-modal .history-delete-icon img {
  width: calc(30px * var(--create-editor-scale, 1)) !important;
  height: calc(30px * var(--create-editor-scale, 1)) !important;
  max-width: none !important;
  max-height: none !important;
  display: block;
}
.edit-storyboard-video-modal .stage-history-panel .history-item.active {
  border-color: var(--ant-color-primary-border);
  box-shadow: var(--ant-box-shadow);
}
.edit-storyboard-video-modal .stage-history-panel .history-item.history-item--generating {
  border-color: var(--ant-color-border-secondary);
}
.edit-storyboard-video-modal .history-generating-mask {
  position: absolute;
  inset: 0;
  z-index: 4;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--ant-color-bg-layout);
  backdrop-filter: blur(calc(3px * var(--create-editor-scale, 1)));
}
.edit-storyboard-video-modal .history-generating-mask__icon {
  font-size: calc(22px * var(--create-editor-scale, 1));
  color: var(--ant-color-primary);
}
.edit-storyboard-video-modal .stage-history-panel .history-item .shimmer-video,
.edit-storyboard-video-modal .stage-history-panel .history-item .video-poster-thumb,
.edit-storyboard-video-modal .history-thumb-video {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.edit-storyboard-video-modal .stage-history-panel .history-item .history-thumb-video {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.edit-storyboard-video-modal .stage-history-panel .history-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  color: var(--ant-color-text-secondary);
  font-size: calc(12px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .stage-history-panel .history-actions {
  margin-top: auto;
  padding: 0 calc(0.25rem * var(--create-editor-scale, 1));
  display: grid;
  gap: calc(0.375rem * var(--create-editor-scale, 1));
  flex-shrink: 0;
  background: var(--ant-color-bg-container);
}
.edit-storyboard-video-modal .stage-history-panel .history-actions .ant-btn {
  width: 100%;
  min-width: 0;
  height: calc(1.75rem * var(--create-editor-scale, 1));
  padding: 0 calc(0.375rem * var(--create-editor-scale, 1));
  font-size: calc(0.75rem * var(--create-editor-scale, 1));
  line-height: 1;
  overflow: visible;
  border: calc(1px * var(--create-editor-scale, 1)) dashed var(--ant-color-border-secondary);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: calc(0.125rem * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .stage-history-panel .history-actions .ant-btn > .ant-btn-icon {
  flex-shrink: 0;
  width: calc(14px * var(--create-editor-scale, 1));
  height: calc(14px * var(--create-editor-scale, 1));
  margin-inline-end: 0 !important;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  line-height: 0;
  overflow: visible;
}
.edit-storyboard-video-modal .stage-history-panel .history-actions .ant-btn .anticon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: calc(14px * var(--create-editor-scale, 1));
  line-height: 1;
}
.edit-storyboard-video-modal .stage-history-panel .history-actions .ant-btn .anticon svg {
  display: block;
  width: calc(14px * var(--create-editor-scale, 1));
  height: calc(14px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .stage-history-panel .history-actions .ant-btn > span:not(.ant-btn-icon) {
  flex: 1 1 auto;
  min-width: 0;
  max-width: 100%;
  overflow: hidden;
  margin-inline-start: 0 !important;
}
.edit-storyboard-video-modal .stage-history-panel .history-actions .ant-btn .ellipsis-tooltip-text {
  display: block;
  width: 100%;
  max-width: 100%;
}
.edit-storyboard-video-modal .video-stage-canvas,
.edit-storyboard-dubbing-modal .video-stage-canvas {
  min-width: 0;
  min-height: 0;
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
  background-size: calc(14px * var(--create-editor-scale, 1)) calc(14px * var(--create-editor-scale, 1)), auto;
  padding: calc(14px * var(--create-editor-scale, 1));
  display: flex;
  flex-direction: column;
  height: 100%;
  box-sizing: border-box;
}
.edit-storyboard-video-modal .video-stage-canvas .video-card-actions,
.edit-storyboard-dubbing-modal .video-stage-canvas .video-card-actions {
  display: flex;
  align-items: center;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  flex-wrap: wrap;
}
`

registerGlobalStyle('components/steps/edit-storyboard-video/edit-storyboard-video-panel-title-styles', OwnStyles)
