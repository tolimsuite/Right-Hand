import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.canvas-generating {
  flex-direction: column;
  gap: calc(12px * var(--create-editor-scale, 1));
}
.canvas-generating__text {
  margin: 0;
  color: var(--ant-color-text);
  font-size: calc(14px * var(--create-editor-scale, 1));
}
.canvas-shimmer-image {
  width: 100%;
  height: 100%;
  cursor: zoom-in;
}
.canvas-image {
  width: 100%;
  height: 100%;
  object-fit: contain;
  display: block;
}
.canvas-empty {
  color: var(--ant-color-text-secondary) !important;
  font-size: calc(14px * var(--create-editor-scale, 1));
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
}
.stage-config-panel {
  padding: calc(20px * var(--create-editor-scale, 1)) calc(12px * var(--create-editor-scale, 1)) calc(12px * var(--create-editor-scale, 1));
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  height: 100%;
  overflow: hidden;
}
.scene-config-below-tabs {
  flex: 1 1 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  padding-right: 0;
}
.scene-config-scroll {
  flex: 1 1 0;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  padding-right: calc(4px * var(--create-editor-scale, 1));
}
.scene-config-scroll::-webkit-scrollbar {
  width: 0px;
}
.scene-config-scroll::-webkit-scrollbar-thumb {
  background: var(--ant-color-fill-tertiary);
  border-radius: calc(4px * var(--create-editor-scale, 1));
}
.scene-config-footer {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  justify-content: flex-end;
  gap: calc(12px * var(--create-editor-scale, 1));
  flex-shrink: 0;
  padding: calc(10px * var(--create-editor-scale, 1)) calc(2px * var(--create-editor-scale, 1)) calc(4px * var(--create-editor-scale, 1));
  border-top: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
}
.scene-config-footer .billing-quote-hint {
  flex: 0 0 auto;
  width: max-content;
}
.scene-config-footer .billing-quote-rule-preview {
  flex: 0 1 auto;
  width: auto;
  max-width: min(58%, 17rem);
  margin: 0;
}
.scene-config-footer .generate-btn {
  margin-top: 0;
  flex: 1 1 auto;
  width: auto !important;
  min-width: calc(140px * var(--create-editor-scale, 1));
  height: calc(46px * var(--create-editor-scale, 1));
  border: none !important;
  outline: none !important;
  border-radius: calc(8px * var(--create-editor-scale, 1)) !important;
  font-size: calc(16px * var(--create-editor-scale, 1));
  font-weight: 600;
  background: var(--ant-color-primary);
  box-shadow: none;
}
.scene-config-footer .generate-btn:hover,
.scene-config-footer .generate-btn:focus,
.scene-config-footer .generate-btn:active {
  border: none !important;
  outline: none !important;
  filter: brightness(1.06);
  box-shadow: none !important;
}
.config-tabs {
  display: flex;
  width: 70%;
  justify-content: center;
  border-radius: calc(8px * var(--create-editor-scale, 1));
  background: var(--ant-color-fill-secondary);
  margin-bottom: calc(18px * var(--create-editor-scale, 1));
  margin-left: auto;
  margin-right: auto;
  flex-shrink: 0;
}
.config-tabs .config-tab.active {
  color: var(--ant-color-text) !important;
  font-weight: 600;
  background: var(--ant-color-fill-tertiary);
}
.config-tab {
  flex: 1;
  height: calc(32px * var(--create-editor-scale, 1));
  border: 0;
  border-radius: calc(6px * var(--create-editor-scale, 1));
  background: transparent;
  color: var(--ant-color-text-secondary);
  font-size: calc(14px * var(--create-editor-scale, 1));
  line-height: calc(20px * var(--create-editor-scale, 1));
  cursor: pointer;
}
.config-body {
  display: flex;
  flex-direction: column;
  gap: calc(8px * var(--create-editor-scale, 1));
  flex: 1 1 0;
  min-height: 0;
  overflow: hidden;
  padding: 0 calc(2px * var(--create-editor-scale, 1)) calc(2px * var(--create-editor-scale, 1));
}
.config-body .prompt-input {
  flex: 1 1 0;
  min-height: 0;
  height: 100%;
  background: var(--ant-color-bg-layout) !important;
}
.config-body .create-modal-prompt-shell .prompt-input .ql-editor {
  padding: calc(12px * var(--create-editor-scale, 1)) calc(12px * var(--create-editor-scale, 1)) calc(28px * var(--create-editor-scale, 1));
}
@media (max-width: 1440px) {
  .figma-stage-layout {
    grid-template-columns: calc(144px * var(--create-editor-scale, 1)) minmax(0, 1fr) calc(398px * var(--create-editor-scale, 1));
  }
}
@media (max-height: 900px) {
  .stage-config-panel {
    padding: calc(10px * var(--create-editor-scale, 1)) calc(10px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1));
  }
  .config-tabs {
    margin-bottom: calc(10px * var(--create-editor-scale, 1));
  }
  .config-body {
    gap: calc(6px * var(--create-editor-scale, 1));
  }
}
`

registerGlobalStyle('components/steps/edit-scene-image/edit-scene-image-stage-canvas-generating-styles', OwnStyles)
