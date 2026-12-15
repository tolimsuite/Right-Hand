import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.edit-storyboard-video-modal .btn-set-storyboard-done .anticon,
.edit-storyboard-dubbing-modal .btn-set-storyboard-done .anticon {
  color: var(--ant-color-success);
}
.edit-storyboard-video-modal .video-placeholder {
  width: 100%;
  height: 100%;
  min-height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-layout);
  border-radius: var(--ant-border-radius-sm);
  color: var(--ant-color-text-secondary);
}
`

registerGlobalStyle('components/steps/edit-storyboard-video/edit-storyboard-video-canvas-anticon-styles', OwnStyles)
