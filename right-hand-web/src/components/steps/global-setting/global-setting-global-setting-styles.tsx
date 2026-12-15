import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.global-setting {
  padding: 1.5rem;
}
.global-setting .content-header {
  margin-bottom: 2rem;
}
.global-setting .dict-placeholder {
  margin: 0.5rem 0 0;
  color: var(--ant-color-text-secondary);
  font-size: 0.9375rem;
}
.global-setting .step-description-text {
  color: var(--ant-color-text-secondary);
  font-size: 1rem;
  line-height: 1.6;
  margin: 0;
  font-weight: 500;
}
.global-setting .setting-sections {
  display: flex;
  flex-direction: column;
  gap: 2.5rem;
  padding: 8px 12px 58px;
}
.global-setting .setting-section {
  display: flex;
  flex-direction: column;
}
.global-setting .section-title {
  font-size: 1.125rem;
  font-weight: 600;
  color: var(--ant-color-text);
  margin: 0;
  display: flex;
  align-items: center;
  gap: 0.5rem;
}
.global-setting .info-icon {
  font-size: 1rem;
  color: var(--ant-color-primary);
  cursor: help;
}
.global-setting .option-group {
  display: flex;
  flex-wrap: wrap;
  gap: 1rem;
}
.global-setting .option-card {
  padding: 0.875rem 1.5rem;
  border: 2px solid var(--ant-color-border);
  border-radius: var(--ant-border-radius-lg);
  background: var(--ant-color-bg-container);
  cursor: pointer;
  transition: all 0.2s ease;
  display: flex;
  align-items: center;
  gap: 0.75rem;
  min-width: 140px;
  justify-content: center;
}
.global-setting .option-card:hover {
  border-color: var(--ant-color-border);
  background: var(--ant-color-fill-secondary);
}
.global-setting .option-card.active {
  border-color: var(--ant-color-border);
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-primary);
  font-weight: 600;
}
.global-setting .option-checkbox {
  width: 20px;
  height: 20px;
  border: 2px solid var(--ant-color-border);
  border-radius: 4px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.global-setting .option-card.active .option-checkbox {
  border-color: var(--ant-color-border);
  background: var(--ant-color-primary-bg);
}
.global-setting .check-icon {
  color: var(--ant-color-text);
  font-size: 0.875rem;
}
.global-setting .option-label {
  font-size: 0.9375rem;
  color: var(--ant-color-text);
  font-weight: 500;
}
.global-setting .option-card.active .option-label {
  color: var(--ant-color-primary);
}
.global-setting .content_box {
  padding: 8px 16px;
}
.global-setting .subsection-title {
  font-size: 14px;
  color: var(--ant-color-text);
  margin-bottom: 0;
}
.global-setting .title-one {
  margin-bottom: 8px;
}
.global-setting .head_box {
  padding-left: 16px;
  height: 40px;
  width: 100%;
  background: var(--ant-color-bg-container);
  display: flex;
  align-items: center;
  gap: 6px;
}
.global-setting .subsection-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8px;
}
.global-setting .style-more-button {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-height: 30px;
  padding: 4px 2px 4px 10px;
  border: 0;
  background: transparent;
  color: var(--ant-color-primary);
  cursor: pointer;
  font-size: 13px;
  font-weight: 500;
  transition: color 0.2s ease;
}
.global-setting .style-more-button:hover,
.global-setting .style-more-button:focus-visible {
  color: var(--ant-color-primary);
  outline: none;
}
.global-setting .style-more-button__arrow {
  font-size: 10px;
  transition: transform 0.2s ease;
}
.global-setting .style-more-button[aria-expanded='true'] .style-more-button__arrow {
  transform: translateX(2px);
}
.global-setting-style-modal-wrap .ant-modal {
  max-width: calc(100vw - 32px);
  padding-bottom: 0;
  height: 698px !important;
  max-height: 698px !important;
}
.global-setting-style-modal.ant-modal,
.global-setting-style-modal-wrap .ant-modal.global-setting-style-modal {
  height: 698px !important;
  max-height: 698px !important;
}
.global-setting-style-modal .ant-modal-content,
.global-setting-style-modal .ant-modal-container,
.global-setting-style-modal-wrap .ant-modal-content,
.global-setting-style-modal-wrap .ant-modal-container,
html.app-shell-create .global-setting-style-modal-wrap .ant-modal-content,
html.app-shell-create .global-setting-style-modal-wrap .ant-modal-container,
html.app-shell-create .ant-modal.global-setting-style-modal .ant-modal-content,
html.app-shell-create .ant-modal.global-setting-style-modal .ant-modal-container {
  display: flex;
  flex-direction: column;
  height: 100% !important;
  max-height: 100% !important;
  padding: 0;
  overflow: hidden;
  border: none !important;
  border-radius: 12px;
  background: var(--ant-color-bg-container);
  box-shadow: var(--ant-box-shadow);
  box-sizing: border-box;
}
.global-setting-style-modal .ant-modal-header,
.global-setting-style-modal-wrap .ant-modal-header,
html.app-shell-create .ant-modal-wrap.global-setting-style-modal-wrap .ant-modal .ant-modal-header,
html.app-shell-create .ant-modal.global-setting-style-modal .ant-modal-header,
html.layout-home-new .ant-modal-wrap.global-setting-style-modal-wrap .ant-modal .ant-modal-header,
html.layout-home-new .ant-modal.global-setting-style-modal .ant-modal-header {
  flex: 0 0 auto;
  margin: 0 !important;
  padding: 20px 24px 0 !important;
  border-bottom: 0 !important;
  background: var(--ant-color-bg-container);
}
.global-setting-style-modal .ant-modal-title,
.global-setting-style-modal-wrap .ant-modal-title,
html.app-shell-create .global-setting-style-modal-wrap .ant-modal-title,
html.layout-home-new .global-setting-style-modal-wrap .ant-modal-title {
  color: var(--ant-color-text);
  font-size: 16px;
  font-weight: 600;
  line-height: 24px;
}
.global-setting-style-modal .ant-modal-close,
.global-setting-style-modal-wrap .ant-modal-close,
html.app-shell-create .ant-modal-wrap.global-setting-style-modal-wrap .ant-modal-close,
html.layout-home-new .ant-modal-wrap.global-setting-style-modal-wrap .ant-modal-close {
  top: 18px !important;
  inset-inline-end: 20px !important;
  color: var(--ant-color-text);
}
.global-setting-style-modal .ant-modal-close:hover,
.global-setting-style-modal-wrap .ant-modal-close:hover {
  color: var(--ant-color-primary);
  background: var(--ant-color-fill-secondary);
}
.global-setting-style-modal .ant-modal-body,
.global-setting-style-modal-wrap .ant-modal-body {
  display: flex;
  flex: 1 1 auto;
  flex-direction: column;
  min-height: 0;
  padding: 0 !important;
  overflow: hidden;
}
.global-setting-style-modal .style-browser-shell,
.global-setting-style-modal-wrap .style-browser-shell {
  display: flex;
  flex: 1 1 auto;
  flex-direction: column;
  min-height: 0;
  height: 100%;
  overflow: hidden;
  box-sizing: border-box;
}
.global-setting-style-modal .style-browser-popover__header {
  flex: 0 0 auto;
  min-width: 0;
  padding: 12px 24px 8px;
  border-bottom: 0;
  background: var(--ant-color-bg-container);
  container-type: inline-size;
}
.global-setting-style-modal .style-browser-popover__body {
  flex: 1 1 auto;
  min-height: 0;
  overflow-x: hidden;
  overflow-y: auto;
  padding: 4px 24px 20px;
  scrollbar-width: thin;
  scrollbar-color: var(--ant-color-fill-secondary) transparent;
}
.global-setting-style-modal .style-browser-popover__body::-webkit-scrollbar {
  width: 6px;
}
.global-setting-style-modal .style-browser-popover__body::-webkit-scrollbar-thumb {
  border-radius: 999px;
  background: var(--ant-color-fill-secondary);
}
.global-setting.global-setting-style-modal .styles-grid {
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 128px), 1fr));
  gap: 10px;
}
.global-setting-style-modal .infinite-scroll-load-footer {
  padding-bottom: 0;
}
.global-setting .style-category-filter {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  gap: 3px;
  width: 100%;
  min-width: 0;
  margin: 0;
  padding: 4px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 11px;
  background: var(--ant-color-fill-tertiary);
  overflow-x: auto;
  overflow-y: hidden;
  scrollbar-width: thin;
}
.global-setting .style-category-filter__item {
  display: inline-flex;
  flex: 1 0 auto;
  align-items: center;
  justify-content: center;
  min-width: 58px;
  min-height: 32px;
  padding: 6px 12px;
  border: 0;
  border-radius: 7px;
  background: transparent;
  color: var(--ant-color-text-secondary);
  cursor: pointer;
  font-size: 13px;
  font-weight: 500;
  line-height: 1.2;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  box-shadow: none;
  transition: color 0.2s ease, border-color 0.2s ease, background 0.2s ease, box-shadow 0.2s ease;
}
.global-setting .style-category-filter__item:hover,
.global-setting .style-category-filter__item:focus-visible {
  color: var(--ant-color-text);
  background: var(--ant-color-fill-secondary);
}
.global-setting .style-category-filter__item:focus-visible {
  outline: 2px solid var(--ant-color-primary);
  outline-offset: -2px;
}
.global-setting .style-category-filter__item.is-active {
  background: var(--ant-color-primary-bg);
  color: var(--ant-color-text);
  box-shadow: inset 0 0 0 1px var(--ant-color-border-secondary);
}
.global-setting .style-category-filter__item:disabled {
  cursor: wait;
  opacity: 0.5;
}
.global-setting .style-category-filter__hint {
  min-height: 32px;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  line-height: 32px;
}
.global-setting .styles-grid {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 10px;
}
.global-setting .style-lock-hint {
  margin: 0 0 14px;
  padding: 10px 12px;
  border: 1px solid color-mix(in srgb, var(--ant-color-warning) 38%, transparent);
  border-radius: 6px;
  color: var(--ant-color-warning);
  background: color-mix(in srgb, var(--ant-color-warning) 8%, transparent);
  font-size: 0.875rem;
  line-height: 1.5;
}
.global-setting .style-card {
  aspect-ratio: 1;
  border-radius: 8px;
  overflow: hidden;
  position: relative;
  cursor: pointer;
  transition: border-color 0.38s cubic-bezier(0.4, 0, 0.2, 1), box-shadow 0.38s cubic-bezier(0.4, 0, 0.2, 1), transform 0.38s cubic-bezier(0.4, 0, 0.2, 1);
  border: 2px solid var(--ant-color-border);
  background: var(--ant-color-bg-container);
  isolation: isolate;
  will-change: transform, box-shadow;
}
.global-setting .style-card:hover:not(.active) {
  box-shadow: none;
  border-color: var(--ant-color-border);
  transform: translateY(-2px);
}
.global-setting .style-card.is-style-locked {
  cursor: not-allowed;
  opacity: 0.48;
  filter: grayscale(0.28);
}
.global-setting .style-card.is-style-locked:hover {
  border-color: var(--ant-color-border);
  box-shadow: none;
  transform: none;
}
.global-setting .style-card.active {
  border-color: var(--ant-color-border);
  transform: translateY(-2px) scale(1.02);
  box-shadow: none;
}
.global-setting .selected-style-shortcut {
  outline: none;
}
.global-setting .selected-style-shortcut:focus-visible {
  box-shadow: none;
}
`

registerGlobalStyle('components/steps/global-setting/global-setting-global-setting-styles', OwnStyles)
