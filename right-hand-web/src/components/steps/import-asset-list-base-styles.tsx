import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.import-asset-preview-modal-shell {
  color: var(--ant-color-text);
  height: 698px;
  max-height: calc(100vh - 80px);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  min-width: 0;
  background: var(--ant-color-bg-container);
}
.import-asset-preview-modal-header {
  flex-shrink: 0;
  min-height: 56px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 0 16px;
}
.import-asset-preview-modal-title {
  margin: 0;
  font-size: 1.125rem;
  font-weight: 600;
  color: var(--ant-color-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  flex: 1;
  min-width: 0;
}
.import-asset-preview-modal-close {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  padding: 0;
  border: none;
  border-radius: 4px;
  background: transparent;
  color: var(--ant-color-text-secondary);
  cursor: pointer;
  font-size: 16px;
  flex-shrink: 0;
}
.import-asset-preview-modal-close:hover {
  color: var(--ant-color-primary);
}
.import-asset-preview-modal-content {
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  padding: 0 16px 16px;
}
.import-asset-preview-modal__loading {
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ant-color-text-secondary);
}
.import-asset-preview-modal__body {
  flex: 1 1 auto;
  min-height: 0;
  overflow: auto;
  color: var(--ant-color-text);
  font-size: 14px;
  line-height: 1.6;
}
.import-asset-preview-modal__plain {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
  font-family: inherit;
  color: var(--ant-color-text);
}
.import-asset-preview-modal__img {
  max-width: 100%;
  border-radius: 6px;
  display: block;
}
.import-asset-preview-modal__video,
.import-asset-preview-modal__audio {
  width: 100%;
  max-width: 100%;
  border-radius: 6px;
  display: block;
}
.import-asset-preview-modal__empty {
  color: var(--ant-color-text-secondary);
  text-align: center;
  padding: 2rem 0;
}
.import-asset-preview-modal__rich {
  color: var(--ant-color-text);
}
.import-asset-preview-modal__rich p {
  margin: 0 0 0.75em;
}
.ant-modal-wrap.import-asset-preview-modal-wrap .ant-modal.import-asset-preview-modal .ant-modal-content {
  padding: 0 !important;
  overflow: hidden;
  border-radius: 12px;
  background: var(--ant-color-bg-container);
  box-shadow: var(--ant-box-shadow);
}
.ant-modal-wrap.import-asset-preview-modal-wrap .ant-modal.import-asset-preview-modal .ant-modal-header {
  display: none !important;
}
.ant-modal-wrap.import-asset-preview-modal-wrap .ant-modal.import-asset-preview-modal .ant-modal-body {
  padding: 0 !important;
  background: var(--ant-color-bg-container);
}
`

registerGlobalStyle('components/steps/import-asset-list-base-styles', OwnStyles)
