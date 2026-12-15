import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.import-script-modal-wrap .main-content {
  flex: 1 1 auto;
  min-width: 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  background: var(--ant-color-bg-container);
}
.import-script-modal-wrap .main-content .breadcrumb {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  padding: 0.75rem 1rem;
  font-size: 13px;
  color: var(--ant-color-text-secondary);
}
.import-script-modal-wrap .main-content .breadcrumb .breadcrumb-item.breadcrumb-muted {
  color: var(--ant-color-text-secondary) !important;
}
.import-script-modal-wrap .breadcrumb-item {
  cursor: pointer;
  transition: color 0.2s ease;
}
.import-script-modal-wrap .breadcrumb-item:hover {
  color: var(--ant-color-primary);
}
.import-script-modal-wrap .breadcrumb-item.breadcrumb-current {
  color: var(--ant-color-text) !important;
  font-weight: 500;
  cursor: default;
}
.import-script-modal-wrap .breadcrumb-item.breadcrumb-current:hover {
  color: var(--ant-color-text) !important;
}
.import-script-modal-wrap .breadcrumb-separator {
  font-size: 0.75rem;
  color: var(--ant-color-text-secondary);
}
.import-script-modal-wrap .content-area {
  flex: 1 1 auto;
  min-height: 0;
  min-width: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}
.import-script-modal-wrap .content-area .asset-list,
.import-script-modal-wrap .content-area .import-asset-list,
.import-script-modal-wrap .content-area .asset-list-container,
.import-script-modal-wrap .content-area .asset-grid-scroll {
  flex: 1 1 auto;
  min-height: 0;
  min-width: 0;
  overflow-y: auto;
  overflow-x: hidden;
  scrollbar-width: none;
  -ms-overflow-style: none;
}
.import-script-modal-wrap .content-area .asset-list::-webkit-scrollbar,
.import-script-modal-wrap .content-area .import-asset-list::-webkit-scrollbar,
.import-script-modal-wrap .content-area .asset-list-container::-webkit-scrollbar,
.import-script-modal-wrap .content-area .asset-grid-scroll::-webkit-scrollbar {
  display: none;
}
.import-script-modal-wrap .modal-footer {
  flex-shrink: 0;
  display: flex;
  justify-content: space-between;
  align-items: center;
  background: var(--ant-color-bg-container);
  padding: 12px 0 16px;
}
.import-script-modal-wrap .footer-left {
  display: flex;
  align-items: center;
}
.import-script-modal-wrap .import-btn-dashed {
  border-radius: 8px !important;
  border: 1px dashed var(--ant-color-border-secondary) !important;
  background: var(--ant-color-bg-layout) !important;
  color: var(--ant-color-text) !important;
  height: 30px;
  padding: 0 12px !important;
  font-size: 14px !important;
}
.import-script-modal-wrap .import-btn-dashed:hover {
  border-color: var(--ant-color-primary-border) !important;
  color: var(--ant-color-primary) !important;
}
.import-script-modal-wrap .footer-right {
  display: flex;
  gap: 0.75rem;
}
.import-script-modal-wrap .footer-right .ant-btn {
  min-width: 96px;
  border-radius: 10px;
  height: 34px;
}
.import-script-modal-wrap .footer-right .ant-btn-default {
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-layout);
  color: var(--ant-color-text);
}
.import-script-modal-wrap .footer-right .ant-btn-primary {
  border: none;
  background: var(--ant-color-primary);
}
@media (max-width: 1200px) {
  .import-script-modal-wrap .import-container {
    flex-direction: column;
  }
  .import-script-modal-wrap .sidebar {
    width: 100%;
    border-right: none;
    border-bottom: 1px solid var(--ant-color-border-secondary);
    max-height: 180px;
  }
}
.ant-modal-wrap.import-script-modal-wrap .ant-modal.import-script-modal .ant-modal-content {
  padding: 0 !important;
  overflow: hidden;
  border-radius: 12px;
  background: var(--ant-color-bg-container);
  box-shadow: var(--ant-box-shadow);
}
.ant-modal-wrap.import-script-modal-wrap .ant-modal.import-script-modal .ant-modal-header {
  display: none !important;
}
.ant-modal-wrap.import-script-modal-wrap .ant-modal.import-script-modal .ant-modal-body {
  padding: 0 !important;
  background: var(--ant-color-bg-container);
}
`

registerGlobalStyle('components/steps/import-script/import-script-modal-main-content-styles', OwnStyles)
