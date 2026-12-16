import {createGlobalStyle} from '@/styles/antd-style'
import {registerGlobalStyle} from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.edit-storyboard-dubbing-modal .dubbing-gen-card-actions .btn-set-lipsync {
  background: none !important;
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary) !important;
  color: var(--ant-color-text) !important;
  flex-shrink: 0;
}
.edit-storyboard-dubbing-modal .btn-set-lipsync:hover,
.edit-storyboard-dubbing-modal .btn-set-lipsync:focus {
  background: var(--ant-color-fill-secondary) !important;
  border-color: var(--ant-color-primary-border) !important;
  color: var(--ant-color-primary) !important;
}
.edit-storyboard-dubbing-modal .btn-set-lipsync-done {
  background: var(--ant-color-fill-tertiary) !important;
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary) !important;
  color: var(--ant-color-text) !important;
  flex-shrink: 0;
}
.edit-storyboard-dubbing-modal .btn-set-lipsync-done:hover,
.edit-storyboard-dubbing-modal .btn-set-lipsync-done:focus {
  background: var(--ant-color-fill-secondary) !important;
  border-color: var(--ant-color-primary-border) !important;
  color: var(--ant-color-text) !important;
}
.edit-storyboard-dubbing-modal .btn-set-lipsync-done .anticon {
  color: var(--ant-color-primary);
}
.edit-storyboard-dubbing-modal .dubbing-video-hero--accent {
  border-color: var(--ant-color-primary) !important;
}
.edit-storyboard-dubbing-modal .dubbing-gen-loading-box {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-height: calc(220px * var(--create-editor-scale, 1));
  gap: calc(1rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text);
}
.edit-storyboard-dubbing-modal .dubbing-gen-loading-text {
  margin: 0;
  font-size: calc(0.95rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text);
}
.edit-storyboard-dubbing-modal .dubbing-gen-footer-hint {
  margin: 0;
  font-size: calc(0.82rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
  line-height: 1.5;
}
.edit-storyboard-dubbing-modal .images-container {
  display: flex;
  min-height: 52vh;
  align-items: stretch;
}
.edit-storyboard-dubbing-modal .dubbing-video-placeholder-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: calc(1rem * var(--create-editor-scale, 1));
  padding: calc(2rem * var(--create-editor-scale, 1));
  border-radius: var(--ant-border-radius);
  border: calc(1px * var(--create-editor-scale, 1)) dashed var(--ant-color-border);
  background: var(--ant-color-bg-layout);
  color: var(--ant-color-text-secondary);
  text-align: center;
}
.edit-storyboard-dubbing-modal .dubbing-video-placeholder-main .anticon {
  font-size: calc(2.5rem * var(--create-editor-scale, 1));
  color: color-mix(in srgb, var(--ant-color-primary) 36%, transparent);
  opacity: 0.85;
}
.edit-storyboard-dubbing-modal .dubbing-video-placeholder-main p {
  margin: 0;
  font-size: calc(0.9rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text);
  line-height: 1.5;
  max-width: calc(22rem * var(--create-editor-scale, 1));
}
`

registerGlobalStyle(
    'components/steps/edit-storyboard-dubbing/edit-storyboard-dubbing-stage-btn-set-lipsync-styles',
    OwnStyles
)
