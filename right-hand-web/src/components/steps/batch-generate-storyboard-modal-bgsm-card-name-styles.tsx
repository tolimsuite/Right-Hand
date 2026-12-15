import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.bgsm-card-name {
  font-size: 14px;
  color: var(--ant-color-text);
  line-height: 20px;
}
.bgsm-footer {
  flex-shrink: 0;
  border-top: 1px solid var(--ant-color-border-secondary);
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  padding: 16px 0 0;
  flex-wrap: nowrap;
}
.bgsm-footer .bgsm-actions {
  flex-shrink: 0;
}
.bgsm-footer-left {
  display: grid;
  grid-template-columns: repeat(2, minmax(180px, 1fr));
  gap: 10px;
  min-width: 0;
}
.bgsm-footer-left--video {
  display: flex;
  flex-wrap: nowrap;
  align-items: flex-end;
  gap: 10px;
  min-width: 0;
  flex: 1 1 auto;
}
.bgsm-field--video-model {
  width: 200px;
  flex: 0 0 200px;
}
.bgsm-field--video-param {
  width: 120px;
  flex: 0 0 120px;
}
.bgsm-video-model-placeholder {
  height: 40px;
  display: flex;
  align-items: center;
  padding: 0 11px;
  border-radius: 8px;
  background: var(--ant-color-bg-layout);
  border: 1px solid var(--ant-color-border-secondary);
  color: var(--ant-color-text-secondary);
  font-size: 14px;
}
.bgsm-video-model-select {
  width: 100%;
}
.bgsm-video-model-select .selected-model.expanded.is-open-down {
  border-bottom-left-radius: 0 !important;
  border-bottom-right-radius: 0 !important;
}
.bgsm-video-model-select .selected-model.expanded.is-open-up {
  border-top-left-radius: 0 !important;
  border-top-right-radius: 0 !important;
}
.bgsm-video-model-select .model-icon-wrapper {
  display: none;
}
.bgsm-video-model-select .model-preview {
  gap: 0;
}
.bgsm-video-model-select .model-name {
  font-size: 14px;
  line-height: 34px;
  color: var(--ant-color-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.bgsm-video-model-select .expand-icon {
  font-size: 12px;
  color: var(--ant-color-text-secondary);
}
.bgsm-field {
  min-width: 0;
}
.bgsm-label {
  display: block;
  margin-bottom: 6px;
  font-size: 12px;
  color: var(--ant-color-text-secondary);
}
.bgsm-select {
  width: 100%;
}
html.app-shell-create .batch-generate-storyboard-wrap .bgsm-select.ant-select {
  --ant-select-selector-bg: var(--ant-color-bg-layout);
  --ant-color-border: var(--ant-color-border-secondary);
}
html.app-shell-create .batch-generate-storyboard-wrap .bgsm-select.ant-select .ant-select-selector,
.bgsm-select .ant-select-selector {
  height: 40px !important;
  border-radius: 8px !important;
  background: var(--ant-color-bg-layout) !important;
  background-color: var(--ant-color-bg-layout) !important;
  border: 1px solid var(--ant-color-border-secondary) !important;
  border-color: var(--ant-color-border-secondary) !important;
  box-shadow: none !important;
  display: flex !important;
  flex-wrap: nowrap !important;
  align-items: center !important;
}
.bgsm-select .ant-select-selection-wrap {
  flex: 1 1 auto !important;
  min-width: 0 !important;
  overflow: hidden !important;
}
.bgsm-select .ant-select-selection-item,
.bgsm-select.ant-select-open .ant-select-selection-item {
  line-height: 38px !important;
  color: var(--ant-color-text) !important;
  overflow: hidden !important;
  text-overflow: ellipsis !important;
  white-space: nowrap !important;
}
.bgsm-select .ant-select-selection-placeholder {
  line-height: 38px !important;
  color: var(--ant-color-text-secondary) !important;
}
.bgsm-select .ant-select-arrow {
  color: var(--ant-color-text-secondary) !important;
  flex-shrink: 0 !important;
}
html.app-shell-create .batch-generate-storyboard-wrap .bgsm-select.ant-select:not(.ant-select-disabled):hover .ant-select-selector,
html.app-shell-create .batch-generate-storyboard-wrap .bgsm-select.ant-select-focused .ant-select-selector,
html.app-shell-create .batch-generate-storyboard-wrap .bgsm-select.ant-select-open .ant-select-selector,
.bgsm-select:hover .ant-select-selector,
.bgsm-select.ant-select-focused .ant-select-selector,
.bgsm-select.ant-select-open .ant-select-selector {
  border-color: var(--ant-color-primary-border) !important;
  background: var(--ant-color-bg-layout) !important;
  background-color: var(--ant-color-bg-layout) !important;
  box-shadow: none !important;
}
html.app-shell-create .batch-generate-storyboard-wrap .bgsm-field--video-model .model-select-dropdown .selected-model,
.batch-generate-storyboard-wrap .bgsm-field--video-model .model-select-dropdown .selected-model,
.bgsm-video-model-select .selected-model {
  height: 40px !important;
  min-height: 40px;
  padding: 0 11px !important;
  border-radius: 8px !important;
  background: var(--ant-color-bg-layout) !important;
  border: 1px solid var(--ant-color-primary-border) !important;
  box-shadow: none !important;
}
html.app-shell-create .batch-generate-storyboard-wrap .bgsm-field--video-model .model-select-dropdown .selected-model:hover,
.batch-generate-storyboard-wrap .bgsm-field--video-model .model-select-dropdown .selected-model:hover,
.bgsm-video-model-select .selected-model:hover {
  border-color: var(--ant-color-primary-border) !important;
  background: var(--ant-color-bg-layout) !important;
}
html.app-shell-create .batch-generate-storyboard-wrap .bgsm-field--video-model .model-select-dropdown .selected-model.expanded,
.batch-generate-storyboard-wrap .bgsm-field--video-model .model-select-dropdown .selected-model.expanded,
.bgsm-video-model-select .selected-model.expanded {
  background: var(--ant-color-bg-layout) !important;
  border-color: var(--ant-color-primary-border) !important;
}
.bgsm-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-left: auto;
}
.bgsm-btn-cancel {
  width: 96px;
  height: 40px;
  border-radius: 6px !important;
  border: 1px solid var(--ant-color-border-secondary) !important;
  background: var(--ant-color-bg-layout) !important;
  color: var(--ant-color-text) !important;
}
.bgsm-btn-ok {
  min-width: 120px;
  height: 40px;
  border-radius: 6px !important;
  border: none !important;
  background: var(--ant-color-bg-container) !important;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
}
.bgsm-btn-ok--danger {
  background: var(--ant-color-bg-container) !important;
}
.bgsm-btn-ok img {
  width: 16px;
  height: 16px;
}
.bgsm-select-popup.ant-select-dropdown {
  background: var(--ant-color-bg-container) !important;
  border: 1px solid var(--ant-color-border-secondary) !important;
}
.bgsm-select-popup .ant-select-item {
  color: var(--ant-color-text) !important;
}
.bgsm-select-popup .ant-select-item-option-selected:not(.ant-select-item-option-disabled) {
  background: var(--ant-color-fill-tertiary) !important;
  color: var(--ant-color-primary) !important;
}
.bgsm-select-popup .ant-select-item-option-active:not(.ant-select-item-option-disabled) {
  background: var(--ant-color-fill-tertiary) !important;
}
`

registerGlobalStyle('components/steps/batch-generate-storyboard-modal-bgsm-card-name-styles', OwnStyles)
