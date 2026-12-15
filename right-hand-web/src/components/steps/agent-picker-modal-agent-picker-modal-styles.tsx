import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
html.app-shell-create .ant-modal-wrap.agent-picker-wrap .ant-modal,
html.app-shell-create .ant-modal.agent-picker-modal {
  background: transparent !important;
}
html.app-shell-create .ant-modal-wrap.agent-picker-wrap .ant-modal-content,
html.app-shell-create .ant-modal.agent-picker-modal .ant-modal-content {
  overflow: hidden;
  border-radius: 12px;
  background: var(--ant-color-bg-container);
  box-shadow: var(--ant-box-shadow);
  display: flex;
  flex-direction: column;
  height: 750px;
  max-height: calc(100dvh - 48px);
}
html.app-shell-create .ant-modal-wrap.agent-picker-wrap .ant-modal-header,
html.app-shell-create .ant-modal.agent-picker-modal .ant-modal-header {
  margin: 0;
  padding: 1.25rem 1.5rem 1rem;
  border-bottom: none !important;
  background: var(--ant-color-bg-container);
  flex-shrink: 0;
}
html.app-shell-create .ant-modal-wrap.agent-picker-wrap .ant-modal-title,
html.app-shell-create .ant-modal.agent-picker-modal .ant-modal-title {
  width: 100%;
}
html.app-shell-create .ant-modal-wrap.agent-picker-wrap .ant-modal-close,
html.app-shell-create .ant-modal.agent-picker-modal .ant-modal-close {
  top: 1rem;
  inset-inline-end: 1rem;
  color: var(--ant-color-text);
}
html.app-shell-create .ant-modal-wrap.agent-picker-wrap .ant-modal-close:hover,
html.app-shell-create .ant-modal.agent-picker-modal .ant-modal-close:hover {
  color: var(--ant-color-primary);
}
html.app-shell-create .ant-modal-wrap.agent-picker-wrap .ant-modal-body,
html.app-shell-create .ant-modal.agent-picker-modal .ant-modal-body {
  padding: 0;
  background: var(--ant-color-bg-container);
  flex: 1 1 auto;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}
.agent-picker-wrap .picker-shell {
  display: flex;
  flex-direction: column;
  flex: 1 1 auto;
  min-height: 0;
  max-height: 100%;
}
.agent-picker-wrap .picker-search {
  flex-shrink: 0;
  padding: 10px 66px 10px 96px;
  background: var(--ant-color-fill-tertiary);
}
.agent-picker-wrap .picker-search .picker-search-input {
  background: var(--ant-color-bg-layout) !important;
  border: 1px solid var(--ant-color-border-secondary) !important;
}
.agent-picker-wrap .picker-search-input .ant-input-affix-wrapper {
  border-radius: 10px;
  color: var(--ant-color-text) !important;
}
.agent-picker-wrap .picker-search-input .ant-input-affix-wrapper:hover,
.agent-picker-wrap .picker-search-input .ant-input-affix-wrapper-focused {
  border-color: var(--ant-color-primary-border) !important;
}
.agent-picker-wrap .picker-search-input .ant-input {
  background: transparent !important;
  color: var(--ant-color-text) !important;
}
.agent-picker-wrap .picker-search-input .ant-input::placeholder {
  color: var(--ant-color-text-secondary);
}
.agent-picker-wrap .picker-search-ico {
  color: var(--ant-color-text-secondary);
  font-size: 1rem;
}
.agent-picker-wrap .picker-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 1.25rem 0 1rem;
  background: var(--ant-color-bg-container);
  scrollbar-width: none;
  -ms-overflow-style: none;
}
.agent-picker-wrap .picker-scroll::-webkit-scrollbar {
  display: none;
}
.agent-picker-wrap .picker-section-label {
  margin: 0 0 0.875rem;
  font-size: 0.9375rem;
  font-weight: 600;
  color: var(--ant-color-text);
}
.agent-picker-wrap .picker-section-label--models {
  margin-top: 24px;
}
.agent-picker-wrap .picker-models-loading,
.agent-picker-wrap .picker-models-empty {
  min-height: 72px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 0.875rem;
  color: var(--ant-color-text-secondary);
  margin-bottom: 0.5rem;
}
.agent-picker-wrap .agent-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  padding: 0;
}
.agent-picker-wrap .agent-grid--agents {
  gap: 1.25rem;
  align-items: start;
}
.agent-picker-wrap .agent-grid--models {
  margin-bottom: 0.25rem;
}
.agent-picker-wrap .agent-card--agent {
  flex-direction: column;
  align-items: stretch;
  justify-content: flex-start;
  text-align: center;
  height: 148px;
  min-height: 148px;
  max-height: 148px;
  padding: 0;
  border-radius: 12px;
  overflow: hidden;
}
.agent-picker-wrap .agent-card--agent .agent-card__avatar-wrap {
  flex: 1 1 0;
  min-height: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 0;
  padding: 14px 12px 10px;
}
.agent-picker-wrap .agent-card--agent .agent-card__avatar-shimmer,
.agent-picker-wrap .agent-card--agent .agent-card__avatar {
  width: 40px;
  height: 40px;
  border-radius: 8px;
}
.agent-picker-wrap .agent-card--agent .agent-card__avatar-shimmer {
  overflow: hidden;
}
.agent-picker-wrap .agent-card--agent .agent-card__avatar {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.agent-picker-wrap .agent-card--agent .agent-card__avatar--placeholder {
  font-size: 1.625rem;
}
.agent-picker-wrap .agent-card--agent .agent-card__info {
  flex: 0 0 auto;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  width: 100%;
  min-height: 52px;
  padding: 8px 12px;
  background: var(--ant-color-bg-layout);
}
.agent-picker-wrap .agent-card--agent .agent-card__name {
  margin-bottom: 2px;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.agent-picker-wrap .agent-card--agent .agent-card__desc {
  max-width: 100%;
  -webkit-line-clamp: 1;
  line-clamp: 1;
  color: var(--ant-color-text-secondary) !important;
}
.agent-picker-wrap .agent-card--agent:hover .agent-card__info,
.agent-picker-wrap .agent-card--agent.agent-card--selected .agent-card__info {
  background: var(--ant-color-bg-layout);
}
`

registerGlobalStyle('components/steps/agent-picker-modal-agent-picker-modal-styles', OwnStyles)
