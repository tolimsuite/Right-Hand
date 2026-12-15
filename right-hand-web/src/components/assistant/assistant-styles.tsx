import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.assistant-entry-header,
.assistant-toolbar,
.assistant-thread,
.assistant-composer {
  padding: 12px;
}
.assistant-close {
  margin-left: auto;
}
.assistant-card {
  padding: 16px;
}
.assistant-card-compact,
.assistant-message {
  padding: 12px;
}
.assistant-message-user {
  margin-left: 24px;
}
.assistant-message-other {
  margin-right: 12px;
}
.assistant-message-role {
  margin-bottom: 4px;
}
.assistant-question-option {
  padding: 8px 12px;
}
.assistant-option-input,
.assistant-option-description {
  margin-top: 4px;
}
.assistant-panel .assistant-field {
  padding: 8px 12px;
  border-radius: 12px;
}
.assistant-card-actions {
  padding-top: 12px;
}
.assistant-composer-tools {
  display: flex;
  align-items: center;
  gap: 8px;
}
.assistant-composer-tools > .ant-btn:last-child {
  margin-left: auto;
}
.assistant-composer-primary-actions {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 8px;
}
.assistant-composer-content {
  display: flex;
  min-width: 0;
  min-height: 0;
  flex-direction: column;
  gap: 8px;
}
.assistant-stop-glyph {
  display: block;
  width: 12px;
  height: 12px;
  border-radius: 2px;
  background: currentColor;
}
.assistant-message-queue {
  padding: 10px 12px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 12px;
  background: var(--ant-color-fill-secondary);
  font-size: 12px;
}
.assistant-message-queue summary {
  cursor: pointer;
}
.assistant-message-queue ul {
  margin: 8px 0 0;
  padding: 0;
  list-style: none;
  max-height: 24dvh;
  overflow-y: auto;
}
.assistant-message-queue li + li {
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px solid var(--ant-color-border-secondary);
}
.assistant-message-queue li > p {
  margin: 0;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  max-height: 7em;
  overflow-y: auto;
}
.assistant-message-queue li > div {
  display: flex;
  align-items: center;
  gap: 4px;
}
.assistant-message-queue li > div > span:first-child {
  flex: 1;
  color: var(--ant-color-text-secondary);
}
.assistant-message-queue .assistant-message-queue-references {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  max-height: 6em;
  margin-bottom: 6px;
}
.assistant-message-queue .assistant-message-queue-references > li {
  margin: 0;
  padding: 2px 6px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 6px;
  max-width: 100%;
  overflow-wrap: anywhere;
}
.assistant-question-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
}
.assistant-question-heading h3 {
  flex: 1;
  min-width: 0;
  overflow-wrap: anywhere;
}
.assistant-question-navigation {
  display: flex;
  align-items: center;
  flex-shrink: 0;
  gap: 2px;
  white-space: nowrap;
}
.assistant-question-navigation .ant-btn {
  width: 28px;
  padding: 0;
}
.assistant-question-progress {
  display: flex;
  gap: 4px;
  overflow-x: auto;
  padding-bottom: 4px;
}
.assistant-thinking-status {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 8px 0 0;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
}
.assistant-node-activity {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  font-size: 12px;
}
.assistant-run-activity {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.assistant-reference-import {
  font-size: 12px;
}
.assistant-reference-import summary {
  cursor: pointer;
  padding: 6px 0;
  color: var(--ant-color-text-secondary);
}
.assistant-option-number {
  display: inline-flex;
  flex: 0 0 20px;
  justify-content: center;
  border-radius: 4px;
  background: var(--ant-color-fill-secondary);
  font-size: 12px;
  line-height: 20px;
}
.assistant-file-link {
  padding: 4px 8px;
}
.assistant-panel input[type='checkbox'],
.assistant-panel input[type='radio'] {
  accent-color: var(--ant-color-primary);
}
.assistant-panel .assistant-field:focus-visible {
  outline: 1px solid var(--ant-color-text-secondary);
  outline-offset: 1px;
}
.assistant-panel fieldset:disabled .assistant-question-option {
  cursor: default;
  opacity: 0.72;
}
.assistant-panel .sr-only {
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
@media (max-width: 767px) {
  .assistant-panel .ant-btn {
    min-height: calc(44 * 1px);
  }
  .assistant-entry-header .ant-btn {
    min-height: calc(44 * 1px);
  }
  .assistant-composer {
    padding-bottom: 12px;
  }
  .assistant-entry-header {
    padding-top: 12px;
  }
}
.assistant-artifact-reader {
  padding: 12px 0;
  color: var(--ant-color-text);
}
.assistant-artifact-body {
  padding: 16px;
  max-height: 48dvh;
  overflow-y: auto;
  overflow-wrap: anywhere;
}
.assistant-artifact-body:focus-visible {
  outline: 2px solid var(--ant-color-primary);
  outline-offset: 2px;
}
.assistant-artifact-body pre {
  margin: 0;
  white-space: pre-wrap;
}
.assistant-artifact-reader h2,
.assistant-artifact-reader h3,
.assistant-artifact-reader p {
  margin: 0;
}
.assistant-panel--conversational .assistant-conversation-timeline {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-width: 0;
}
.assistant-panel--conversational .assistant-conversation-entry {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-width: 0;
}
:is(.assistant-panel--conversational,.assistant-panel--canvas-layout) .assistant-conversation-message {
  min-width: 0;
  color: var(--ant-color-text);
  font-size: 14px;
  line-height: 1.75;
  overflow-wrap: anywhere;
}
:is(.assistant-panel--conversational,.assistant-panel--canvas-layout) .assistant-conversation-message.is-user {
  align-self: flex-end;
  max-width: 88%;
  padding: 11px 15px;
  border-radius: 16px 16px 4px 16px;
  background: var(--ant-color-fill-secondary);
}
:is(.assistant-panel--conversational,.assistant-panel--canvas-layout) .assistant-conversation-content > :first-child {
  margin-top: 0;
}
:is(.assistant-panel--conversational,.assistant-panel--canvas-layout) .assistant-conversation-content > :last-child {
  margin-bottom: 0;
}
:is(.assistant-panel--conversational,.assistant-panel--canvas-layout) .assistant-conversation-content p {
  margin: 0 0 12px;
  white-space: normal;
}
:is(.assistant-panel--conversational,.assistant-panel--canvas-layout) .assistant-conversation-content h1,
:is(.assistant-panel--conversational,.assistant-panel--canvas-layout) .assistant-conversation-content h2,
:is(.assistant-panel--conversational,.assistant-panel--canvas-layout) .assistant-conversation-content h3,
:is(.assistant-panel--conversational,.assistant-panel--canvas-layout) .assistant-conversation-content h4,
:is(.assistant-panel--conversational,.assistant-panel--canvas-layout) .assistant-conversation-content h5,
:is(.assistant-panel--conversational,.assistant-panel--canvas-layout) .assistant-conversation-content h6 {
  font-size: 15px;
  font-weight: 600;
  line-height: 1.65;
  margin: 20px 0 8px;
}
:is(.assistant-panel--conversational,.assistant-panel--canvas-layout) .assistant-conversation-content ul,
:is(.assistant-panel--conversational,.assistant-panel--canvas-layout) .assistant-conversation-content ol {
  margin: 8px 0 14px;
  padding-left: 22px;
}
:is(.assistant-panel--conversational,.assistant-panel--canvas-layout) .assistant-conversation-content ul {
  list-style: disc;
}
:is(.assistant-panel--conversational,.assistant-panel--canvas-layout) .assistant-conversation-content ol {
  list-style: decimal;
}
:is(.assistant-panel--conversational,.assistant-panel--canvas-layout) .assistant-conversation-content li + li {
  margin-top: 6px;
}
:is(.assistant-panel--conversational,.assistant-panel--canvas-layout) .assistant-conversation-content blockquote {
  margin: 12px 0;
  padding: 0 0 0 14px;
  border-left: 2px solid var(--ant-color-border-secondary);
  color: var(--ant-color-text-secondary);
}
.assistant-panel--conversational .assistant-answered-questions {
  padding: 0;
  font-size: 13px;
  line-height: 1.65;
}
.assistant-panel--conversational .assistant-answered-questions summary,
.assistant-panel--conversational .assistant-thinking-disclosure summary {
  display: flex;
  align-items: center;
  gap: 7px;
  min-height: 32px;
  cursor: pointer;
  color: var(--ant-color-text-secondary);
  list-style: none;
}
.assistant-panel--conversational .assistant-answered-questions summary::-webkit-details-marker,
.assistant-panel--conversational .assistant-thinking-disclosure summary::-webkit-details-marker {
  display: none;
}
.assistant-panel--conversational .assistant-answered-questions summary > .anticon:last-child,
.assistant-panel--conversational .assistant-thinking-disclosure summary > .anticon:last-child {
  font-size: 10px;
  transition: transform 0.16s ease;
  transform: rotate(-90deg);
}
.assistant-panel--conversational .assistant-answered-questions[open] summary > .anticon:last-child,
.assistant-panel--conversational .assistant-thinking-disclosure[open] summary > .anticon:last-child {
  transform: rotate(0);
}
.assistant-panel--conversational .assistant-answered-questions dl {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin: 7px 0 0;
  padding-left: 19px;
}
.assistant-panel--conversational .assistant-answered-questions dt {
  font-weight: 500;
  color: var(--ant-color-text);
}
.assistant-panel--conversational .assistant-answered-questions dd {
  margin: 3px 0 0;
  color: var(--ant-color-text-secondary);
  overflow-wrap: anywhere;
}
.assistant-panel--conversational .assistant-thinking-disclosure {
  min-width: 0;
  font-size: 12px;
}
.assistant-panel--conversational .assistant-thinking-disclosure summary > .assistant-thinking-mark {
  width: 14px;
  height: 14px;
  flex: 0 0 auto;
}
.assistant-panel--conversational .assistant-thinking-content {
  padding: 8px 12px;
  border-left: 2px solid var(--ant-color-border-secondary);
}
.assistant-panel--conversational .assistant-thinking-viewport {
  max-height: 184px;
  overflow-y: auto;
  overscroll-behavior: contain;
  scrollbar-width: thin;
}
.assistant-panel--conversational .assistant-thinking-disclosure.has-live-reasoning .assistant-thinking-viewport {
  height: 184px;
}
.assistant-panel--conversational .assistant-thinking-stages {
  display: flex;
  flex-direction: column;
  gap: 9px;
  list-style: none;
  margin: 0;
  padding: 0;
}
.assistant-panel--conversational .assistant-thinking-stages li {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  line-height: 1.65;
  color: var(--ant-color-text-secondary);
}
.assistant-panel--conversational .assistant-thinking-stages li.is-active {
  color: var(--ant-color-text);
}
.assistant-panel--conversational .assistant-thinking-stages li.is-failed {
  color: var(--ant-color-error);
}
.assistant-panel--conversational .assistant-thinking-stages li > span:first-child {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 14px;
  min-width: 14px;
  height: 20px;
}
.assistant-panel--conversational .assistant-stage-dot {
  display: block;
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: currentColor;
}
.assistant-panel--conversational .assistant-model-reasoning {
  margin-top: 12px;
  color: var(--ant-color-text-secondary);
  line-height: 1.8;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.assistant-panel--conversational .assistant-thinking-placeholder {
  margin: 0;
  color: var(--ant-color-text-secondary);
}
.assistant-panel--conversational .assistant-live-stage {
  margin: 12px 0 0;
  line-height: 1.65;
  color: var(--ant-color-text);
}
.assistant-panel--conversational .assistant-generation-progress {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 12px;
  margin-top: 12px;
  color: var(--ant-color-text-secondary);
}
.assistant-panel--conversational .assistant-generation-progress > span:first-child {
  color: var(--ant-color-text);
}
.assistant-panel--conversational .assistant-generation-progress progress {
  flex-basis: 100%;
  height: 3px;
  width: 100%;
  accent-color: var(--ant-color-primary);
}
.assistant-panel--conversational .assistant-node-receipt {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 7px;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
}
.assistant-panel--conversational .assistant-prompt-action {
  display: inline-flex;
  flex-wrap: wrap;
  align-items: center;
  min-width: 0;
}
.assistant-panel--conversational .assistant-prompt-action .ant-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 32px;
  padding: 0 3px;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
}
.assistant-panel--conversational .assistant-prompt-action .ant-btn:hover {
  color: var(--ant-color-text);
}
.assistant-panel--conversational .assistant-inline-artifact {
  min-width: 0;
}
.assistant-panel--conversational .assistant-inline-artifact header {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 6px 10px;
  margin-bottom: 9px;
  font-size: 13px;
  font-weight: 500;
}
.assistant-panel--conversational .assistant-inline-artifact img,
.assistant-panel--conversational .assistant-inline-artifact video {
  display: block;
  width: 100%;
  max-height: 320px;
  min-height: 120px;
  border-radius: 12px;
  object-fit: contain;
  background: var(--ant-color-fill-secondary);
}
.assistant-panel--conversational .assistant-inline-artifact audio {
  width: 100%;
}
.assistant-panel--conversational .assistant-media-result-group {
  min-width: 0;
}
.assistant-panel--conversational .assistant-media-result-toggle {
  display: flex;
  align-items: center;
  gap: 7px;
  min-height: 36px;
  margin-bottom: 8px;
  padding: 0;
  border: 0;
  background: transparent;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  text-align: left;
  cursor: pointer;
}
.assistant-panel--conversational .assistant-media-result-toggle > .anticon:last-child {
  font-size: 10px;
}
.assistant-panel--conversational .assistant-media-result-grid {
  position: relative;
  display: grid;
  min-width: 0;
  gap: 10px;
  grid-template-columns: minmax(0, 1fr);
}
.assistant-panel--conversational .assistant-media-result-group.is-expanded .assistant-media-result-grid {
  grid-template-columns: repeat(auto-fit, minmax(min(180px, 100%), 1fr));
}
.assistant-panel--conversational .assistant-media-result-more {
  position: absolute;
  right: 12px;
  bottom: 12px;
  min-width: 44px;
  min-height: 36px;
  padding: 5px 10px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  color: var(--ant-color-text);
  background: var(--ant-color-bg-layout);
  backdrop-filter: blur(8px);
  font-size: 13px;
  cursor: pointer;
}
.assistant-panel--conversational .assistant-message-references {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  list-style: none;
  margin: 0 0 9px;
  padding: 0;
}
.assistant-panel--conversational .assistant-message-references li {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  max-width: 100%;
  padding: 5px 8px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 7px;
  color: var(--ant-color-text);
  font-size: 12px;
  line-height: 1.5;
}
.assistant-panel--conversational .assistant-message-references img {
  display: block;
  flex: 0 0 24px;
  width: 24px;
  height: 24px;
  object-fit: cover;
  border-radius: 4px;
}
.assistant-panel--conversational .assistant-message-references img[hidden] {
  display: none;
}
.assistant-panel--conversational .assistant-message-references li > span {
  min-width: 0;
  overflow-wrap: anywhere;
}
.assistant-panel--conversational .assistant-message-references small {
  color: var(--ant-color-text-secondary);
}
.assistant-panel--conversational .assistant-inline-artifact-text {
  font-size: 14px;
  line-height: 1.75;
  overflow-wrap: anywhere;
}
.assistant-panel--conversational .assistant-inline-loading {
  margin: 0;
  font-size: 12px;
  color: var(--ant-color-text-secondary);
}
.assistant-panel--conversational .assistant-inline-error {
  margin: 4px 0 0;
  font-size: 12px;
  line-height: 1.6;
  color: var(--ant-color-error);
  overflow-wrap: anywhere;
}
.assistant-panel--conversational .assistant-question-deck {
  display: flex;
  flex: 0 1 auto;
  flex-direction: column;
  gap: 12px;
  min-width: 0;
  min-height: 0;
  padding: 16px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 16px;
  background: var(--ant-color-bg-container);
}
.assistant-panel--conversational .assistant-question-heading {
  flex: 0 0 auto;
  align-items: center;
  gap: 12px;
}
.assistant-panel--conversational .assistant-question-heading h3 {
  margin: 0;
  font-size: 14px;
  font-weight: 500;
  line-height: 1.6;
  outline: none;
}
.assistant-panel--conversational .assistant-question-navigation .ant-btn {
  width: 32px;
  height: 32px;
  padding: 0;
  color: var(--ant-color-text-secondary);
}
.assistant-panel--conversational .assistant-question-navigation > span {
  font-size: 12px;
}
.assistant-panel--conversational .assistant-question-description {
  margin: 0;
  font-size: 12px;
  color: var(--ant-color-text-secondary);
  line-height: 1.65;
}
.assistant-panel--conversational .assistant-question-body {
  display: flex;
  flex: 0 1 auto;
  min-height: 0;
  min-width: 0;
  max-height: min(280px, 34dvh);
  flex-direction: column;
  gap: 10px;
  overflow-x: hidden;
  overflow-y: auto;
  overscroll-behavior: contain;
  scrollbar-width: thin;
}
.assistant-panel--conversational .assistant-question-body:focus-visible {
  outline: 2px solid var(--ant-color-primary);
  outline-offset: 2px;
  border-radius: 4px;
}
.assistant-panel--conversational .assistant-question-choices {
  display: flex;
  flex: 0 0 auto;
  min-width: 0;
  flex-direction: column;
  gap: 4px;
  margin: 0;
  padding: 0;
  border: 0;
}
.assistant-panel--conversational .assistant-question-option {
  position: relative;
  display: flex;
  flex: 0 0 auto;
  box-sizing: border-box;
  align-items: flex-start;
  gap: 10px;
  min-height: 44px;
  padding: 11px 10px;
  border: 1px solid transparent;
  border-radius: 9px;
  cursor: pointer;
  transition: background-color 0.14s ease, border-color 0.14s ease;
}
.assistant-panel--conversational .assistant-question-option:hover,
.assistant-panel--conversational .assistant-question-option.is-selected {
  background: var(--ant-color-fill-secondary);
  border-color: var(--ant-color-border);
}
.assistant-panel--conversational .assistant-question-option:focus-within {
  outline: 2px solid var(--ant-color-primary);
  outline-offset: -2px;
}
.assistant-panel--conversational .assistant-question-option .assistant-option-input {
  position: absolute;
  width: 1px;
  height: 1px;
  opacity: 0;
}
.assistant-panel--conversational .assistant-option-number {
  display: grid;
  flex: 0 0 20px;
  place-items: center;
  margin-top: 1px;
  width: 20px;
  height: 20px;
  font-size: 11px;
  line-height: 1;
  letter-spacing: normal;
  color: var(--ant-color-text);
  background: var(--ant-color-fill-secondary);
}
.assistant-panel--conversational .assistant-question-option.is-selected .assistant-option-number {
  background: var(--ant-color-text);
  color: var(--ant-color-bg-container);
}
.assistant-panel--conversational .assistant-option-copy {
  display: block;
  flex: 1;
  min-width: 0;
  font-size: 13px;
  line-height: 1.6;
  letter-spacing: normal;
  overflow-wrap: anywhere;
}
.assistant-panel--conversational .assistant-option-copy small {
  display: block;
  margin-top: 3px;
  font-size: 12px;
  color: var(--ant-color-text-secondary);
}
.assistant-panel--conversational .assistant-question-free-text {
  display: flex;
  flex-direction: column;
  gap: 7px;
  padding: 8px 2px 2px;
  font-size: 12px;
  color: var(--ant-color-text-secondary);
}
.assistant-panel--conversational .assistant-question-free-text .assistant-field {
  width: 100%;
  min-width: 0;
  min-height: 44px;
  border: 1px solid var(--ant-color-border-secondary);
  background: transparent;
  color: var(--ant-color-text);
  font-size: 13px;
  line-height: 1.6;
  resize: vertical;
}
.assistant-panel--conversational .assistant-question-footer {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
}
.assistant-panel--conversational .assistant-question-sync {
  margin-right: auto;
  min-width: 0;
  color: var(--ant-color-text-secondary);
  font-size: 11px;
}
.assistant-panel--conversational .assistant-question-footer .ant-btn {
  border-radius: 9px;
}
.assistant-panel--conversational .assistant-question-conflict {
  padding: 10px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  font-size: 12px;
  line-height: 1.6;
}
.assistant-panel--conversational .assistant-question-conflict p {
  margin: 0 0 8px;
}
.assistant-panel--conversational .assistant-question-conflict > div {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.assistant-panel--conversational .assistant-generation-confirmation-detail {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 10px;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
}
.assistant-panel--conversational .assistant-generation-confirmation-detail .assistant-prompt-action .ant-btn {
  text-decoration: underline;
  text-underline-offset: 3px;
}
.assistant-panel--conversational .assistant-generation-confirmation-amount {
  color: var(--ant-color-text);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}
.assistant-panel--conversational summary:focus-visible {
  outline: 2px solid var(--ant-color-primary);
  outline-offset: 3px;
  border-radius: 4px;
}
@media (max-width: 767px) {
  .assistant-panel--conversational .assistant-question-navigation .ant-btn {
    min-width: 44px;
    min-height: 44px;
  }
  .assistant-panel--conversational .assistant-answered-questions summary,
  .assistant-panel--conversational .assistant-thinking-disclosure summary,
  .assistant-panel--conversational .assistant-prompt-action .ant-btn {
    min-height: 44px;
  }
  .assistant-panel--conversational .assistant-question-deck {
    padding: 12px;
  }
}
@media (prefers-reduced-motion: reduce) {
  .assistant-panel--conversational .assistant-question-option,
  .assistant-panel--conversational .assistant-answered-questions summary > .anticon,
  .assistant-panel--conversational .assistant-thinking-disclosure summary > .anticon {
    transition: none;
  }
  .assistant-panel--conversational .anticon-spin {
    animation: none;
  }
}
.assistant-context-recovery {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  border-radius: 12px;
  background: var(--ant-color-fill-secondary);
  font-size: 12px;
  line-height: 1.6;
}
.assistant-context-recovery p {
  width: 100%;
  margin: 0;
  overflow-wrap: anywhere;
}
.assistant-context-recovery.is-inline {
  flex-wrap: nowrap;
}
.assistant-context-recovery.is-inline > p {
  width: auto;
  flex: 1 1 auto;
  min-width: 0;
}
.assistant-context-recovery.is-inline > .ant-btn {
  flex: 0 0 auto;
  height: 32px;
  min-height: 32px;
  padding: 0 12px;
  border-radius: 8px;
  font-size: 13px;
  line-height: 30px;
}
.assistant-panel--conversational .assistant-markdown-table-scroll {
  max-width: 100%;
  margin: 10px 0 14px;
  overflow-x: auto;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 10px;
  background: var(--ant-color-bg-container);
  scrollbar-gutter: stable;
}
.assistant-panel--conversational .assistant-markdown-table-scroll:focus-visible {
  outline: 2px solid var(--ant-color-primary);
  outline-offset: 2px;
}
.assistant-panel--conversational .assistant-markdown-table-scroll table {
  width: max-content;
  min-width: 100%;
  border-collapse: collapse;
  font-size: 13px;
  line-height: 1.55;
}
.assistant-panel--conversational .assistant-markdown-table-scroll th,
.assistant-panel--conversational .assistant-markdown-table-scroll td {
  min-width: 112px;
  max-width: 320px;
  padding: 9px 11px;
  border-right: 1px solid var(--ant-color-border-secondary);
  border-bottom: 1px solid var(--ant-color-border-secondary);
  text-align: left;
  vertical-align: top;
  overflow-wrap: anywhere;
}
.assistant-panel--conversational .assistant-markdown-table-scroll th {
  color: var(--ant-color-text);
  font-weight: 600;
  background: var(--ant-color-fill-secondary);
}
.assistant-panel--conversational .assistant-markdown-table-scroll tr:last-child td {
  border-bottom: 0;
}
.assistant-panel--conversational .assistant-markdown-table-scroll th:last-child,
.assistant-panel--conversational .assistant-markdown-table-scroll td:last-child {
  border-right: 0;
}
.assistant-panel--conversational .assistant-markdown-code {
  display: block;
  box-sizing: border-box;
  max-width: 100%;
  margin: 10px 0 14px;
  padding: 12px 14px;
  overflow-x: auto;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 10px;
  background: var(--ant-color-bg-container);
  color: var(--ant-color-text);
  font: 12px/1.65 ui-monospace, SFMono-Regular, Consolas, "Liberation Mono", monospace;
  white-space: pre;
  scrollbar-gutter: stable;
}
.assistant-panel--conversational .assistant-markdown-code:focus-visible {
  outline: 2px solid var(--ant-color-primary);
  outline-offset: 2px;
}
.assistant-panel--conversational .assistant-markdown-code code {
  font: inherit;
  color: inherit;
}
.assistant-entry {
  color: var(--ant-color-text);
  background: var(--ant-color-bg-container);
}
.assistant-entry-floating {
  width: min(400px, 45%);
  margin-inline-start: 16px;
  overflow: hidden;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 12px;
}
.assistant-entry .assistant-toolbar,
.assistant-entry-header {
  padding: 8px 12px;
}
.assistant-entry-settings .ant-select {
  min-width: 0;
}
.assistant-entry .assistant-composer-content > .assistant-field {
  font-size: 14px;
}
:is(.assistant-panel--conversational,.assistant-panel--canvas-layout) .assistant-conversation-content :is(h1, h2) {
  font-size: 18px;
  font-weight: 700;
  line-height: 1.45;
}
.assistant-completed-process {
  min-width: 0;
  color: var(--ant-color-text-secondary);
  font-size: 13px;
}
.assistant-completed-process > summary {
  width: fit-content;
  padding-block: 5px;
  cursor: pointer;
}
.assistant-completed-process > div {
  padding-inline-start: 12px;
  border-inline-start: 1px solid var(--ant-color-border-secondary);
}
`

registerGlobalStyle('components/assistant/assistant-styles', OwnStyles)
