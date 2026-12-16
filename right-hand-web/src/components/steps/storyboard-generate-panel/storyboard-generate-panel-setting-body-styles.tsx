import {createGlobalStyle} from '@/styles/antd-style'
import {registerGlobalStyle} from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.storyboard-generate-panel .setting-body::-webkit-scrollbar {
  width: calc(4px * var(--create-editor-scale, 1));
}
.storyboard-generate-panel .setting-body::-webkit-scrollbar-track {
  background: transparent;
}
.storyboard-generate-panel .setting-body::-webkit-scrollbar-thumb {
  background: var(--ant-color-fill-tertiary);
  border-radius: calc(3px * var(--create-editor-scale, 1));
}
.storyboard-generate-panel .setting-body::-webkit-scrollbar-thumb:hover {
  background: var(--ant-color-fill-tertiary);
}
.storyboard-generate-panel .setting-textarea {
  position: relative;
}
.storyboard-generate-panel .setting-textarea .ql-editor {
  background: var(--ant-color-bg-container);
  color: var(--ant-color-text);
}
.storyboard-generate-panel .setting-actions {
  position: absolute;
  right: calc(0.35rem * var(--create-editor-scale, 1));
  bottom: calc(0.25rem * var(--create-editor-scale, 1));
  display: flex;
  gap: calc(0.25rem * var(--create-editor-scale, 1));
}
@media (max-height: 820px) {
  .storyboard-generate-panel .storyboard-top {
    grid-template-columns: calc(156px * var(--create-editor-scale, 1)) minmax(0, 1fr);
  }
  .storyboard-generate-panel .storyboard-top-expanded {
    grid-template-columns: calc(156px * var(--create-editor-scale, 1)) minmax(0, 1fr);
  }
  .storyboard-generate-panel .setting-header {
    padding: calc(2px * var(--create-editor-scale, 1)) 0;
  }
}
.storyboard-generate-panel.use-param-modal {
  flex: 1 1 0;
  min-height: 0;
  height: 100%;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}
.storyboard-generate-panel.use-param-modal > div:first-child,
.storyboard-generate-panel.use-param-modal > .storyboard-slot-wrap {
  flex-shrink: 0;
}
.storyboard-generate-panel.use-param-modal .storyboard-prompt-modal {
  flex: 1 1 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  margin-top: 0;
  padding: 0;
  gap: 0;
  background: transparent;
  border: none !important;
}
.storyboard-generate-panel.use-param-modal .storyboard-prompt-modal .rich-text-editor {
  flex: 1 1 0;
  min-height: 0;
  background: var(--ant-color-bg-layout) !important;
}
.storyboard-generate-panel.use-param-modal .storyboard-prompt-modal .ql-container {
  flex: 1 1 0;
  min-height: 0;
  overflow-y: auto;
}
.storyboard-generate-panel.use-param-modal .storyboard-prompt-modal .ql-editor {
  background: var(--ant-color-bg-layout) !important;
  background-color: var(--ant-color-bg-layout) !important;
  border: none !important;
  height: auto !important;
  max-height: none !important;
  overflow: visible !important;
}
.storyboard-generate-panel .prompt-footer-modal {
  flex-shrink: 0;
}
.storyboard-generate-panel .prompt-footer-right {
  display: flex;
  align-items: center;
  gap: calc(10px * var(--create-editor-scale, 1));
}
.storyboard-generate-panel .param-settings-btn {
  display: flex;
  justify-content: center;
  align-items: center;
  gap: calc(4px * var(--create-editor-scale, 1));
  padding: calc(2px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1));
  border-radius: calc(8px * var(--create-editor-scale, 1));
  min-height: calc(30px * var(--create-editor-scale, 1));
  background: color-mix(in srgb, var(--ant-color-text) 8%, var(--ant-color-fill-tertiary));
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border);
  color: var(--ant-color-text);
  font-size: calc(12px * var(--create-editor-scale, 1));
  font-weight: 600;
  cursor: pointer;
  transition: background 0.15s ease;
}
.storyboard-generate-panel .param-settings-icon {
  width: calc(14px * var(--create-editor-scale, 1));
  height: calc(14px * var(--create-editor-scale, 1));
  object-fit: contain;
}
`

registerGlobalStyle(
    'components/steps/storyboard-generate-panel/storyboard-generate-panel-setting-body-styles',
    OwnStyles
)
