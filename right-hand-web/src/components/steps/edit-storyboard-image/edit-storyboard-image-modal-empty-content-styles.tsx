import {createGlobalStyle} from '@/styles/antd-style'
import {registerGlobalStyle} from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.edit-storyboard-image-modal .empty-content {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
  color: var(--ant-color-text-secondary);
  font-size: calc(14px * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .images-container {
  display: flex;
  flex-direction: column;
  gap: calc(2rem * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .image-card {
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  border-radius: calc(12px * var(--create-editor-scale, 1));
  padding: calc(1.5rem * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-container);
  transition: all 0.2s ease;
}
.edit-storyboard-image-modal .image-card.active {
  border-color: var(--ant-color-primary-border);
  box-shadow: var(--ant-box-shadow);
}
.edit-storyboard-image-modal .image-card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: calc(1rem * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .image-header-left {
  display: flex;
  flex-direction: column;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  flex: 1;
  min-width: 0;
}
.edit-storyboard-image-modal .image-title {
  font-weight: 600;
  cursor: pointer;
  padding: calc(0.25rem * var(--create-editor-scale, 1)) calc(0.5rem * var(--create-editor-scale, 1));
  border-radius: var(--ant-border-radius);
  transition: all 0.2s ease;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  color: var(--ant-color-text);
}
.edit-storyboard-image-modal .image-title:hover {
  background: var(--ant-color-fill-secondary);
}
.edit-storyboard-image-modal .image-meta {
  display: flex;
  align-items: center;
  gap: calc(0.75rem * var(--create-editor-scale, 1));
  font-size: calc(0.75rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
}
.edit-storyboard-image-modal .image-source {
  padding: calc(0.125rem * var(--create-editor-scale, 1)) calc(0.5rem * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-layout);
  border-radius: var(--ant-border-radius-sm);
  color: var(--ant-color-text);
}
.edit-storyboard-image-modal .image-date {
  color: var(--ant-color-text-secondary);
}
.edit-storyboard-image-modal .image-card-body {
  margin-bottom: calc(1rem * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .main-image {
  width: 100%;
  max-height: calc(400px * var(--create-editor-scale, 1));
  object-fit: contain;
  border-radius: var(--ant-border-radius);
}
.edit-storyboard-image-modal .four-grid-images {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  border-radius: var(--ant-border-radius);
  overflow: hidden;
}
.edit-storyboard-image-modal .grid-image-item {
  position: relative;
  aspect-ratio: 1;
  overflow: hidden;
  border-radius: var(--ant-border-radius-sm);
}
.edit-storyboard-image-modal .grid-image {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.edit-storyboard-image-modal .angle-label {
  position: absolute;
  bottom: 0;
  left: 0;
  right: 0;
  background: var(--ant-color-bg-container);
  color: var(--ant-color-text-light-solid);
  padding: calc(0.5rem * var(--create-editor-scale, 1));
  font-size: calc(0.75rem * var(--create-editor-scale, 1));
  text-align: center;
}
.edit-storyboard-image-modal .image-placeholder {
  aspect-ratio: 16/9;
  border: calc(2px * var(--create-editor-scale, 1)) dashed var(--ant-color-border-secondary);
  border-radius: var(--ant-border-radius);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: calc(1rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
  background: var(--ant-color-bg-layout);
}
.edit-storyboard-image-modal .image-placeholder .anticon {
  font-size: calc(3rem * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .image-card-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: calc(0.75rem * var(--create-editor-scale, 1));
  flex-wrap: wrap;
}
.edit-storyboard-image-modal .image-card-actions-right {
  display: flex;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  flex-wrap: wrap;
}
.edit-storyboard-image-modal .image-card-actions .ant-btn,
.edit-storyboard-image-modal .image-card-actions-right .ant-btn {
  border-radius: calc(8px * var(--create-editor-scale, 1));
  font-size: calc(12px * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .image-card-actions .ant-btn-default {
  background: var(--ant-color-bg-layout) !important;
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary) !important;
  color: var(--ant-color-text) !important;
}
.edit-storyboard-image-modal .image-card-actions .ant-btn-primary {
  background: var(--ant-color-primary) !important;
  border: none !important;
}
.edit-storyboard-image-modal .images-container-card {
  display: grid;
  grid-template-columns: repeat(auto-fill, calc(286px * var(--create-editor-scale, 1)));
  gap: calc(1.5rem * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .image-card-view {
  width: calc(286px * var(--create-editor-scale, 1));
  height: calc(130px * var(--create-editor-scale, 1));
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  border-radius: calc(12px * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-container);
  overflow: hidden;
  transition: all 0.2s ease;
  cursor: pointer;
  display: flex;
  flex-direction: column;
}
.edit-storyboard-image-modal .image-card-view:hover {
  border-color: var(--ant-color-primary-border);
  box-shadow: var(--ant-box-shadow);
}
.edit-storyboard-image-modal .image-card-view.active {
  border-color: var(--ant-color-primary-border);
  box-shadow: var(--ant-box-shadow);
}
.edit-storyboard-image-modal .card-image-wrapper {
  position: relative;
  width: 100%;
  height: calc(90px * var(--create-editor-scale, 1));
  overflow: hidden;
  background: var(--ant-color-bg-layout);
}
.edit-storyboard-image-modal .card-image-top-actions {
  position: absolute;
  top: calc(0.75rem * var(--create-editor-scale, 1));
  right: calc(0.75rem * var(--create-editor-scale, 1));
  display: flex;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  z-index: 10;
}
.edit-storyboard-image-modal .card-image-top-actions .card-action-btn {
  background: var(--ant-color-bg-layout) !important;
  backdrop-filter: blur(calc(6px * var(--create-editor-scale, 1)));
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary) !important;
  color: var(--ant-color-text) !important;
  transition: all 0.2s ease;
}
`

registerGlobalStyle(
    'components/steps/edit-storyboard-image/edit-storyboard-image-modal-empty-content-styles',
    OwnStyles
)
