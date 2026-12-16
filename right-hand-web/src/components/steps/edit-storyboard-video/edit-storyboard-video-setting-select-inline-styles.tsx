import {createGlobalStyle} from '@/styles/antd-style'
import {registerGlobalStyle} from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.edit-storyboard-video-modal .setting-select-inline {
  width: 100%;
  min-width: 0;
}
html.app-shell-create .edit-storyboard-video-modal .setting-select-inline.ant-select {
  --ant-select-selector-bg: var(--ant-color-bg-layout);
  --ant-color-border: var(--ant-color-border-secondary);
}
html.app-shell-create .edit-storyboard-video-modal .setting-select-inline .ant-select-selector,
.edit-storyboard-video-modal .setting-select-inline .ant-select-selector {
  height: calc(44px * var(--create-editor-scale, 1)) !important;
  border-radius: calc(8px * var(--create-editor-scale, 1)) !important;
  background: var(--ant-color-bg-layout) !important;
  background-color: var(--ant-color-bg-layout) !important;
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary) !important;
  border-color: var(--ant-color-border-secondary) !important;
  box-shadow: none !important;
  display: flex !important;
  flex-wrap: nowrap !important;
  align-items: center !important;
}
.edit-storyboard-video-modal .setting-select-inline .ant-select-selection-wrap {
  flex: 1 1 auto !important;
  min-width: 0 !important;
  overflow: hidden !important;
}
html.app-shell-create .edit-storyboard-video-modal .setting-select-inline:not(.ant-select-disabled):hover .ant-select-selector,
html.app-shell-create .edit-storyboard-video-modal .setting-select-inline.ant-select-focused .ant-select-selector,
html.app-shell-create .edit-storyboard-video-modal .setting-select-inline.ant-select-open .ant-select-selector,
.edit-storyboard-video-modal .setting-select-inline .ant-select-selector:hover,
.edit-storyboard-video-modal .setting-select-inline.ant-select-focused .ant-select-selector,
.edit-storyboard-video-modal .setting-select-inline.ant-select-open .ant-select-selector {
  background: var(--ant-color-bg-layout) !important;
  background-color: var(--ant-color-bg-layout) !important;
  border-color: var(--ant-color-primary-border) !important;
  box-shadow: none !important;
}
.edit-storyboard-video-modal .setting-select-inline .ant-select-selection-item {
  line-height: calc(42px * var(--create-editor-scale, 1)) !important;
  font-size: calc(13px * var(--create-editor-scale, 1));
  color: var(--ant-color-text) !important;
  overflow: hidden !important;
  text-overflow: ellipsis !important;
  white-space: nowrap !important;
}
.edit-storyboard-video-modal .setting-select-inline .ant-select-arrow {
  flex-shrink: 0 !important;
}
.edit-storyboard-video-modal .setting-duration-select-wrap,
.edit-storyboard-video-modal .setting-duration-select-wrap > span,
.edit-storyboard-video-modal .setting-duration-select-wrap > div {
  display: block !important;
  width: 100% !important;
  max-width: 100% !important;
  min-width: 0 !important;
}
.edit-storyboard-video-modal .setting-duration-select-wrap .ant-select {
  display: inline-flex !important;
  align-items: center !important;
  width: 100% !important;
  max-width: 100% !important;
  min-width: 0 !important;
}
.edit-storyboard-video-modal .setting-duration-select-wrap .ant-select-selector {
  flex: 1 1 auto !important;
  min-width: 0 !important;
}
.edit-storyboard-video-modal .setting-duration-select-wrap .ant-select-arrow {
  position: static !important;
  transform: none !important;
  margin-inline-start: calc(4px * var(--create-editor-scale, 1)) !important;
  flex-shrink: 0 !important;
}
.video-modal-select-dropdown .ant-select-item-option-active:not(.ant-select-item-option-disabled),
.video-modal-select-dropdown .ant-select-item-option-selected:not(.ant-select-item-option-disabled) {
  background: var(--ant-color-bg-layout) !important;
}
.edit-storyboard-video-modal .generate-btn {
  margin-top: calc(0.5rem * var(--create-editor-scale, 1));
}
.edit-storyboard-video-modal .mr-1 {
  margin-right: calc(0.25rem * var(--create-editor-scale, 1));
}
`

registerGlobalStyle(
    'components/steps/edit-storyboard-video/edit-storyboard-video-setting-select-inline-styles',
    OwnStyles
)
