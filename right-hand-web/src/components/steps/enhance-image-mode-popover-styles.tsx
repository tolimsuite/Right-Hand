import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.enhance-mode-popover-root {
  display: inline-flex;
  vertical-align: middle;
}
.enhance-mode-popover-trigger {
  display: inline-flex;
}
.enhance-mode-panel {
  padding: calc(10px * var(--create-editor-scale, 1));
  border-radius: calc(12px * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-container);
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  box-shadow: none;
  box-sizing: border-box;
}
.enhance-mode-panel.is-open-down {
  border-top-left-radius: calc(10px * var(--create-editor-scale, 1));
  border-top-right-radius: calc(10px * var(--create-editor-scale, 1));
}
.enhance-mode-panel.is-open-up {
  border-bottom-left-radius: calc(10px * var(--create-editor-scale, 1));
  border-bottom-right-radius: calc(10px * var(--create-editor-scale, 1));
}
.enhance-mode-item {
  display: flex;
  align-items: flex-start;
  gap: calc(12px * var(--create-editor-scale, 1));
  width: 100%;
  padding: calc(10px * var(--create-editor-scale, 1)) calc(10px * var(--create-editor-scale, 1));
  margin: 0;
  border: none;
  border-radius: calc(10px * var(--create-editor-scale, 1));
  background: transparent;
  cursor: pointer;
  text-align: left;
  color: var(--ant-color-text);
  transition: background 0.15s ease;
}
.enhance-mode-item:hover {
  background: var(--ant-color-fill-secondary);
}
.enhance-mode-item + .enhance-mode-item {
  border-top: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  margin-top: calc(4px * var(--create-editor-scale, 1));
  padding-top: calc(14px * var(--create-editor-scale, 1));
}
.enhance-mode-thumb {
  position: relative;
  flex-shrink: 0;
  width: calc(52px * var(--create-editor-scale, 1));
  height: calc(52px * var(--create-editor-scale, 1));
  border-radius: calc(8px * var(--create-editor-scale, 1));
  overflow: hidden;
  display: flex;
  background: var(--ant-color-fill-tertiary);
}
.enhance-mode-thumb__half {
  flex: 1;
  height: 100%;
}
.enhance-mode-thumb__half--before {
  filter: blur(calc(1.2px * var(--create-editor-scale, 1))) saturate(0.85);
  opacity: 0.72;
}
.enhance-mode-thumb__half--after {
  filter: contrast(1.08) saturate(1.05);
}
.enhance-mode-thumb--redraw_ultra .enhance-mode-thumb__half--before {
  background: var(--ant-color-bg-container);
}
.enhance-mode-thumb--redraw_ultra .enhance-mode-thumb__half--after {
  background: var(--ant-color-bg-container);
}
.enhance-mode-thumb--lossless_upscale .enhance-mode-thumb__half--before {
  background: var(--ant-color-bg-container);
}
.enhance-mode-thumb--lossless_upscale .enhance-mode-thumb__half--after {
  background: var(--ant-color-bg-container);
}
.enhance-mode-thumb__divider {
  position: absolute;
  left: 50%;
  top: calc(4px * var(--create-editor-scale, 1));
  bottom: calc(4px * var(--create-editor-scale, 1));
  width: calc(2px * var(--create-editor-scale, 1));
  margin-left: calc(-1px * var(--create-editor-scale, 1));
  background: var(--ant-color-fill-tertiary);
  border-radius: calc(1px * var(--create-editor-scale, 1));
  box-shadow: none;
}
.enhance-mode-body {
  flex: 1;
  min-width: 0;
}
.enhance-mode-title-row {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: calc(4px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1));
  font-size: calc(14px * var(--create-editor-scale, 1));
  font-weight: 600;
  line-height: 1.35;
}
.enhance-mode-title {
  color: var(--ant-color-text);
}
.enhance-mode-cost {
  font-size: calc(12px * var(--create-editor-scale, 1));
  font-weight: 500;
  color: var(--ant-color-text-secondary);
  display: inline-flex;
  align-items: center;
  gap: calc(2px * var(--create-editor-scale, 1));
}
.enhance-mode-coin {
  width: calc(14px * var(--create-editor-scale, 1));
  height: calc(14px * var(--create-editor-scale, 1));
  vertical-align: middle;
  display: inline-block;
}
.enhance-mode-desc {
  margin: calc(6px * var(--create-editor-scale, 1)) 0 0;
  font-size: calc(12px * var(--create-editor-scale, 1));
  line-height: 1.45;
  color: var(--ant-color-text-secondary);
}
.enhance-mode-fade-enter-active,
.enhance-mode-fade-leave-active {
  transition: opacity 0.15s ease, transform 0.15s ease;
}
.enhance-mode-fade-enter-from,
.enhance-mode-fade-leave-to {
  opacity: 0;
  transform: translateY(calc(4px * var(--create-editor-scale, 1)));
}
.enhance-mode-panel.is-open-up.enhance-mode-fade-enter-from,
.enhance-mode-panel.is-open-up.enhance-mode-fade-leave-to {
  transform: translateY(calc(-4px * var(--create-editor-scale, 1)));
}
`

registerGlobalStyle('components/steps/enhance-image-mode-popover-styles', OwnStyles)
