import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.select-scene-image-modal-wrap .select-scene-shell {
  color: var(--ant-color-text);
  height: 698px;
  max-height: calc(100vh - 80px);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  background: var(--ant-color-bg-container);
}
.select-scene-image-modal-wrap .select-scene-body {
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  padding: 0 16px;
}
.select-scene-image-modal-wrap .modal-header {
  flex-shrink: 0;
  padding: 12px 16px 0.75rem;
  background: var(--ant-color-bg-container);
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
}
.select-scene-image-modal-wrap .header-top {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 56px;
  padding-right: 32px;
}
.select-scene-image-modal-wrap .select-scene-close {
  position: absolute;
  top: 50%;
  right: 0;
  transform: translateY(-50%);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  padding: 0;
  border: none;
  border-radius: 4px;
  background: transparent;
  color: var(--ant-color-text);
  cursor: pointer;
  font-size: 16px;
}
.select-scene-image-modal-wrap .select-scene-close:hover {
  color: var(--ant-color-primary);
}
.select-scene-image-modal-wrap .header-tabs {
  display: flex;
  justify-content: center;
  width: 100%;
}
.select-scene-image-modal-wrap .import-tab-bar__inner {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 0;
  padding: 6px 16px;
  background: var(--ant-color-fill-tertiary);
  border-radius: 8px;
}
.select-scene-image-modal-wrap .import-tab-bar__inner .h-scroll-tab-bar__track {
  background: var(--ant-color-fill-tertiary);
  border-radius: 8px;
}
.select-scene-image-modal-wrap .import-tab-inner {
  background: var(--ant-color-fill-secondary);
  border-radius: 8px;
  gap: 0;
}
.select-scene-image-modal-wrap .import-tab {
  position: relative;
  margin: 0;
  padding: 0.25rem 1rem;
  border: none;
  border-radius: 8px;
  font-size: 14px;
  font-weight: 500;
  color: var(--ant-color-text);
  cursor: pointer;
  background: transparent;
  flex-shrink: 0;
  white-space: nowrap;
  transition: color 0.2s ease, background 0.2s ease;
}
.select-scene-image-modal-wrap .import-tab:hover {
  color: var(--ant-color-text);
}
.select-scene-image-modal-wrap .import-tab--active {
  background: var(--ant-color-fill-tertiary);
}
.select-scene-image-modal-wrap .import-tab--active span {
  color: var(--ant-color-text) !important;
}
.select-scene-image-modal-wrap .scene-tab-name {
  font-size: 14px;
}
.select-scene-image-modal-wrap .scene-count {
  font-size: 14px;
  color: var(--ant-color-text);
  white-space: nowrap;
}
.select-scene-image-modal-wrap .import-container {
  display: flex;
  flex-direction: column;
  flex: 1 1 auto;
  min-height: 0;
  border-radius: 8px;
  overflow: hidden;
}
.select-scene-image-modal-wrap .content-area {
  flex: 1 1 auto;
  min-height: 0;
  padding: 0 0 1rem;
  overflow-y: auto;
}
.select-scene-image-modal-wrap .empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  flex: 1 1 auto;
  min-height: 160px;
}
.select-scene-image-modal-wrap .empty-icon-wrapper {
  width: 120px;
  height: 120px;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 1.5rem;
}
.select-scene-image-modal-wrap .empty-icon {
  font-size: 4rem;
  color: var(--ant-color-text-tertiary);
}
.select-scene-image-modal-wrap .empty-text {
  color: var(--ant-color-text-secondary);
  font-size: 1rem;
}
.select-scene-image-modal-wrap .images-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
  gap: 1.5rem;
}
.select-scene-image-modal-wrap .image-card {
  position: relative;
  overflow: hidden;
  aspect-ratio: 16 / 9;
  border-radius: 10px;
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-layout);
  cursor: pointer;
  transition: all 0.2s ease;
}
.select-scene-image-modal-wrap .image-card:hover {
  border-color: var(--ant-color-primary-border);
}
.select-scene-image-modal-wrap .image-card.selected {
  border-color: var(--ant-color-primary-border);
  box-shadow: var(--ant-box-shadow);
}
.select-scene-image-modal-wrap .image-wrapper {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  overflow: hidden;
  background: var(--ant-color-bg-layout);
}
.select-scene-image-modal-wrap .scene-image {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.select-scene-image-modal-wrap .scene-image-shimmer {
  width: 100%;
  height: 100%;
}
.select-scene-image-modal-wrap .image-wrapper .shimmer-image {
  width: 100%;
  height: 100%;
}
`

registerGlobalStyle('components/steps/select-scene-image-modal-select-scene-shell-styles', OwnStyles)
