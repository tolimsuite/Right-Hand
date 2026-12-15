import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.select-scene-image-modal-wrap .image-wrapper .shimmer-image__img.scene-image {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.select-scene-image-modal-wrap .image-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: var(--ant-color-text-tertiary);
  gap: 0.5rem;
}
.select-scene-image-modal-wrap .check-icon {
  font-size: 3rem;
  color: var(--ant-color-text-secondary);
}
.select-scene-image-modal-wrap .image-info {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  z-index: 2;
  display: flex;
  flex-direction: column;
  padding: 4px 8px;
  background: var(--ant-color-bg-layout);
}
.select-scene-image-modal-wrap .image-title {
  font-size: 0.875rem;
  font-weight: 600;
  color: var(--ant-color-text);
  margin: 0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.select-scene-image-modal-wrap .image-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  font-size: 0.75rem;
  color: var(--ant-color-text-secondary);
  line-height: 1;
}
.select-scene-image-modal-wrap .image-source {
  padding: 0;
  background: transparent;
  color: var(--ant-color-text-secondary);
}
.select-scene-image-modal-wrap .image-date {
  color: var(--ant-color-text-secondary);
}
.select-scene-image-modal-wrap .modal-footer {
  flex-shrink: 0;
  display: flex;
  justify-content: space-between;
  align-items: center;
  background: var(--ant-color-bg-container);
  padding: 12px 16px 16px;
}
.select-scene-image-modal-wrap .footer-left,
.select-scene-image-modal-wrap .footer-right {
  display: flex;
  gap: 0.75rem;
}
.select-scene-image-modal-wrap .footer-left .ant-btn {
  min-width: 96px;
  border-radius: 10px;
  height: 28px;
}
.select-scene-image-modal-wrap .footer-right .ant-btn {
  min-width: 96px;
  border-radius: 10px;
  height: 34px;
}
.select-scene-image-modal-wrap .footer-left .ant-btn {
  font-size: 12px;
  border: 1px dashed var(--ant-color-border-secondary);
}
.select-scene-image-modal-wrap .footer-left .ant-btn-default,
.select-scene-image-modal-wrap .footer-right .ant-btn-default {
  background: var(--ant-color-bg-layout);
  color: var(--ant-color-text);
}
.select-scene-image-modal-wrap .footer-right .ant-btn-primary {
  border: none;
  background: var(--ant-color-primary);
}
.ant-modal-wrap.select-scene-image-modal-wrap .ant-modal.select-scene-image-modal .ant-modal-content {
  padding: 0 !important;
  overflow: hidden;
  border-radius: 12px;
  background: var(--ant-color-bg-container);
  box-shadow: var(--ant-box-shadow);
}
.ant-modal-wrap.select-scene-image-modal-wrap .ant-modal.select-scene-image-modal .ant-modal-header {
  display: none !important;
}
.ant-modal-wrap.select-scene-image-modal-wrap .ant-modal.select-scene-image-modal .ant-modal-body {
  padding: 0 !important;
  background: var(--ant-color-bg-container);
}
`

registerGlobalStyle('components/steps/select-scene-image-modal-scene-image-styles', OwnStyles)
