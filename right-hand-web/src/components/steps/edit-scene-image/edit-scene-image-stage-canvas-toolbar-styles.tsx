import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.canvas-toolbar {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  width: calc(492px * var(--create-editor-scale, 1));
  max-width: 100%;
  margin: 0 auto;
  gap: calc(4px * var(--create-editor-scale, 1));
  padding: calc(6px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1));
  border-radius: calc(8px * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-container);
  box-sizing: border-box;
}
.canvas-toolbar > * {
  flex: 1 1 0;
  min-width: 0;
  display: flex;
  justify-content: center;
  align-items: center;
}
.canvas-toolbar-tooltip-wrap {
  display: flex;
  flex: 1 1 0;
  min-width: 0;
  width: 100%;
  vertical-align: middle;
}
.canvas-toolbar .ant-tooltip-open {
  flex: 1 1 0;
  min-width: 0;
  display: flex;
}
.canvas-toolbar .upscale-model-popover-root,
.canvas-toolbar .setting-card-popover-root {
  flex: 1 1 0;
  min-width: 0;
  width: 100%;
  display: flex;
}
.canvas-toolbar .upscale-model-popover-trigger,
.canvas-toolbar .setting-card-popover-trigger {
  flex: 1;
  width: 100%;
  display: flex;
  justify-content: center;
  align-items: center;
}
.canvas-toolbar .ant-btn {
  flex: 1;
  width: 100%;
  min-width: 0;
  height: calc(36px * var(--create-editor-scale, 1));
  padding: 0 calc(4px * var(--create-editor-scale, 1));
  border-radius: calc(8px * var(--create-editor-scale, 1));
  font-size: calc(0.75rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
  display: inline-flex;
  flex-direction: row;
  align-items: center;
  justify-content: center;
  gap: calc(2px * var(--create-editor-scale, 1));
  transition: background 0.2s linear, color 0.2s linear;
}
.canvas-toolbar .ant-btn .ant-btn-icon {
  margin-inline-end: 0 !important;
  margin-inline-start: 0 !important;
  line-height: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.canvas-toolbar .ant-btn.toolbar-tab-hover,
.canvas-toolbar .ant-btn:hover:not(:disabled) {
  background: var(--ant-color-bg-layout) !important;
}
.canvas-toolbar .ant-btn > span:not(.ant-btn-icon) {
  flex: 0 1 auto;
  min-width: 0;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.canvas-toolbar .ant-btn .toolbar-tab-icon {
  width: calc(14px * var(--create-editor-scale, 1));
  height: calc(14px * var(--create-editor-scale, 1));
  max-width: calc(14px * var(--create-editor-scale, 1));
  max-height: calc(14px * var(--create-editor-scale, 1));
  object-fit: contain;
  display: block;
  flex-shrink: 0;
}
.canvas-toolbar .ant-btn.toolbar-tab-hover,
.canvas-toolbar .ant-btn.toolbar-tab-hover > span,
.canvas-toolbar .ant-btn.toolbar-tab-hover .ant-btn-icon {
  color: var(--ant-color-text) !important;
}
.figma-stage-layout .canvas-toolbar .ant-btn-text,
.figma-stage-layout .canvas-toolbar .ant-btn-text .ant-btn-icon,
.figma-stage-layout .canvas-toolbar .ant-btn-text .anticon,
.figma-stage-layout .canvas-toolbar .ant-btn-text > span {
  color: var(--ant-color-text-secondary) !important;
  transition: all 0.2s linear;
}
.figma-stage-layout .canvas-toolbar .ant-btn-text.toolbar-tab-hover,
.figma-stage-layout .canvas-toolbar .ant-btn-text.toolbar-tab-hover > span,
.figma-stage-layout .canvas-toolbar .ant-btn-text.toolbar-tab-hover .ant-btn-icon {
  color: var(--ant-color-text) !important;
}
.scene-canvas-meta {
  display: flex;
  align-items: center;
  justify-content: flex-start;
  gap: calc(0.75rem * var(--create-editor-scale, 1));
  margin: 0 auto;
  padding: 0;
  width: calc(492px * var(--create-editor-scale, 1));
  max-width: 100%;
  box-sizing: border-box;
  min-width: 0;
}
.scene-canvas-meta-left {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  gap: calc(0.5rem * var(--create-editor-scale, 1)) calc(0.75rem * var(--create-editor-scale, 1));
  min-width: 0;
  flex: 1;
  font-size: calc(12px * var(--create-editor-scale, 1));
  overflow: hidden;
}
.scene-canvas-meta-title {
  font-weight: 600;
  color: var(--ant-color-text);
  cursor: pointer;
  min-width: 0;
  flex: 1 1 auto;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.scene-meta-title-input {
  flex: 1 1 auto;
  min-width: 0;
  max-width: 100%;
}
.canvas-preview {
  margin: auto;
  width: calc(492px * var(--create-editor-scale, 1));
  max-width: 100%;
  height: calc(278px * var(--create-editor-scale, 1));
  flex: 0 0 auto;
  border-radius: calc(12px * var(--create-editor-scale, 1));
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-layout);
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  transition: border-color 0.2s ease, box-shadow 0.2s ease;
}
.canvas-preview.is-selected {
  border-color: var(--ant-color-primary-border);
  box-shadow: none;
}
.canvas-image-frame {
  width: 100%;
  height: 100%;
  overflow: hidden;
}
.canvas-image-frame--enhance-wrap {
  position: relative;
}
.canvas-upscale-mask {
  position: absolute;
  inset: 0;
  z-index: 6;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: calc(14px * var(--create-editor-scale, 1));
  padding: calc(16px * var(--create-editor-scale, 1));
  text-align: center;
  background: var(--ant-color-bg-layout);
  backdrop-filter: blur(calc(5px * var(--create-editor-scale, 1)));
}
.canvas-upscale-mask--failed {
  gap: calc(12px * var(--create-editor-scale, 1));
}
.canvas-upscale-mask__icon {
  font-size: calc(32px * var(--create-editor-scale, 1));
  color: var(--ant-color-primary);
}
.canvas-upscale-mask__text {
  margin: 0;
  font-size: calc(13px * var(--create-editor-scale, 1));
  color: var(--ant-color-text);
  max-width: 90%;
}
.canvas-upscale-mask__err {
  margin: 0;
  font-size: calc(13px * var(--create-editor-scale, 1));
  color: var(--ant-color-error);
  max-width: 92%;
  line-height: 1.45;
}
`

registerGlobalStyle('components/steps/edit-scene-image/edit-scene-image-stage-canvas-toolbar-styles', OwnStyles)
