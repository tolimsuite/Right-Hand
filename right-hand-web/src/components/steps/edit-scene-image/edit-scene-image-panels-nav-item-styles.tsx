import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.nav-item {
  width: 100%;
  aspect-ratio: 1;
  border: calc(2px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  border-radius: var(--ant-border-radius);
  cursor: pointer;
  overflow: hidden;
  transition: all 0.2s ease;
}
.nav-item.active {
  border-color: var(--ant-color-primary);
  box-shadow: var(--ant-box-shadow);
}
.nav-item img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.nav-placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  font-size: calc(0.75rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
  background: var(--ant-color-bg-layout);
  border-radius: var(--ant-border-radius);
}
.main-content-area {
  flex: 1;
  overflow-y: auto;
  padding: calc(1.5rem * var(--create-editor-scale, 1));
}
.empty-content {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
  color: var(--ant-color-text-secondary);
}
.images-container {
  display: flex;
  flex-direction: column;
  gap: calc(2rem * var(--create-editor-scale, 1));
}
.image-card {
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  border-radius: var(--ant-border-radius-lg);
  padding: calc(1.5rem * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-container);
  transition: all 0.2s ease;
}
.image-card.active {
  border-color: var(--ant-color-primary);
  box-shadow: 0 0 0 calc(3px * var(--create-editor-scale, 1)) color-mix(in srgb, var(--ant-color-primary) 10%, transparent);
}
.image-card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: calc(1rem * var(--create-editor-scale, 1));
}
.image-header-left {
  display: flex;
  flex-direction: column;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  flex: 1;
  min-width: 0;
}
.image-title {
  font-weight: 600;
  cursor: pointer;
  padding: calc(0.25rem * var(--create-editor-scale, 1)) calc(0.5rem * var(--create-editor-scale, 1));
  border-radius: var(--ant-border-radius);
  transition: all 0.2s ease;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.image-title:hover {
  background: var(--ant-color-bg-layout);
}
.image-meta {
  display: flex;
  align-items: center;
  gap: calc(0.75rem * var(--create-editor-scale, 1));
  font-size: calc(0.75rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
}
.image-source {
  padding: calc(0.125rem * var(--create-editor-scale, 1)) calc(0.5rem * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-layout);
  border-radius: var(--ant-border-radius-sm);
  color: var(--ant-color-text-secondary);
}
.image-date {
  color: var(--ant-color-text-secondary);
}
.image-card-body {
  margin-bottom: calc(1rem * var(--create-editor-scale, 1));
}
.main-image {
  width: 100%;
  max-height: calc(400px * var(--create-editor-scale, 1));
  object-fit: contain;
  border-radius: var(--ant-border-radius);
}
.four-grid-images {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  border-radius: var(--ant-border-radius);
  overflow: hidden;
}
.grid-image-item {
  position: relative;
  aspect-ratio: 1;
  overflow: hidden;
  border-radius: var(--ant-border-radius-sm);
}
.grid-image {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.angle-label {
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
.image-placeholder {
  aspect-ratio: 16 / 9;
  border: calc(2px * var(--create-editor-scale, 1)) dashed var(--ant-color-border);
  border-radius: var(--ant-border-radius);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: calc(1rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text-tertiary);
}
.image-placeholder .anticon {
  font-size: calc(3rem * var(--create-editor-scale, 1));
}
.image-card-footer {
  display: flex;
  gap: calc(0.75rem * var(--create-editor-scale, 1));
  margin-bottom: calc(1rem * var(--create-editor-scale, 1));
}
.image-card-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: calc(0.75rem * var(--create-editor-scale, 1));
  flex-wrap: wrap;
}
.image-card-actions-right {
  display: flex;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  flex-wrap: wrap;
}
.bottom-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: calc(1rem * var(--create-editor-scale, 1)) calc(1.5rem * var(--create-editor-scale, 1));
  border-top: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
  flex-shrink: 0;
}
.bottom-right-actions {
  display: flex;
  gap: calc(0.75rem * var(--create-editor-scale, 1));
}
.dialogue-content {
  padding: calc(1.5rem * var(--create-editor-scale, 1));
  display: flex;
  flex-direction: column;
  gap: calc(1.5rem * var(--create-editor-scale, 1));
  flex: 1;
  min-height: 0;
  overflow-y: auto;
}
.dialogue-section {
  display: flex;
  flex-direction: column;
  gap: calc(1.5rem * var(--create-editor-scale, 1));
}
`

registerGlobalStyle('components/steps/edit-scene-image/edit-scene-image-panels-nav-item-styles', OwnStyles)
