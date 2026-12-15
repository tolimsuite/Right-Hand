import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.agent-paused-runtime-notice {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin: 4px 0 2px;
  padding: 12px 14px;
  color: var(--ant-color-text);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 12px;
  background: var(--ant-color-bg-elevated);
}
.agent-paused-runtime-notice__copy {
  min-width: 0;
  flex: 1 1 auto;
}
.agent-paused-runtime-notice__copy strong {
  display: block;
  color: var(--ant-color-text);
  font-size: 13px;
  font-weight: 600;
  line-height: 1.4;
}
.agent-paused-runtime-notice__copy p {
  margin: 4px 0 0;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  line-height: 1.5;
}
.agent-paused-runtime-notice__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.agent-paused-runtime-notice__resume,
.agent-paused-runtime-notice__stop {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  gap: 6px;
  min-height: 32px;
  padding: 0 14px;
  color: var(--ant-color-text-light-solid);
  border: 0;
  border-radius: 8px;
  background: var(--ant-color-primary);
  cursor: pointer;
  font-size: 13px;
  font-weight: 500;
  line-height: 1;
  transition: filter 0.18s ease, opacity 0.18s ease;
}
.agent-paused-runtime-notice__stop {
  color: var(--ant-color-text);
  border: 1px solid var(--ant-color-border);
  background: transparent;
}
.agent-paused-runtime-notice__resume:hover:not(:disabled),
.agent-paused-runtime-notice__stop:hover:not(:disabled) {
  filter: brightness(1.08);
}
.agent-paused-runtime-notice__resume:disabled,
.agent-paused-runtime-notice__stop:disabled {
  cursor: not-allowed;
  opacity: 0.5;
}
.agent-paused-runtime-notice__resume .anticon,
.agent-paused-runtime-notice__stop .anticon {
  font-size: 11px;
}
@media (max-width: 420px) {
  .agent-paused-runtime-notice {
    flex-direction: column;
    align-items: stretch;
  }
  .agent-paused-runtime-notice__resume,
  .agent-paused-runtime-notice__stop {
    width: 100%;
  }
}
`

registerGlobalStyle('components/share/agent-conversation/agent-paused-runtime-notice-styles', OwnStyles)
