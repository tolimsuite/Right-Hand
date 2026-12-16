import {createGlobalStyle} from '@/styles/antd-style'
import {registerGlobalStyle} from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.select-asset-image-modal.select-asset-image-modal--figma .ant-modal-content {
  padding: 0 !important;
  overflow: hidden;
  border-radius: 12px;
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
  box-shadow: var(--ant-box-shadow);
  display: flex;
  flex-direction: column;
}
.select-asset-image-modal.select-asset-image-modal--figma .ant-modal-header {
  display: none;
}
.select-asset-image-modal.select-asset-image-modal--figma .ant-modal-body {
  padding: 0 !important;
  background: var(--ant-color-bg-container);
  display: flex;
  flex-direction: column;
  flex: 1 1 auto;
  min-height: 0;
  overflow: hidden;
}
.saim-inner {
  display: flex;
  flex-direction: column;
  flex: 1 1 auto;
  min-height: 0;
  height: 698px;
  max-height: 698px;
  overflow: hidden;
  box-sizing: border-box;
  color: var(--ant-color-text);
}
.content_box {
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.saim-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 0 16px;
  flex-shrink: 0;
}
.saim-header-tabs {
  display: flex;
  justify-content: center;
  flex-shrink: 0;
  height: 46px;
  align-items: center;
  background: var(--ant-color-fill-tertiary);
  border-radius: 8px 8px 0 0;
  border: 1px solid var(--ant-color-border-secondary);
}
.saim-config-tabs.config-tabs--three {
  display: flex;
  width: 100%;
  max-width: min(480px, 100%);
  justify-content: center;
  gap: 4px;
  border-radius: 8px;
  background: var(--ant-color-fill-secondary);
  flex-shrink: 0;
  padding: 0;
}
.saim-config-tabs.config-tabs--three .config-tab {
  flex: 1;
  min-width: 0;
  height: 32px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--ant-color-text-secondary);
  font-size: 14px;
  line-height: 1.2;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  padding: 0 10px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  transition: color 0.2s, background 0.2s;
}
.saim-config-tabs.config-tabs--three .config-tab.active {
  color: var(--ant-color-text) !important;
  font-weight: 600;
  background: var(--ant-color-fill-tertiary);
}
.saim-title {
  margin: 0;
  font-size: 1.125rem;
  font-weight: 600;
  color: var(--ant-color-text);
  letter-spacing: 0.02em;
}
.saim-header-actions {
  display: flex;
  align-items: center;
  gap: 4px;
}
.saim-icon-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 26px !important;
  padding: 0;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: var(--ant-color-text);
  cursor: pointer;
  transition: color 0.2s, background 0.2s;
}
.saim-icon-btn:hover {
  color: var(--ant-color-primary);
  background: var(--ant-color-fill-secondary);
}
.saim-body-shell--voice {
  padding: 12px 16px 8px;
  min-height: 0;
  border-bottom: 1px solid var(--ant-color-border-secondary);
  border-left: 1px solid var(--ant-color-border-secondary);
  border-right: 1px solid var(--ant-color-border-secondary);
}
.saim-body-shell {
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  background: var(--ant-color-bg-container);
}
.saim-content-row {
  display: flex;
  flex: 1 1 auto;
  min-height: 0;
  overflow: hidden;
  border-bottom: 1px solid var(--ant-color-border-secondary);
  border-left: 1px solid var(--ant-color-border-secondary);
  border-right: 1px solid var(--ant-color-border-secondary);
}
.saim-sidebar {
  width: 220px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  min-height: 0;
  padding: 12px 10px 12px 12px;
  border-right: 1px solid var(--ant-color-border-secondary);
}
.saim-sidebar-scroll {
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
  gap: 4px;
  scrollbar-width: none;
  -ms-overflow-style: none;
}
.saim-sidebar-scroll::-webkit-scrollbar {
  width: 0;
  background: transparent;
}
.saim-sidebar-scroll:hover {
  scrollbar-width: thin;
  scrollbar-color: var(--ant-color-fill) transparent;
}
.saim-sidebar-scroll:hover::-webkit-scrollbar {
  width: 4px;
}
.saim-sidebar-scroll:hover::-webkit-scrollbar-track {
  background: transparent;
}
.saim-sidebar-scroll:hover::-webkit-scrollbar-thumb {
  background: var(--ant-color-fill-tertiary);
  border-radius: 4px;
}
.saim-sidebar-scroll:hover::-webkit-scrollbar-thumb:hover {
  background: var(--ant-color-fill-tertiary);
}
`

registerGlobalStyle(
    'components/steps/select-asset-image/select-asset-image-modal-select-asset-image-modal-figma-styles',
    OwnStyles
)
