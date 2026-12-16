import {createGlobalStyle} from '@/styles/antd-style'
import {registerGlobalStyle} from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.storyboard-generate-panel .storyboard-prompt-in-left-col {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  margin-top: 0;
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  border-radius: var(--ant-border-radius-lg);
  overflow: hidden;
}
.storyboard-generate-panel .storyboard-prompt-in-left-col .ql-container {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
}
.storyboard-generate-panel .storyboard-prompt-in-left-col .ql-editor {
  flex: none;
  min-height: 100%;
  border: none;
  resize: none;
  overflow: visible;
}
.storyboard-generate-panel .storyboard-top-expanded .storyboard-prompt-in-left-col {
  flex: 0 0 auto;
  min-height: 0;
}
.storyboard-generate-panel .storyboard-top-expanded .storyboard-prompt-in-left-col .ql-container {
  flex: 0 0 auto !important;
  height: var(--storyboard-prompt-expanded-height, calc(88px * var(--create-editor-scale, 1))) !important;
  min-height: var(--storyboard-prompt-expanded-height, calc(88px * var(--create-editor-scale, 1))) !important;
  max-height: var(--storyboard-prompt-expanded-height, calc(88px * var(--create-editor-scale, 1))) !important;
  overflow-y: auto;
}
.storyboard-generate-panel .storyboard-top-expanded .storyboard-prompt-in-left-col .ql-editor {
  flex: none !important;
  height: auto !important;
  min-height: 100% !important;
  max-height: none !important;
  overflow: visible !important;
}
.storyboard-generate-panel .storyboard-prompt-full {
  width: 100%;
  flex-shrink: 0;
  margin-top: 0;
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  border-radius: var(--ant-border-radius-lg);
  overflow: hidden;
}
.storyboard-generate-panel .storyboard-prompt-full .ql-container {
  border: none;
  resize: none;
  height: var(--storyboard-prompt-collapsed-height, calc(97px * var(--create-editor-scale, 1))) !important;
  min-height: var(--storyboard-prompt-collapsed-height, calc(97px * var(--create-editor-scale, 1))) !important;
  max-height: var(--storyboard-prompt-collapsed-height, calc(97px * var(--create-editor-scale, 1))) !important;
  overflow-y: auto;
}
.storyboard-generate-panel .storyboard-prompt-full .ql-editor {
  height: auto !important;
  min-height: 100% !important;
  max-height: none !important;
  overflow: visible !important;
  resize: none !important;
  box-sizing: border-box;
}
.storyboard-generate-panel .storyboard-prompt {
  border-radius: var(--ant-border-radius-lg);
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
  padding: var(--storyboard-panel-padding-y, calc(6px * var(--create-editor-scale, 1))) var(--storyboard-panel-padding-x, calc(6px * var(--create-editor-scale, 1)));
  display: flex;
  flex-direction: column;
  gap: var(--storyboard-block-gap, calc(10px * var(--create-editor-scale, 1)));
}
.storyboard-generate-panel .storyboard-prompt .ql-editor {
  background: transparent;
  color: var(--ant-color-text);
  border: none;
}
.storyboard-generate-panel .storyboard-prompt .ql-editor h1,
.storyboard-generate-panel .storyboard-prompt .ql-editor h2,
.storyboard-generate-panel .storyboard-prompt .ql-editor h3,
.storyboard-generate-panel .storyboard-prompt .ql-editor h4,
.storyboard-generate-panel .storyboard-prompt .ql-editor h5,
.storyboard-generate-panel .storyboard-prompt .ql-editor h6 {
  font-weight: 600;
  line-height: 1.45;
  margin: 0.4em 0 0.25em;
}
.storyboard-generate-panel .storyboard-prompt .ql-editor h1 {
  font-size: 1.05em;
}
.storyboard-generate-panel .storyboard-prompt .ql-editor h2 {
  font-size: 1em;
}
.storyboard-generate-panel .storyboard-prompt .ql-editor h3,
.storyboard-generate-panel .storyboard-prompt .ql-editor h4,
.storyboard-generate-panel .storyboard-prompt .ql-editor h5,
.storyboard-generate-panel .storyboard-prompt .ql-editor h6 {
  font-size: 0.95em;
}
.storyboard-generate-panel .storyboard-prompt .ql-editor ul,
.storyboard-generate-panel .storyboard-prompt .ql-editor ol {
  margin: 0.25em 0;
  padding-left: 1.35em;
}
.storyboard-generate-panel .storyboard-prompt .ql-editor li {
  margin: 0.12em 0;
}
.storyboard-generate-panel .storyboard-prompt .ql-editor blockquote {
  margin: 0.25em 0;
  padding-left: 0.75em;
  border-left: calc(2px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  color: var(--ant-color-text);
}
.storyboard-generate-panel .storyboard-prompt .ql-editor p {
  margin: 0.2em 0;
}
.storyboard-generate-panel .prompt-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  padding: calc(0.3rem * var(--create-editor-scale, 1)) var(--storyboard-panel-padding-x, calc(0.75rem * var(--create-editor-scale, 1)));
  font-size: calc(0.8rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
}
.storyboard-generate-panel .prompt-actions {
  display: flex;
  align-items: center;
  gap: calc(0.25rem * var(--create-editor-scale, 1));
}
.storyboard-generate-panel .prompt-actions .ant-btn,
.storyboard-generate-panel .setting-actions .ant-btn {
  color: var(--ant-color-text-secondary) !important;
}
.storyboard-generate-panel .prompt-actions .ant-btn .anticon,
.storyboard-generate-panel .setting-actions .ant-btn .anticon {
  color: var(--ant-color-text-secondary) !important;
}
.storyboard-generate-panel .prompt-actions .ant-btn:hover,
.storyboard-generate-panel .setting-actions .ant-btn:hover {
  color: var(--ant-color-text-secondary) !important;
}
.storyboard-generate-panel .prompt-count {
  flex-shrink: 0;
}
.storyboard-generate-panel .setting-panel {
  padding: var(--storyboard-panel-padding-y, calc(6px * var(--create-editor-scale, 1))) var(--storyboard-panel-padding-x, calc(8px * var(--create-editor-scale, 1)));
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  border-radius: var(--ant-border-radius-lg);
  display: flex;
  flex-direction: column;
  gap: var(--storyboard-block-gap, calc(12px * var(--create-editor-scale, 1)));
  min-height: 0;
  min-width: 0;
  height: 100%;
  max-height: 100%;
  box-sizing: border-box;
}
.storyboard-generate-panel .setting-panel:not(.expanded) .setting-body {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
}
.storyboard-generate-panel .setting-panel.expanded {
  min-height: 0;
  align-self: stretch;
}
.storyboard-generate-panel .setting-panel.expanded .setting-body {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
}
.storyboard-generate-panel .setting-header {
  display: flex;
  justify-content: center;
  align-items: center;
  padding: calc(4px * var(--create-editor-scale, 1)) 0;
  color: var(--ant-color-text-secondary);
  cursor: pointer;
  flex-shrink: 0;
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  border-radius: calc(8px * var(--create-editor-scale, 1));
}
.storyboard-generate-panel .setting-chevron {
  transition: transform 0.2s ease;
}
.storyboard-generate-panel .setting-chevron.expanded {
  transform: rotate(180deg);
}
.storyboard-generate-panel .setting-body {
  display: flex;
  flex-direction: column;
  gap: var(--storyboard-field-gap, calc(12px * var(--create-editor-scale, 1)));
  min-height: 0;
  scrollbar-width: thin;
  scrollbar-color: var(--ant-color-fill) transparent;
}
.storyboard-generate-panel .setting-body .setting-field {
  display: flex;
  flex-direction: column;
  gap: var(--storyboard-block-gap, calc(6px * var(--create-editor-scale, 1)));
}
.storyboard-generate-panel .setting-body .setting-field .setting-title {
  color: var(--ant-color-text-secondary) !important;
  font-weight: 600;
  font-size: calc(0.85rem * var(--create-editor-scale, 1));
}
`

registerGlobalStyle(
    'components/steps/storyboard-generate-panel/storyboard-generate-panel-storyboard-prompt-in-left-col-styles',
    OwnStyles
)
