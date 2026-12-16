import {createGlobalStyle} from '@/styles/antd-style'
import {registerGlobalStyle} from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.edit-storyboard-dubbing-modal .stage-history-panel,
.edit-storyboard-dubbing-modal .stage-config-panel.dubbing-stage-config {
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
}
.edit-storyboard-dubbing-modal .stage-history-panel {
  display: flex;
  flex-direction: column;
  padding: calc(10px * var(--create-editor-scale, 1)) calc(7px * var(--create-editor-scale, 1));
  height: 100%;
  min-height: 0;
  overflow: hidden;
  box-sizing: border-box;
}
.edit-storyboard-dubbing-modal .stage-history-panel .panel-title {
  margin: 0 0 calc(10px * var(--create-editor-scale, 1));
  font-size: calc(12px * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
  flex-shrink: 0;
}
.edit-storyboard-dubbing-modal .stage-history-panel .history-list {
  display: flex;
  flex-direction: column;
  gap: calc(8px * var(--create-editor-scale, 1));
  overflow-y: auto;
  overflow-x: hidden;
  min-height: 0;
  flex: 1;
  padding: 0 calc(12px * var(--create-editor-scale, 1)) calc(10px * var(--create-editor-scale, 1));
  scrollbar-gutter: stable;
}
.edit-storyboard-dubbing-modal .history-empty-msg {
  padding: calc(12px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1));
  font-size: calc(12px * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
  text-align: center;
  line-height: 1.4;
}
.edit-storyboard-dubbing-modal .stage-history-panel .history-item {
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
.edit-storyboard-dubbing-modal .stage-history-panel .history-item.active {
  border-color: var(--ant-color-primary-border);
  box-shadow: var(--ant-box-shadow);
}
.edit-storyboard-dubbing-modal .stage-history-panel .history-item.history-item--main {
  border-color: var(--ant-color-border-secondary);
}
.edit-storyboard-dubbing-modal .stage-history-panel .history-item.history-item--generating {
  border-color: var(--ant-color-border-secondary);
}
.edit-storyboard-dubbing-modal .history-delete-icon {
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
.edit-storyboard-dubbing-modal .history-delete-icon img {
  width: calc(30px * var(--create-editor-scale, 1)) !important;
  height: calc(30px * var(--create-editor-scale, 1)) !important;
  max-width: none !important;
  max-height: none !important;
  display: block;
}
.edit-storyboard-dubbing-modal .history-generating-mask {
  position: absolute;
  inset: 0;
  z-index: 4;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--ant-color-bg-layout);
  backdrop-filter: blur(calc(3px * var(--create-editor-scale, 1)));
}
.edit-storyboard-dubbing-modal .history-generating-mask__icon {
  font-size: calc(22px * var(--create-editor-scale, 1));
  color: var(--ant-color-primary);
}
.edit-storyboard-dubbing-modal .history-thumb-video {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.edit-storyboard-dubbing-modal .stage-history-panel .history-item .video-poster-thumb {
  width: 100%;
  height: 100%;
}
.edit-storyboard-dubbing-modal .stage-history-panel .history-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  color: var(--ant-color-text-secondary);
  font-size: calc(12px * var(--create-editor-scale, 1));
}
.edit-storyboard-dubbing-modal .dubbing-stage-canvas {
  overflow: hidden;
}
.edit-storyboard-dubbing-modal .dubbing-stage-config {
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
  padding: 0;
  height: 100%;
}
.edit-storyboard-dubbing-modal .dubbing-config-below-tabs {
  flex: 1 1 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  padding: calc(12px * var(--create-editor-scale, 1));
  box-sizing: border-box;
  padding-right: calc(16px * var(--create-editor-scale, 1));
}
.edit-storyboard-dubbing-modal .dubbing-stage-config .dubbing-edit-left {
  flex: 1 1 0;
  height: 100%;
  min-height: 0;
}
@media (max-height: 900px) {
  .edit-storyboard-dubbing-modal .dubbing-config-below-tabs {
    padding: calc(8px * var(--create-editor-scale, 1)) calc(12px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1));
  }
}
.edit-storyboard-dubbing-modal .dubbing-canvas-empty {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: calc(1rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text);
  text-align: center;
  padding: calc(2rem * var(--create-editor-scale, 1));
}
.edit-storyboard-dubbing-modal .dubbing-canvas-empty .anticon {
  font-size: calc(2.5rem * var(--create-editor-scale, 1));
  color: var(--ant-color-primary);
  opacity: 0.85;
}
.edit-storyboard-dubbing-modal .dubbing-canvas-preview {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: calc(0.75rem * var(--create-editor-scale, 1));
  min-height: 0;
}
.edit-storyboard-dubbing-modal .dubbing-canvas-preview--loading {
  flex: 1;
}
.edit-storyboard-dubbing-modal .video-placeholder--blank {
  width: 100%;
  height: 100%;
  min-height: 100%;
  background: var(--ant-color-bg-layout);
}
.edit-storyboard-dubbing-modal .video-card-generating-mask {
  position: absolute;
  inset: 0;
  z-index: 6;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: calc(10px * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-layout);
  backdrop-filter: blur(calc(4px * var(--create-editor-scale, 1)));
}
`

registerGlobalStyle(
    'components/steps/edit-storyboard-dubbing/edit-storyboard-dubbing-stage-dubbing-stage-config-styles',
    OwnStyles
)
