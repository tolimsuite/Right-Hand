import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.nine-grid-generate-panel {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: calc(14px * var(--create-editor-scale, 1));
}
.nine-grid-generate-panel .nine-grid-section {
  display: flex;
  flex-direction: column;
  gap: calc(8px * var(--create-editor-scale, 1));
}
.nine-grid-generate-panel .nine-grid-section__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: calc(8px * var(--create-editor-scale, 1));
}
.nine-grid-generate-panel .nine-grid-section__label {
  display: flex;
  align-items: center;
  gap: calc(8px * var(--create-editor-scale, 1));
  font-size: calc(13px * var(--create-editor-scale, 1));
  font-weight: 600;
  color: var(--ant-color-text);
}
.nine-grid-generate-panel .nine-grid-dot {
  width: calc(6px * var(--create-editor-scale, 1));
  height: calc(6px * var(--create-editor-scale, 1));
  border-radius: 50%;
  background: var(--ant-color-fill-tertiary);
  flex-shrink: 0;
}
.nine-grid-generate-panel .nine-grid-hint {
  margin: 0;
  font-size: calc(12px * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
  line-height: 1.45;
}
.nine-grid-generate-panel .nine-grid-reset-btn {
  border: 0;
  background: transparent;
  color: var(--ant-color-primary);
  font-size: calc(12px * var(--create-editor-scale, 1));
  cursor: pointer;
  padding: calc(2px * var(--create-editor-scale, 1)) calc(6px * var(--create-editor-scale, 1));
  border-radius: calc(6px * var(--create-editor-scale, 1));
  transition: color 0.2s ease, background 0.2s ease;
}
.nine-grid-generate-panel .nine-grid-reset-btn:hover {
  color: var(--ant-color-primary);
  background: var(--ant-color-fill-secondary);
}
.nine-grid-generate-panel .nine-grid-reference {
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  border-radius: calc(12px * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-container);
  overflow: hidden;
  min-height: calc(88px * var(--create-editor-scale, 1));
  display: flex;
  align-items: center;
  justify-content: center;
}
.nine-grid-generate-panel .nine-grid-reference__img {
  width: 100%;
  max-height: calc(120px * var(--create-editor-scale, 1));
  object-fit: contain;
  display: block;
}
.nine-grid-generate-panel .nine-grid-reference__empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: calc(8px * var(--create-editor-scale, 1));
  padding: calc(20px * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
  font-size: calc(12px * var(--create-editor-scale, 1));
}
.nine-grid-generate-panel .nine-grid-reference__empty .anticon {
  font-size: calc(24px * var(--create-editor-scale, 1));
}
.nine-grid-generate-panel .nine-grid-cells {
  display: grid;
  grid-template-columns: 1fr;
  gap: calc(10px * var(--create-editor-scale, 1));
}
.nine-grid-generate-panel .nine-grid-cell {
  display: flex;
  flex-direction: column;
  gap: calc(4px * var(--create-editor-scale, 1));
}
.nine-grid-generate-panel .nine-grid-cell__label {
  font-size: calc(12px * var(--create-editor-scale, 1));
  color: var(--ant-color-primary);
  font-weight: 500;
}
.nine-grid-generate-panel .nine-grid-cell__input textarea,
.nine-grid-generate-panel textarea.nine-grid-cell__input {
  background: var(--ant-color-bg-layout) !important;
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary) !important;
  border-radius: calc(8px * var(--create-editor-scale, 1)) !important;
  color: var(--ant-color-text) !important;
  font-size: calc(12px * var(--create-editor-scale, 1));
  resize: none;
}
.nine-grid-generate-panel .nine-grid-cell__input textarea::placeholder,
.nine-grid-generate-panel textarea.nine-grid-cell__input::placeholder {
  color: var(--ant-color-text-secondary);
}
.nine-grid-generate-panel .nine-grid-cell__input textarea:hover,
.nine-grid-generate-panel .nine-grid-cell__input textarea:focus,
.nine-grid-generate-panel textarea.nine-grid-cell__input:hover,
.nine-grid-generate-panel textarea.nine-grid-cell__input:focus {
  border-color: var(--ant-color-primary-border) !important;
}
.nine-grid-generate-panel .generate-model-config-block {
  margin-top: calc(4px * var(--create-editor-scale, 1));
}
.nine-grid-generate-panel .generate-settings-params .setting-item:nth-child(2),
.nine-grid-generate-panel .generate-settings-params .setting-item:nth-child(3) {
  display: none;
}
`

registerGlobalStyle('components/steps/nine-grid-generate-panel-styles', OwnStyles)
