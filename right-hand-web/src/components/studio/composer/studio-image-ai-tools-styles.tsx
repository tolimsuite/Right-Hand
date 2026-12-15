import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.studio-image-ai-panel {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-width: 0;
  color: var(--studio-ui-text, #e8ebf0);
}
.studio-image-ai-panel--hd {
  font-size: 13px;
}
.studio-image-ai-panel__tabs {
  display: inline-flex;
  gap: 4px;
  padding: 3px;
  border-radius: 12px;
  background: var(--studio-ui-control, rgba(255, 255, 255, 0.05));
}
.studio-image-ai-panel__tabs button {
  min-width: 88px;
  height: 32px;
  padding: 0 12px;
  color: var(--studio-ui-muted, #8e97a5);
  border: 0;
  border-radius: 9px;
  background: transparent;
  font: inherit;
  font-size: 13px;
  cursor: pointer;
}
.studio-image-ai-panel__tabs button.is-active {
  color: var(--studio-ui-text, #fff);
  background: var(--studio-ui-selected, rgba(255, 255, 255, 0.1));
}
.studio-image-ai-panel__tabs button:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}
.studio-image-ai-panel__rows {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.studio-image-ai-panel__hint {
  margin: 0;
  color: var(--studio-ui-muted, #aeb5c0);
  font-size: 12px;
  line-height: 1.5;
}
.studio-image-ai-panel__row {
  display: grid;
  grid-template-columns: 88px minmax(0, 1fr);
  align-items: center;
  gap: 12px;
  margin: 0;
}
.studio-image-ai-panel__row > span {
  color: var(--studio-ui-muted, #9aa3af);
  font-size: 13px;
}
.studio-image-ai-panel__select {
  min-width: 0;
  height: 36px;
  display: inline-flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 0 12px;
  color: var(--studio-ui-text, #eef1f5);
  border: 1px solid var(--studio-ui-border, rgba(255, 255, 255, 0.08));
  border-radius: 10px;
  background: var(--studio-ui-control, rgba(255, 255, 255, 0.04));
  font: inherit;
  cursor: pointer;
}
.studio-image-ai-panel__select em {
  flex: 1;
  overflow: hidden;
  font-style: normal;
  text-align: left;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.studio-image-ai-panel__select > .studio-image-ai-panel__select-icon {
  display: grid;
  flex: 0 0 auto;
  place-items: center;
  color: var(--studio-ui-text, #b8c2cf);
  font-style: normal;
}
.studio-image-ai-panel__select > .studio-image-ai-panel__select-icon img {
  width: 18px;
  height: 18px;
  object-fit: contain;
  border-radius: 4px;
}
.studio-image-ai-panel__select:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.studio-image-ai-panel__select--compact {
  height: 30px;
  padding: 0 8px;
  border-radius: 8px;
  font-size: 12px;
}
.studio-image-ai-panel__select--compact em {
  font-size: 12px;
}
.studio-image-ai-panel__select--compact > .studio-image-ai-panel__select-icon img {
  width: 14px;
  height: 14px;
}
.studio-image-ai-panel__segment {
  display: inline-flex;
  gap: 6px;
  padding: 3px;
  border-radius: 10px;
  background: var(--studio-ui-control, rgba(255, 255, 255, 0.04));
}
.studio-image-ai-panel__segment button {
  min-width: 52px;
  height: 30px;
  color: var(--studio-ui-text, #b8c0cb);
  border: 0;
  border-radius: 8px;
  background: transparent;
  font: inherit;
  cursor: pointer;
  transition: background 0.14s ease, color 0.14s ease;
}
.studio-image-ai-panel__segment button.is-active {
  color: var(--studio-ui-text, #fff);
  background: var(--studio-ui-selected, #0396ff);
}
.studio-image-ai-panel__footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-top: 8px;
  border-top: 1px solid var(--studio-ui-border, rgba(255, 255, 255, 0.06));
}
.studio-image-ai-panel__thumb {
  width: 44px;
  height: 44px;
  object-fit: cover;
  border-radius: 8px;
  background: var(--studio-ui-control, rgba(255, 255, 255, 0.06));
}
.studio-image-ai-panel__actions {
  display: inline-flex;
  align-items: center;
  gap: 10px;
}
.studio-image-ai-panel__eta {
  color: var(--studio-ui-muted, #aeb5c0);
  font-size: 12px;
}
.image-crop-overlay,
.image-expand-overlay {
  position: absolute;
  z-index: 6;
  inset: 0;
  overflow: visible;
  pointer-events: none;
}
.image-crop-overlay__frame,
.image-expand-overlay__frame {
  position: absolute;
  pointer-events: auto;
  border: 1.5px solid rgba(255, 255, 255, 0.92);
  box-shadow: 0 0 0 9999px rgba(0, 0, 0, 0.38);
}
.image-crop-overlay__frame {
  cursor: move;
  touch-action: none;
  user-select: none;
}
.image-expand-overlay__frame {
  overflow: visible;
  border-color: rgba(232, 236, 242, 0.92);
  background: transparent;
  box-shadow: none;
}
.image-expand-overlay__pad {
  position: absolute;
  inset: 0;
  overflow: hidden;
  pointer-events: none;
}
.image-expand-overlay__source {
  position: absolute;
  box-sizing: border-box;
  border: 1px dashed rgba(255, 255, 255, 0.28);
  background: transparent;
  box-shadow: 0 0 0 4000px rgba(18, 20, 26, 0.45);
  pointer-events: none;
}
.image-crop-overlay__grid,
.image-expand-overlay__grid {
  position: absolute;
  inset: 0;
  background: linear-gradient(to right, transparent 32.8%, rgba(255, 255, 255, 0.55) 33%, rgba(255, 255, 255, 0.55) 33.4%, transparent 33.6%, transparent 66%, rgba(255, 255, 255, 0.55) 66.2%, rgba(255, 255, 255, 0.55) 66.6%, transparent 66.8%), linear-gradient(to bottom, transparent 32.8%, rgba(255, 255, 255, 0.55) 33%, rgba(255, 255, 255, 0.55) 33.4%, transparent 33.6%, transparent 66%, rgba(255, 255, 255, 0.55) 66.2%, rgba(255, 255, 255, 0.55) 66.6%, transparent 66.8%);
  pointer-events: none;
}
.image-crop-overlay__handle,
.image-expand-overlay__handle {
  position: absolute;
  z-index: 2;
  width: 18px;
  height: 18px;
  padding: 0;
  border: 0;
  border-radius: 5px;
  background: rgba(236, 240, 246, 0.95);
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.35);
  pointer-events: auto;
  cursor: nwse-resize;
}
.image-crop-overlay__handle.is-n,
.image-crop-overlay__handle.is-s,
.image-expand-overlay__handle.is-n,
.image-expand-overlay__handle.is-s {
  width: 28px;
  height: 10px;
  cursor: ns-resize;
}
.image-crop-overlay__handle.is-w,
.image-crop-overlay__handle.is-e,
.image-expand-overlay__handle.is-w,
.image-expand-overlay__handle.is-e {
  width: 10px;
  height: 28px;
  cursor: ew-resize;
}
.image-crop-overlay__handle.is-nw,
.image-expand-overlay__handle.is-nw {
  left: -9px;
  top: -9px;
  cursor: nwse-resize;
}
.image-crop-overlay__handle.is-ne,
.image-expand-overlay__handle.is-ne {
  right: -9px;
  top: -9px;
  cursor: nesw-resize;
}
.image-crop-overlay__handle.is-sw,
.image-expand-overlay__handle.is-sw {
  left: -9px;
  bottom: -9px;
  cursor: nesw-resize;
}
.image-crop-overlay__handle.is-se,
.image-expand-overlay__handle.is-se {
  right: -9px;
  bottom: -9px;
  cursor: nwse-resize;
}
.image-crop-overlay__handle.is-n,
.image-expand-overlay__handle.is-n {
  left: 50%;
  top: -5px;
  transform: translateX(-50%);
}
.image-crop-overlay__handle.is-s,
.image-expand-overlay__handle.is-s {
  left: 50%;
  bottom: -5px;
  transform: translateX(-50%);
}
.image-crop-overlay__handle.is-w,
.image-expand-overlay__handle.is-w {
  left: -5px;
  top: 50%;
  transform: translateY(-50%);
}
.image-crop-overlay__handle.is-e,
.image-expand-overlay__handle.is-e {
  right: -5px;
  top: 50%;
  transform: translateY(-50%);
}
.image-tool-bar {
  position: absolute;
  z-index: 8;
  top: calc(100% + 14px);
  bottom: auto;
  left: 50%;
  display: inline-flex;
  flex-wrap: nowrap;
  align-items: center;
  gap: 8px;
  width: max-content;
  max-width: none;
  padding: 6px 10px;
  color: var(--studio-ui-text, #eef1f5);
  border: 1px solid var(--studio-ui-border, rgba(255, 255, 255, 0.1));
  border-radius: 999px;
  background: var(--studio-ui-surface, rgba(22, 24, 30, 0.94));
  box-shadow: 0 14px 36px var(--studio-ui-shadow, rgba(0, 0, 0, 0.42));
  backdrop-filter: blur(14px);
  white-space: nowrap;
  transform: translateX(-50%);
  animation: studio-image-tool-bar-in 0.2s ease both;
  pointer-events: auto;
  font-size: 12px;
  line-height: 1;
}
.image-edit-dock {
  position: absolute;
  z-index: 103;
  display: inline-flex;
  pointer-events: auto;
}
.image-tool-bar--chrome {
  position: relative;
  top: auto;
  left: auto;
  transform: none;
  font-size: 14px;
  animation: studio-image-tool-bar-in-chrome 0.2s ease both;
}
.image-tool-bar.image-tool-bar--chrome > button,
.image-tool-bar.image-tool-bar--chrome .image-tool-bar__ghost-label,
.image-tool-bar.image-tool-bar--chrome .image-tool-bar__chip,
.image-tool-bar.image-tool-bar--chrome .image-tool-bar__chip > span,
.image-tool-bar.image-tool-bar--chrome .composer-chip,
.image-tool-bar.image-tool-bar--chrome .canvas-dropdown-popover__trigger button,
.image-tool-bar.image-tool-bar--chrome .canvas-dropdown-popover__trigger .composer-chip,
.image-tool-bar.image-tool-bar--chrome .composer-chip > .studio-composer-chip__label {
  font: inherit;
  font-size: inherit;
  line-height: inherit;
}
.image-tool-bar--chrome > button,
.image-tool-bar--chrome .composer-chip,
.image-tool-bar--chrome .canvas-dropdown-popover__trigger .composer-chip {
  height: 34px;
}
.image-tool-bar--chrome .studio-composer-chip__arrow {
  font-size: 10px;
}
@keyframes studio-image-tool-bar-in-chrome {
  from {
    opacity: 0;
    transform: translateY(8px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}
.image-tool-bar > button,
.image-tool-bar .composer__send {
  height: 32px;
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 0 10px;
  color: var(--studio-ui-text, #e8ebf0);
  border: 0;
  border-radius: 999px;
  background: transparent;
  font: inherit;
  font-size: inherit;
  line-height: 1;
  white-space: nowrap;
  cursor: pointer;
}
.image-tool-bar > button > span {
  display: inline;
  white-space: nowrap;
}
.image-tool-bar .ant-dropdown-trigger,
.image-tool-bar .ant-popover-open,
.image-tool-bar [class*='ant-dropdown'],
.image-tool-bar > span {
  flex: 0 0 auto;
  max-width: none;
  white-space: nowrap;
}
.node-shell.is-image-editing,
.node-card.is-image-editing {
  overflow: visible !important;
  z-index: 6;
}
.image-tool-bar > button:hover,
.image-tool-bar__chip.is-active,
.studio-image-tool-bar__text.is-active {
  background: var(--studio-ui-selected, rgba(255, 255, 255, 0.1));
}
.image-tool-bar__chip {
  background: var(--studio-ui-control, rgba(255, 255, 255, 0.08)) !important;
}
.image-tool-bar__chip.is-primary {
  background: var(--studio-ui-control, rgba(255, 255, 255, 0.14)) !important;
}
.image-tool-bar__divider {
  flex: 0 0 auto;
  width: 1px;
  height: 18px;
  background: var(--studio-ui-border, rgba(255, 255, 255, 0.12));
}
.studio-image-tool-bar__text {
  color: var(--studio-ui-text, #d7dde6);
}
.image-tool-bar__ghost-label {
  display: none;
}
.image-tool-param-popover__trigger {
  display: inline-flex;
}
.image-tool-param-panel {
  width: 320px;
  box-sizing: border-box;
  padding: 14px 16px;
}
.image-tool-param-panel__row {
  display: grid;
  grid-template-columns: 56px minmax(0, 1fr);
  align-items: center;
  gap: 12px;
  min-height: 44px;
  color: var(--studio-ui-text, #eef1f5);
  font-size: 14px;
  line-height: 1.4;
}
.image-tool-param-panel__label {
  color: var(--studio-ui-muted, #9aa3af);
  font-size: 14px;
  font-weight: 500;
}
.image-tool-param-panel__control {
  min-width: 0;
}
.studio-image-expand-param-select {
  position: relative;
  display: block;
  width: 100%;
}
.studio-image-expand-param-select select {
  width: 100%;
  height: 40px;
  padding: 0 32px 0 12px;
  color: var(--studio-ui-text, #eef1f5);
  border: 1px solid var(--studio-ui-border, rgba(255, 255, 255, 0.1));
  border-radius: 10px;
  background: var(--studio-ui-control, rgba(255, 255, 255, 0.05));
  font: inherit;
  font-size: 14px;
  line-height: 1.4;
  cursor: pointer;
  appearance: none;
}
.studio-image-expand-param-select select:hover,
.studio-image-expand-param-select select:focus-visible {
  border-color: var(--studio-ui-border-strong, rgba(255, 255, 255, 0.18));
  background: var(--studio-ui-hover, rgba(255, 255, 255, 0.08));
  outline: none;
}
.studio-image-expand-param-select__arrow {
  position: absolute;
  top: 50%;
  right: 12px;
  color: var(--studio-ui-muted, #8f99a6);
  font-size: 10px;
  pointer-events: none;
  transform: translateY(-50%);
}
.image-tool-param-panel__segmented {
  display: inline-flex;
  width: 100%;
  gap: 4px;
  padding: 4px;
  border-radius: 10px;
  background: var(--studio-ui-control, rgba(255, 255, 255, 0.05));
}
.image-tool-param-panel__segmented button {
  flex: 1;
  height: 32px;
  color: var(--studio-ui-text, #c5ccd6);
  border: 0;
  border-radius: 8px;
  background: transparent;
  font: inherit;
  font-size: 14px;
  cursor: pointer;
  transition: background 0.14s ease, color 0.14s ease;
}
.image-tool-param-panel__segmented button:hover {
  color: var(--studio-ui-text, #eef1f5);
  background: var(--studio-ui-hover, rgba(255, 255, 255, 0.08));
}
.image-tool-param-panel__segmented button.is-active {
  color: var(--studio-ui-text, #ffffff);
  background: var(--studio-ui-selected, rgba(3, 150, 255, 0.88));
}
.sr-only {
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
.node-card__hd-placeholder {
  display: grid;
  place-items: center;
  width: 100%;
  height: 100%;
  min-height: 160px;
  color: var(--studio-ui-muted, #8e97a5);
  font-size: 14px;
  text-align: center;
  letter-spacing: 0.02em;
}
@keyframes studio-image-tool-bar-in {
  from {
    opacity: 0;
    transform: translateX(-50%) translateY(8px);
  }
  to {
    opacity: 1;
    transform: translateX(-50%) translateY(0);
  }
}
@media (prefers-reduced-motion: reduce) {
  .image-tool-bar {
    animation: none;
  }
}
.image-matting-sparkle {
  position: relative;
  display: grid;
  place-items: center;
  width: 100%;
  height: 100%;
  min-height: 160px;
  overflow: hidden;
  border-radius: inherit;
  background: #0a0b0e;
}
.image-matting-sparkle > canvas {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  pointer-events: none;
}
.image-matting-sparkle__label {
  position: relative;
  z-index: 1;
  padding: 6px 12px;
  color: rgba(232, 236, 242, 0.88);
  border-radius: 999px;
  background: rgba(12, 14, 18, 0.45);
  font-size: 12px;
  letter-spacing: 0.06em;
  backdrop-filter: blur(6px);
}
.node-card.is-matting-result .image-node-preview {
  background-color: var(--studio-ui-surface, #1a1c22);
  background-image: linear-gradient(45deg, var(--studio-ui-surface, #2a2e38) 25%, transparent 25%), linear-gradient(-45deg, var(--studio-ui-surface, #2a2e38) 25%, transparent 25%), linear-gradient(45deg, transparent 75%, var(--studio-ui-surface, #2a2e38) 75%), linear-gradient(-45deg, transparent 75%, var(--studio-ui-surface, #2a2e38) 75%);
  background-size: 16px 16px;
  background-position: 0 0, 0 8px, 8px -8px, -8px 0;
}
.node-card.is-matting-result .image-node-preview > img {
  background: transparent;
}
.node-card__media-stage {
  position: relative;
  flex: 1;
  min-height: 0;
  width: 100%;
  display: flex;
  flex-direction: column;
}
.node-card__media-stage > :first-child {
  flex: 1 1 auto;
  min-height: 0;
  width: 100%;
}
.node-card.is-image-editing .image-node-preview,
.node-card.is-image-editing .node-card__preview {
  pointer-events: none;
  user-select: none;
}
.node-card.is-image-editing .image-node-preview img,
.node-card.is-image-editing .video-node-preview video {
  pointer-events: none;
  user-select: none;
}
.node-card.is-image-editing .image-node-preview__actions,
.node-card.is-image-editing .video-node-preview__play {
  opacity: 0;
  pointer-events: none;
}
.image-mask-overlay {
  position: absolute;
  z-index: 1;
  inset: 0;
  overflow: hidden;
  border-radius: inherit;
  touch-action: none;
  pointer-events: auto;
  background: transparent;
}
.image-mask-surface {
  position: absolute;
  z-index: 102;
  overflow: hidden;
  border-radius: 16px;
  touch-action: none;
  pointer-events: auto;
  box-sizing: border-box;
}
.image-mask-surface .image-mask-overlay {
  border-radius: inherit;
}
.studio-image-mask-overlay--brush {
  cursor: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' viewBox='0 0 24 24' fill='%23ffffff'%3E%3Cpath d='M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a1.003 1.003 0 0 0 0-1.42l-2.34-2.34a1.003 1.003 0 0 0-1.42 0l-1.83 1.83 3.75 3.75 1.84-1.82z'/%3E%3C/svg%3E") 0 24, crosshair;
}
.studio-image-mask-overlay--rect {
  cursor: crosshair;
}
.studio-image-mask-overlay--eraser {
  cursor: cell;
}
.image-mask-overlay__canvas {
  display: block;
  width: 100%;
  height: 100%;
  pointer-events: none;
}
.image-edit-dock--top {
  z-index: 104;
}
.image-tool-bar--mask-top,
.image-tool-bar--mask-bottom {
  min-height: 44px;
  min-width: 480px;
  justify-content: flex-start;
}
.studio-image-edit-dock--erase .image-tool-bar--mask-top,
.studio-image-edit-dock--erase .image-tool-bar--mask-bottom,
.studio-image-edit-dock--repaint .image-tool-bar--mask-top,
.studio-image-edit-dock--repaint .image-mask-bottom--repaint {
  box-sizing: border-box;
  width: max-content;
  min-width: 520px;
  max-width: min(640px, 92vw);
}
.image-tool-bar--mask-top > button.is-active,
.image-tool-bar--mask-top .image-tool-bar__tool.is-active {
  background: var(--studio-ui-selected, rgba(255, 255, 255, 0.12));
}
.image-tool-bar--mask-top .image-tool-bar__tool {
  width: 32px;
  height: 32px;
  padding: 0;
  border: 0;
  border-radius: 999px;
  background: transparent;
  color: var(--studio-ui-text, #e8ebf0);
  font-size: 15px;
  cursor: pointer;
}
.image-tool-bar--mask-top .image-tool-bar__tool:hover:not(:disabled) {
  background: var(--studio-ui-hover, rgba(255, 255, 255, 0.08));
}
.image-tool-bar--mask-top > button:disabled,
.image-tool-bar--mask-top .image-tool-bar__tool:disabled {
  opacity: 0.35;
  cursor: not-allowed;
}
.image-tool-bar__brush {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  gap: 8px;
  min-width: 132px;
  padding: 0 4px 0 8px;
  color: var(--studio-ui-text, #c5ccd6);
}
.image-tool-bar__brush.image-lighting-slider {
  display: inline-flex;
  flex-direction: row;
  align-items: center;
  gap: 8px;
}
.image-tool-bar__brush .image-lighting-slider__row {
  display: flex;
  flex: 1;
  grid-template-columns: minmax(0, 1fr);
  min-width: 88px;
}
.image-tool-bar__brush .ant-slider {
  flex: 1;
  margin: 0;
  min-width: 88px;
}
.image-mask-bottom__params {
  display: flex;
  flex: 1;
  align-items: center;
  gap: 6px;
  min-width: 0;
}
.image-tool-bar--mask-bottom .image-mask-bottom__params,
.image-mask-bottom--repaint .image-mask-bottom__params {
  width: 100%;
}
.image-mask-bottom__params .studio-credit-send {
  margin-left: auto;
  flex: 0 0 auto;
}
.studio-image-tool-bar--erase .image-mask-bottom__params {
  width: 100%;
  justify-content: flex-start;
}
.image-mask-bottom--repaint {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-width: 460px;
  max-width: min(560px, 92vw);
  padding: 12px 14px;
  color: var(--studio-ui-text, #eef1f5);
  border: 1px solid var(--studio-ui-border, rgba(255, 255, 255, 0.1));
  border-radius: 18px;
  background: var(--studio-ui-surface, rgba(22, 24, 30, 0.94));
  box-shadow: 0 14px 36px var(--studio-ui-shadow, rgba(0, 0, 0, 0.42));
  backdrop-filter: blur(14px);
  animation: studio-image-tool-bar-in-chrome 0.2s ease both;
}
.image-mask-bottom__prompt {
  width: 100%;
  min-height: 56px;
  max-height: 120px;
  padding: 8px 4px;
  color: var(--studio-ui-text, #eef1f5);
  border: 0;
  border-radius: 8px;
  background: transparent;
  font: inherit;
  font-size: 14px;
  line-height: 1.45;
  resize: none;
  outline: none;
}
.image-mask-bottom__prompt::placeholder {
  color: var(--studio-ui-muted, #7d8694);
}
.image-mask-bottom--repaint .image-mask-bottom__params {
  padding-top: 8px;
  border-top: 1px solid var(--studio-ui-border, rgba(255, 255, 255, 0.06));
}
.image-mask-bottom__params .canvas-dropdown-popover__trigger {
  display: inline-flex;
}
.grid-split-menu {
  min-width: 196px;
}
.grid-split-menu__divider {
  display: block;
  height: 1px;
  margin: 6px 8px;
  background: var(--studio-ui-border, rgba(255, 255, 255, 0.08));
}
.grid-split-menu__custom {
  white-space: nowrap;
}
.grid-split-menu__chevron {
  flex: 0 0 auto;
  color: var(--studio-ui-muted, #8e97a5);
  font-size: 10px;
}
.grid-custom-panel {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-width: 168px;
  padding: 4px;
  color: var(--studio-ui-text, #e8ebf0);
}
.grid-custom-panel > strong {
  font-size: 13px;
  font-weight: 600;
}
.grid-custom-panel__board {
  display: grid;
  gap: 4px;
}
.grid-custom-panel__cell {
  width: 22px;
  height: 22px;
  border: 1px solid var(--studio-ui-border, rgba(255, 255, 255, 0.14));
  border-radius: 4px;
  background: var(--studio-ui-control, rgba(255, 255, 255, 0.04));
  cursor: pointer;
}
.grid-custom-panel__cell.is-active {
  border-color: var(--studio-ui-border-strong, #4f8cff);
  background: var(--studio-ui-selected, rgba(79, 140, 255, 0.35));
}
.grid-custom-panel__hint {
  color: var(--studio-ui-muted, #9aa3af);
  font-size: 12px;
}
.image-grid-surface {
  z-index: 24;
  overflow: hidden;
  border-radius: 2px;
  pointer-events: auto;
}
.image-grid-overlay {
  position: relative;
  width: 100%;
  height: 100%;
  cursor: crosshair;
  user-select: none;
  touch-action: none;
}
.image-grid-overlay__lines {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  pointer-events: none;
}
.image-grid-overlay__lines line {
  stroke: rgba(255, 255, 255, 0.55);
  stroke-width: 0.03;
}
.image-grid-overlay__cells {
  position: absolute;
  inset: 0;
  display: grid;
}
.image-grid-overlay__cell {
  position: relative;
  border: 1px solid transparent;
  box-sizing: border-box;
}
.image-grid-overlay__cell.is-hover {
  background: rgba(79, 140, 255, 0.12);
}
.image-grid-overlay__cell.is-selected {
  border-color: #4f8cff;
  background: rgba(79, 140, 255, 0.22);
  box-shadow: inset 0 0 0 1px rgba(79, 140, 255, 0.8);
}
.image-grid-overlay__label {
  position: absolute;
  top: 4px;
  left: 4px;
  padding: 1px 5px;
  color: #fff;
  border-radius: 4px;
  background: rgba(15, 18, 24, 0.72);
  font-size: 11px;
  line-height: 1.3;
  pointer-events: none;
}
.image-grid-overlay__hint {
  position: absolute;
  left: 50%;
  top: 50%;
  transform: translate(-50%, -50%);
  padding: 6px 12px;
  color: #eef1f5;
  border-radius: 8px;
  background: rgba(15, 18, 24, 0.72);
  font-size: 13px;
  pointer-events: none;
  white-space: nowrap;
}
.image-tool-bar--grid {
  gap: 8px;
}
.image-tool-bar--grid .image-tool-bar__ghost-label {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--studio-ui-text, #c9d0da);
}
.grid-storyboard-preview {
  display: grid;
  gap: 4px;
  width: 100%;
  height: 100%;
  padding: 10px;
  box-sizing: border-box;
  background: var(--studio-ui-surface, #14161b);
}
.grid-storyboard-preview__cell {
  position: relative;
  display: grid;
  place-items: center;
  overflow: hidden;
  min-height: 0;
  min-width: 0;
  padding: 0;
  color: var(--studio-ui-muted, #8e97a5);
  border: 1px dashed var(--studio-ui-border, rgba(255, 255, 255, 0.16));
  border-radius: 8px;
  background: var(--studio-ui-control, rgba(255, 255, 255, 0.03));
  cursor: pointer;
}
.grid-storyboard-preview__cell.is-filled {
  border-style: solid;
  border-color: var(--studio-ui-border, rgba(255, 255, 255, 0.08));
  background: var(--studio-ui-surface, #0f1115);
  cursor: grab;
}
.grid-storyboard-preview__cell.is-filled:active {
  cursor: grabbing;
}
.grid-storyboard-preview__cell.is-generating {
  opacity: 0.7;
}
.grid-storyboard-preview__cell > img,
.grid-storyboard-preview__cell > video {
  width: 100%;
  height: 100%;
  object-fit: cover;
  pointer-events: none;
}
.grid-storyboard-preview__serial {
  position: absolute;
  top: 4px;
  left: 4px;
  z-index: 1;
  padding: 1px 5px;
  color: #fff;
  border-radius: 4px;
  background: rgba(15, 18, 24, 0.72);
  font-size: 11px;
  line-height: 1.3;
  pointer-events: none;
}
.grid-storyboard-preview__badge {
  position: absolute;
  right: 4px;
  bottom: 4px;
  z-index: 1;
  padding: 1px 5px;
  color: #dce7ff;
  border-radius: 4px;
  background: rgba(60, 100, 220, 0.75);
  font-size: 10px;
  line-height: 1.3;
  pointer-events: none;
}
.grid-cell-menu {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 180px;
}
.grid-cell-menu > button {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  min-height: 36px;
  padding: 0 12px;
  color: var(--studio-ui-text, #e8ebf0);
  border: 0;
  border-radius: 8px;
  background: transparent;
  font: inherit;
  font-size: 14px;
  text-align: left;
  cursor: pointer;
}
.grid-cell-menu > button:hover {
  background: var(--studio-ui-hover, rgba(255, 255, 255, 0.06));
}
.layer-split-top {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  gap: 6px;
  width: max-content;
  min-width: max-content;
  max-width: none;
  min-height: 44px;
  padding: 6px 10px;
  color: var(--studio-ui-text, #eef1f5);
  border: 1px solid var(--studio-ui-border, rgba(255, 255, 255, 0.1));
  border-radius: 999px;
  background: var(--studio-ui-surface, rgba(22, 24, 30, 0.94));
  box-shadow: 0 14px 36px var(--studio-ui-shadow, rgba(0, 0, 0, 0.42));
  backdrop-filter: blur(14px);
  white-space: nowrap;
  animation: studio-image-tool-bar-in-chrome 0.2s ease both;
}
.layer-split-top > button,
.layer-split-top > a {
  height: 34px;
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 0 10px;
  color: var(--studio-ui-text, #e8ebf0);
  border: 0;
  border-radius: 999px;
  background: transparent;
  font: inherit;
  font-size: 14px;
  line-height: 1;
  white-space: nowrap;
  text-decoration: none;
  cursor: pointer;
}
.layer-split-top > button:hover:not(:disabled),
.layer-split-top > a:hover {
  background: var(--studio-ui-hover, rgba(255, 255, 255, 0.1));
}
.layer-split-top > button:disabled {
  opacity: 0.35;
  cursor: not-allowed;
}
.layer-split-top__divider {
  width: 1px;
  height: 18px;
  margin: 0 2px;
  background: var(--studio-ui-border, rgba(255, 255, 255, 0.08));
}
.layer-split-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
  box-sizing: border-box;
  width: 28rem;
  min-width: 18rem;
  padding: 14px 16px 12px;
  color: var(--studio-ui-text, #eef1f5);
  border: 1px solid var(--studio-ui-border, rgba(255, 255, 255, 0.1));
  border-radius: 18px;
  background: var(--studio-ui-panel, rgba(22, 24, 30, 0.96));
  box-shadow: 0 14px 36px var(--studio-ui-shadow, rgba(0, 0, 0, 0.42));
  backdrop-filter: blur(var(--studio-ui-blur, 14px));
  animation: studio-image-tool-bar-in-chrome 0.2s ease both;
}
.layer-split-panel__title {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
  line-height: 1.3;
}
.layer-split-panel__fields {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 8rem);
  gap: 8px;
}
.layer-split-panel__fields label {
  display: grid;
  gap: 5px;
  color: var(--studio-ui-muted, #9aa3af);
  font-size: 12px;
}
.layer-split-panel__fields .canvas-dropdown-popover__trigger {
  display: block;
  min-width: 0;
}
.layer-split-panel__select {
  min-width: 0;
  width: 100%;
  height: 34px;
  padding: 0 8px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  color: var(--studio-ui-text, #eef1f5);
  border: 1px solid var(--studio-ui-border, rgba(255, 255, 255, 0.12));
  border-radius: 8px;
  background: var(--studio-ui-control, #252933);
  font: inherit;
  text-align: left;
  cursor: pointer;
}
.layer-split-panel__select:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.layer-split-panel__status {
  margin: 0;
  color: var(--studio-ui-muted, #9aa3af);
  font-size: 12px;
  line-height: 1.45;
}
.layer-split-panel__regions {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin: 0;
  padding: 0;
  max-height: 7.5rem;
  overflow-y: auto;
  list-style: none;
}
.layer-split-panel__region {
  display: flex;
  width: 100%;
  align-items: center;
  gap: 10px;
  padding: 8px 10px;
  color: inherit;
  border: 0;
  border-radius: 10px;
  background: var(--studio-ui-control, rgba(255, 255, 255, 0.05));
  font: inherit;
  font-size: 13px;
  text-align: left;
  cursor: pointer;
}
.layer-split-panel__region.is-active,
.layer-split-panel__region:hover {
  background: var(--studio-ui-selected, rgba(255, 255, 255, 0.12));
}
.layer-split-panel__thumb {
  display: block;
  width: 2rem;
  height: 2rem;
  flex: 0 0 auto;
  overflow: hidden;
  border-radius: 6px;
  background: var(--studio-ui-control, rgba(255, 255, 255, 0.08));
  object-fit: cover;
  background-repeat: no-repeat;
}
.layer-split-panel__thumb-fallback {
  display: grid;
  place-items: center;
  width: 2rem;
  height: 2rem;
  flex: 0 0 auto;
  border-radius: 6px;
  background: var(--studio-ui-control, rgba(255, 255, 255, 0.08));
  font-size: 11px;
  color: var(--studio-ui-muted, #9aa3af);
}
.layer-split-panel__prompt {
  width: 100%;
  min-height: 4.5rem;
  max-height: 8rem;
  box-sizing: border-box;
  margin: 0;
  padding: 10px 12px;
  color: var(--studio-ui-text, #eef1f5);
  border: 1px solid var(--studio-ui-border, rgba(255, 255, 255, 0.08));
  border-radius: 12px;
  background: var(--studio-ui-surface, rgba(0, 0, 0, 0.28));
  font: inherit;
  font-size: 13px;
  line-height: 1.5;
  resize: vertical;
  outline: none;
}
.layer-split-panel__prompt-wrap {
  display: flex;
  align-items: flex-start;
  gap: 10px;
}
.layer-split-panel__prompt-wrap .layer-split-panel__thumb {
  width: 3rem;
  height: 3rem;
}
.layer-split-panel__prompt::placeholder {
  color: var(--studio-ui-muted, #7d8694);
}
.layer-split-panel__actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 4px;
}
.layer-split-panel__reason {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  margin: 0 auto 0 0;
  overflow: hidden;
  color: var(--studio-ui-muted, #9aa3af);
  font-size: 12px;
  line-height: 1.3;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.layer-split-panel__reason::before {
  content: '';
  flex: 0 0 auto;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--studio-ui-accent, #8fb4ff);
  opacity: 0.7;
}
.layer-split-panel__btn {
  height: 36px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 0 14px;
  border: 0;
  border-radius: 10px;
  font: inherit;
  font-size: 13px;
  font-weight: 500;
  line-height: 1;
  cursor: pointer;
}
.layer-split-panel__btn--ghost {
  color: var(--studio-ui-text, #e8ebf0);
  background: var(--studio-ui-control, rgba(255, 255, 255, 0.1));
}
.layer-split-panel__btn--ghost:hover {
  background: var(--studio-ui-hover, rgba(255, 255, 255, 0.16));
}
.layer-split-panel__btn--primary {
  color: var(--studio-ui-inverse, #111);
  background: var(--studio-ui-accent, #fff);
}
.layer-split-panel__btn--primary .credit-amount,
.layer-split-panel__btn--primary .credit-amount b {
  color: var(--studio-ui-inverse, #111);
}
.layer-split-panel__btn--primary:hover {
  background: var(--studio-ui-accent, #f3f4f6);
}
.layer-split-panel__btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}
.layer-split-tip {
  pointer-events: none;
  position: absolute;
  left: 50%;
  top: 50%;
  z-index: 2;
  max-width: 16rem;
  padding: 10px 14px;
  color: var(--studio-ui-text, #fff);
  border-radius: 10px;
  background: var(--studio-ui-surface, rgba(17, 18, 22, 0.82));
  box-shadow: 0 8px 24px var(--studio-ui-shadow, rgba(0, 0, 0, 0.35));
  font-size: 13px;
  font-weight: 500;
  line-height: 1.4;
  text-align: center;
  transform: translate(-50%, -50%);
  white-space: normal;
}
.layer-split-rect {
  pointer-events: none;
  position: absolute;
  box-sizing: border-box;
  border: 2px solid rgba(255, 255, 255, 0.75);
}
.layer-split-rect.is-active {
  pointer-events: auto;
  border-color: #fff;
}
.layer-split-rect__handle {
  position: absolute;
  width: 10px;
  height: 10px;
  box-sizing: border-box;
  border: 2px solid #111;
  border-radius: 2px;
  background: #fff;
  padding: 0;
  pointer-events: auto;
  cursor: pointer;
}
.layer-split-rect__handle.is-nw {
  left: -5px;
  top: -5px;
  cursor: nwse-resize;
}
.layer-split-rect__handle.is-n {
  left: 50%;
  top: -5px;
  cursor: ns-resize;
  transform: translateX(-50%);
}
.layer-split-rect__handle.is-ne {
  right: -5px;
  top: -5px;
  cursor: nesw-resize;
}
.layer-split-rect__handle.is-w {
  left: -5px;
  top: 50%;
  cursor: ew-resize;
  transform: translateY(-50%);
}
.layer-split-rect__handle.is-e {
  right: -5px;
  top: 50%;
  cursor: ew-resize;
  transform: translateY(-50%);
}
.layer-split-rect__handle.is-sw {
  left: -5px;
  bottom: -5px;
  cursor: nesw-resize;
}
.layer-split-rect__handle.is-s {
  left: 50%;
  bottom: -5px;
  cursor: ns-resize;
  transform: translateX(-50%);
}
.layer-split-rect__handle.is-se {
  right: -5px;
  bottom: -5px;
  cursor: nwse-resize;
}
.layer-compose-panel {
  display: flex;
  align-items: center;
  gap: 12px;
  box-sizing: border-box;
  width: 32rem;
  min-width: 18rem;
  padding: 12px 14px;
  color: var(--studio-ui-text, #eef1f5);
  border: 1px solid var(--studio-ui-border, rgba(255, 255, 255, 0.1));
  border-radius: 18px;
  background: var(--studio-ui-panel, rgba(22, 24, 30, 0.96));
  box-shadow: 0 14px 36px var(--studio-ui-shadow, rgba(0, 0, 0, 0.42));
  backdrop-filter: blur(var(--studio-ui-blur, 14px));
  font-size: 13px;
  line-height: 1.4;
  animation: studio-image-tool-bar-in-chrome 0.2s ease both;
}
.layer-compose-panel__copy {
  flex: 1 1 auto;
  min-width: 0;
}
.layer-compose-layer {
  position: absolute;
  box-sizing: border-box;
  border: 1px solid rgba(255, 255, 255, 0.4);
}
.layer-compose-layer.is-active {
  z-index: 2;
  border: 2px solid #fff;
}
.layer-compose-layer.is-extracting {
  outline: 2px dashed rgba(125, 211, 252, 0.9);
  outline-offset: 2px;
}
`

registerGlobalStyle('components/studio/composer/studio-image-ai-tools-styles', OwnStyles)
