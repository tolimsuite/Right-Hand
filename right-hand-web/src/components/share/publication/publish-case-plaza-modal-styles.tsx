import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.publish-case-plaza {
  padding-bottom: 4px;
}
.publish-case-plaza__loading {
  padding: 2rem 0;
  text-align: center;
  color: var(--ant-color-text-secondary);
}
.publish-case-plaza__tip {
  margin: 0 0 1.25rem;
  font-size: 0.875rem;
  line-height: 1.5;
  color: var(--ant-color-text-secondary);
}
.publish-case-plaza__field {
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
}
.publish-case-plaza__field + .publish-case-plaza__field {
  margin-top: 1.25rem;
}
.publish-case-plaza__permission-panel {
  display: flex;
  flex-direction: column;
  gap: 0.875rem;
  margin-top: 1.25rem;
  padding: 1rem;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 10px;
  background: var(--ant-color-fill-tertiary);
}
.publish-case-plaza__permission-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1.5rem;
}
.publish-case-plaza__permission-title {
  color: var(--ant-color-text);
  font-size: 0.875rem;
  font-weight: 500;
}
.publish-case-plaza__permission-desc {
  margin-top: 0.25rem;
  color: var(--ant-color-text-secondary);
  font-size: 0.75rem;
  line-height: 1.5;
}
.publish-case-plaza__label {
  font-size: 0.875rem;
  font-weight: 500;
  color: var(--ant-color-text);
}
.publish-case-plaza__required {
  margin-left: 0.15rem;
  color: var(--ant-color-error);
}
.publish-case-plaza__cover {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 0.5rem;
}
.publish-case-plaza__cover-btn,
.publish-case-plaza__cover-preview {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 160px;
  height: 90px;
  padding: 0;
  overflow: hidden;
  border-radius: 8px;
  background: var(--ant-color-fill-tertiary);
}
.publish-case-plaza__cover-btn {
  border: 1px dashed var(--ant-color-border);
  cursor: pointer;
  transition: border-color 0.15s ease, background 0.15s ease;
}
.publish-case-plaza__cover-preview {
  border: 1px solid var(--ant-color-border);
  cursor: zoom-in;
}
.publish-case-plaza__cover-delete {
  position: absolute;
  top: 6px;
  right: 6px;
  z-index: 2;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  padding: 0;
  border: none;
  border-radius: 6px;
  background: var(--ant-color-bg-mask);
  cursor: pointer;
  opacity: 0;
  pointer-events: none;
  transition: opacity 0.15s ease, background 0.15s ease;
}
.publish-case-plaza__cover-preview:hover .publish-case-plaza__cover-delete,
.publish-case-plaza__cover-delete:focus-visible {
  opacity: 1;
  pointer-events: auto;
}
.publish-case-plaza__cover-delete:hover:not(:disabled) {
  background: var(--ant-color-error);
}
.publish-case-plaza__cover-delete:disabled {
  cursor: not-allowed;
  opacity: 0.4;
}
.publish-case-plaza__cover-btn:hover:not(:disabled) {
  border-color: var(--ant-color-primary-border);
  background: var(--ant-color-fill-tertiary);
}
.publish-case-plaza__cover-btn:disabled {
  cursor: not-allowed;
  opacity: 0.7;
}
.publish-case-plaza__cover-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0.35rem;
  font-size: 0.8125rem;
  color: var(--ant-color-text-secondary);
}
.publish-case-plaza__file {
  display: none;
}
.publish-case-plaza__field .ant-input-textarea textarea {
  border: 1px solid var(--ant-color-border) !important;
  border-radius: 8px;
  background: var(--ant-color-fill-tertiary) !important;
  padding: 10px 12px;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}
.publish-case-plaza__field .ant-input-textarea-show-count {
  position: relative;
  display: block;
}
.publish-case-plaza__field .ant-input-textarea-show-count textarea {
  padding-bottom: 28px !important;
}
.publish-case-plaza__field .ant-input-textarea-show-count::after,
.publish-case-plaza__field .ant-input-data-count {
  position: absolute;
  right: 12px;
  bottom: 8px;
  margin: 0;
  line-height: 1.2;
  pointer-events: none;
}
.publish-case-plaza__field .ant-input-textarea:hover textarea {
  border-color: var(--ant-color-primary-border) !important;
}
.publish-case-plaza__field .ant-input-textarea-focused textarea,
.publish-case-plaza__field .ant-input-textarea textarea:focus,
.publish-case-plaza__field .ant-input-textarea textarea:focus-visible {
  border-color: var(--ant-color-primary) !important;
  box-shadow: 0 0 0 2px color-mix(in srgb, var(--ant-color-primary) 20%, transparent) !important;
}
.publish-case-plaza-modal-wrap .ant-modal {
  width: 680px !important;
  max-width: 680px !important;
}
.publish-case-plaza-modal-wrap .ant-modal-content {
  display: flex !important;
  flex-direction: column !important;
  min-height: 480px;
}
.publish-case-plaza-modal-wrap .ant-modal-body {
  flex: 1 1 auto;
  padding-bottom: 20px !important;
}
.publish-case-plaza-modal-wrap .ant-modal-footer {
  display: flex !important;
  flex-direction: row !important;
  flex-wrap: nowrap !important;
  justify-content: flex-end !important;
  align-items: center !important;
  text-align: end !important;
  flex-shrink: 0;
  margin-top: 0 !important;
  padding-top: 16px !important;
}
.publish-case-plaza-modal-wrap .publish-case-plaza__footer {
  display: flex !important;
  flex-direction: row !important;
  flex-wrap: nowrap !important;
  justify-content: flex-end !important;
  align-items: center !important;
  gap: 8px !important;
  width: 100%;
}
.publish-case-plaza-modal-wrap .publish-case-plaza__btn-cancel.ant-btn,
.publish-case-plaza-modal-wrap .publish-case-plaza__btn-ok.ant-btn {
  display: inline-flex !important;
  align-items: center !important;
  justify-content: center !important;
  width: auto !important;
  min-width: 96px !important;
  height: 40px !important;
  padding: 0 16px !important;
  flex: 0 0 auto !important;
  margin: 0 !important;
  font-size: 14px !important;
  font-weight: 500 !important;
  border-radius: 8px !important;
  box-shadow: none !important;
}
.publish-case-plaza-modal-wrap .publish-case-plaza__btn-cancel.ant-btn {
  border: 1px solid var(--ant-color-border-secondary) !important;
  background: var(--ant-color-bg-container) !important;
  color: var(--ant-color-text) !important;
}
.publish-case-plaza-modal-wrap .publish-case-plaza__btn-cancel.ant-btn .text-gradient {
  color: var(--ant-color-text) !important;
  -webkit-text-fill-color: var(--ant-color-text) !important;
  background: none !important;
  -webkit-background-clip: unset !important;
  background-clip: unset !important;
  font-size: inherit !important;
  font-weight: inherit !important;
  line-height: 1 !important;
}
.publish-case-plaza-modal-wrap .publish-case-plaza__btn-cancel.ant-btn:hover:not(:disabled) {
  border-color: var(--ant-color-primary) !important;
  background: var(--ant-color-fill-tertiary) !important;
  color: var(--ant-color-primary) !important;
}
.publish-case-plaza-modal-wrap .publish-case-plaza__btn-cancel.ant-btn:hover:not(:disabled) .text-gradient {
  color: var(--ant-color-primary) !important;
  -webkit-text-fill-color: var(--ant-color-primary) !important;
}
.publish-case-plaza-modal-wrap .publish-case-plaza__btn-ok.ant-btn {
  border: none !important;
  background: var(--ant-color-primary) !important;
  color: var(--ant-color-text-light-solid) !important;
}
.publish-case-plaza-modal-wrap .publish-case-plaza__btn-ok.ant-btn:hover:not(:disabled) {
  background: var(--ant-color-primary-hover) !important;
  color: var(--ant-color-text-light-solid) !important;
}
.publish-case-plaza-modal-wrap .publish-case-plaza__btn-cancel.ant-btn:disabled,
.publish-case-plaza-modal-wrap .publish-case-plaza__btn-ok.ant-btn:disabled {
  opacity: 0.45 !important;
  cursor: not-allowed !important;
}
.publish-case-plaza-modal-wrap .ant-modal-body .ant-input-textarea textarea {
  min-height: 160px;
  max-height: min(280px, 40vh);
  overflow-y: auto !important;
}
`

registerGlobalStyle('components/share/publication/publish-case-plaza-modal-styles', OwnStyles)
