import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.batch-generate-asset-wrap .bgam-card-meta {
  padding: 8px;
  background: var(--ant-color-bg-layout);
}
.batch-generate-asset-wrap .bgam-card-name {
  font-size: 16px;
  color: var(--ant-color-text);
  line-height: 22px;
  margin-bottom: 4px;
}
.batch-generate-asset-wrap .bgam-footer {
  flex-shrink: 0;
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  padding-top: 16px;
}
.batch-generate-asset-wrap .bgam-config {
  display: grid;
  grid-template-columns: repeat(3, minmax(180px, 1fr));
  gap: 10px;
  min-width: 0;
}
.batch-generate-asset-wrap .bgam-field {
  min-width: 0;
}
.batch-generate-asset-wrap .bgam-label {
  display: block;
  margin-bottom: 6px;
  font-size: 12px;
  color: var(--ant-color-text-secondary);
}
.batch-generate-asset-wrap .bgam-select {
  width: 100%;
}
.batch-generate-asset-wrap .bgam-select .ant-select-selector {
  height: 36px !important;
  border-radius: 4px !important;
  background: var(--ant-color-bg-layout) !important;
  border: 1px solid var(--ant-color-border-secondary) !important;
  box-shadow: none !important;
}
.batch-generate-asset-wrap .bgam-select .ant-select-selection-item,
.batch-generate-asset-wrap .bgam-select.ant-select-open .ant-select-selection-item {
  line-height: 34px !important;
  color: var(--ant-color-text) !important;
}
.batch-generate-asset-wrap .bgam-select .ant-select-selection-placeholder {
  line-height: 34px !important;
  color: var(--ant-color-text-secondary) !important;
}
.batch-generate-asset-wrap .bgam-select .ant-select-arrow {
  color: var(--ant-color-text-secondary) !important;
}
.batch-generate-asset-wrap .bgam-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-left: auto;
}
.batch-generate-asset-wrap .bgam-btn-cancel {
  width: 96px;
  height: 40px;
  border-radius: 6px !important;
  border: 1px solid var(--ant-color-border-secondary) !important;
  background: var(--ant-color-bg-layout) !important;
  color: var(--ant-color-text) !important;
}
.batch-generate-asset-wrap .bgam-btn-ok {
  width: 120px;
  height: 40px;
  border-radius: 6px !important;
  border: none !important;
  background: var(--ant-color-bg-container) !important;
}
.batch-generate-asset-wrap .bgam-btn-ok--danger {
  background: var(--ant-color-bg-container) !important;
}
.bgam-select-popup.ant-select-dropdown {
  background: var(--ant-color-bg-container) !important;
  border: 1px solid var(--ant-color-border-secondary) !important;
}
.bgam-select-popup .ant-select-item {
  color: var(--ant-color-text) !important;
}
.bgam-select-popup .ant-select-item-option-selected:not(.ant-select-item-option-disabled) {
  background: var(--ant-color-fill-tertiary) !important;
  color: var(--ant-color-primary) !important;
}
.bgam-select-popup .ant-select-item-option-active:not(.ant-select-item-option-disabled) {
  background: var(--ant-color-fill-tertiary) !important;
}
`

registerGlobalStyle('components/steps/batch-generate-asset-modal-bgam-card-meta-styles', OwnStyles)
