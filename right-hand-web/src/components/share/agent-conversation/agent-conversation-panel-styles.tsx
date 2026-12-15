import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'
import '../composer-send/home-composer-flow-styles'
import './agent-thinking-styles'

const OwnStyles = createGlobalStyle`
.agent-conversation-panel {
  display: flex;
  min-width: 0;
  min-height: 0;
  flex: 1;
  flex-direction: column;
}
.agent-conversation-panel__surface {
  display: flex;
  min-height: 0;
  flex: 1;
  flex-direction: column;
  overflow: hidden;
  background: var(--ant-color-bg-container);
  backdrop-filter: none;
}
.agent-conversation-panel__header {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-height: 52px;
  padding: 12px;
}
.agent-conversation-panel__brand {
  display: flex;
  align-items: center;
  gap: 8px;
}
.agent-conversation-panel__brand-icon,
.story-script-agent-panel__brand-icon {
  display: block;
  width: 28px;
  height: 28px;
  overflow: hidden;
}
.agent-conversation-panel__brand-icon.liquid-orb .liquid-orb__halo,
.story-script-agent-panel__brand-icon.liquid-orb .liquid-orb__halo {
  inset: -10%;
  filter: blur(6px);
  opacity: 0.45;
}
.agent-conversation-panel__brand strong,
.story-script-agent-panel__brand strong {
  color: var(--ant-color-text);
  font-size: 14px;
  font-weight: 650;
}
.agent-conversation-panel__header-actions {
  display: flex;
  align-items: center;
  gap: 4px;
  margin-left: auto;
}
.agent-conversation-panel__header button,
.story-script-agent-panel__header button {
  display: grid;
  width: 28px;
  height: 28px;
  place-items: center;
  padding: 0;
  border: 0;
  background: transparent;
  cursor: pointer;
}
.agent-conversation-panel__header button:focus-visible,
.story-script-agent-panel__header button:focus-visible {
  border-radius: 7px;
  outline: 2px solid var(--ant-color-primary);
  outline-offset: 2px;
}
.agent-conversation-panel__messages {
  min-height: 0;
  flex: 1;
  padding: 8px 12px 12px;
}
.agent-conversation-panel__composer {
  flex: 0 0 auto;
  padding: 16px;
}
.agent-conversation-panel__input-wrap {
  box-sizing: border-box;
  height: 122px;
  display: flex;
  flex-direction: column;
  border-radius: 16px;
  background: var(--ant-color-fill-tertiary);
}
.agent-conversation-panel__input-wrap.has-context-chips,
.story-script-agent-panel__input-wrap.has-context-chips {
  height: 168px;
}
.agent-conversation-panel__input-wrap textarea {
  display: block;
  width: 100%;
  min-height: 0;
  flex: 1;
  resize: none;
  padding: 14px 16px 48px;
  color: var(--ant-color-text);
  border: 0;
  outline: 0;
  background: transparent;
  font-family: inherit;
  font-size: 14px;
  line-height: 20px;
}
.agent-conversation-panel__input-wrap textarea::placeholder {
  color: var(--ant-color-text-secondary);
}
.agent-conversation-panel__composer-tools {
  position: absolute;
  z-index: 3;
  right: 12px;
  bottom: 12px;
  left: 12px;
  display: flex;
  align-items: center;
  justify-content: flex-end;
}
.agent-conversation-panel__send {
  display: grid;
  width: 32px;
  height: 32px;
  padding: 0;
  place-items: center;
  border: 0;
  border-radius: 16px;
  background: transparent;
  cursor: pointer;
}
.agent-conversation-panel__send:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.agent-conversation-panel__chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  padding: 0 16px 8px;
}
.agent-conversation-panel__chip {
  display: inline-flex;
  align-items: center;
  max-width: 100%;
  padding: 4px 8px;
  overflow: hidden;
  color: var(--ant-color-text);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  background: var(--ant-color-fill-tertiary);
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 12px;
  cursor: pointer;
}
.agent-conversation-empty {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 18px 8px 8px;
  color: var(--ant-color-text-secondary);
}
.agent-conversation-empty strong {
  color: var(--ant-color-text);
  font-size: 14px;
}
.agent-conversation-empty__skills {
  display: grid;
  gap: 6px;
}
.agent-conversation-empty__skills button {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 2px;
  padding: 10px;
  color: var(--ant-color-text);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 10px;
  background: var(--ant-color-fill-tertiary);
  text-align: left;
  cursor: pointer;
}
.agent-conversation-empty__skills small {
  color: var(--ant-color-text-secondary);
  font-size: 12px;
}
`

registerGlobalStyle('components/share/agent-conversation/agent-conversation-panel-styles', OwnStyles)
