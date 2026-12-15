import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.prompt-param-ref-picker-mask {
  position: fixed;
  inset: 0;
  z-index: 1100;
  background: transparent;
}
.prompt-param-ref-picker {
  position: fixed;
  z-index: 1101;
  min-width: 160px;
  max-width: 240px;
  max-height: 260px;
  overflow-y: auto;
  padding: 6px;
  border-radius: 10px;
  background: var(--ant-color-bg-elevated);
  border: 1px solid var(--ant-color-border-secondary);
  box-shadow: var(--ant-box-shadow);
}
.prompt-param-ref-picker__item {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 8px 10px;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: var(--ant-color-text);
  cursor: pointer;
  text-align: left;
  transition: background 0.15s ease;
  margin-bottom: 4px;
}
.prompt-param-ref-picker__item:last-child {
  margin-bottom: 0;
}
.prompt-param-ref-picker__item:hover {
  background: var(--ant-color-fill-tertiary);
}
.prompt-param-ref-picker__item.is-selected {
  background: var(--ant-color-primary-bg);
}
.prompt-param-ref-picker__name {
  flex: 1;
  min-width: 0;
  font-size: 13px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.prompt-param-ref-picker__check {
  flex-shrink: 0;
  font-size: 16px;
  color: var(--ant-color-success);
}
.prompt-param-ref-picker__empty {
  padding: 12px;
  font-size: 13px;
  color: var(--ant-color-text-secondary);
  text-align: center;
}
`

registerGlobalStyle('components/share/picker/prompt-param-ref-picker-styles', OwnStyles)
