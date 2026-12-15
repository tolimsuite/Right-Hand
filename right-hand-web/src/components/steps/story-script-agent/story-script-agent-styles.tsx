import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.create-page .preview-content.step-story-script {
  overflow: hidden;
}
.story-script-agent-layout {
  --story-script-agent-duration: 300ms;
  position: relative;
  container-type: inline-size;
  display: flex;
  flex: 1;
  width: 100%;
  height: 100%;
  min-width: 0;
  min-height: 0;
  overflow: hidden;
}
.story-script-agent-layout__editor {
  flex: 1 1 auto;
  min-width: 0;
  min-height: 0;
  overflow: hidden;
  transition: filter 0.28s ease;
}
.story-script-agent-panel {
  --story-agent-panel-w: min(440px, 100%);
  display: flex;
  flex-direction: column;
  align-self: stretch;
  height: 100%;
  flex: 0 0 0;
  width: 0;
  min-width: 0;
  min-height: 0;
  margin-left: 0;
  overflow: hidden;
  opacity: 0;
  transform: translateX(28px) scale(0.985);
  transform-origin: right center;
  pointer-events: none;
  transition: flex-basis 0.42s cubic-bezier(0.16, 1, 0.3, 1), width 0.42s cubic-bezier(0.16, 1, 0.3, 1), margin-left 0.42s cubic-bezier(0.16, 1, 0.3, 1), transform 0.42s cubic-bezier(0.16, 1, 0.3, 1), opacity 0.24s ease;
}
.story-script-agent-panel.is-open {
  flex-basis: var(--story-agent-panel-w);
  width: var(--story-agent-panel-w);
  max-width: 100%;
  margin-left: 0;
  opacity: 1;
  transform: translateX(0) scale(1);
  pointer-events: auto;
}
.story-script-agent-panel > .agent-conversation-panel {
  height: 100%;
  min-height: 0;
  flex: 1;
}
.story-script-agent-panel__surface {
  position: relative;
  display: flex;
  flex-direction: column;
  width: 100%;
  max-width: 100%;
  height: 100%;
  min-height: 0;
  overflow: hidden;
  border: 0;
  border-left: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-elevated);
}
.story-script-agent-panel__header {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-height: 40px;
  padding: 0 12px;
}
.story-script-agent-panel__brand {
  display: flex;
  min-width: 0;
  align-items: center;
  gap: 6px;
}
.story-script-agent-panel__brand-icon {
  display: block;
  width: 28px;
  height: 28px;
  flex: 0 0 28px;
  object-fit: contain;
}
.story-script-agent-panel__brand strong {
  color: var(--ant-color-text);
  font-size: 16px;
  font-weight: 400;
  line-height: 22px;
}
.story-script-agent-panel__header > button {
  display: grid;
  width: 20px;
  height: 20px;
  flex: 0 0 20px;
  padding: 0;
  place-items: center;
  border: 0;
  background: transparent;
  cursor: pointer;
}
.story-script-agent-panel__header > button img {
  display: block;
  width: 20px;
  height: 20px;
}
.story-script-agent-panel .sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  margin: -1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
  white-space: nowrap;
  border: 0;
}
.story-script-agent-panel__messages {
  display: flex;
  flex: 1 1 auto;
  min-height: 0;
  flex-direction: column;
  gap: 13px;
  overflow-x: hidden;
  overflow-y: auto;
  padding: 16px 16px 24px;
  scrollbar-width: none;
}
.story-script-agent-panel__messages > * {
  flex: 0 0 auto;
  animation: story-agent-message-enter 0.34s cubic-bezier(0.2, 0.75, 0.25, 1) both;
}
.story-script-agent-panel__messages > .story-agent-empty {
  flex: 1 0 auto;
}
.story-script-agent-panel__messages::-webkit-scrollbar {
  display: none;
  width: 0;
  height: 0;
}
@keyframes story-agent-message-enter {
  from {
    opacity: 0;
    transform: translateY(10px) scale(0.992);
  }
  to {
    opacity: 1;
    transform: translateY(0) scale(1);
  }
}
.story-agent-empty {
  display: flex;
  flex: 1;
  min-height: 250px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 24px;
  text-align: center;
}
.story-agent-empty > img {
  display: block;
  width: 28px;
  height: 28px;
  margin-bottom: 14px;
  object-fit: contain;
}
.story-agent-empty strong {
  color: var(--ant-color-text);
  font-size: 14px;
}
.story-agent-empty p {
  max-width: min(280px, 100%);
  margin: 8px 0 0;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  line-height: 1.65;
}
.story-agent-loading {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  padding: 18px;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
}
.story-agent-loading span {
  width: 4px;
  height: 4px;
  border-radius: 50%;
  background: var(--ant-color-fill-tertiary);
  animation: story-agent-loading-dot 1.15s ease-in-out infinite;
}
.story-agent-loading span:nth-child(2) {
  animation-delay: 0.14s;
}
.story-agent-loading span:nth-child(3) {
  animation-delay: 0.28s;
}
@keyframes story-agent-loading-dot {
  0%,
  70%,
  100% {
    opacity: 0.34;
    transform: translateY(0);
  }
  35% {
    opacity: 1;
    transform: translateY(-3px);
  }
}
.story-agent-user-message {
  max-width: 88%;
  align-self: flex-end;
}
.story-agent-user-message > p {
  margin: 0;
  padding: 10px 12px;
  color: var(--ant-color-text);
  border-radius: 8px;
  background: var(--ant-color-bg-container);
  font-size: 14px;
  line-height: 20px;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.story-agent-assistant-turn {
  display: flex;
  flex-direction: column;
  gap: 8px;
  align-self: stretch;
  min-width: 0;
}
.story-agent-assistant-turn > .agent-thinking-process {
  margin: 0;
}
.story-agent-assistant-message {
  display: flex;
  flex-direction: column;
  gap: 6px;
  max-width: 92%;
  align-self: flex-start;
}
.story-agent-assistant-message__bubble {
  position: relative;
  padding: 10px 12px;
  color: var(--ant-color-text);
  border-radius: 10px;
  background: var(--ant-color-bg-container);
}
.story-agent-assistant-message__bubble > p {
  margin: 0;
  font-size: 14px;
  line-height: 1.65;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.story-agent-assistant-message__bubble.is-placeholder > p {
  color: var(--ant-color-text-secondary);
}
.story-agent-assistant-message__stream-dot {
  position: absolute;
  top: 12px;
  right: 10px;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--ant-color-fill-tertiary);
  box-shadow: none;
  animation: story-agent-pulse 1.5s ease-out infinite;
}
.story-agent-assistant-message__paused-label {
  position: absolute;
  top: 10px;
  right: 10px;
  color: var(--ant-color-text-secondary);
  font-size: 11px;
}
.story-agent-assistant-message__toolbar {
  display: flex;
  justify-content: flex-end;
  padding-left: 2px;
}
.story-agent-assistant-message__toolbar button {
  display: inline-flex;
  width: 28px;
  height: 28px;
  align-items: center;
  justify-content: center;
  padding: 0;
  color: var(--ant-color-text-secondary);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 7px;
  background: var(--ant-color-fill-tertiary);
  cursor: pointer;
}
.story-agent-assistant-message__toolbar button:hover {
  color: var(--ant-color-text);
  border-color: var(--ant-color-border);
}
.story-agent-assistant-message .agent-thinking-process {
  margin: 0 0 2px;
}
.story-agent-reference-quote {
  overflow: hidden;
  border: 1px solid var(--ant-color-border);
  border-radius: 8px;
  background: var(--ant-color-fill-tertiary);
}
.story-agent-reference-quotes {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-bottom: 6px;
}
.story-agent-reference-quote > span {
  display: block;
  padding: 6px 9px 4px;
  color: var(--ant-color-primary);
  font-size: 12px;
}
.story-agent-reference-quote > p {
  display: -webkit-box;
  margin: 0;
  overflow: hidden;
  padding: 0 9px 7px;
  color: var(--ant-color-text);
  font-size: 12px;
  line-height: 1.5;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 3;
}
.story-agent-document {
  position: relative;
  overflow: hidden;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 13px;
  background: var(--ant-color-bg-container);
  box-shadow: none;
}
.story-agent-document .agent-thinking-process {
  margin: 0 16px 10px;
}
.story-agent-document.is-streaming {
  border-color: var(--ant-color-border);
}
.story-agent-document.is-streaming::before {
  position: absolute;
  top: 0;
  left: -45%;
  width: 40%;
  height: 1px;
  background: var(--ant-color-bg-container);
  content: '';
  animation: story-agent-stream-line 1.8s linear infinite;
}
@keyframes story-agent-stream-line {
  to {
    left: 115%;
  }
}
.story-agent-document.is-error {
  border-color: color-mix(in srgb, var(--ant-color-error) 22%, transparent);
}
.story-agent-document__header {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 12px 10px;
  border-bottom: 1px solid var(--ant-color-border-secondary);
}
.story-agent-document__icon {
  display: grid;
  width: 31px;
  height: 31px;
  flex: 0 0 31px;
  place-items: center;
  color: var(--ant-color-primary);
  border-radius: 8px;
  background: var(--ant-color-fill-tertiary);
}
.story-agent-document__identity {
  display: flex;
  min-width: 0;
  flex: 1;
  flex-direction: column;
  gap: 2px;
}
.story-agent-document__identity strong {
  color: var(--ant-color-text);
  font-size: 12px;
  font-weight: 600;
}
.story-agent-document__identity small {
  overflow: hidden;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.story-agent-document__stream-dot {
  width: 7px;
  height: 7px;
  flex: 0 0 7px;
  border-radius: 50%;
  background: var(--ant-color-fill-tertiary);
  box-shadow: none;
  animation: story-agent-pulse 1.5s ease-out infinite;
}
@keyframes story-agent-pulse {
  70% {
    box-shadow: none;
  }
  100% {
    box-shadow: none;
  }
}
.story-agent-document__content {
  position: relative;
  max-height: 210px;
  overflow: hidden;
  padding: 14px;
  color: var(--ant-color-text);
  font-family: inherit;
  font-size: 14px;
  line-height: 1.75;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.story-agent-document__content:not(.is-expanded):not(.is-placeholder) {
  overflow-x: hidden;
  overflow-y: auto;
  scrollbar-width: none;
  -ms-overflow-style: none;
}
.story-agent-document__content:not(.is-expanded):not(.is-placeholder)::-webkit-scrollbar {
  width: 0;
  height: 0;
  display: none;
}
.story-agent-document__content.is-placeholder {
  color: var(--ant-color-text-secondary);
}
.story-agent-document__content.is-expanded {
  max-height: none;
  overflow: visible;
  animation: story-agent-document-reveal 0.24s cubic-bezier(0.2, 0.75, 0.25, 1) both;
}
@keyframes story-agent-document-reveal {
  from {
    opacity: 0.76;
    transform: translateY(-3px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}
.story-agent-document__content:not(.is-expanded)::after {
  position: absolute;
  right: 0;
  bottom: 0;
  left: 0;
  height: 42px;
  background: var(--ant-color-bg-container);
  content: '';
  pointer-events: none;
}
.story-agent-document.is-streaming .story-agent-document__content::after,
.story-agent-document.is-error .story-agent-document__content::after {
  display: none;
}
.story-agent-document.is-streaming .story-agent-document__content {
  max-height: none;
  overflow: visible;
}
.story-agent-document__actions {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 9px 10px;
  border-top: 1px solid var(--ant-color-border-secondary);
}
.story-agent-document__actions button {
  display: inline-flex;
  height: 28px;
  align-items: center;
  justify-content: center;
  gap: 5px;
  padding: 0 8px;
  color: var(--ant-color-text-secondary);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 7px;
  background: var(--ant-color-fill-tertiary);
  cursor: pointer;
  font-size: 12px;
  transition: 0.18s ease;
}
.story-agent-document__actions button:hover {
  color: var(--ant-color-text);
  border-color: var(--ant-color-border);
}
.story-agent-document__actions .story-agent-document__apply {
  position: relative;
  z-index: 2;
  min-width: max-content;
  flex: 0 0 auto;
  margin-left: auto;
  color: var(--ant-color-text-light-solid);
  border: none;
  background: var(--ant-color-bg-container);
  overflow: hidden;
  pointer-events: auto;
  touch-action: manipulation;
  white-space: nowrap;
}
.story-agent-document__actions .story-agent-document__apply > * {
  pointer-events: none;
}
.story-agent-document__actions .story-agent-document__apply:hover {
  color: var(--ant-color-text);
  border: none;
}
.story-agent-clarification {
  padding: 14px;
  color: var(--ant-color-text);
  border: 1px solid var(--ant-color-border);
  border-radius: 13px;
  background: var(--ant-color-bg-container);
  box-shadow: none;
}
.story-agent-clarification.is-answered {
  border-color: color-mix(in srgb, var(--ant-color-success) 20%, transparent);
}
.story-agent-clarification > header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  color: var(--ant-color-primary);
  font-size: 13px;
  font-weight: 600;
  letter-spacing: 0.02em;
}
.story-agent-clarification.is-answered > header {
  color: var(--ant-color-success);
}
.story-agent-clarification__question {
  margin: 8px 0 12px;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  line-height: 1.55;
}
.story-agent-clarification__options {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}
.story-agent-clarification__options button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 36px;
  padding: 0 16px;
  color: var(--ant-color-text-secondary);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  background: var(--ant-color-bg-container);
  cursor: pointer;
  font-size: 13px;
  font-weight: 500;
  box-shadow: none;
  transition: color 0.2s ease, border-color 0.2s ease, background 0.2s ease, box-shadow 0.2s ease;
}
.story-agent-clarification__options button:hover:not(:disabled):not(.is-active) {
  color: var(--ant-color-text);
  border-color: var(--ant-color-border);
}
.story-agent-clarification__options button.is-active {
  color: var(--ant-color-text);
  border-color: var(--ant-color-border);
  background: var(--ant-color-primary-bg);
  box-shadow: none;
}
.story-agent-clarification__confirm {
  flex-shrink: 0;
  min-height: 34px;
  min-width: 72px;
  padding: 0 16px;
  color: var(--ant-color-text-light-solid);
  border: none;
  border-radius: 8px;
  background: var(--ant-color-bg-container);
  cursor: pointer;
  font-size: 13px;
  font-weight: 600;
  overflow: hidden;
  transition: filter 0.18s ease, opacity 0.18s ease;
}
.story-agent-clarification__confirm:hover:not(:disabled) {
  color: var(--ant-color-text-light-solid);
  border: none;
  filter: brightness(1.06);
}
.story-agent-clarification button:disabled {
  cursor: default;
  opacity: 0.62;
}
.story-agent-clarification__custom {
  margin-top: 12px;
}
.story-agent-clarification__custom label {
  display: block;
  margin-bottom: 6px;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
}
.story-agent-clarification__custom > div {
  display: flex;
  align-items: center;
  gap: 7px;
}
.story-agent-clarification__custom-input-wrap {
  position: relative;
  display: flex;
  flex: 1;
  min-width: 0;
  align-items: center;
}
.story-agent-clarification__custom input,
.story-agent-clarification__custom textarea {
  box-sizing: border-box;
  width: 100%;
  min-width: 0;
  height: 34px;
  padding: 0 44px 0 10px;
  color: var(--ant-color-text);
  font-size: 12px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  outline: none;
  background: var(--ant-color-fill-tertiary);
  -moz-appearance: textfield;
  appearance: textfield;
}
.story-agent-clarification__custom textarea {
  min-height: 96px;
  height: auto;
  padding: 9px 10px;
  font-family: inherit;
  line-height: 1.55;
  resize: vertical;
}
.story-agent-clarification__custom input::-webkit-outer-spin-button,
.story-agent-clarification__custom input::-webkit-inner-spin-button {
  -webkit-appearance: none;
  margin: 0;
}
.story-agent-clarification__custom input:focus,
.story-agent-clarification__custom textarea:focus {
  border-color: var(--ant-color-border);
}
.story-agent-clarification__custom-input-unit {
  position: absolute;
  right: 10px;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  pointer-events: none;
  user-select: none;
}
.story-agent-clarification__answer,
.story-agent-clarification__validation {
  margin: 10px 0 0;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
}
.story-agent-clarification__validation {
  color: var(--ant-color-text);
}
.story-agent-input-request > header small {
  color: var(--ant-color-text-secondary);
  font-size: 11px;
  font-weight: 500;
}
.story-agent-input-request__assumption {
  margin: 9px 0 0;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  line-height: 1.55;
}
.story-agent-input-request__questions {
  display: grid;
  gap: 14px;
  margin-top: 12px;
}
.story-agent-input-request__question {
  padding-top: 12px;
  border-top: 1px solid var(--ant-color-border-secondary);
}
.story-agent-input-request__question-title {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 8px;
}
.story-agent-input-request__question-title strong {
  color: var(--ant-color-text);
  font-size: 13px;
  line-height: 1.55;
}
.story-agent-input-request__question-title span {
  flex-shrink: 0;
  color: var(--ant-color-primary);
  font-size: 11px;
}
.story-agent-input-request__question > p {
  margin: -2px 0 9px;
  color: var(--ant-color-text-secondary);
  font-size: 11px;
  line-height: 1.5;
}
.story-agent-input-request__ai {
  margin-top: 9px;
  padding: 5px 10px;
  color: var(--ant-color-text-secondary);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 999px;
  background: transparent;
  cursor: pointer;
}
.story-agent-input-request__ai.is-active {
  color: var(--ant-color-text);
  border-color: var(--ant-color-border);
  background: var(--ant-color-primary-bg);
}
.story-agent-input-request__actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 15px;
}
.story-agent-input-request__actions > button:not(.home-grad-btn) {
  min-height: 34px;
  padding: 0 12px;
  color: var(--ant-color-text-secondary);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  background: var(--ant-color-fill-tertiary);
  cursor: pointer;
}
.story-agent-retry {
  display: inline-flex;
  align-self: center;
  align-items: center;
  gap: 6px;
  padding: 7px 11px;
  color: var(--ant-color-primary);
  border: 1px solid var(--ant-color-border);
  border-radius: 8px;
  background: var(--ant-color-fill-tertiary);
  cursor: pointer;
  font-size: 12px;
}
.story-agent-error-notice {
  padding: 8px 10px;
  color: var(--ant-color-text);
  border: 1px solid color-mix(in srgb, var(--ant-color-error) 16%, transparent);
  border-radius: 8px;
  background: color-mix(in srgb, var(--ant-color-error) 5.5%, transparent);
  font-size: 12px;
  line-height: 1.5;
  text-align: center;
}
.story-script-agent-panel__composer {
  flex: 0 0 auto;
  padding: 16px;
  background: transparent;
}
.story-script-agent-panel__input-wrap {
  position: relative;
  box-sizing: border-box;
  height: 122px;
  display: flex;
  min-width: 0;
  flex-direction: column;
  border-radius: 16px;
  background: var(--ant-color-fill-tertiary);
  transition: height 0.24s cubic-bezier(0.2, 0.75, 0.25, 1);
}
.story-agent-document.is-paused::before {
  display: none;
}
.story-agent-document__paused-label {
  flex: 0 0 auto;
  padding: 3px 7px;
  color: var(--ant-color-text-secondary);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 999px;
  background: var(--ant-color-fill-tertiary);
  font-size: 12px;
}
.story-script-agent-panel__input-wrap.has-references {
  height: clamp(220px, 44vh, 310px);
}
.story-script-agent-panel__references {
  display: flex;
  min-height: 0;
  max-height: 170px;
  flex: 0 1 auto;
  flex-direction: column;
  gap: 6px;
  margin: 10px 10px 0;
}
.story-script-agent-panel__references-head {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 0 2px;
  color: var(--ant-color-text);
  font-size: 12px;
}
.story-script-agent-panel__references-head > span {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.story-script-agent-panel__references-head .anticon {
  color: var(--ant-color-primary);
}
.story-script-agent-panel__references-head > button {
  padding: 2px 5px;
  color: var(--ant-color-text-secondary);
  border: 0;
  background: transparent;
  cursor: pointer;
  font-size: 12px;
}
.story-script-agent-panel__references-head > button:hover:not(:disabled) {
  color: var(--ant-color-text);
}
.story-script-agent-panel__references-head > button:disabled,
.story-script-agent-panel__reference > button:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
.story-script-agent-panel__reference-list {
  display: flex;
  min-height: 0;
  flex-direction: column;
  gap: 6px;
  overflow-x: hidden;
  overflow-y: auto;
  scrollbar-color: color-mix(in srgb, var(--ant-color-primary) 24%, transparent) transparent;
  scrollbar-width: thin;
}
.story-script-agent-panel__reference {
  position: relative;
  display: flex;
  min-height: 72px;
  flex: 0 0 auto;
  flex-direction: column;
  gap: 5px;
  margin: 0;
  padding: 9px 34px 9px 10px;
  overflow: hidden;
  border: 1px solid var(--ant-color-border);
  border-radius: 10px;
  background: var(--ant-color-bg-container);
  animation: story-agent-reference-enter 0.2s cubic-bezier(0.2, 0.75, 0.25, 1) both;
}
.story-script-agent-panel__reference > div {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--ant-color-primary);
  font-size: 12px;
}
.story-script-agent-panel__reference > p {
  display: -webkit-box;
  margin: 0;
  overflow: hidden;
  color: var(--ant-color-text);
  font-size: 12px;
  line-height: 1.55;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}
.story-script-agent-panel__reference > button {
  position: absolute;
  top: 8px;
  right: 8px;
  display: grid;
  width: 22px;
  height: 22px;
  padding: 0;
  place-items: center;
  color: var(--ant-color-text-secondary);
  border: 0;
  border-radius: 7px;
  background: transparent;
  cursor: pointer;
}
.story-script-agent-panel__reference > button:hover:not(:disabled) {
  color: var(--ant-color-text);
  background: var(--ant-color-fill-secondary);
}
@keyframes story-agent-reference-enter {
  from {
    opacity: 0;
    transform: translateY(5px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}
.story-script-agent-panel__input-wrap textarea {
  display: block;
  width: 100%;
  min-height: 0;
  flex: 1 1 auto;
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
.story-script-agent-panel__input-wrap textarea::placeholder {
  color: var(--ant-color-text-secondary);
}
.story-script-agent-panel__input-wrap > .story-script-agent-panel__composer-tools {
  position: absolute;
  z-index: 3;
  right: 12px;
  bottom: 12px;
  left: 12px;
  display: flex;
  min-width: 0;
  align-items: center;
  flex-wrap: nowrap;
}
.story-script-agent-panel__composer-tools > .skill-picker-trigger {
  flex: 0 0 auto;
}
.story-agent-model-picker__trigger {
  display: flex;
  min-width: 0;
  max-width: 168px;
  height: 32px;
  align-items: center;
  gap: 6px;
  padding: 0 8px;
  color: var(--ant-color-text-secondary);
  border: 0;
  border-radius: 8px;
  background: transparent;
  cursor: pointer;
  font-size: 14px;
}
.story-agent-model-picker__trigger:hover:not(:disabled),
.story-agent-model-picker__trigger.is-open {
  color: var(--ant-color-text);
  background: var(--ant-color-fill-secondary);
}
.story-agent-model-picker__trigger:disabled {
  cursor: not-allowed;
  opacity: 0.45;
}
.story-agent-model-picker__trigger > span:not(.anticon) {
  overflow: hidden;
  min-width: 0;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.story-agent-model-picker__arrow {
  flex: 0 0 auto;
  font-size: 9px;
}
.story-agent-model-picker__popover .ant-popover-container {
  padding: 0 !important;
  overflow: hidden;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 16px;
  background: var(--ant-color-bg-container) !important;
  box-shadow: var(--ant-box-shadow);
}
.story-agent-model-picker__panel {
  display: flex;
  width: 320px;
  max-width: 320px;
  max-height: 360px;
  flex-direction: column;
}
.story-agent-model-picker__panel > header {
  padding: 14px 16px 8px;
  color: var(--ant-color-text-secondary);
  font-size: 13px;
  font-weight: 500;
}
.story-agent-model-picker__list {
  display: flex;
  min-height: 0;
  flex-direction: column;
  gap: 2px;
  overflow: auto;
  padding: 0 8px 8px;
}
.story-agent-model-picker__item {
  display: flex;
  width: 100%;
  align-items: center;
  gap: 10px;
  padding: 9px 10px;
  color: var(--ant-color-text);
  border: 0;
  border-radius: 11px;
  background: transparent;
  text-align: left;
  cursor: pointer;
}
.story-agent-model-picker__item:hover,
.story-agent-model-picker__item.is-active {
  background: var(--ant-color-fill-tertiary);
}
.story-agent-model-picker__logo {
  display: grid;
  width: 30px;
  height: 30px;
  flex: 0 0 30px;
  place-items: center;
  border-radius: 9px;
  background: var(--ant-color-fill-tertiary);
}
.story-agent-model-picker__logo img {
  width: 18px;
  height: 18px;
  object-fit: contain;
}
.story-agent-model-picker__meta {
  display: flex;
  min-width: 0;
  flex: 1;
  flex-direction: column;
}
.story-agent-model-picker__meta strong,
.story-agent-model-picker__meta small {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.story-agent-model-picker__meta strong {
  font-size: 13px;
  font-weight: 500;
}
.story-agent-model-picker__meta small {
  color: var(--ant-color-text-secondary);
  font-size: 11px;
}
.story-agent-model-picker__check {
  flex: 0 0 auto;
  color: var(--ant-color-primary);
}
.story-script-agent-panel__composer-actions {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
  gap: 8px;
  margin-left: auto;
}
.story-script-agent-panel__send {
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
.story-script-agent-panel__send img {
  display: block;
  width: 32px;
  height: 32px;
}
.story-script-agent-panel__send:hover:not(:disabled) {
  filter: brightness(1.1);
}
.story-script-agent-panel__send:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.story-script-agent-panel__send.is-pause {
  color: var(--ant-color-text-light-solid);
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-primary);
  font-size: 14px;
  transition: color 0.2s ease, border-color 0.2s ease, transform 0.2s ease, background 0.2s ease;
}
.story-script-agent-panel__send.is-pause:hover:not(:disabled) {
  color: var(--ant-color-text-light-solid);
  border-color: var(--ant-color-border);
  background: var(--ant-color-primary);
  transform: translateY(-1px);
}
.story-script-agent-panel__send.is-pause:not(:disabled) {
  animation: story-agent-pause-ready 1.8s ease-in-out infinite;
}
@keyframes story-agent-pause-ready {
  50% {
    box-shadow: none;
  }
}
@media (max-width: 1180px) {
  .story-script-agent-layout__editor {
    transition: filter 0.28s ease;
  }
  .story-script-agent-layout:has(.story-script-agent-panel.is-open) .story-script-agent-layout__editor {
    filter: brightness(0.78);
  }
  .story-script-agent-panel,
  .story-script-agent-panel.is-open {
    position: absolute;
    z-index: 7;
    top: 0;
    right: 0;
    bottom: 0;
    width: min(440px, 76vw);
    flex-basis: auto;
    margin-left: 0;
  }
  .story-script-agent-panel__surface {
    width: min(440px, 76vw);
  }
}
@media (max-width: 720px) {
  .story-script-agent-panel,
  .story-script-agent-panel.is-open,
  .story-script-agent-panel__surface {
    width: min(100%, 440px);
  }
}
@media (prefers-reduced-motion: reduce) {
  .story-script-agent-panel,
  .story-script-agent-layout__editor {
    transition: none;
  }
  .story-script-agent-panel__messages > *,
  .story-agent-loading span,
  .story-agent-document.is-streaming::before,
  .story-agent-document__content.is-expanded,
  .story-agent-document__stream-dot,
  .story-script-agent-panel__reference,
  .story-script-agent-panel__send.is-pause:not(:disabled) {
    animation: none;
  }
}
.story-script-agent-panel__composer-tools :is(.skill-picker-trigger, .story-agent-model-picker__trigger) > :is(.anticon, svg, img):first-child {
  flex: 0 0 18px;
  width: 18px;
  height: 18px;
  font-size: 18px;
  object-fit: contain;
}
.story-script-agent-panel.story-script-edit-conversation {
  --story-agent-panel-w: min(440px, 100cqw);
  container-type: normal;
  flex: 0 0 0px;
  width: auto;
  opacity: 1;
  transform: none;
  visibility: hidden;
  transition: flex-basis var(--story-script-agent-duration) cubic-bezier(0.25, 0.7, 0.25, 1), visibility 0s linear var(--story-script-agent-duration);
}
.story-script-edit-conversation.story-script-agent-panel.is-open {
  flex-basis: var(--story-agent-panel-w);
  visibility: visible;
  transition-delay: 0s;
}
.story-script-edit-conversation > :is(.assistant-panel, .agent-conversation-panel) {
  flex: 1;
  width: var(--story-agent-panel-w);
  min-height: 0;
  align-self: flex-end;
}
@media (max-width: 1180px) {
  .story-script-agent-panel.story-script-edit-conversation {
    width: var(--story-agent-panel-w);
    transform: translateX(100%);
    transition-property: transform, visibility;
  }
  .story-script-edit-conversation.story-script-agent-panel.is-open {
    transform: translateX(0);
  }
  .story-script-edit-conversation .story-script-agent-panel__surface {
    width: 100%;
  }
}
@media (prefers-reduced-motion: reduce) {
  .story-script-agent-panel.story-script-edit-conversation,
  .story-script-edit-conversation.story-script-agent-panel.is-open {
    transition: none;
  }
}
.story-script-edit-conversation .agent-conversation-panel {
  flex: 1;
  min-height: 0;
}
.story-script-edit-conversation .agent-conversation-panel__header {
  min-height: 48px;
  padding-inline: 16px;
}
.story-script-edit-conversation .agent-conversation-panel__brand strong {
  font-size: 14px;
}
.story-script-edit-history {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding-bottom: 16px;
}
.story-script-edit-history:has(+ .assistant-thread) {
  border-bottom: 1px solid var(--ant-color-border-secondary);
  margin-bottom: 16px;
}
.story-script-edit-references {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
}
.story-script-edit-conversation .assistant-composer {
  background: var(--ant-color-fill-tertiary);
}
.story-script-edit-conversation .assistant-composer-tools {
  position: static;
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  gap: 8px;
  padding: 0;
  background: transparent;
}
.story-script-edit-conversation .assistant-composer-primary-actions > .ant-btn {
  border: 0;
  border-radius: 50%;
  background: transparent;
  box-shadow: none;
  color: var(--ant-color-text);
}
.story-script-edit-conversation .assistant-composer-primary-actions > .ant-btn:not(:disabled):hover {
  background: transparent;
  filter: brightness(1.12);
}
.story-script-edit-conversation .assistant-source-import-trigger,
.story-script-edit-tool {
  display: inline-flex;
  min-width: 32px;
  min-height: 36px;
  align-items: center;
  justify-content: center;
  gap: 6px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: var(--ant-color-text-secondary);
}
.story-script-edit-conversation .assistant-source-import-trigger:not(:disabled):hover {
  background: var(--ant-color-fill-secondary);
  color: var(--ant-color-text);
}
.story-script-edit-conversation .assistant-source-import-trigger:disabled {
  opacity: 0.5;
}
.story-script-edit-tools {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  font-size: 12px;
}
.story-script-edit-tool > span:last-child {
  white-space: nowrap;
}
.story-script-edit-conversation .assistant-source-import-status {
  grid-column: 1 / -1;
  display: flex;
  flex-wrap: wrap;
  gap: 6px 12px;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  overflow-wrap: anywhere;
}
.story-script-edit-conversation .assistant-source-import-status > button {
  color: var(--ant-color-primary);
}
.story-script-edit-documents {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  padding: 0;
  margin: 0;
  list-style: none;
}
.story-script-edit-documents > li {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  max-width: 100%;
  padding: 2px 8px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  color: var(--ant-color-text);
  font-size: 12px;
  overflow-wrap: anywhere;
}
.story-script-edit-documents > li > button {
  flex: none;
  padding: 2px;
  color: var(--ant-color-text-secondary);
}
`

registerGlobalStyle('components/steps/story-script-agent/story-script-agent-styles', OwnStyles)
