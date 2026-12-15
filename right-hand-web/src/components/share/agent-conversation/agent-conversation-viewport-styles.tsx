import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.agent-conversation-viewport {
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow-x: hidden;
  overflow-y: auto;
  overscroll-behavior: contain;
  scrollbar-width: none;
}
.agent-conversation-viewport::-webkit-scrollbar {
  display: none;
  width: 0;
  height: 0;
}
.agent-conversation-viewport > * {
  flex: 0 0 auto;
}
.agent-conversation-viewport__history {
  align-self: center;
  padding: 3px 10px;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  line-height: 18px;
  text-align: center;
}
`

registerGlobalStyle('components/share/agent-conversation/agent-conversation-viewport-styles', OwnStyles)
