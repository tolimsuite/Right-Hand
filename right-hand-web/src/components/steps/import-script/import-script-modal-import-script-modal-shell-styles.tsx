import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.import-script-modal-wrap .import-script-modal-shell {
  color: var(--ant-color-text);
  height: 698px;
  max-height: calc(100vh - 80px);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  min-width: 0;
  background: var(--ant-color-bg-container);
}
.import-script-modal-wrap .modal-header {
  flex-shrink: 0;
  padding: 0 0 0.75rem;
  background: var(--ant-color-bg-container);
  display: flex;
  flex-direction: column;
  gap: 1rem;
  align-items: center;
  border: none !important;
}
.import-script-modal-wrap .header-top {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  min-height: 56px;
  padding-right: 32px;
}
.import-script-modal-wrap .import-script-close {
  position: absolute;
  top: 50%;
  right: 0;
  transform: translateY(-50%);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  padding: 0;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: var(--ant-color-text);
  cursor: pointer;
  font-size: 24px;
}
.import-script-modal-wrap .import-script-close:hover {
  color: var(--ant-color-primary);
  background: var(--ant-color-fill-secondary);
}
.import-script-modal-wrap .header-tabs {
  display: flex;
  justify-content: center;
  width: 100%;
}
.import-script-modal-wrap .import-tab-bar__inner {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 0;
  padding: 6px 0;
  background: var(--ant-color-fill-tertiary);
  border-radius: 8px;
}
.import-script-modal-wrap .import-tab-bar__inner .import-tab-inner {
  background: var(--ant-color-fill-secondary);
  border-radius: 8px;
}
.import-script-modal-wrap .import-tab-bar__inner .import-tab-inner .import-tab--active {
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text) !important;
}
.import-script-modal-wrap .import-tab {
  position: relative;
  margin: 0;
  padding: 0.25rem 1rem;
  border: none;
  border-radius: 8px;
  font-size: 14px;
  font-weight: 500;
  color: var(--ant-color-text);
  cursor: pointer;
  background: transparent;
  transition: color 0.2s ease, background 0.2s ease;
}
.import-script-modal-wrap .import-tab:hover {
  color: var(--ant-color-text);
}
.import-script-modal-wrap .import-container {
  display: flex;
  flex: 1 1 auto;
  min-height: 0;
  min-width: 0;
  align-self: stretch;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  overflow: hidden;
  background: var(--ant-color-bg-container);
  box-sizing: border-box;
}
.import-script-modal-wrap .sidebar {
  width: 260px;
  flex-shrink: 0;
  border-right: 1px solid var(--ant-color-border-secondary);
  display: flex;
  flex-direction: column;
  background: var(--ant-color-bg-layout);
  min-height: 0;
  overflow: hidden;
}
.import-script-modal-wrap .sidebar-header {
  padding: 0.875rem 1rem;
  border-bottom: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-fill-tertiary);
}
.import-script-modal-wrap .sidebar-title {
  font-size: 1.125rem;
  color: var(--ant-color-text);
  margin: 0;
}
.import-script-modal-wrap .document-tree {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
  padding: 0.625rem;
  scrollbar-width: none;
  -ms-overflow-style: none;
}
.import-script-modal-wrap .document-tree::-webkit-scrollbar {
  display: none;
}
.import-script-modal-wrap .tree-empty-hint {
  margin: 0;
  padding: 0.75rem 1rem;
  font-size: 13px;
  line-height: 1.5;
  color: var(--ant-color-text-secondary);
}
.import-script-modal-wrap .tree-item {
  margin-bottom: 0.25rem;
}
.import-script-modal-wrap .tree-node {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  padding: 0.375rem 0.625rem;
  border-radius: var(--ant-border-radius);
  cursor: pointer;
  transition: all 0.2s ease;
  color: var(--ant-color-text);
  font-size: 14px;
}
.import-script-modal-wrap .tree-node:hover {
  background: var(--ant-color-fill-secondary);
}
.import-script-modal-wrap .tree-item.active .tree-node {
  background: var(--ant-color-fill-secondary);
  font-weight: 500;
  border-left: 2px solid var(--ant-color-primary-border);
  padding-left: calc(0.625rem - 2px);
}
.import-script-modal-wrap .tree-item.active .tree-node span {
  color: var(--ant-color-primary);
}
.import-script-modal-wrap .tree-item.active .tree-node .tree-icon {
  color: var(--ant-color-primary);
}
.import-script-modal-wrap .tree-node.leaf {
  padding-left: 2rem;
}
.import-script-modal-wrap .tree-icon {
  font-size: 0.875rem;
  color: var(--ant-color-text-secondary);
  width: 16px;
  min-width: 16px;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: color 0.2s ease;
}
.import-script-modal-wrap .tree-icon:hover {
  color: var(--ant-color-primary);
}
.import-script-modal-wrap .tree-node.active .tree-icon {
  color: var(--ant-color-primary);
}
.import-script-modal-wrap .tree-label {
  flex: 1;
}
.import-script-modal-wrap .tree-children {
  margin-left: 1rem;
}
`

registerGlobalStyle('components/steps/import-script/import-script-modal-import-script-modal-shell-styles', OwnStyles)
