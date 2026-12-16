import {createGlobalStyle} from '@/styles/antd-style'
import {registerGlobalStyle} from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.edit-storyboard-dubbing-modal .video-card-generating-mask__icon {
  font-size: calc(28px * var(--create-editor-scale, 1));
  color: var(--ant-color-primary);
}
.edit-storyboard-dubbing-modal .video-card-generating-mask__text {
  margin: 0;
  font-size: calc(12px * var(--create-editor-scale, 1));
  color: var(--ant-color-text);
  text-align: center;
  padding: 0 calc(12px * var(--create-editor-scale, 1));
}
.edit-storyboard-dubbing-modal .dubbing-canvas-actions {
  margin-top: 0;
}
.edit-storyboard-dubbing-modal .dubbing-canvas-footer {
  margin-top: auto;
  padding-top: calc(0.75rem * var(--create-editor-scale, 1));
}
.edit-storyboard-dubbing-modal .nav-thumb-video {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.edit-storyboard-dubbing-modal .scene-image-tab {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: calc(6px * var(--create-editor-scale, 1));
  width: calc(172px * var(--create-editor-scale, 1));
  min-width: calc(172px * var(--create-editor-scale, 1));
  max-width: calc(172px * var(--create-editor-scale, 1));
  border: calc(1px * var(--create-editor-scale, 1)) solid transparent;
  border-radius: calc(8px * var(--create-editor-scale, 1));
  background: transparent;
  cursor: pointer;
  flex-shrink: 0;
  transition: border-color 0.2s ease, box-shadow 0.2s ease;
  box-shadow: none;
}
.edit-storyboard-dubbing-modal .scene-image-tab:hover:not(.active) {
  border-color: transparent;
  background: transparent;
}
.edit-storyboard-dubbing-modal .scene-image-tab.active {
  border-color: var(--ant-color-primary-border);
  background: transparent;
  box-shadow: none;
}
.edit-storyboard-dubbing-modal .scene-image-thumbnail {
  width: 100%;
  height: calc(54px * var(--create-editor-scale, 1));
  border-radius: var(--ant-border-radius-sm);
  overflow: hidden;
  background: var(--ant-color-bg-layout);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.edit-storyboard-dubbing-modal .thumbnail-video-wrap {
  width: 100%;
  height: 100%;
}
.edit-storyboard-dubbing-modal .thumbnail-video-wrap .video-poster-thumb,
.edit-storyboard-dubbing-modal .thumbnail-video-wrap .shimmer-image {
  width: 100%;
  height: 100%;
}
.edit-storyboard-dubbing-modal .thumbnail-video {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.edit-storyboard-dubbing-modal .thumbnail-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ant-color-text-secondary);
  font-size: calc(1.25rem * var(--create-editor-scale, 1));
}
.edit-storyboard-dubbing-modal .thumbnail-loading-wrap {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--ant-color-bg-layout);
  color: var(--ant-color-primary);
}
.edit-storyboard-dubbing-modal .thumbnail-loading-icon {
  font-size: calc(1.25rem * var(--create-editor-scale, 1));
}
.edit-storyboard-dubbing-modal .scene-label {
  font-size: calc(0.75rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text);
  max-width: 100%;
}
.edit-storyboard-dubbing-modal .scene-image-tab.active .scene-label--dubbing {
  font-weight: 500;
}
.edit-storyboard-dubbing-modal .dubbing-video-hero {
  --dubbing-hero-max-h: clamp(calc(240px * var(--create-editor-scale, 1)), 68vh, calc(560px * var(--create-editor-scale, 1)));
  position: relative;
  width: 100%;
  max-width: 100%;
  margin-inline: auto;
  border-radius: var(--ant-border-radius);
  overflow: hidden;
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-layout);
  aspect-ratio: 16 / 9;
  height: auto;
  flex: 0 0 auto;
}
.edit-storyboard-dubbing-modal .dubbing-video-hero--in-card {
  box-shadow: none;
}
.edit-storyboard-dubbing-modal .dubbing-video-hero .shimmer-video {
  width: 100%;
  height: 100%;
}
.edit-storyboard-dubbing-modal .dubbing-hero-video,
.edit-storyboard-dubbing-modal .dubbing-video-hero .dubbing-hero-video {
  width: 100%;
  height: 100%;
  object-fit: contain;
  display: block;
}
.edit-storyboard-dubbing-modal .dubbing-hero-top-actions {
  position: absolute;
  top: calc(0.5rem * var(--create-editor-scale, 1));
  right: calc(0.5rem * var(--create-editor-scale, 1));
  display: flex;
  gap: calc(0.25rem * var(--create-editor-scale, 1));
  z-index: 2;
}
.edit-storyboard-dubbing-modal .dubbing-hero-action {
  color: var(--ant-color-text) !important;
  background: var(--ant-color-bg-layout) !important;
  border-radius: var(--ant-border-radius-sm);
}
.edit-storyboard-dubbing-modal .dubbing-gen-main {
  display: flex;
  flex-direction: column;
  gap: calc(1.25rem * var(--create-editor-scale, 1));
}
.edit-storyboard-dubbing-modal .dubbing-gen-card {
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  border-radius: var(--ant-border-radius);
  padding: calc(1rem * var(--create-editor-scale, 1)) calc(1.25rem * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-container);
  transition: box-shadow 0.2s;
}
.edit-storyboard-dubbing-modal .dubbing-gen-card--active {
  box-shadow: var(--ant-box-shadow);
}
.edit-storyboard-dubbing-modal .dubbing-gen-card--loading {
  border: calc(2px * var(--create-editor-scale, 1)) solid var(--ant-color-primary);
  background: var(--ant-color-bg-layout);
}
.edit-storyboard-dubbing-modal .dubbing-gen-card--loading .dubbing-gen-card-title {
  color: var(--ant-color-text);
}
.edit-storyboard-dubbing-modal .dubbing-gen-card-title {
  font-size: calc(0.88rem * var(--create-editor-scale, 1));
  font-weight: 600;
  color: var(--ant-color-text);
  margin-bottom: calc(0.75rem * var(--create-editor-scale, 1));
}
.edit-storyboard-dubbing-modal .dubbing-gen-card-body {
  margin-bottom: calc(0.75rem * var(--create-editor-scale, 1));
}
.edit-storyboard-dubbing-modal .dubbing-gen-card-actions {
  margin-top: calc(0.5rem * var(--create-editor-scale, 1));
}
`

registerGlobalStyle(
    'components/steps/edit-storyboard-dubbing/edit-storyboard-dubbing-stage-video-card-generating-mask-icon-styles',
    OwnStyles
)
