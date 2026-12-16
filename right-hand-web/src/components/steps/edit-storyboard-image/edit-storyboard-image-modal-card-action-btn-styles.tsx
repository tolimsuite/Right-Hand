import {createGlobalStyle} from '@/styles/antd-style'
import {registerGlobalStyle} from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.edit-storyboard-image-modal .card-image-top-actions .card-action-btn:hover {
  background: var(--ant-color-fill-secondary) !important;
  border-color: var(--ant-color-primary-border) !important;
  color: var(--ant-color-primary) !important;
}
.edit-storyboard-image-modal .card-bottom-right .card-action-btn {
  width: calc(28px * var(--create-editor-scale, 1));
  height: calc(28px * var(--create-editor-scale, 1));
  padding: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--ant-color-bg-layout);
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  color: var(--ant-color-text);
  transition: all 0.2s ease;
}
.edit-storyboard-image-modal .card-bottom-right .card-action-btn:hover {
  background: var(--ant-color-fill-secondary);
  border-color: var(--ant-color-primary-border);
  color: var(--ant-color-primary);
}
.edit-storyboard-image-modal .card-image-body {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
}
.edit-storyboard-image-modal .card-main-image {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.edit-storyboard-image-modal .card-image-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: calc(1rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
}
.edit-storyboard-image-modal .card-image-placeholder .anticon {
  font-size: calc(3rem * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .card-actions-bar {
  width: 100%;
  height: calc(40px * var(--create-editor-scale, 1));
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 calc(0.5rem * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-container);
  border-top: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  flex-shrink: 0;
}
.edit-storyboard-image-modal .card-bottom-left {
  display: flex;
  align-items: center;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  flex: 1;
}
.edit-storyboard-image-modal .card-bottom-left .ant-btn {
  height: calc(28px * var(--create-editor-scale, 1));
  font-size: calc(0.75rem * var(--create-editor-scale, 1));
  padding: 0 calc(0.75rem * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .card-bottom-left .ant-btn-default {
  background: var(--ant-color-bg-layout) !important;
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary) !important;
  color: var(--ant-color-text) !important;
}
.edit-storyboard-image-modal .card-bottom-left .ant-btn-primary {
  background: var(--ant-color-primary) !important;
  border: none !important;
}
.edit-storyboard-image-modal .image-card-header .ant-input {
  background: var(--ant-color-bg-layout) !important;
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary) !important;
  color: var(--ant-color-text) !important;
}
.edit-storyboard-image-modal .card-bottom-right {
  display: flex;
  align-items: center;
  gap: calc(0.25rem * var(--create-editor-scale, 1));
}
`

registerGlobalStyle(
    'components/steps/edit-storyboard-image/edit-storyboard-image-modal-card-action-btn-styles',
    OwnStyles
)
