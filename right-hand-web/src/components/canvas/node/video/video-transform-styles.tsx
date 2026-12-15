import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.video-transform-dock {
  position: absolute;
  z-index: 38;
  display: flex;
  align-items: center;
  gap: 12px;
  width: 960px;
  min-height: 74px;
  padding: 10px 16px;
  color: var(--ant-color-text);
  background: var(--ant-color-bg-elevated);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 18px;
  box-shadow: 0 14px 38px var(--ant-color-shadow);
}
.video-transform-dock > button {
  display: grid;
  place-items: center;
  flex: 0 0 40px;
  height: 40px;
  padding: 0;
  color: var(--ant-color-text);
  font-size: 20px;
  background: transparent;
  border: 0;
  border-radius: 10px;
  cursor: pointer;
}
.video-transform-dock > button:hover,
.video-transform-dock > button[aria-pressed="true"] {
  color: var(--ant-color-text);
  background: var(--ant-color-primary-bg);
}
.video-transform-dock > button[aria-pressed="true"] {
  color: var(--ant-color-primary);
}
.video-transform-dock > button:disabled {
  opacity: 0.45;
  cursor: default;
}
.video-transform-dock > button:focus-visible {
  outline: 2px solid var(--ant-color-border);
  outline-offset: 2px;
}
.video-transform-dock > .video-transform-dock__submit {
  flex-basis: 48px;
  height: 48px;
  color: var(--ant-color-text-light-solid);
  background: var(--ant-color-primary);
  border-radius: 13px;
}
.video-transform-dock > .video-transform-dock__submit:hover {
  color: var(--ant-color-text-light-solid);
  background: var(--ant-color-primary);
}
.video-transform-dock__timeline {
  flex: 1;
  min-width: 0;
}
.video-transform-dock .video-clip {
  padding: 0;
  border: 0;
  border-radius: 0;
  box-shadow: none;
  background: transparent;
}
.video-transform-dock .video-clip__track {
  min-width: 0;
}
.video-clip__playhead {
  position: absolute;
  top: 0;
  bottom: 0;
  z-index: 4;
  width: 2px;
  background: var(--ant-color-bg-container);
  pointer-events: none;
}
.video-transform-dock.is-crop {
  min-height: 54px;
  padding: 6px;
  gap: 12px;
  border-radius: 14px;
}
.video-transform-dock.is-crop > button {
  flex-basis: 32px;
  height: 32px;
  font-size: 16px;
}
.video-transform-dock__size {
  flex: 1;
  text-align: center;
  font-size: 13px;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}
.video-transform-dock__progress {
  position: absolute;
  left: 16px;
  right: 16px;
  bottom: -8px;
  height: 3px;
  background: var(--ant-color-bg-container);
  border-radius: 2px;
}
.video-transform-dock__progress > span {
  display: block;
  height: 100%;
  background: var(--ant-color-fill-tertiary);
  transition: width 0.2s;
}
.video-transform-dock__progress output {
  position: absolute;
  top: 5px;
  right: 0;
  font-size: 12px;
  color: var(--ant-color-text);
  background: var(--ant-color-bg-container);
  border-radius: 4px;
  padding: 2px 5px;
}
.video-shortcuts-popover .ant-popover-container {
  background: var(--ant-color-bg-elevated);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 16px;
}
.video-shortcuts {
  width: 520px;
  box-sizing: border-box;
  padding: var(--ant-padding-sm);
  color: var(--ant-color-text-secondary);
}
.video-shortcuts__heading {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 24px;
  color: var(--ant-color-text);
}
.video-shortcuts__heading button {
  border: 0;
  background: transparent;
  color: var(--ant-color-text-secondary);
  cursor: pointer;
}
.video-shortcuts__grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px 30px;
  font-size: 13px;
}
.video-shortcuts__grid > div {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.video-shortcuts__grid > div > span:last-child {
  display: flex;
  gap: 6px;
}
.video-shortcuts kbd {
  display: inline-block;
  padding: 6px 9px;
  border-radius: 7px;
  background: var(--ant-color-bg-container);
  color: var(--ant-color-text);
  font: inherit;
  white-space: nowrap;
}
.video-crop-surface {
  position: absolute;
  z-index: 37;
  overflow: hidden;
  pointer-events: auto;
  touch-action: none;
  user-select: none;
}
.video-crop-frame {
  position: absolute;
  border: 1px solid var(--ant-color-border-secondary);
  box-shadow: 0 0 0 9999px var(--ant-color-shadow);
  cursor: move;
  touch-action: none;
}
.video-crop-frame__size {
  position: absolute;
  top: 7px;
  left: 7px;
  padding: 3px 6px;
  color: var(--ant-color-text);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  border-radius: 4px;
  background: var(--ant-color-bg-container);
  pointer-events: none;
}
.video-crop-frame__grid {
  position: absolute;
  inset: 0;
  pointer-events: none;
  background: linear-gradient(to right, transparent calc(33.333% - 0.5px), var(--ant-color-fill-tertiary) 33.333%, transparent calc(33.333% + 0.5px), transparent calc(66.666% - 0.5px), var(--ant-color-fill-tertiary) 66.666%, transparent calc(66.666% + 0.5px)), linear-gradient(to bottom, transparent calc(33.333% - 0.5px), var(--ant-color-fill-tertiary) 33.333%, transparent calc(33.333% + 0.5px), transparent calc(66.666% - 0.5px), var(--ant-color-fill-tertiary) 66.666%, transparent calc(66.666% + 0.5px));
}
.video-crop-handle {
  position: absolute;
  width: 11px;
  height: 11px;
  padding: 0;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 50%;
  background: var(--ant-color-bg-container);
  transform: translate(-50%, -50%);
  touch-action: none;
}
.video-crop-handle.is-nw {
  left: 0;
  top: 0;
  cursor: nwse-resize;
}
.video-crop-handle.is-n {
  left: 50%;
  top: 0;
  cursor: ns-resize;
}
.video-crop-handle.is-ne {
  left: 100%;
  top: 0;
  cursor: nesw-resize;
}
.video-crop-handle.is-w {
  left: 0;
  top: 50%;
  cursor: ew-resize;
}
.video-crop-handle.is-e {
  left: 100%;
  top: 50%;
  cursor: ew-resize;
}
.video-crop-handle.is-sw {
  left: 0;
  top: 100%;
  cursor: nesw-resize;
}
.video-crop-handle.is-s {
  left: 50%;
  top: 100%;
  cursor: ns-resize;
}
.video-crop-handle.is-se {
  left: 100%;
  top: 100%;
  cursor: nwse-resize;
}
@media (max-width: 640px) {
  .video-transform-dock {
    flex-wrap: wrap;
    gap: 6px;
  }
  .video-transform-dock__timeline {
    flex-basis: calc(100% - 104px);
  }
  .video-shortcuts__grid {
    grid-template-columns: 1fr;
  }
}
`

registerGlobalStyle('components/canvas/node/video/video-transform-styles', OwnStyles)
