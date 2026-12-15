import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.touch-edit-dock {
  position: absolute;
  z-index: 24;
  pointer-events: auto;
}
.touch-edit-surface {
  position: absolute;
  z-index: 22;
  pointer-events: auto;
  overflow: hidden;
}
.touch-edit-bar {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-height: 36px;
  padding: 4px 10px;
  border-radius: 999px;
  background: var(--ant-color-bg-elevated);
  border: 1px solid var(--ant-color-border-secondary);
  color: var(--ant-color-text);
  box-shadow: 0 8px 24px var(--ant-color-shadow);
  font-size: 12px;
  white-space: nowrap;
}
.touch-edit-bar__divider {
  width: 1px;
  height: 16px;
  background: var(--ant-color-border-secondary);
  margin: 0 2px;
}
.touch-edit-bar__tool,
.touch-edit-bar__text-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  min-width: 28px;
  height: 28px;
  padding: 0 8px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: inherit;
  cursor: pointer;
}
.touch-edit-bar__text-btn:hover,
.touch-edit-bar__tool:hover:not(.is-active) {
  color: var(--ant-color-text);
  background: var(--ant-color-fill-secondary);
}
.touch-edit-bar__tool.is-active {
  color: var(--ant-color-primary-text);
  background: var(--ant-color-primary-bg);
}
.touch-edit-bar__brush {
  display: inline-flex;
  align-items: center;
  width: 88px;
  padding: 0 4px;
}
.touch-edit-bar__brush .ant-slider {
  margin: 0;
  flex: 1;
}
.touch-edit-region-menu {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  min-height: 40px;
  padding: 6px 10px;
  border-radius: 12px;
  background: var(--ant-color-bg-elevated);
  border: 1px solid var(--ant-color-border-secondary);
  color: var(--ant-color-text);
  box-shadow: 0 8px 24px var(--ant-color-shadow);
  font-size: 12px;
}
.touch-edit-region-menu .touch-edit-bar__text-btn {
  font-size: 12px;
  line-height: 1;
}
.touch-edit-region-menu__thumb {
  flex: 0 0 auto;
  width: 28px;
  height: 28px;
  border-radius: 6px;
  object-fit: cover;
  background: var(--ant-color-bg-container);
  background-clip: padding-box;
  overflow: hidden;
}
.touch-edit-region-menu__label {
  font-size: 12px;
  opacity: 0.85;
}
.touch-edit-region-menu__input {
  width: 160px;
  height: 28px;
  border: 0;
  border-radius: 8px;
  padding: 0 8px;
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text);
  outline: none;
}
.touch-edit-region-menu__add {
  height: 28px;
  padding: 0 12px;
  border: 0;
  border-radius: 999px;
  background: var(--ant-color-bg-container);
  color: var(--ant-color-text-secondary);
  font-weight: 600;
  cursor: pointer;
}
.touch-edit-content {
  width: min(420px, 92vw);
  padding: 12px;
  border-radius: 14px;
  background: var(--ant-color-bg-container);
  border: 1px solid var(--ant-color-border-secondary);
  color: var(--ant-color-text);
  box-shadow: 0 8px 24px var(--ant-color-shadow);
  font-size: 12px;
}
.touch-edit-content__head,
.touch-edit-content__row,
.touch-edit-content__tag,
.touch-edit-content__text,
.touch-edit-content__cancel,
.touch-edit-content__generate,
.touch-edit-content .credit-amount,
.touch-edit-content .credit-amount b {
  font: inherit;
  font-size: inherit;
}
.touch-edit-content__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}
.touch-edit-content__list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 160px;
  overflow: auto;
  margin-bottom: 12px;
}
.touch-edit-content__row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 8px;
  border-radius: 10px;
  background: var(--ant-color-fill-tertiary);
  cursor: pointer;
}
.touch-edit-content__row.is-active {
  outline: 1px solid var(--ant-color-border);
}
.touch-edit-content__tag {
  padding: 2px 6px;
  border-radius: 6px;
  background: var(--ant-color-fill-tertiary);
}
.touch-edit-content__text {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.touch-edit-content__actions {
  display: flex;
  gap: 8px;
}
.touch-edit-content__cancel {
  flex: 1;
  height: 34px;
  border: 0;
  border-radius: 10px;
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text);
  cursor: pointer;
}
.touch-edit-content__generate {
  flex: 1.2;
  height: 34px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  border: 0;
  border-radius: 10px;
  background: var(--ant-color-bg-container);
  color: var(--ant-color-text-secondary);
  font-weight: 600;
  cursor: pointer;
}
.touch-edit-content__generate:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
.touch-edit-overlay {
  position: absolute;
  inset: 0;
  touch-action: none;
}
.touch-edit-overlay__hint {
  position: absolute;
  left: 50%;
  top: 50%;
  transform: translate(-50%, -50%);
  padding: 8px 14px;
  border-radius: 999px;
  background: var(--ant-color-bg-mask);
  color: var(--ant-color-white);
  font-size: 13px;
  pointer-events: none;
}
.touch-edit-overlay__box {
  position: absolute;
  border: 1.5px solid var(--ant-color-white);
  box-shadow: 0 0 0 1px var(--ant-color-bg-mask);
  pointer-events: none;
}
.touch-edit-overlay__box.is-draft {
  pointer-events: auto;
  cursor: move;
}
.touch-edit-overlay__box.is-ghost {
  border-style: dashed;
  opacity: 0.7;
}
.touch-edit-overlay__handle {
  position: absolute;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--ant-color-white);
  transform: translate(-50%, -50%);
}
.touch-edit-overlay__handle--tl {
  left: 0;
  top: 0;
}
.touch-edit-overlay__handle--tr {
  left: 100%;
  top: 0;
}
.touch-edit-overlay__handle--bl {
  left: 0;
  top: 100%;
}
.touch-edit-overlay__handle--br {
  left: 100%;
  top: 100%;
}
.touch-edit-overlay__link {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  pointer-events: none;
  overflow: visible;
}
.touch-edit-overlay__brush {
  fill: none;
  stroke: color-mix(in srgb, var(--ant-color-white) 90%, transparent);
  stroke-linecap: round;
  stroke-linejoin: round;
}
`

registerGlobalStyle('components/canvas/node/touch-edit/touch-edit-styles', OwnStyles)
