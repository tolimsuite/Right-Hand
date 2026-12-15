import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.edit-storyboard-video-modal .video-stage-canvas .video-card-actions .btn-set-storyboard,
.edit-storyboard-dubbing-modal .video-stage-canvas .video-card-actions .btn-set-storyboard {
  font-size: calc(14px * var(--create-editor-scale, 1));
  background: none !important;
  flex-shrink: 0;
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary) !important;
}
.edit-storyboard-video-modal .video-canvas-toolbar,
.edit-storyboard-dubbing-modal .video-canvas-toolbar {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: flex-start;
  margin-bottom: calc(10px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .video-canvas-body,
.edit-storyboard-dubbing-modal .video-canvas-body {
  flex: 1;
  min-height: 0;
  overflow: auto;
  padding: 0 calc(4px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .video-canvas-body--enhance-wrap,
.edit-storyboard-dubbing-modal .video-canvas-body--enhance-wrap {
  position: relative;
}
.edit-storyboard-video-modal .video-card--generating .video-preview-wrap,
.edit-storyboard-dubbing-modal .video-card--generating .video-preview-wrap {
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
}
.edit-storyboard-video-modal .video-placeholder--blank,
.edit-storyboard-dubbing-modal .video-placeholder--blank {
  min-height: 100%;
  background: var(--ant-color-bg-layout);
}
.edit-storyboard-video-modal .video-card-generating-mask,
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
.edit-storyboard-video-modal .video-card-generating-mask__icon,
.edit-storyboard-dubbing-modal .video-card-generating-mask__icon {
  font-size: calc(28px * var(--create-editor-scale, 1));
  color: var(--ant-color-primary);
}
.edit-storyboard-video-modal .video-card-generating-mask__text,
.edit-storyboard-dubbing-modal .video-card-generating-mask__text {
  margin: 0;
  font-size: calc(12px * var(--create-editor-scale, 1));
  color: var(--ant-color-text);
  text-align: center;
  padding: 0 calc(12px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .video-canvas-empty,
.edit-storyboard-dubbing-modal .video-canvas-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: calc(200px * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
  font-size: calc(0.9rem * var(--create-editor-scale, 1));
  text-align: center;
  padding: calc(2rem * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .videos-list--in-canvas,
.edit-storyboard-dubbing-modal .videos-list--in-canvas {
  padding-bottom: calc(0.5rem * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .video-stage-config {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  height: 100%;
  padding: calc(12px * var(--create-editor-scale, 1)) calc(12px * var(--create-editor-scale, 1)) calc(12px * var(--create-editor-scale, 1));
  overflow: hidden;
}
.edit-storyboard-video-modal .config-tabs--three,
.edit-storyboard-video-modal .config-tabs--two {
  display: flex;
  width: 100%;
  justify-content: center;
  gap: calc(4px * var(--create-editor-scale, 1));
  border-radius: calc(8px * var(--create-editor-scale, 1));
  background: var(--ant-color-fill-secondary);
  margin-bottom: calc(12px * var(--create-editor-scale, 1));
  flex-shrink: 0;
}
.edit-storyboard-video-modal .config-tabs--three .config-tab,
.edit-storyboard-video-modal .config-tabs--two .config-tab {
  flex: 1;
  min-width: 0;
  height: calc(32px * var(--create-editor-scale, 1));
  border: 0;
  border-radius: calc(6px * var(--create-editor-scale, 1));
  background: transparent;
  color: var(--ant-color-text-secondary);
  font-size: calc(14px * var(--create-editor-scale, 1));
  line-height: 1.2;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: calc(4px * var(--create-editor-scale, 1));
  padding: 0 calc(4px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .config-tabs--three .config-tab.active,
.edit-storyboard-video-modal .config-tabs--two .config-tab.active {
  color: var(--ant-color-text) !important;
  font-weight: 600;
  background: var(--ant-color-fill-tertiary);
}
.edit-storyboard-video-modal .video-config-below-tabs {
  flex: 1 1 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  padding-right: 0;
}
.edit-storyboard-video-modal .video-config-scroll {
  flex: 1 1 0;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  padding-right: calc(4px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .video-config-scroll::-webkit-scrollbar {
  width: 0px;
}
.edit-storyboard-video-modal .video-config-scroll::-webkit-scrollbar-thumb {
  background: var(--ant-color-fill-tertiary);
  border-radius: calc(4px * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .video-config-footer {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  gap: calc(12px * var(--create-editor-scale, 1));
  flex-shrink: 0;
  padding: calc(10px * var(--create-editor-scale, 1)) calc(2px * var(--create-editor-scale, 1)) calc(4px * var(--create-editor-scale, 1));
  border-top: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
}
.edit-storyboard-video-modal .video-config-footer .billing-quote-hint {
  flex: 0 0 auto;
  width: max-content;
}
.edit-storyboard-video-modal .video-config-footer .generate-btn {
  display: flex;
  flex: 1 1 auto;
  align-items: center;
  justify-content: center;
  width: auto !important;
  min-width: calc(140px * var(--create-editor-scale, 1));
  margin: 0;
  font-size: calc(16px * var(--create-editor-scale, 1));
  border: none !important;
  outline: none !important;
  border-radius: calc(8px * var(--create-editor-scale, 1)) !important;
}
.edit-storyboard-video-modal .video-config-footer .generate-btn:hover,
.edit-storyboard-video-modal .video-config-footer .generate-btn:focus,
.edit-storyboard-video-modal .video-config-footer .generate-btn:active {
  border: none !important;
  outline: none !important;
}
.edit-storyboard-video-modal .video-config-below-tabs .storyboard-generate-panel {
  height: auto !important;
  max-height: none !important;
  overflow: visible !important;
}
.edit-storyboard-video-modal .video-config-below-tabs .storyboard-generate-panel.is-compact-height {
  overflow-y: visible !important;
}
.edit-storyboard-video-modal .video-config-body {
  flex: 1 1 0;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}
.edit-storyboard-video-modal .video-left-content {
  flex: 1 1 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  gap: 0;
  min-height: 0;
}
.edit-storyboard-video-modal .video-left-content .storyboard-generate-panel {
  flex: 1 1 0;
  min-height: 0;
}
.edit-storyboard-video-modal .video-config-below-tabs .storyboard-generate-panel.use-param-modal {
  height: 100% !important;
  flex: 1 1 0;
  min-height: 0;
  overflow: hidden !important;
}
@media (max-height: 900px) {
  .edit-storyboard-video-modal .video-stage-config {
    padding: calc(8px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1));
  }
  .edit-storyboard-video-modal .config-tabs--three {
    margin-bottom: calc(8px * var(--create-editor-scale, 1));
  }
  .edit-storyboard-video-modal .config-tabs--three .config-tab {
    height: calc(28px * var(--create-editor-scale, 1));
    font-size: calc(13px * var(--create-editor-scale, 1));
  }
}
`

registerGlobalStyle('components/steps/edit-storyboard-video/edit-storyboard-video-btn-set-storyboard-styles', OwnStyles)
