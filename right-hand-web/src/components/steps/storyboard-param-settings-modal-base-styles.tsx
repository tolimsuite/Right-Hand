import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.storyboard-param-settings-modal .ant-modal-body {
  padding: 0 !important;
}
.spsm-inner {
  color: var(--ant-color-text);
  height: 698px;
  max-height: calc(100vh - 80px);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  background: var(--ant-color-bg-container);
}
.spsm-header {
  flex-shrink: 0;
  min-height: 56px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 16px 16px;
}
.spsm-title {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: var(--ant-color-text);
}
.spsm-close {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: var(--ant-color-text-secondary);
  cursor: pointer;
  font-size: 14px;
}
.spsm-close:hover {
  color: var(--ant-color-text);
  background: var(--ant-color-fill-secondary);
}
.spsm-body {
  flex: 1 1 auto;
  min-height: 0;
  display: grid;
  grid-template-columns: 66% 31%;
  gap: 24px;
  overflow: hidden;
  padding: 0 16px;
}
.spsm-left {
  display: flex;
  flex-direction: column;
  min-height: 0;
}
.spsm-upload-row {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: 8px;
  margin-bottom: 14px;
  flex-shrink: 0;
  width: 100%;
}
.spsm-upload-btn {
  display: flex;
  min-width: 0;
  height: 46px;
  padding: 4px 6px;
  align-items: center;
  justify-content: center;
  flex-direction: column;
  gap: 2px;
  border-radius: 8px;
  border: 1px dashed var(--ant-color-border-secondary);
  background: var(--ant-color-bg-layout);
  cursor: pointer;
  font-size: 12px;
  white-space: nowrap;
  transition: border-color 0.15s ease, color 0.15s ease;
}
.spsm-upload-btn img {
  width: 16px;
  height: 16px;
  flex-shrink: 0;
}
.spsm-upload-btn div {
  max-width: 100%;
  overflow: hidden;
  color: var(--ant-color-text-light-solid) !important;
  line-height: 16px;
  text-overflow: ellipsis;
}
.spsm-upload-btn:hover {
  border-color: var(--ant-color-primary-border);
  color: var(--ant-color-text-light-solid);
}
.spsm-hidden-scrollbar {
  scrollbar-width: none;
  -ms-overflow-style: none;
}
.spsm-hidden-scrollbar::-webkit-scrollbar {
  display: none;
}
.spsm-grid-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  background: var(--ant-color-bg-layout);
  padding: 12px;
  box-sizing: border-box;
  border-radius: 8px;
}
.spsm-grid {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 12px;
}
.spsm-grid-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 120px;
  font-size: 14px;
}
.spsm-grid-empty span {
  color: var(--ant-color-text-secondary) !important;
}
.spsm-grid-item {
  position: relative;
  border-radius: 8px;
  overflow: hidden;
  border: 1px solid var(--ant-color-border-secondary);
  cursor: pointer;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
  height: 140px;
  padding: 4px;
  box-sizing: border-box;
}
.spsm-grid-item:hover {
  border-color: var(--ant-color-primary-border);
}
.spsm-grid-item .ant-image {
  width: 100%;
  object-fit: cover;
  height: 106px;
}
.spsm-grid-item .ant-image .ant-image-img {
  height: 100%;
  border-radius: 8px;
}
.spsm-grid-item--selected {
  border: 1px solid var(--ant-color-primary-border);
  box-shadow: none;
}
.spsm-grid-select {
  position: absolute;
  top: 8px;
  right: 8px;
  width: 24px;
  height: 24px;
  object-fit: contain;
  pointer-events: none;
  z-index: 2;
}
.spsm-grid-img {
  width: 100%;
  aspect-ratio: 1;
  object-fit: cover;
  display: block;
}
.spsm-grid-name {
  display: block;
  padding: 6px 6px 4px 0;
  font-size: 12px;
  color: var(--ant-color-text-secondary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  text-align: left;
}
.spsm-grid-remove {
  position: absolute;
  top: 4px;
  right: 4px;
  width: 18px;
  height: 18px;
  padding: 0;
  line-height: 16px;
  font-size: 14px;
  border: none;
  border-radius: 4px;
  background: var(--ant-color-bg-layout);
  color: var(--ant-color-text);
  cursor: pointer;
  z-index: 2;
}
`

registerGlobalStyle('components/steps/storyboard-param-settings-modal-base-styles', OwnStyles)
