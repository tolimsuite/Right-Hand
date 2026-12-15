import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.agent-picker-wrap .agent-card--model {
  flex-direction: row;
  align-items: center;
  justify-content: flex-start;
  text-align: left;
  gap: 12px;
  border-radius: 10px;
  padding: 24px 16px;
}
.agent-picker-wrap .agent-card--model .agent-card__avatar-wrap {
  margin-bottom: 0;
  flex-shrink: 0;
}
.agent-picker-wrap .agent-card--model .agent-card__avatar {
  width: 40px;
  height: 40px;
  border-radius: 8px;
}
.agent-picker-wrap .agent-card--model .agent-card__avatar--placeholder {
  font-size: 1rem;
}
.agent-picker-wrap .agent-card--model .agent-card__info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: flex-start;
  gap: 5px;
}
.agent-picker-wrap .agent-card--model .agent-card__name {
  flex: 1 1 auto;
  min-width: 0;
  margin-bottom: 0;
  font-size: 0.875rem;
  line-height: 1.3;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.agent-picker-wrap .agent-card__model-name-row {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  min-width: 0;
}
.agent-picker-wrap .agent-card__model-name-row .model-free-badge {
  flex-shrink: 0;
}
.agent-picker-wrap .agent-card--model .agent-card__desc {
  font-size: 0.75rem;
  line-height: 1.35;
  -webkit-line-clamp: 1;
  line-clamp: 1;
  color: var(--ant-color-text-secondary) !important;
}
.agent-picker-wrap .agent-card--model .agent-card__avatar--model {
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-primary);
}
.agent-picker-wrap .picker-model-billing-detail {
  display: grid;
  grid-template-columns: minmax(120px, auto) minmax(0, 1fr);
  align-items: start;
  gap: 12px;
  margin-top: 10px;
  padding: 9px 12px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  background: var(--ant-color-bg-layout);
}
.agent-picker-wrap .picker-model-billing-detail__label {
  overflow: hidden;
  color: var(--ant-color-text);
  font-size: 12px;
  line-height: 16px;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.agent-picker-wrap .picker-model-billing-detail .model-billing-rules {
  margin-top: 0;
}
.agent-picker-wrap .picker-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 280px;
  color: var(--ant-color-text-secondary);
  font-size: 0.9375rem;
}
.agent-picker-wrap .agent-card {
  display: flex;
  box-sizing: border-box;
  margin: 0;
  appearance: none;
  -webkit-appearance: none;
  font: inherit;
  color: inherit;
  border: 2px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
  cursor: pointer;
  transition: border-color 0.2s ease;
}
.agent-picker-wrap .agent-card:hover {
  border-color: var(--ant-color-primary-border);
  background: var(--ant-color-bg-container);
}
.agent-picker-wrap .agent-card--selected {
  border-color: var(--ant-color-primary-border);
  background: var(--ant-color-bg-container);
}
.agent-picker-wrap .agent-card__avatar {
  object-fit: cover;
  display: block;
}
.agent-picker-wrap .agent-card__avatar--placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-primary);
  font-weight: 800;
}
.agent-picker-wrap .agent-card__name {
  font-size: 0.9375rem;
  font-weight: 600;
  color: var(--ant-color-text);
  line-height: 1.35;
}
.agent-picker-wrap .agent-card__desc {
  font-size: 0.8125rem;
  line-height: 1.5;
  color: var(--ant-color-text-secondary);
  display: -webkit-box;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.agent-picker-wrap .picker-footer {
  flex-shrink: 0;
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 0.75rem;
  padding: 1rem 1.5rem 1.25rem;
  border-top: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
}
.agent-picker-wrap .picker-footer .picker-btn-cancel {
  min-width: 96px;
  border-radius: 10px !important;
  border: 1px solid var(--ant-color-border-secondary) !important;
  background: var(--ant-color-bg-layout) !important;
  color: var(--ant-color-text) !important;
}
.agent-picker-wrap .picker-btn-cancel:hover {
  border-color: var(--ant-color-primary-border) !important;
  color: var(--ant-color-primary) !important;
}
.agent-picker-wrap .picker-btn-ok {
  min-width: 96px;
  border-radius: 10px !important;
  border: none !important;
  font-weight: 600;
  background: var(--ant-color-bg-container) !important;
  color: var(--ant-color-text) !important;
  box-shadow: none !important;
}
.agent-picker-wrap .picker-btn-ok:hover:not(:disabled) {
  background: var(--ant-color-bg-container) !important;
  color: var(--ant-color-text) !important;
}
.agent-picker-wrap .picker-btn-ok:disabled {
  opacity: 0.45;
}
`

registerGlobalStyle('components/steps/agent-picker-modal-agent-card-model-styles', OwnStyles)
