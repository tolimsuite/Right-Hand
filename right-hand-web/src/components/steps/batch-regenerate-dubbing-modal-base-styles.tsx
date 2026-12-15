import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.batch-regenerate-dubbing-modal .ant-modal-content {
  padding: 0 !important;
  border-radius: 4px;
  overflow: hidden;
  background: var(--ant-color-bg-container);
  border: 1px solid var(--ant-color-border-secondary);
}
.batch-regenerate-dubbing-modal .ant-modal-header {
  display: none;
}
.batch-regenerate-dubbing-modal .ant-modal-body {
  padding: 0 !important;
}
.batch-regenerate-dubbing-wrap .brdm {
  color: var(--ant-color-text);
  height: 698px;
  max-height: calc(100vh - 80px);
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.batch-regenerate-dubbing-wrap .brdm-header {
  flex-shrink: 0;
  height: 56px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}
.batch-regenerate-dubbing-wrap .brdm-title {
  margin: 0;
  font-size: 18px;
  line-height: 24px;
  font-weight: 600;
  color: var(--ant-color-text);
}
.batch-regenerate-dubbing-wrap .brdm-close {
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
.batch-regenerate-dubbing-wrap .brdm-close:hover {
  color: var(--ant-color-primary);
}
.batch-regenerate-dubbing-wrap .brdm-toolbar {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  gap: 16px;
  padding-bottom: 14px;
}
.batch-regenerate-dubbing-wrap .brdm-check-icon {
  width: 24px;
  height: 24px;
  display: block;
  object-fit: contain;
  flex-shrink: 0;
  pointer-events: none;
}
.batch-regenerate-dubbing-wrap .brdm-select-all {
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
.batch-regenerate-dubbing-wrap .brdm-select-all-text {
  font-size: 14px;
  color: var(--ant-color-text);
}
.batch-regenerate-dubbing-wrap .brdm-pending {
  font-size: 14px;
  color: var(--ant-color-primary);
}
.batch-regenerate-dubbing-wrap .brdm-body {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
  scrollbar-width: none;
  -ms-overflow-style: none;
}
.batch-regenerate-dubbing-wrap .brdm-body::-webkit-scrollbar {
  display: none;
}
.batch-regenerate-dubbing-wrap .brdm-loading {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 240px;
  font-size: 14px;
  color: var(--ant-color-text-secondary);
}
.batch-regenerate-dubbing-wrap .brdm-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
}
.batch-regenerate-dubbing-wrap .brdm-card {
  position: relative;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 6px;
  background: var(--ant-color-bg-layout);
  overflow: hidden;
  cursor: pointer;
  transition: border-color 0.2s ease, box-shadow 0.2s ease, opacity 0.2s ease;
}
.batch-regenerate-dubbing-wrap .brdm-card:hover:not(.brdm-card--disabled):not(.brdm-card--selected) {
  border-color: var(--ant-color-primary-border);
}
.batch-regenerate-dubbing-wrap .brdm-card--selected {
  border-color: var(--ant-color-primary-border);
  box-shadow: none;
}
.batch-regenerate-dubbing-wrap .brdm-card--disabled {
  cursor: not-allowed;
  opacity: 0.85;
}
.batch-regenerate-dubbing-wrap .brdm-card-media {
  position: relative;
  height: 165px;
  background: var(--ant-color-bg-container);
  overflow: hidden;
}
.batch-regenerate-dubbing-wrap .brdm-card-media .shimmer-video {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
}
.batch-regenerate-dubbing-wrap .brdm-card-media-cover {
  width: 100%;
  height: 165px;
  display: flex;
  align-items: center;
  justify-content: center;
}
.batch-regenerate-dubbing-wrap .brdm-card-img,
.batch-regenerate-dubbing-wrap .brdm-card-media .brdm-card-img,
.batch-regenerate-dubbing-wrap .brdm-card-media video {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.batch-regenerate-dubbing-wrap .brdm-card-placeholder-img {
  opacity: 0.75;
}
.batch-regenerate-dubbing-wrap .brdm-card-select {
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
.batch-regenerate-dubbing-wrap .brdm-card-meta {
  padding: 8px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.batch-regenerate-dubbing-wrap .brdm-card-name {
  font-size: 14px;
  color: var(--ant-color-text);
  line-height: 20px;
  margin-bottom: 2px;
}
`

registerGlobalStyle('components/steps/batch-regenerate-dubbing-modal-base-styles', OwnStyles)
