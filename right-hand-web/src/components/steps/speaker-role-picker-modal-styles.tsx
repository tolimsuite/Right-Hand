import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.speaker-role-picker-wrap .ant-modal-content {
  background: var(--ant-color-bg-container) !important;
  border-radius: 4px !important;
  padding: 0 !important;
  overflow: hidden;
}
.speaker-role-picker-wrap .ant-modal-header {
  display: none !important;
}
.speaker-role-picker-wrap .ant-modal-close {
  color: var(--ant-color-text-secondary) !important;
  top: 12px !important;
  right: 12px !important;
}
.speaker-role-picker-wrap .ant-modal-close:hover {
  color: var(--ant-color-primary) !important;
}
.speaker-role-picker-wrap .ant-modal-body {
  padding: 0 !important;
  background: var(--ant-color-bg-container) !important;
}
.speaker-picker-close {
  font-size: 14px;
}
.speaker-picker-shell {
  display: flex;
  flex-direction: column;
  min-height: 197px;
  padding: 12px 16px 16px;
  color: var(--ant-color-text);
  background: var(--ant-color-fill-tertiary);
}
.speaker-picker-title {
  margin: 0 0 16px;
  font-size: 16px;
  font-weight: 600;
  line-height: 22px;
  color: var(--ant-color-text);
}
.speaker-picker-list {
  display: flex;
  flex-wrap: nowrap;
  gap: 12px;
  min-height: 80px;
  overflow-x: auto;
  padding-bottom: 4px;
  scrollbar-width: none;
  -ms-overflow-style: none;
}
.speaker-picker-list::-webkit-scrollbar {
  display: none;
}
.speaker-picker-item {
  position: relative;
  flex-shrink: 0;
  width: 80px;
  height: 80px;
  padding: 0;
  border: 3px solid transparent;
  border-radius: 12px;
  overflow: hidden;
  background: var(--ant-color-bg-layout);
  cursor: pointer;
  color: inherit;
  transition: border-color 0.2s ease;
}
.speaker-picker-item.is-selected {
  border-color: var(--ant-color-primary-border);
}
.speaker-picker-cover {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  background: var(--ant-color-bg-layout);
}
.speaker-picker-cover--placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
}
.speaker-picker-cover--placeholder img {
  width: 32px;
  height: 32px;
  object-fit: contain;
  opacity: 0.85;
}
.speaker-picker-name {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 24px;
  padding: 2px 4px;
  font-size: 12px;
  line-height: 16px;
  font-weight: 400;
  text-align: center;
  color: var(--ant-color-text);
  background: var(--ant-color-bg-layout);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.speaker-picker-empty {
  width: 100%;
  padding: 16px 0;
  text-align: center;
  color: var(--ant-color-text-secondary);
  font-size: 14px;
}
.speaker-picker-empty p {
  margin: 0;
}
.speaker-picker-footer {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
  margin-top: auto;
  padding-top: 16px;
}
.speaker-picker-btn-cancel {
  background: transparent !important;
  border-color: var(--ant-color-border-secondary) !important;
  color: var(--ant-color-text) !important;
  min-width: 72px;
  height: 32px;
  padding: 0 16px;
  border-radius: 4px !important;
}
.speaker-picker-btn-cancel:hover {
  border-color: var(--ant-color-primary-border) !important;
  color: var(--ant-color-primary) !important;
}
.speaker-picker-btn-ok {
  background: var(--ant-color-bg-container) !important;
  border: none !important;
  color: var(--ant-color-text) !important;
  font-weight: 500;
  min-width: 72px;
  height: 32px;
  padding: 0 16px;
  border-radius: 4px !important;
}
.speaker-picker-btn-ok:hover:not(:disabled) {
  filter: brightness(1.08);
  border: none !important;
  color: var(--ant-color-text) !important;
}
.speaker-picker-btn-ok:disabled {
  opacity: 0.45;
}
`

registerGlobalStyle('components/steps/speaker-role-picker-modal-styles', OwnStyles)
