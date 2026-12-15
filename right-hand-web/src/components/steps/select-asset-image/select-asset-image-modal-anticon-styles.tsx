import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.saim-btn-tool .anticon {
  color: inherit;
}
.saim-btn-cancel.ant-btn {
  min-width: 104px;
  height: 40px;
  border-radius: 10px !important;
  border: 1px solid var(--ant-color-border-secondary) !important;
  background: var(--ant-color-bg-layout) !important;
  color: var(--ant-color-text) !important;
}
.saim-btn-cancel.ant-btn:hover {
  border-color: var(--ant-color-primary-border) !important;
  color: var(--ant-color-primary) !important;
}
html.app-shell-create .create-flow-modal .saim-btn-ok.ant-btn,
.saim-btn-ok.ant-btn {
  min-width: 104px;
  height: 40px;
  border-radius: 10px !important;
  border: none !important;
  font-weight: 600;
  background: var(--ant-color-bg-container) !important;
  color: var(--ant-color-text) !important;
  box-shadow: none !important;
}
html.app-shell-create .create-flow-modal .saim-btn-ok.ant-btn:hover:not(:disabled):not(.ant-btn-disabled),
.saim-btn-ok.ant-btn:hover:not(:disabled) {
  background: var(--ant-color-bg-container) !important;
  color: var(--ant-color-text) !important;
}
html.app-shell-create .create-flow-modal .saim-btn-ok.ant-btn:disabled,
html.app-shell-create .create-flow-modal .saim-btn-ok.ant-btn.ant-btn-disabled,
.saim-btn-ok.ant-btn:disabled {
  opacity: 0.45;
  color: var(--ant-color-text) !important;
}
@media (max-width: 720px) {
  .saim-content-row {
    flex-direction: column;
    min-height: 0;
  }
  .saim-sidebar {
    width: 100%;
    flex: 0 0 140px;
    max-height: 140px;
    min-height: 0;
    border-right: none;
    border-bottom: 1px solid var(--ant-color-border-secondary);
  }
  .saim-main {
    flex: 1 1 auto;
    min-height: 0;
  }
}
html.app-shell-create .create-flow-modal .select-asset-image-modal--figma .ant-modal-body .saim-cat {
  color: var(--ant-color-text-secondary) !important;
}
html.app-shell-create .create-flow-modal .select-asset-image-modal--figma .ant-modal-body .saim-cat:hover,
html.app-shell-create .create-flow-modal .select-asset-image-modal--figma .ant-modal-body .saim-cat.saim-cat--active {
  color: var(--ant-color-primary) !important;
}
`

registerGlobalStyle('components/steps/select-asset-image/select-asset-image-modal-anticon-styles', OwnStyles)
