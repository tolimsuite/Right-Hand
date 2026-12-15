import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.create-first-step-form {
  display: grid;
  grid-template-columns: 324px 1fr;
  gap: 16px;
  min-height: 0;
}
.create-first-step-form--page {
  flex: 1;
  min-height: 0;
  height: 100%;
  grid-template-columns: minmax(280px, 340px) 1fr;
  align-content: stretch;
}
.create-first-step-form .left-panel,
.create-first-step-form .right-panel {
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-layout);
  border-radius: 10px;
  box-sizing: border-box;
  overflow: hidden;
  min-height: 0;
  display: flex;
  flex-direction: column;
}
.create-first-step-form .left-panel {
  width: 100%;
}
.create-first-step-form--page .left-panel,
.create-first-step-form--page .right-panel {
  border-color: var(--ant-color-border-secondary);
  background: var(--ant-color-bg-layout);
  height: 100%;
}
.create-first-step-form .content_box {
  padding: 10px 14px 12px;
  overflow-y: auto;
  flex: 1;
  min-height: 0;
}
.create-first-step-form .content-config-lock-hint {
  margin: 0 0 12px;
  padding: 9px 10px;
  border: 1px solid color-mix(in srgb, var(--ant-color-warning) 22%, transparent);
  border-radius: 7px;
  background: color-mix(in srgb, var(--ant-color-warning) 7%, transparent);
  color: var(--ant-color-warning);
  font-size: 12px;
  line-height: 1.55;
}
.create-first-step-form .head_box {
  height: 40px;
  width: 100%;
  background: var(--ant-color-fill-tertiary);
  display: flex;
  align-items: center;
  gap: 6px;
  padding-left: 16px;
  border-bottom: 1px solid var(--ant-color-border-secondary);
  flex-shrink: 0;
}
.create-first-step-form .head_box .block-title {
  font-size: 15px;
  margin-bottom: 0;
  line-height: 22px;
  color: var(--ant-color-text);
  font-weight: 600;
}
.create-first-step-form .field-group {
  margin-bottom: 14px;
}
.create-first-step-form .field-group .chip-group {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.create-first-step-form .field-group .chip-group .chip {
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text-secondary) !important;
  border-radius: 6px;
  padding: 0 10px;
  cursor: pointer;
  font-size: 12px;
  line-height: 26px;
  box-sizing: border-box;
  transition: all 0.2s ease;
}
.create-first-step-form .field-group .chip-group .chip.is-disabled {
  opacity: 0.45;
  cursor: not-allowed;
  pointer-events: none;
}
.create-first-step-form .field-group .chip-group .chip-tooltip-wrap {
  display: inline-flex;
}
.create-first-step-form .field-group .chip-group .chip.active,
.create-first-step-form .field-group .chip-group .chip:hover {
  color: var(--ant-color-primary) !important;
  border-color: var(--ant-color-primary);
  background: var(--ant-color-fill-secondary);
}
.create-first-step-form .field-group .name-input-wrap {
  position: relative;
}
.create-first-step-form .field-group .name-input-wrap .name-input {
  width: 100%;
  height: 36px;
  border-radius: 6px;
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-layout);
  color: var(--ant-color-text) !important;
  padding: 0 58px 0 12px;
  font-size: 14px;
  line-height: 20px;
  outline: none;
  transition: border-color 0.2s ease;
}
.create-first-step-form .field-group .name-input-wrap .name-input:focus {
  border-color: var(--ant-color-primary-border);
}
.create-first-step-form .field-group .name-input-wrap .count-text {
  position: absolute;
  right: 10px;
  top: 8px;
  font-size: 12px;
  color: var(--ant-color-text-secondary) !important;
}
.create-first-step-form .field-group .ratio-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
}
.create-first-step-form .field-group .ratio-grid .ratio-item {
  transition: all 0.2s ease;
}
.create-first-step-form .field-group .ratio-grid .ratio-item span {
  color: var(--ant-color-text-secondary) !important;
}
.create-first-step-form .field-group .ratio-grid .ratio-item:hover,
.create-first-step-form .field-group .ratio-grid .ratio-item.active {
  border-color: var(--ant-color-primary);
  background: var(--ant-color-fill-secondary);
}
.create-first-step-form .field-group .ratio-grid .ratio-item:hover span,
.create-first-step-form .field-group .ratio-grid .ratio-item.active span {
  color: var(--ant-color-primary) !important;
}
.create-first-step-form .field-label {
  display: block;
  font-size: 13px;
  margin-bottom: 8px;
  color: var(--ant-color-text);
  font-weight: 500;
}
.create-first-step-form .ratio-item {
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 6px;
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text);
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 5px 6px;
  cursor: pointer;
  min-height: 28px;
  font-size: 12px;
  line-height: 16px;
}
.create-first-step-form .ratio-item.is-disabled {
  opacity: 0.52;
  cursor: not-allowed;
}
.create-first-step-form .ratio-item img {
  width: 16px;
  height: 16px;
}
.create-first-step-form .right-panel .global-setting {
  padding: 0;
  flex: 1 1 0;
  min-height: 0;
  height: 0;
  overflow-y: auto;
  padding-right: 4px;
}
.create-first-step-form .right-panel .setting-sections {
  gap: 12px;
  padding: 8px 12px 12px;
}
.create-first-step-form .right-panel .my-styles .subsection-title.title-one {
  display: none;
}
.create-first-step-form .right-panel .my-styles {
  margin-bottom: 8px;
}
.create-first-step-form .right-panel .section-title {
  font-size: 14px;
  margin-bottom: 10px;
}
.create-first-step-form .right-panel .styles-grid {
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: 8px;
}
.create-first-step-form .right-panel .style-card {
  aspect-ratio: 1;
  width: 100%;
  height: auto;
}
.create-first-step-form .right-panel .style-card.add-style {
  border-style: dashed;
  border-color: var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
}
.create-first-step-form .right-panel .style-card.add-style span {
  color: var(--ant-color-text-secondary) !important;
}
.create-first-step-form .right-panel .style-card.add-style .add-text {
  color: var(--ant-color-text-secondary) !important;
}
.create-first-step-form .right-panel .style-card.add-style .add-icon {
  color: var(--ant-color-text-secondary) !important;
}
.create-first-step-form .right-panel .style-card.add-style .add-icon svg,
.create-first-step-form .right-panel .style-card.add-style .add-icon svg path {
  fill: currentColor !important;
}
.create-first-step-form .dict-placeholder {
  margin: 0 0 8px;
  font-size: 12px;
  color: var(--ant-color-text-secondary);
}
`

registerGlobalStyle('components/steps/create-first-step-form-body-styles', OwnStyles)
