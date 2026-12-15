import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.prompt-script-file-header {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 1rem;
  align-items: stretch;
  padding: 6px 8px;
  height: 82px;
  background: var(--ant-color-bg-layout);
  border: 1px solid transparent;
  border-radius: var(--ant-border-radius-lg);
}
.prompt-script-file-header--no-actions {
  justify-content: flex-start;
}
.prompt-script-file-header--panel.prompt-script-file-header--no-actions {
  justify-content: flex-start;
}
.prompt-script-file-header--panel .scene-file-info {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  flex: 1;
  min-width: 0;
}
.prompt-script-file-header--panel .scene-file-info--clickable {
  cursor: pointer;
}
.prompt-script-file-header--panel .scene-file-info--clickable:hover .scene-file-name {
  color: var(--ant-color-primary-active);
}
.prompt-script-file-header--panel .file-icon {
  font-size: 1.25rem;
  color: var(--ant-color-primary);
  flex-shrink: 0;
}
.prompt-script-file-header--panel .scene-file-name {
  font-weight: 600;
  color: var(--ant-color-primary-hover);
  font-size: 0.875rem;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.prompt-script-file-header--scene-modal {
  padding: 8px 10px;
  border-radius: 10px;
  justify-content: space-between;
  margin-bottom: 8px;
}
.prompt-script-file-header--scene-modal.prompt-script-file-header--no-actions {
  height: auto;
  min-height: 0;
  padding: 10px 10px;
  gap: 0;
  margin-bottom: 8px;
}
.prompt-script-file-header--scene-modal .scene-file-info {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  flex: 1;
  min-width: 0;
  cursor: pointer;
}
.prompt-script-file-header--scene-modal .scene-file-info--blocked {
  cursor: not-allowed;
  opacity: 0.85;
}
.prompt-script-file-header--scene-modal .file-icon--img {
  width: 14px;
  height: 14px;
  object-fit: contain;
  flex-shrink: 0;
}
.prompt-script-file-header--scene-modal .scene-file-name {
  font-size: 12px;
  color: var(--ant-color-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.prompt-script-file-header .prompt-row-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  flex-shrink: 0;
  width: 100%;
  margin-left: 0;
  margin-top: auto;
  min-height: 28px;
  height: auto;
}
.prompt-script-file-header .generate-prompt-with-quote {
  display: inline-flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  flex: 0 1 auto;
  min-width: 0;
  height: 100%;
}
.prompt-script-file-header .generate-prompt-with-quote .billing-quote-hint {
  flex: 0 0 auto;
  width: max-content;
}
.prompt-script-file-header .generate-prompt-with-quote .generate-prompt-btn {
  flex: 0 0 auto;
}
:where(html:not([data-ui-surface="v10"])) .prompt-script-file-header--panel .prompt-row-actions .generate-prompt-btn:not(.generate-prompt-btn--outline),
:where(html:not([data-ui-surface="v10"])) .prompt-script-file-header--scene-modal .prompt-row-actions .generate-prompt-btn:not(.generate-prompt-btn--outline) {
  background: var(--ant-color-bg-layout) !important;
  border: 1px solid var(--ant-color-border-secondary) !important;
}
.prompt-script-file-header .ref-link-btn {
  color: var(--ant-color-text);
  padding-left: 0;
  font-size: 13px;
}
.prompt-script-file-header .ref-link-btn .anticon {
  font-size: 14px;
}
.prompt-script-file-header .ref-link-label {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: var(--ant-color-text);
  font-size: 13px;
  user-select: none;
  pointer-events: none;
}
.prompt-script-file-header .ref-link-label__icon {
  font-size: 14px;
}
.prompt-script-file-header--scene-modal .ref-link-label {
  font-size: 14px;
}
.prompt-script-file-header .generate-prompt-btn .ant-btn {
  box-shadow: none !important;
}
.prompt-script-file-header .generate-prompt-btn {
  display: inline-flex !important;
  flex-direction: row !important;
  flex-wrap: nowrap !important;
  align-items: center !important;
  justify-content: center;
  white-space: nowrap;
  vertical-align: middle;
}
.prompt-script-file-header .generate-prompt-btn .text-gradient {
  display: inline;
  white-space: nowrap;
  line-height: 1.2;
}
.prompt-script-file-header .generate-prompt-btn .ant-btn-loading-icon {
  display: inline-flex !important;
  align-items: center;
  flex-shrink: 0;
}
.prompt-script-file-header--panel .generate-prompt-btn {
  height: 28px;
  border-radius: 8px;
  padding: 0 10px;
  font-size: 12px;
  font-weight: 600;
}
.prompt-script-file-header .generate-prompt-btn--outline {
  height: 40px;
  border-radius: 999px;
  padding: 0 18px;
  color: var(--ant-color-primary) !important;
  font-size: 13px;
  font-weight: 500;
  background: transparent !important;
  border: 1px solid var(--ant-color-border-secondary) !important;
  box-shadow: none !important;
}
.prompt-script-file-header .generate-prompt-btn--outline:hover,
.prompt-script-file-header .generate-prompt-btn--outline:active {
  background: var(--ant-color-bg-layout) !important;
  border-color: var(--ant-color-primary-border) !important;
  color: var(--ant-color-primary) !important;
  box-shadow: none !important;
}
.prompt-script-file-header--modal-dark .ref-link-btn {
  height: 40px;
  border-radius: 999px !important;
  padding: 0 16px !important;
  color: var(--ant-color-text) !important;
  background: var(--ant-color-fill-tertiary) !important;
  border: 1px solid var(--ant-color-border-secondary) !important;
}
.prompt-script-file-header--modal-dark .ref-link-btn:hover {
  color: var(--ant-color-text) !important;
  background: var(--ant-color-fill-secondary) !important;
  border-color: var(--ant-color-primary-border) !important;
}
.prompt-script-file-header--scene-modal .prompt-row-actions .ant-btn {
  height: 28px;
  border-radius: 8px;
  padding: 0 10px;
  font-size: 12px;
  font-weight: 600;
  box-shadow: none !important;
}
`

registerGlobalStyle('components/steps/prompt-script-file-header-styles', OwnStyles)
