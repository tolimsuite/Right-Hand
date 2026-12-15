import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.batch-generate-storyboard-modal .ant-modal-content {
  padding: 0 !important;
  border-radius: 4px;
  overflow: hidden;
  background: var(--ant-color-bg-container);
  border: 1px solid var(--ant-color-border-secondary);
}
.batch-generate-storyboard-modal .ant-modal-header {
  display: none;
}
.batch-generate-storyboard-modal .ant-modal-body {
  padding: 0 !important;
}
.bgsm {
  color: var(--ant-color-text);
  height: 698px;
  max-height: 698px;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  box-sizing: border-box;
}
.bgsm-header {
  flex-shrink: 0;
  height: 56px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}
.bgsm-title-wrap {
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 10px;
}
.bgsm-title {
  margin: 0;
  font-size: 18px;
  line-height: 24px;
  font-weight: 600;
  color: var(--ant-color-text);
}
.bgsm-subtitle {
  margin: 0;
  font-size: 12px;
  color: var(--ant-color-text-secondary);
}
.bgsm-close {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  padding: 0;
  border: none;
  border-radius: 4px;
  background: transparent;
  color: var(--ant-color-text-secondary);
  cursor: pointer;
  font-size: 24px;
  flex-shrink: 0;
}
.bgsm-close:hover {
  color: var(--ant-color-primary);
}
.bgsm-toolbar {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  gap: 16px;
  padding-bottom: 14px;
}
.bgsm-check-icon {
  width: 24px;
  height: 24px;
  display: block;
  object-fit: contain;
  flex-shrink: 0;
  pointer-events: none;
}
.bgsm-select-all {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 0;
  border: none;
  background: transparent;
  cursor: pointer;
  user-select: none;
  color: inherit;
}
.bgsm-select-all-text {
  font-size: 14px;
  color: var(--ant-color-text);
}
.bgsm-pending {
  font-size: 14px;
  color: var(--ant-color-primary);
}
.bgsm-pending--muted {
  color: var(--ant-color-text);
}
.bgsm-body {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
  scrollbar-width: none;
  -ms-overflow-style: none;
}
.bgsm-body::-webkit-scrollbar {
  display: none;
}
.bgsm-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
}
.bgsm-grid .ant-tooltip {
  display: contents;
}
.bgsm-card {
  position: relative;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 6px;
  background: var(--ant-color-bg-container);
  overflow: hidden;
  cursor: pointer;
  transition: border-color 0.2s ease, box-shadow 0.2s ease, opacity 0.2s ease;
}
.bgsm-card:hover:not(.bgsm-card--disabled):not(.bgsm-card--selected) {
  border-color: var(--ant-color-primary-border);
}
.bgsm-card--selected {
  border-color: var(--ant-color-primary-border);
  box-shadow: none;
}
.bgsm-card--disabled {
  cursor: not-allowed;
  opacity: 0.85;
}
.bgsm-card-media {
  position: relative;
  height: 165px;
  background: var(--ant-color-bg-container);
  overflow: hidden;
}
.bgsm-card-media .shimmer-image,
.bgsm-card-media .shimmer-video {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
}
.bgsm-card-img,
.bgsm-card-media .bgsm-card-img,
.bgsm-card-media video {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.bgsm-card-empty {
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  font-size: 14px;
  padding: 8px;
  text-align: center;
}
.bgsm-card-empty__icon {
  opacity: 0.75;
}
.bgsm-card-select {
  position: absolute;
  top: 4px;
  right: 4px;
  width: 24px;
  height: 24px;
  display: block;
  object-fit: contain;
  pointer-events: none;
  z-index: 2;
}
.bgsm-card-meta {
  padding: 8px;
  background: var(--ant-color-bg-layout);
}
`

registerGlobalStyle('components/steps/batch-generate-storyboard-modal-base-styles', OwnStyles)
