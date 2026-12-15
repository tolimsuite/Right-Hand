import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.agent-response-stopped-divider {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
  margin: 10px 0 2px;
  color: var(--ant-color-text-secondary);
  font-size: 11px;
  line-height: 1.4;
}
.agent-response-stopped-divider::before,
.agent-response-stopped-divider::after {
  content: '';
  flex: 1 1 auto;
  height: 1px;
  background: var(--ant-color-border-secondary);
}
.agent-response-stopped-divider__label {
  flex: 0 0 auto;
  color: var(--ant-color-text-tertiary);
  white-space: nowrap;
}
.story-agent-assistant-message .agent-response-stopped-divider {
  margin-top: 8px;
}
.story-agent-document .agent-response-stopped-divider {
  margin: 0 12px 12px;
}
`

registerGlobalStyle('components/share/agent-conversation/agent-response-stopped-divider-styles', OwnStyles)
