import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.create-first-step-wrap .ant-modal-content {
  background: transparent !important;
  box-shadow: none !important;
  padding: 0 !important;
}
.create-first-step-wrap .ant-modal-container {
  padding: 0 !important;
}
.create-first-step-wrap .ant-modal-body {
  padding: 0 !important;
}
.create-first-step-wrap .modal-shell {
  position: relative;
  width: 1100px;
  height: 698px;
  max-height: calc(100dvh - 80px);
  background: var(--ant-color-bg-container);
  border-radius: 8px;
  color: var(--ant-color-text);
  overflow: hidden;
  display: flex;
  flex-direction: column;
}
.create-first-step-wrap .close-btn {
  position: absolute;
  top: 22px;
  right: 24px;
  border: none;
  background: transparent;
  color: var(--ant-color-text);
  cursor: pointer;
  z-index: 2;
  font-size: 18px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
}
.create-first-step-wrap .close-btn.is-disabled {
  opacity: 0.45;
  pointer-events: none;
  cursor: not-allowed;
}
.create-first-step-wrap .modal-title {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 16px 16px 0;
  height: 54px;
  box-sizing: border-box;
  line-height: 54px;
  flex-shrink: 0;
}
.create-first-step-wrap .modal-body {
  flex: 1 1 auto;
  min-height: 0;
  padding: 16px 21px 0;
  box-sizing: border-box;
  overflow: hidden;
}
.create-first-step-wrap .modal-body .create-first-step-form {
  height: 100%;
  min-height: 0;
}
.create-first-step-wrap .modal-body .left-panel,
.create-first-step-wrap .modal-body .right-panel {
  height: 100%;
  border-color: var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
  border-radius: 8px;
}
.create-first-step-wrap .modal-actions {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
  padding: 16px 24px;
  flex-shrink: 0;
  background: var(--ant-color-bg-container);
}
.create-first-step-wrap .btn {
  height: 40px;
  border-radius: 10px;
  padding: 0 24px;
  border: 1px solid var(--ant-color-border-secondary);
  cursor: pointer;
  font-size: 16px;
  line-height: 22px;
}
.create-first-step-wrap .btn-secondary {
  background: var(--ant-color-bg-layout);
  color: var(--ant-color-text);
}
.create-first-step-wrap .btn-secondary.is-disabled {
  opacity: 0.45;
  pointer-events: none;
  cursor: not-allowed;
}
.create-first-step-wrap .btn-primary {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  background: var(--ant-color-primary);
  color: var(--ant-color-text-light-solid);
  border: none;
}
.create-first-step-wrap .btn-primary:disabled {
  opacity: 0.85;
  cursor: not-allowed;
}
.create-first-step-wrap .btn-loading-icon {
  font-size: 16px;
}
`

registerGlobalStyle('components/steps/create-first-step-modal-styles', OwnStyles)
