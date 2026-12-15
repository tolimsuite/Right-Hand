import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.storyboard-generate-modal .ant-modal-header {
  padding-bottom: 0.25rem;
}
.storyboard-generate-modal .ant-modal-footer {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 0.5rem;
}
.storyboard-generate-modal.storyboard-generate-modal--figma .ant-modal-content {
  padding: 0 !important;
  overflow: hidden;
  border-radius: 12px;
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
  box-shadow: var(--ant-box-shadow);
}
.storyboard-generate-modal.storyboard-generate-modal--figma .ant-modal-header {
  margin: 0;
  padding: 1.25rem 1.5rem 0.75rem;
  border-bottom: none !important;
  background: var(--ant-color-bg-container);
}
.storyboard-generate-modal.storyboard-generate-modal--figma .ant-modal-title {
  width: 100%;
}
.storyboard-generate-modal.storyboard-generate-modal--figma .modal-title-watermark__bg {
  opacity: 0.2;
}
.storyboard-generate-modal.storyboard-generate-modal--figma .ant-modal-close {
  top: 1rem;
  inset-inline-end: 1rem;
  color: var(--ant-color-text);
}
.storyboard-generate-modal.storyboard-generate-modal--figma .ant-modal-close:hover {
  color: var(--ant-color-primary);
}
.storyboard-generate-modal.storyboard-generate-modal--figma .ant-modal-body {
  padding: 0 !important;
  background: var(--ant-color-bg-container);
}
.storyboard-generate-modal .modal-header {
  padding-right: 0.5rem;
}
.storyboard-generate-modal .modal-title {
  font-size: 1.125rem;
  font-weight: 600;
  color: var(--ant-color-text);
  display: block;
}
.storyboard-generate-modal .modal-subtitle {
  font-size: 0.8125rem;
  color: var(--ant-color-text-secondary);
  margin: 0.25rem 0 0;
}
.storyboard-generate-modal .modal-body {
  padding: 0.5rem 0 1rem;
}
.storyboard-generate-modal .form-section {
  margin-bottom: 1.25rem;
}
.storyboard-generate-modal .form-section:last-child {
  margin-bottom: 0;
}
.storyboard-generate-modal .form-label {
  font-size: 0.875rem;
  font-weight: 500;
  color: var(--ant-color-text);
  margin-bottom: 0.5rem;
}
.storyboard-generate-modal .agent-card {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  padding: 0.75rem 1rem;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: var(--ant-border-radius-lg);
  background: var(--ant-color-bg-layout);
  cursor: pointer;
  transition: all 0.2s;
}
.storyboard-generate-modal .agent-card:hover {
  border-color: color-mix(in srgb, var(--ant-color-primary) 36%, transparent);
  background: var(--ant-color-fill-secondary);
}
.storyboard-generate-modal .agent-icon {
  width: 40px;
  height: 40px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--ant-color-bg-container);
  border-radius: var(--ant-border-radius);
  color: var(--ant-color-text-secondary);
  font-size: 1.25rem;
}
.storyboard-generate-modal .agent-info {
  flex: 1;
  min-width: 0;
}
.storyboard-generate-modal .agent-name {
  font-weight: 600;
  color: var(--ant-color-text);
  margin-bottom: 0.25rem;
}
.storyboard-generate-modal .agent-desc {
  font-size: 0.8125rem;
  color: var(--ant-color-text-secondary);
  line-height: 1.4;
}
.storyboard-generate-modal .agent-arrow {
  color: var(--ant-color-text-secondary);
  font-size: 0.75rem;
}
.storyboard-generate-modal .shot-density-options {
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
}
.storyboard-generate-modal .shot-density-card {
  padding: 0.75rem 1rem;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: var(--ant-border-radius-lg);
  background: var(--ant-color-bg-layout);
  cursor: pointer;
  transition: all 0.2s;
}
.storyboard-generate-modal .shot-density-card:hover {
  border-color: color-mix(in srgb, var(--ant-color-primary) 36%, transparent);
  background: var(--ant-color-fill-secondary);
}
.storyboard-generate-modal .shot-density-card.active {
  border-color: var(--ant-color-primary);
  background: var(--ant-color-fill-tertiary);
  box-shadow: var(--ant-box-shadow);
}
.storyboard-generate-modal .shot-density-name {
  font-weight: 600;
  margin-bottom: 0.25rem;
  color: var(--ant-color-text);
}
.storyboard-generate-modal .shot-density-desc {
  font-size: 0.8125rem;
  line-height: 1.4;
  color: var(--ant-color-text-secondary);
}
.storyboard-generate-modal .shot-density-card.active .shot-density-name,
.storyboard-generate-modal .shot-density-card.active .shot-density-desc {
  color: var(--ant-color-text);
}
.storyboard-generate-modal .shot-density-card.active .shot-density-desc {
  color: var(--ant-color-text-secondary);
  opacity: 1;
}
.storyboard-generate-modal .video-model-options {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 0.75rem;
}
.storyboard-generate-modal .video-model-card {
  padding: 0.75rem 1rem;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: var(--ant-border-radius-lg);
  background: var(--ant-color-bg-layout);
  cursor: pointer;
  transition: all 0.2s;
  position: relative;
}
.storyboard-generate-modal .video-model-card:hover {
  border-color: color-mix(in srgb, var(--ant-color-primary) 36%, transparent);
  background: var(--ant-color-fill-secondary);
}
.storyboard-generate-modal .video-model-card.active {
  border-color: var(--ant-color-primary);
  background: var(--ant-color-fill-tertiary);
  box-shadow: var(--ant-box-shadow);
}
.storyboard-generate-modal .video-model-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 0.35rem;
}
.storyboard-generate-modal .video-model-tag {
  font-size: 0.6875rem;
  color: color-mix(in srgb, var(--ant-color-primary) 36%, transparent);
  background: var(--ant-color-fill-tertiary);
  padding: 0.1rem 0.35rem;
  border-radius: var(--ant-border-radius-sm);
}
`

registerGlobalStyle('components/steps/storyboard-generate-modal-base-styles', OwnStyles)
