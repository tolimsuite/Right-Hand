import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.prompt-asset-ref-picker-mask {
  position: fixed;
  inset: 0;
  z-index: 1100;
  background: transparent;
}
.prompt-asset-ref-picker {
  position: fixed;
  z-index: 1101;
  min-width: 220px;
  max-width: 280px;
  max-height: 260px;
  overflow-y: auto;
  padding: 6px;
  border-radius: 10px;
  background: var(--ant-color-bg-elevated);
  border: 1px solid var(--ant-color-border-secondary);
  box-shadow: var(--ant-box-shadow);
}
.prompt-asset-ref-picker__item {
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
.prompt-asset-ref-picker__item:last-child {
  margin-bottom: 0;
}
.prompt-asset-ref-picker__item:hover {
  background: var(--ant-color-fill-tertiary);
}
.prompt-asset-ref-picker__item.is-selected {
  background: var(--ant-color-primary-bg);
}
.prompt-asset-ref-picker__thumb--audio {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: color-mix(in srgb, var(--ant-color-info) 10%, transparent);
  border: 1px solid color-mix(in srgb, var(--ant-color-info) 42%, transparent);
}
.prompt-asset-ref-picker__thumb--audio::after {
  content: '';
  width: 18px;
  height: 12px;
  background: repeating-linear-gradient(90deg, var(--ant-color-info) 0 2px, transparent 2px 4px);
}
.prompt-asset-ref-picker__thumb {
  width: 36px;
  height: 36px;
  border-radius: 6px;
  object-fit: cover;
  flex-shrink: 0;
  border: 1px solid var(--ant-color-border-secondary);
}
.prompt-asset-ref-picker__thumb--empty {
  display: inline-block;
  background: var(--ant-color-fill-tertiary);
}
.prompt-asset-ref-picker__name {
  flex: 1;
  min-width: 0;
  font-size: 13px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.prompt-asset-ref-picker__check {
  flex-shrink: 0;
  font-size: 16px;
  color: var(--ant-color-success);
}
.prompt-asset-ref-picker__empty {
  padding: 12px;
  font-size: 13px;
  color: var(--ant-color-text-secondary);
  text-align: center;
}
`

registerGlobalStyle('components/share/picker/prompt-asset-ref-picker-styles', OwnStyles)
