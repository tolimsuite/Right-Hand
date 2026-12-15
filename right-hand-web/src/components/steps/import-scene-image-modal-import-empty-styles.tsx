import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.import-scene-image-modal-wrap .import-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  flex: 1 1 auto;
  min-height: 160px;
  color: var(--ant-color-text-secondary);
}
.import-scene-image-modal-wrap .import-empty__icon {
  font-size: 3rem;
  margin-bottom: 0.75rem;
  opacity: 0.65;
}
.import-scene-image-modal-wrap .import-empty__text {
  margin: 0;
  font-size: 0.9375rem;
}
.import-scene-image-modal-wrap .import-footer {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
  flex-shrink: 0;
  background: var(--ant-color-bg-container);
}
.import-scene-image-modal-wrap .import-footer__left {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
}
.import-scene-image-modal-wrap .import-footer__right {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  margin-left: auto;
}
.import-scene-image-modal-wrap .import-btn-dashed {
  border-radius: 8px !important;
  border: 1px dashed var(--ant-color-border-secondary) !important;
  background: var(--ant-color-bg-layout) !important;
  color: var(--ant-color-text) !important;
  height: 28px;
  padding: 0 10px !important;
  font-size: 14px !important;
}
.import-scene-image-modal-wrap .import-btn-dashed:hover {
  border-color: var(--ant-color-primary-border) !important;
  color: var(--ant-color-primary) !important;
}
.import-scene-image-modal-wrap .import-btn-cancel {
  min-width: 96px;
  border-radius: 10px !important;
  border: 1px solid var(--ant-color-border-secondary) !important;
  background: var(--ant-color-bg-layout) !important;
  color: var(--ant-color-text) !important;
}
.import-scene-image-modal-wrap .import-btn-cancel:hover {
  border-color: var(--ant-color-primary-border) !important;
  color: var(--ant-color-primary) !important;
}
.import-scene-image-modal-wrap .import-btn-ok {
  min-width: 100px;
  border-radius: 10px !important;
  border: none !important;
  font-weight: 600;
  background: var(--ant-color-bg-container) !important;
  color: var(--ant-color-text) !important;
  box-shadow: none !important;
}
.import-scene-image-modal-wrap .import-btn-ok:hover:not(:disabled) {
  background: var(--ant-color-bg-container) !important;
  color: var(--ant-color-text) !important;
}
.ant-modal-wrap.import-scene-image-modal-wrap .ant-modal.import-scene-image-modal .ant-modal-content {
  padding: 0 !important;
  overflow: hidden;
  border-radius: 12px;
  background: var(--ant-color-bg-container);
  box-shadow: var(--ant-box-shadow);
}
.ant-modal-wrap.import-scene-image-modal-wrap .ant-modal.import-scene-image-modal .ant-modal-header {
  display: none !important;
}
.ant-modal-wrap.import-scene-image-modal-wrap .ant-modal.import-scene-image-modal .ant-modal-body {
  padding: 0 !important;
  background: var(--ant-color-bg-container);
}
`

registerGlobalStyle('components/steps/import-scene-image-modal-import-empty-styles', OwnStyles)
