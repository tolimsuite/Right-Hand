import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.audio-picker-modal {
  --audio-picker-gutter: clamp(14px, 2vw, 20px);
  --audio-picker-header-size: 60px;
  --audio-picker-close-size: 32px;
}
.audio-picker-modal.ant-modal :is(.ant-modal-container, .ant-modal-content) {
  display: flex;
  flex-direction: column;
  max-height: calc(100dvh - 32px);
  padding: 0;
  overflow: hidden;
  border-radius: var(--ant-border-radius-lg);
  background: var(--ant-color-bg-container);
}
.audio-picker-modal.ant-modal .ant-modal-header {
  display: flex;
  flex: none;
  align-items: center;
  min-height: var(--audio-picker-header-size);
  margin: 0;
  padding: 0 !important;
  border: 0;
  background: transparent;
}
.audio-picker-modal.ant-modal .ant-modal-title {
  padding-inline: var(--audio-picker-gutter);
  color: var(--ant-color-text);
  font-size: 18px;
  font-weight: 600;
  line-height: 1.4;
}
.audio-picker-modal.ant-modal .ant-modal-close {
  inset-block-start: calc((var(--audio-picker-header-size) - var(--audio-picker-close-size)) / 2);
  inset-inline-end: var(--audio-picker-gutter);
  width: var(--audio-picker-close-size);
  height: var(--audio-picker-close-size);
  color: var(--ant-color-text-secondary);
}
.audio-picker-modal.ant-modal .ant-modal-body {
  min-height: 0;
  overflow-y: auto;
  padding: 0 var(--audio-picker-gutter) var(--audio-picker-gutter);
}
`

registerGlobalStyle('components/steps/audio-picker-modal-styles', OwnStyles)
