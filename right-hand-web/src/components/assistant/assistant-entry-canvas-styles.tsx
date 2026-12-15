import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.assistant-entry.canvas-assistant-panel .assistant-entry-header,
.assistant-entry.canvas-assistant-panel .assistant-toolbar {
  padding: 10px 14px;
  gap: 6px;
}
.assistant-entry-header .ant-btn {
  border: 0;
  border-radius: 8px;
  box-shadow: none;
}
.assistant-entry-header .ant-btn[aria-pressed="false"] {
  background: transparent;
  color: var(--ant-color-text-secondary);
}
.assistant-entry-header .ant-btn[aria-pressed="true"] {
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text);
}
.assistant-entry .assistant-toolbar .canvas-dropdown-popover__trigger {
  min-width: 0;
  flex: 1;
}
.assistant-entry-history {
  display: flex;
  align-items: center;
  gap: 7px;
  min-width: 0;
  max-width: 100%;
  min-height: 32px;
  padding: 5px 9px;
  border: 0;
  border-radius: 8px;
  color: var(--ant-color-text);
  background: var(--ant-color-fill-tertiary);
  cursor: pointer;
}
.assistant-entry-history > span:last-child {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.assistant-entry-history:disabled {
  opacity: 0.5;
  cursor: default;
}
.assistant-panel--canvas-layout .assistant-thread > .assistant-card {
  border: 0;
  border-top: 1px solid var(--ant-color-border-secondary);
  border-radius: 0;
  padding: 14px 0 0;
}
.assistant-panel--canvas-layout .assistant-conversation-message.is-user {
  margin-inline-start: 0;
}
.assistant-panel--canvas-layout .assistant-composer .composer-send-button__glyph {
  width: 28px;
  height: 28px;
}
.assistant-entry .story-agent-user-message > p {
  padding: 11px 15px;
  border-radius: 16px 16px 4px 16px;
  background: var(--ant-color-fill-secondary);
}
.assistant-entry .story-agent-assistant-message__bubble {
  border: 0;
  background: transparent;
}
@media (max-width: 767px) {
  .assistant-entry-history {
    min-height: 44px;
  }
}
`

registerGlobalStyle('components/assistant/assistant-entry-canvas-styles', OwnStyles)
