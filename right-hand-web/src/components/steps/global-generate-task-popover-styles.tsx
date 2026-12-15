import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.global-task-btn {
  position: relative;
}
.global-task-circle {
  width: 32px;
  height: 32px;
  border-radius: 999px;
  background: var(--ant-color-primary);
  color: var(--ant-color-text-light-solid);
  font-size: 14px;
  font-weight: 650;
  border: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: background 0.2s ease;
}
.global-task-circle__count {
  line-height: 1;
}
.global-task-circle:hover,
.global-task-circle.is-open {
  background: color-mix(in srgb, var(--ant-color-primary) 86%, var(--ant-color-white));
}
.global-task-circle.global-task-circle--partial-only {
  background: var(--ant-color-warning);
  color: var(--ant-color-bg-layout);
}
.global-task-circle.global-task-circle--partial-only:hover,
.global-task-circle.global-task-circle--partial-only.is-open {
  background: color-mix(in srgb, var(--ant-color-warning) 86%, var(--ant-color-white));
}
.global-task-circle.global-task-circle--cancelled-only {
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text);
}
.global-task-circle.global-task-circle--cancelled-only:hover,
.global-task-circle.global-task-circle--cancelled-only.is-open {
  background: var(--ant-color-fill-secondary);
}
.global-task-circle.global-task-circle--failed-only {
  background: var(--ant-color-error);
  color: var(--ant-color-text-light-solid);
}
.global-task-circle.global-task-circle--failed-only:hover,
.global-task-circle.global-task-circle--failed-only.is-open {
  background: color-mix(in srgb, var(--ant-color-error) 86%, var(--ant-color-white));
}
.global-task-panel__subtitle {
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  font-weight: 600;
  margin: 12px 0 8px;
}
.global-task-panel__subtitle:first-of-type {
  margin-top: 0;
}
.global-task-panel__subtitle--partial {
  color: var(--ant-color-error);
}
.global-task-panel__subtitle--cancelled {
  color: var(--ant-color-primary);
}
.global-task-panel__subtitle--failed {
  color: var(--ant-color-error);
}
.global-generate-task-popover .ant-popover-inner {
  background: var(--ant-color-bg-container);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 10px;
  box-shadow: var(--ant-box-shadow);
}
.global-generate-task-popover .ant-popover-arrow::before {
  background: var(--ant-color-bg-container);
}
.global-task-panel {
  width: 360px;
  max-height: 420px;
  overflow: auto;
}
.global-task-panel__loading {
  padding: 16px 0;
  text-align: center;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
}
.global-task-panel__item {
  animation: global-task-item-in 0.28s ease both;
}
@keyframes global-task-item-in {
  from {
    opacity: 0;
    transform: translateY(8px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}
.global-task-panel__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}
.global-task-panel__title {
  color: var(--ant-color-text);
  font-size: 16px;
  font-weight: 600;
}
.global-task-panel__empty {
  color: var(--ant-color-text-secondary);
  padding: 18px 8px;
}
.global-task-panel__list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.global-task-panel__item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 8px;
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-fill-tertiary);
}
.global-task-panel__name {
  color: var(--ant-color-text);
  font-size: 14px;
  font-weight: 500;
}
.global-task-panel__model {
  margin-top: 4px;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
}
.global-task-panel__ops {
  display: flex;
  align-items: center;
  gap: 8px;
}
.global-task-panel__icon-btn {
  width: 28px;
  height: 28px;
  border: 0;
  border-radius: 8px;
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-error);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}
.global-task-panel__icon-btn--restart {
  color: var(--ant-color-primary);
}
.global-task-panel__icon-btn:hover {
  background: var(--ant-color-fill-secondary);
}
.global-task-panel__glyph {
  width: 14px;
  height: 14px;
  background: currentColor;
  mask: var(--task-icon) center / contain no-repeat;
  -webkit-mask: var(--task-icon) center / contain no-repeat;
}
`

registerGlobalStyle('components/steps/global-generate-task-popover-styles', OwnStyles)
