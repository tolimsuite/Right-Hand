import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.global-setting .my-styles {
  margin-bottom: 16px;
}
.asset-form-modal {
  padding: 8px 0 0;
  display: flex;
  flex-direction: column;
  flex: 1 1 auto;
  min-height: 0;
  max-height: calc(100vh - 160px);
  overflow: hidden;
}
.asset-form-modal__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  column-gap: 12px;
  flex: 1 1 auto;
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
  scrollbar-width: none;
  -ms-overflow-style: none;
}
.asset-form-modal__grid::-webkit-scrollbar {
  display: none;
}
.asset-form-item {
  margin-bottom: 14px;
}
.asset-form-item--half {
  grid-column: span 1;
}
.asset-form-item--full {
  grid-column: 1 / -1;
}
.asset-form-item--upload {
  margin-bottom: 18px;
}
.asset-form-item--upload .ant-form-item-label {
  display: none;
}
.style-cover-upload {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}
.style-cover-upload--header {
  width: 100%;
  align-items: center;
  padding: 14px 16px;
  border-radius: 8px;
  border: 1px dashed var(--ant-color-border);
  background: var(--ant-color-bg-container);
  box-sizing: border-box;
}
.style-cover-upload__box {
  width: 120px;
  height: 120px;
  border: 1px dashed var(--ant-color-border);
  border-radius: 8px;
  background: var(--ant-color-bg-container);
  padding: 0;
  cursor: pointer;
  overflow: hidden;
  flex-shrink: 0;
  transition: border-color 0.2s ease, background 0.2s ease;
}
.style-cover-upload__box:hover:not(:disabled) {
  border-color: var(--ant-color-border);
  background: var(--ant-color-fill-secondary);
}
.style-cover-upload__box:disabled {
  cursor: not-allowed;
  opacity: 0.7;
}
.style-cover-upload__box--filled {
  border-style: solid;
  border-color: var(--ant-color-border);
}
.style-cover-upload__placeholder,
.style-cover-upload__hint {
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
}
.style-cover-upload__icon {
  font-size: 22px;
  color: var(--ant-color-primary);
}
.style-cover-upload .style-cover-upload__preview {
  width: 100%;
  height: 100%;
}
.style-cover-upload .style-cover-upload__img {
  width: 100%;
  height: 100%;
  display: block;
}
.style-cover-upload__meta {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding-top: 4px;
}
.style-cover-upload__tip {
  margin: 0;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  line-height: 18px;
}
.style-cover-upload__remove {
  color: var(--ant-color-primary);
  font-size: 12px;
  cursor: pointer;
}
.style-cover-upload__remove:hover {
  color: var(--ant-color-primary);
}
.asset-form-modal__footer {
  flex-shrink: 0;
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 12px;
  margin-top: 0;
  padding-top: 16px;
  border-top: 1px solid var(--ant-color-border-secondary);
}
.asset-form-modal .ant-form-item-label > label {
  color: var(--ant-color-text);
  font-size: 14px;
  line-height: 20px;
}
.asset-form-modal .ant-input,
.asset-form-modal .ant-input-affix-wrapper,
.asset-form-modal .ant-input-textarea textarea,
.asset-form-modal .ant-select-selector {
  background: var(--ant-color-fill-tertiary) !important;
  border: none !important;
  color: var(--ant-color-text) !important;
  border-radius: 8px !important;
  box-shadow: none !important;
}
.asset-form-modal input.ant-input,
.asset-form-modal .ant-input-affix-wrapper {
  height: 40px;
}
.asset-form-modal .ant-select-selector {
  min-height: 40px !important;
  height: 40px !important;
  display: flex;
  align-items: center;
}
.asset-form-modal .ant-select-selection-item,
.asset-form-modal .ant-select-selection-placeholder {
  line-height: 40px !important;
}
.asset-form-modal .ant-input-textarea textarea {
  min-height: 110px !important;
  height: 110px !important;
  line-height: 22px;
  padding: 10px 12px;
  resize: none;
}
.asset-form-modal .ant-input:focus,
.asset-form-modal .ant-input-focused,
.asset-form-modal .ant-input-affix-wrapper:focus,
.asset-form-modal .ant-input-affix-wrapper-focused,
.asset-form-modal .ant-input-textarea textarea:focus,
.asset-form-modal .ant-select-focused .ant-select-selector {
  border: none !important;
  box-shadow: none !important;
}
.asset-form-modal .ant-input::placeholder,
.asset-form-modal .ant-input-textarea textarea::placeholder,
.asset-form-modal .ant-select-selection-placeholder {
  color: var(--ant-color-text-secondary) !important;
}
.asset-form-modal .ant-select-arrow {
  color: var(--ant-color-text-secondary);
}
.global-setting .featured-styles {
  padding: 8px 0;
  background: transparent;
}
`

registerGlobalStyle('components/steps/global-setting/global-setting-my-styles-styles', OwnStyles)
