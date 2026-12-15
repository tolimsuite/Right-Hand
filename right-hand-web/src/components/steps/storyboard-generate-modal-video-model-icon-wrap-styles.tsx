import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.storyboard-generate-modal .video-model-icon-wrap {
  width: 28px;
  height: 28px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: var(--ant-border-radius);
  overflow: hidden;
}
.storyboard-generate-modal .video-model-icon-svg {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
  font-size: 0.875rem;
  color: var(--ant-color-text);
}
.storyboard-generate-modal .video-model-icon-vidu {
  background: var(--ant-color-bg-container);
}
.storyboard-generate-modal .video-model-icon-keling {
  background: var(--ant-color-bg-container);
}
.storyboard-generate-modal .video-model-name {
  font-weight: 600;
  color: var(--ant-color-text);
  margin-bottom: 0.25rem;
}
.storyboard-generate-modal .video-model-desc {
  font-size: 0.8125rem;
  color: var(--ant-color-text-secondary);
  line-height: 1.4;
  margin-bottom: 0.35rem;
}
.storyboard-generate-modal .video-model-cost {
  font-size: 0.75rem;
  color: var(--ant-color-text-secondary);
  display: flex;
  flex-wrap: wrap;
  gap: 0.25rem 0.5rem;
}
.storyboard-generate-modal .video-model-card.active .video-model-name {
  color: var(--ant-color-text);
}
.storyboard-generate-modal .video-model-card.active .video-model-desc,
.storyboard-generate-modal .video-model-card.active .video-model-cost {
  color: var(--ant-color-text-secondary);
}
.storyboard-generate-modal .form-row {
  display: flex;
  gap: 1rem;
}
.storyboard-generate-modal .form-section-half {
  flex: 1;
  min-width: 0;
}
.storyboard-generate-modal .form-select {
  width: 100%;
}
.storyboard-generate-modal .form-select-full {
  max-width: 100%;
}
.storyboard-generate-modal .footer-left {
  margin-right: auto;
  display: flex;
  align-items: center;
}
.storyboard-generate-modal .footer-cost {
  font-size: 0.875rem;
  color: var(--ant-color-text-secondary);
}
.story-gen-video-select-dropdown.ant-select-dropdown {
  background: var(--ant-color-bg-container) !important;
  border: 1px solid var(--ant-color-border-secondary) !important;
  border-radius: 8px !important;
  padding: 4px !important;
  box-shadow: var(--ant-box-shadow) !important;
}
.story-gen-video-select-dropdown .ant-select-item {
  color: var(--ant-color-text) !important;
  border-radius: 6px !important;
}
.story-gen-video-select-dropdown .ant-select-item-option-active:not(.ant-select-item-option-disabled) {
  background: var(--ant-color-fill-tertiary) !important;
}
.story-gen-video-select-dropdown .ant-select-item-option-selected:not(.ant-select-item-option-disabled) {
  background: var(--ant-color-fill-tertiary) !important;
  color: var(--ant-color-text) !important;
  font-weight: 500;
}
`

registerGlobalStyle('components/steps/storyboard-generate-modal-video-model-icon-wrap-styles', OwnStyles)
