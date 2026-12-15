import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.cvfm-filmstrip__placeholder.is-loading::after,
.cvfm-filmstrip.is-loading .cvfm-filmstrip__placeholder::after {
  content: '';
  position: absolute;
  inset: 0;
  background: var(--ant-color-bg-container);
  transform: translateX(-120%);
  animation: cvfm-filmstrip-shimmer 1.4s ease-in-out infinite;
}
@keyframes cvfm-filmstrip-shimmer {
  0% {
    transform: translateX(-120%);
  }
  100% {
    transform: translateX(120%);
  }
}
.cvfm-filmstrip__playhead {
  position: absolute;
  z-index: 2;
  top: -5px;
  bottom: -5px;
  width: 2px;
  background: var(--ant-color-success);
  pointer-events: none;
  transform: translateX(-1px);
  transition: left 80ms linear;
  will-change: left;
  box-shadow: none;
}
.cvfm-filmstrip__playhead::before {
  position: absolute;
  top: 0;
  left: 50%;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: var(--ant-color-success);
  content: '';
  transform: translate(-50%, -50%);
}
.cvfm-filmstrip__input {
  position: absolute;
  z-index: 3;
  inset: 0;
  width: 100%;
  height: 100%;
  margin: 0;
  cursor: pointer;
  opacity: 0;
}
.cvfm-filmstrip__input:disabled {
  cursor: not-allowed;
}
.cvfm-time {
  width: 72px;
  flex-shrink: 0;
  color: var(--ant-color-text-secondary);
  font-variant-numeric: tabular-nums;
  font-size: 12px;
}
.cvfm-empty {
  display: flex;
  min-height: 430px;
  flex: 1 1 auto;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: var(--ant-color-text-secondary);
}
.cvfm-empty p {
  margin: 14px 0 4px;
  color: var(--ant-color-text);
  font-size: 16px;
}
.cvfm-empty span {
  font-size: 13px;
}
.cvfm-footer {
  display: flex;
  flex-shrink: 0;
  justify-content: flex-end;
  gap: 12px;
  padding-top: 14px;
  border-top: 1px solid var(--ant-color-border-secondary);
}
.cvfm-cancel-btn,
.cvfm-confirm-btn {
  min-width: 96px;
  height: 36px;
  border-radius: 8px;
}
@media (max-width: 760px) {
  .cvfm-content {
    min-height: 440px;
  }
  .cvfm-preview {
    min-height: 240px;
  }
  .cvfm-time {
    display: none;
  }
  .cvfm-boundary-btn {
    padding: 0 8px;
  }
}
@media (max-height: 820px) {
  .cvfm-content {
    min-height: 0;
    gap: 12px;
  }
  .cvfm-preview {
    min-height: 220px;
  }
  .cvfm-preview__video {
    height: min(38vh, 320px);
  }
}
.capture-video-frame-modal-wrap .ant-modal {
  max-width: calc(100vw - 24px);
}
.capture-video-frame-modal-wrap .ant-modal-body {
  max-height: calc(100vh - 120px);
  overflow-y: auto;
}
`

registerGlobalStyle('components/steps/capture-video-frame-modal-cvfm-filmstrip-placeholder-styles', OwnStyles)
