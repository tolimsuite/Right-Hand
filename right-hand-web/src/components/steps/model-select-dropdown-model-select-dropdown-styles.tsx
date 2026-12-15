import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.model-select-dropdown {
  position: relative;
  width: 100%;
}
.model-select-dropdown .selected-model {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: calc(0.75rem * var(--create-editor-scale, 1)) calc(1rem * var(--create-editor-scale, 1));
  background: var(--ant-color-fill-tertiary);
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  border-radius: var(--ant-border-radius);
  cursor: pointer;
  transition: all 0.2s ease;
  height: calc(40px * var(--create-editor-scale, 1));
  box-sizing: border-box;
}
.model-select-dropdown .selected-model:hover {
  border-color: var(--ant-color-primary-border);
  box-shadow: none;
}
.model-select-dropdown .selected-model.expanded {
  border-color: var(--ant-color-primary);
  background: var(--ant-color-bg-container);
}
.model-select-dropdown .selected-model.expanded.is-open-down {
  border-bottom-left-radius: 0;
  border-bottom-right-radius: 0;
}
.model-select-dropdown .selected-model.expanded.is-open-up {
  border-top-left-radius: 0;
  border-top-right-radius: 0;
}
.model-select-dropdown .model-preview {
  display: flex;
  align-items: center;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  flex: 1;
  min-width: 0;
}
.model-select-dropdown .model-icon-wrapper,
.model-select-dropdown-portal .model-icon-wrapper {
  flex-shrink: 0;
}
.model-select-dropdown .model-icon,
.model-select-dropdown-portal .model-icon {
  width: calc(24px * var(--create-editor-scale, 1));
  height: calc(24px * var(--create-editor-scale, 1));
  border-radius: calc(8px * var(--create-editor-scale, 1));
  object-fit: cover;
  background: var(--ant-color-bg-layout);
}
.model-select-dropdown .model-icon.placeholder,
.model-select-dropdown-portal .model-icon.placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ant-color-text);
  font-weight: 600;
  font-size: calc(1rem * var(--create-editor-scale, 1));
}
.model-select-dropdown .model-info {
  flex: 1;
  min-width: 0;
}
.model-select-dropdown .model-name-row {
  display: flex;
  align-items: center;
  gap: calc(8px * var(--create-editor-scale, 1));
  min-width: 0;
}
.model-select-dropdown .model-name-row .model-free-badge,
.model-select-dropdown-portal .model-free-badge {
  flex-shrink: 0;
}
.model-select-dropdown .model-name {
  flex: 1;
  min-width: 0;
  font-size: calc(0.875rem * var(--create-editor-scale, 1));
  font-weight: 500;
  color: var(--ant-color-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.model-select-dropdown .model-name.is-placeholder {
  color: var(--ant-color-text-secondary);
  font-weight: 400;
}
.model-select-dropdown .expand-icon {
  font-size: calc(0.75rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
  flex-shrink: 0;
  margin-left: calc(0.5rem * var(--create-editor-scale, 1));
}
.options-list.model-select-dropdown-portal {
  box-sizing: border-box;
  background: var(--ant-color-bg-container);
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  overflow-y: auto;
  box-shadow: none;
  padding: calc(6px * var(--create-editor-scale, 1)) 0;
  scrollbar-width: thin;
  scrollbar-color: var(--ant-color-fill) transparent;
}
.options-list.model-select-dropdown-portal::-webkit-scrollbar {
  width: calc(6px * var(--create-editor-scale, 1));
}
.options-list.model-select-dropdown-portal::-webkit-scrollbar-thumb {
  background: var(--ant-color-fill-tertiary);
  border-radius: calc(6px * var(--create-editor-scale, 1));
}
.options-list.model-select-dropdown-portal.is-open-down {
  border-top: none;
  border-radius: 0 0 var(--ant-border-radius) var(--ant-border-radius);
}
.options-list.model-select-dropdown-portal.is-open-up {
  border-bottom: none;
  border-radius: var(--ant-border-radius) var(--ant-border-radius) 0 0;
}
.model-select-dropdown-portal .option-item {
  display: flex;
  align-items: flex-start;
  gap: calc(12px * var(--create-editor-scale, 1));
  padding: calc(14px * var(--create-editor-scale, 1)) calc(14px * var(--create-editor-scale, 1)) calc(16px * var(--create-editor-scale, 1));
  margin: 0 calc(8px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1));
  border-radius: calc(10px * var(--create-editor-scale, 1));
  cursor: pointer;
  transition: background 0.15s ease;
  border: calc(1px * var(--create-editor-scale, 1)) solid transparent;
}
.model-select-dropdown-portal .option-item:last-child {
  margin-bottom: calc(6px * var(--create-editor-scale, 1));
}
.model-select-dropdown-portal .option-item:hover {
  background: var(--ant-color-fill-secondary);
  border-color: var(--ant-color-primary-border);
  box-shadow: none;
}
.model-select-dropdown-portal .option-item.selected {
  background: var(--ant-color-fill-tertiary);
  border-color: var(--ant-color-primary-border);
}
.model-select-dropdown-portal .option-left {
  flex-shrink: 0;
  padding-top: calc(2px * var(--create-editor-scale, 1));
}
.model-select-dropdown-portal .model-icon {
  width: calc(26px * var(--create-editor-scale, 1));
  height: calc(26px * var(--create-editor-scale, 1));
  font-size: calc(0.8125rem * var(--create-editor-scale, 1));
}
.model-select-dropdown-portal .option-right {
  flex: 1;
  min-width: calc(180px * var(--create-editor-scale, 1));
}
.model-select-dropdown-portal .option-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: calc(10px * var(--create-editor-scale, 1));
  margin-bottom: 0;
}
.model-select-dropdown-portal .option-name-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: calc(6px * var(--create-editor-scale, 1)) calc(10px * var(--create-editor-scale, 1));
  flex: 1;
  min-width: 0;
}
.model-select-dropdown-portal .option-name {
  font-size: calc(0.875rem * var(--create-editor-scale, 1));
  font-weight: 600;
  color: var(--ant-color-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 100%;
}
.model-select-dropdown-portal .option-tag {
  font-size: calc(0.75rem * var(--create-editor-scale, 1));
  padding: calc(0.125rem * var(--create-editor-scale, 1)) calc(0.5rem * var(--create-editor-scale, 1));
  border-radius: var(--ant-border-radius-sm);
  font-weight: 500;
  white-space: nowrap;
}
`

registerGlobalStyle('components/steps/model-select-dropdown-model-select-dropdown-styles', OwnStyles)
