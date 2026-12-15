import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.card-actions-bar {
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
.card-bottom-left {
  display: flex;
  align-items: center;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  flex: 1;
}
.card-bottom-left .ant-btn {
  height: calc(28px * var(--create-editor-scale, 1));
  font-size: calc(0.75rem * var(--create-editor-scale, 1));
  padding: 0 calc(0.75rem * var(--create-editor-scale, 1));
}
.card-bottom-right {
  display: flex;
  align-items: center;
  gap: calc(0.25rem * var(--create-editor-scale, 1));
}
`

registerGlobalStyle('components/steps/edit-scene-image/edit-scene-image-panels-card-actions-bar-styles', OwnStyles)
