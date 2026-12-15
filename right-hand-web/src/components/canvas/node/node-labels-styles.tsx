import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.label-palette {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 4px;
}
.label-palette button {
  width: 22px;
  height: 22px;
  border: 0;
  border-radius: 50%;
  color: var(--ant-color-bg-spotlight);
  display: grid;
  place-items: center;
  cursor: pointer;
  padding: 0;
}
.label-palette button:focus-visible {
  outline: 2px solid var(--ant-color-border);
  outline-offset: 3px;
}
.label-palette .label-clear {
  background: var(--ant-color-bg-container);
  color: var(--ant-color-text);
}
.label-icon {
  position: relative;
  display: inline-flex;
}
.label-icon i {
  position: absolute;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  right: -3px;
  top: -3px;
  border: 1px solid var(--ant-color-border-secondary);
}
.node-label-dot {
  position: absolute;
  right: 10px;
  top: -23px;
  width: 12px;
  height: 12px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 50%;
  pointer-events: none;
  z-index: 5;
}
.node-label-outline {
  position: absolute;
  inset: -2px;
  border: 2px solid;
  border-radius: inherit;
  pointer-events: none;
  z-index: 4;
}
.node-shell:has(> .node-label-outline) {
  border-radius: 16px;
}
.canvas-labels {
  position: absolute;
  bottom: 22px;
  left: 50%;
  transform: translateX(-50%);
  z-index: 20;
  display: flex;
  align-items: center;
  gap: 10px;
  max-width: calc(100% - 32px);
  padding: 8px;
  border-radius: 12px;
  background: var(--ant-color-bg-container);
  box-shadow: 0 4px 16px var(--ant-color-shadow);
}
.canvas-labels:empty {
  display: none;
}
.canvas-labels__color {
  width: 22px;
  height: 22px;
  border-radius: 5px;
  border: 2px solid transparent;
  cursor: pointer;
  flex-shrink: 0;
}
.canvas-labels__color[aria-pressed=true] {
  outline: 2px solid var(--ant-color-border-secondary);
  outline-offset: 2px;
}
.canvas-labels__close {
  border: 0;
  background: transparent;
  color: var(--ant-color-text);
  cursor: pointer;
}
.label-group {
  width: 230px;
  color: var(--ant-color-text);
}
.label-group header {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px;
  border-bottom: 1px solid var(--ant-color-border-secondary);
}
.label-group header i {
  width: 10px;
  height: 10px;
  border-radius: 3px;
}
.label-group header span {
  margin-left: auto;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
}
.label-group__list {
  max-height: min(300px, 45vh);
  overflow-y: auto;
  overscroll-behavior: contain;
  padding: 4px 0;
}
.label-group button {
  display: flex;
  align-items: center;
  gap: 9px;
  width: 100%;
  padding: 9px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: inherit;
  text-align: left;
  cursor: pointer;
}
.label-group button:hover,
.label-group button:focus-visible {
  background: var(--ant-color-fill-secondary);
}
.label-group button span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.label-group button.is-danger {
  color: var(--ant-color-error);
}
.label-group button:disabled {
  opacity: 0.5;
  cursor: wait;
}
@media (max-width: 800px) {
  .canvas-labels {
    bottom: 76px;
  }
}
`

registerGlobalStyle('components/canvas/node/node-labels-styles', OwnStyles)
