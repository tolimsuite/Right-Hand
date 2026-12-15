import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.aspect-ratio-picker-popover {
  filter: none !important;
}
.aspect-ratio-picker-popover .ant-popover-container {
  padding: 0 !important;
  overflow: hidden;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 16px;
  background: var(--ant-color-bg-elevated) !important;
  box-shadow: var(--ant-box-shadow);
  backdrop-filter: none;
}
.aspect-ratio-picker-popover .ant-popover-content {
  padding: 0 !important;
}
.aspect-ratio-picker__panel {
  width: max-content;
  max-width: 560px;
  padding: 12px 12px 14px;
}
.aspect-ratio-picker__head {
  padding: 2px 4px 10px;
  color: var(--ant-color-text-secondary);
  font-size: 13px;
  font-weight: 500;
  line-height: 20px;
}
.aspect-ratio-picker__row {
  position: relative;
  display: flex;
  align-items: stretch;
  gap: 4px;
  overflow-x: auto;
}
.aspect-ratio-picker__highlight {
  position: absolute;
  top: 0;
  z-index: 0;
  height: 100%;
  border-radius: 12px;
  background: var(--ant-color-fill-secondary);
  opacity: 0;
  pointer-events: none;
  transition: left 0.22s cubic-bezier(0.22, 1, 0.36, 1), width 0.22s cubic-bezier(0.22, 1, 0.36, 1), opacity 0.16s ease;
}
.aspect-ratio-picker__highlight.is-ready {
  opacity: 1;
}
.aspect-ratio-picker__item {
  position: relative;
  z-index: 1;
  display: flex;
  min-width: 52px;
  flex: 1 0 auto;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 10px 8px 8px;
  border: 0;
  border-radius: 12px;
  background: transparent;
  color: var(--ant-color-text-secondary);
  cursor: pointer;
}
.aspect-ratio-picker__item.is-active,
.aspect-ratio-picker__item:hover {
  color: var(--ant-color-text);
}
.aspect-ratio-picker__item:disabled {
  cursor: not-allowed;
  opacity: 0.45;
}
.aspect-ratio-picker__icon {
  display: grid;
  width: 22px;
  height: 22px;
  place-items: center;
}
.aspect-ratio-picker__shape {
  display: block;
  border: 1.5px solid currentColor;
  border-radius: 3px;
}
.aspect-ratio-picker__label {
  color: inherit;
  font-size: 11px;
  font-weight: 500;
  line-height: 16px;
  white-space: nowrap;
}
.aspect-ratio-picker__trigger {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 32px;
  padding: 0 10px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  background: transparent;
  color: var(--ant-color-text);
  font-size: 13px;
  line-height: 20px;
  cursor: pointer;
}
.aspect-ratio-picker__trigger:hover,
.aspect-ratio-picker__trigger.is-open {
  border-color: var(--ant-color-primary-border);
  background: var(--ant-color-fill-tertiary);
}
.aspect-ratio-picker__trigger:disabled {
  cursor: not-allowed;
  opacity: 0.45;
}
@media (prefers-reduced-motion: reduce) {
  .aspect-ratio-picker__highlight {
    transition: none;
  }
}
`

registerGlobalStyle('components/share/picker/aspect-ratio-picker-styles', OwnStyles)
