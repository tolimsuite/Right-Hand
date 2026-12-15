import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.setting-select {
  width: 100%;
  height: calc(36px * var(--create-editor-scale, 1));
  border-radius: calc(8px * var(--create-editor-scale, 1));
  border: none;
  background: var(--ant-color-bg-layout);
  color: var(--ant-color-text);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 calc(0.75rem * var(--create-editor-scale, 1));
  cursor: pointer;
  transition: border-color 0.2s, box-shadow 0.2s;
}
.setting-select svg,
.setting-select .anticon {
  flex-shrink: 0;
}
.setting-select:hover {
  border-color: var(--ant-color-primary);
}
.setting-select:disabled,
.setting-select.is-empty {
  cursor: not-allowed;
  opacity: 0.65;
}
.setting-select.active {
  border-color: var(--ant-color-primary);
  box-shadow: 0 0 0 calc(2px * var(--create-editor-scale, 1)) color-mix(in srgb, var(--ant-color-primary) 10%, transparent);
}
.setting-select-panel {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: hidden;
  background: var(--ant-color-bg-layout);
  padding: calc(0.75rem * var(--create-editor-scale, 1)) calc(1rem * var(--create-editor-scale, 1));
  box-sizing: border-box;
}
.setting-select-panel-title {
  font-size: calc(0.9375rem * var(--create-editor-scale, 1));
  font-weight: 600;
  color: var(--ant-color-bg-container);
  margin-bottom: calc(0.75rem * var(--create-editor-scale, 1));
  flex-shrink: 0;
}
.setting-select-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  overflow-y: auto;
  flex: 1;
  min-height: 0;
  align-content: start;
  grid-auto-rows: max-content;
}
.setting-select-option {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: calc(0.25rem * var(--create-editor-scale, 1));
  padding: calc(0.35rem * var(--create-editor-scale, 1)) calc(0.5rem * var(--create-editor-scale, 1));
  align-self: start;
  width: 100%;
  box-sizing: border-box;
  background: var(--ant-color-bg-layout);
  border-radius: var(--ant-border-radius);
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  cursor: pointer;
  transition: border-color 0.2s, box-shadow 0.2s;
}
.setting-select-option:hover {
  border-color: color-mix(in srgb, var(--ant-color-primary) 36%, transparent);
}
.setting-select-option.is-selected {
  border-color: var(--ant-color-primary-border);
  box-shadow: none;
}
.setting-select-option-thumb {
  width: 100%;
  height: calc(92px * var(--create-editor-scale, 1));
  flex-shrink: 0;
  border-radius: var(--ant-border-radius-sm);
  background: var(--ant-color-bg-layout);
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ant-color-text-secondary);
  font-size: calc(1rem * var(--create-editor-scale, 1));
  overflow: hidden;
  position: relative;
}
.setting-select-option-thumb .setting-select-option-thumb__shimmer {
  width: 100%;
  height: 100%;
}
.option-thumb-img {
  width: 100%;
  height: 100%;
  display: block;
  object-fit: cover;
  object-position: center;
}
.option-icon-none {
  font-size: calc(1.25rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text-tertiary);
}
.option-icon-placeholder {
  font-size: calc(1rem * var(--create-editor-scale, 1));
  font-weight: 600;
  color: var(--ant-color-text-tertiary);
}
.setting-select-option-label {
  font-size: calc(0.75rem * var(--create-editor-scale, 1));
  color: var(--ant-color-bg-container);
  text-align: center;
  line-height: 1.2;
}
.setting-select-panel-fixed {
  box-sizing: border-box;
  border-radius: var(--ant-border-radius);
  background: var(--ant-color-bg-container);
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  box-shadow: none;
  overflow: hidden;
}
.setting-select-fade-enter-active,
.setting-select-fade-leave-active {
  transition: opacity 0.15s ease;
}
.setting-select-fade-enter-from,
.setting-select-fade-leave-to {
  opacity: 0;
}
.setting-reference-unavailable {
  display: grid;
  place-content: center;
  justify-items: center;
  gap: 7px;
  width: 100%;
  height: 100%;
  color: var(--ant-color-text-secondary);
  font-size: 10px;
  line-height: 1.4;
}
.setting-reference-unavailable > .anticon {
  font-size: 23px;
  opacity: 0.7;
}
.setting-reference-loading {
  color: var(--ant-color-text-secondary);
  font-size: 10px;
}
.setting-select-option:focus-visible {
  outline: 2px solid color-mix(in srgb, var(--ant-color-primary) 36%, transparent);
  outline-offset: -2px;
}
`

registerGlobalStyle('components/steps/setting-select-field-styles', OwnStyles)
