import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.agent-thinking-process {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin: 8px 0 10px;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  line-height: 1.45;
}
.agent-thinking-process.is-live {
  color: var(--ant-color-text-secondary);
}
.agent-thinking-process.is-complete {
  margin-top: 6px;
}
.agent-thinking-process.is-collapsible > summary {
  display: flex;
  align-items: center;
  gap: 6px;
  list-style: none;
  cursor: pointer;
  user-select: none;
  color: var(--ant-color-text-secondary);
}
.agent-thinking-process.is-collapsible > summary::-webkit-details-marker {
  display: none;
}
.agent-thinking-process.is-collapsible > summary .agent-thinking-process__chevron {
  margin-left: auto;
  color: var(--ant-color-text-tertiary);
  font-size: 10px;
  transition: transform 0.18s ease;
}
.agent-thinking-process.is-collapsible[open] > summary .agent-thinking-process__chevron {
  transform: rotate(180deg);
}
.agent-thinking-process__body {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding-top: 8px;
}
.agent-thinking-process__reasoning-viewport {
  margin-top: 4px;
  min-width: 0;
}
.agent-thinking-process__reasoning-viewport.is-live {
  height: 148px;
  overflow-x: hidden;
  overflow-y: auto;
  overscroll-behavior: contain;
  scrollbar-width: none;
  -ms-overflow-style: none;
}
.agent-thinking-process__reasoning-viewport.is-live::-webkit-scrollbar {
  display: none;
  width: 0;
  height: 0;
}
.agent-thinking-process__reasoning-viewport.is-complete {
  max-height: none;
  overflow: visible;
}
.agent-thinking-process__reasoning {
  padding: 6px 2px 2px;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  line-height: 1.55;
  white-space: pre-wrap;
  word-break: break-word;
}
.agent-thinking-process__reasoning.is-live {
  color: var(--ant-color-text);
}
.agent-thinking-process__summary {
  margin: 0 0 2px;
  color: var(--ant-color-text-tertiary);
  font-size: 11px;
}
.agent-thinking-step {
  display: flex;
  align-items: center;
  gap: 8px;
  min-height: 24px;
  padding: 2px 0;
}
.agent-thinking-step.is-active {
  color: var(--ant-color-text);
}
.agent-thinking-step__icon {
  display: grid;
  width: 14px;
  height: 14px;
  flex: 0 0 14px;
  place-items: center;
  color: var(--ant-color-text-tertiary);
  font-size: 12px;
}
.agent-thinking-step.is-active .agent-thinking-step__icon {
  color: var(--ant-color-text-secondary);
}
.agent-thinking-step__label {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.agent-thinking-step__label.is-shimmer {
  color: var(--ant-color-text-secondary);
  background-image: linear-gradient(90deg, var(--ant-color-text-tertiary) 0%, var(--ant-color-text-tertiary) 35%, var(--ant-color-text) 50%, var(--ant-color-text-tertiary) 65%, var(--ant-color-text-tertiary) 100%);
  background-size: 220% 100%;
  background-clip: text;
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
  animation: agent-thinking-label-shimmer 2.6s ease-in-out infinite;
}
@keyframes agent-thinking-label-shimmer {
  0% {
    background-position: 120% 0;
  }
  100% {
    background-position: -120% 0;
  }
}
@media (prefers-reduced-motion: reduce) {
  .agent-thinking-step__label.is-shimmer {
    animation: none;
    background: none;
    -webkit-text-fill-color: currentColor;
    color: var(--ant-color-text);
  }
}
.agent-thinking-step__duration {
  flex: 0 0 auto;
  color: var(--ant-color-text-tertiary);
  font-size: 11px;
  font-variant-numeric: tabular-nums;
}
.agent-thinking-process__organizing {
  display: flex;
  align-items: center;
  gap: 8px;
  min-height: 24px;
  color: var(--ant-color-text);
}
.agent-thinking-process__organizing .agent-thinking-step__icon {
  color: var(--ant-color-text-secondary);
}
.agent-thinking-process__organizing .agent-thinking-step__duration {
  color: var(--ant-color-text-tertiary);
}
.agent-thinking-process__organizing .agent-thinking-step__duration::before {
  content: '·';
  margin-right: 4px;
}
.agent-chat-message .agent-thinking-process {
  margin: 4px 0 8px;
}
.story-agent-document .agent-thinking-process {
  margin: 0 12px 12px;
}
.story-agent-document .agent-thinking-process.is-collapsible > summary {
  padding: 0 2px;
}
.story-agent-document .agent-thinking-process__body {
  padding: 4px 2px 0;
}
`

registerGlobalStyle('components/share/agent-conversation/agent-thinking-process-styles', OwnStyles)
