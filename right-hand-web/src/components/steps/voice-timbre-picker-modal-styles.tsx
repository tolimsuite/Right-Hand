import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.voice-picker-select-popup,
.voice-timbre-picker-wrap {
  --voice-picker-control-surface: var(--ant-color-fill-tertiary);
  --voice-picker-control-surface-active: var(--ant-color-fill-tertiary);
  --voice-picker-list-max-h: min(48vh, 520px);
}
html.app-shell-create .voice-timbre-picker-wrap .voice-picker-select.ant-select {
  --ant-select-selector-bg: var(--voice-picker-control-surface);
  --ant-color-border: var(--ant-color-border-secondary);
}
html.app-shell-create .voice-timbre-picker-wrap .voice-picker-select.ant-select .ant-select-selector,
.voice-timbre-picker-wrap .voice-picker-select .ant-select-selector {
  height: 44px !important;
  min-height: 44px !important;
  border-radius: 10px !important;
  background: var(--voice-picker-control-surface) !important;
  background-color: var(--voice-picker-control-surface) !important;
  border: 1px solid var(--ant-color-border-secondary) !important;
  border-color: var(--ant-color-border-secondary) !important;
  box-shadow: none !important;
}
html.app-shell-create .voice-timbre-picker-wrap .voice-picker-select.ant-select:not(.ant-select-disabled):hover .ant-select-selector,
html.app-shell-create .voice-timbre-picker-wrap .voice-picker-select.ant-select-open .ant-select-selector,
.voice-timbre-picker-wrap .voice-picker-select:hover .ant-select-selector,
.voice-timbre-picker-wrap .voice-picker-select.ant-select-open .ant-select-selector {
  background: var(--voice-picker-control-surface-active) !important;
  background-color: var(--voice-picker-control-surface-active) !important;
  border-color: var(--ant-color-primary-border) !important;
  box-shadow: none !important;
}
html.app-shell-create .voice-timbre-picker-wrap .voice-picker-select.ant-select-focused:not(.ant-select-disabled) .ant-select-selector,
.voice-timbre-picker-wrap .voice-picker-select.ant-select-focused:not(.ant-select-disabled) .ant-select-selector {
  background: var(--voice-picker-control-surface-active) !important;
  background-color: var(--voice-picker-control-surface-active) !important;
  border-color: var(--ant-color-primary-border) !important;
  box-shadow: none !important;
}
.voice-timbre-picker-wrap .voice-picker-select .ant-select-selection-item {
  line-height: 42px !important;
  font-size: 13px;
  color: var(--ant-color-text) !important;
}
.voice-timbre-picker-wrap .voice-picker-select .ant-select-selection-placeholder {
  line-height: 42px !important;
  font-size: 13px;
  color: var(--ant-color-text-secondary) !important;
}
.voice-timbre-picker-wrap .voice-picker-select .ant-select-arrow {
  color: var(--ant-color-text-secondary) !important;
}
.voice-picker-select-popup.ant-select-dropdown {
  background: var(--voice-picker-control-surface) !important;
  border: 1px solid var(--ant-color-border-secondary) !important;
}
.voice-picker-select-popup .ant-select-item {
  color: var(--ant-color-text) !important;
}
.voice-picker-select-popup .ant-select-item-option-selected:not(.ant-select-item-option-disabled) {
  background: var(--ant-color-fill-tertiary) !important;
  color: var(--ant-color-primary) !important;
  font-weight: 600;
}
.voice-picker-select-popup .ant-select-item-option-active:not(.ant-select-item-option-disabled) {
  background: var(--ant-color-fill-tertiary) !important;
}
.voice-picker-filters {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 16px;
}
.voice-picker-select {
  min-width: 0;
  flex: 1 0 100px;
}
.voice-picker-list {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 220px), 1fr));
  grid-auto-rows: max-content;
  align-content: start;
  gap: 12px;
  max-height: var(--voice-picker-list-max-h, min(48vh, 520px));
  overflow-y: auto;
}
.voice-card {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  background: var(--ant-color-bg-layout);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  min-height: 64px;
  transition: background 0.2s, border-color 0.2s;
}
.voice-card.is-selected {
  border-color: var(--ant-color-primary-border);
}
.voice-card-avatar-wrap {
  position: relative;
  width: 44px;
  height: 44px;
  flex-shrink: 0;
  border-radius: 50%;
  overflow: hidden;
  cursor: pointer;
}
.voice-card-avatar-wrap .voice-card-avatar-shimmer {
  width: 100%;
  height: 100%;
}
.voice-card-avatar-wrap .voice-card-avatar {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.voice-card-avatar-mask {
  position: absolute;
  inset: 0;
  z-index: 3;
  background: var(--ant-color-bg-layout);
  opacity: 0;
  transition: opacity 0.2s;
  pointer-events: none;
}
.voice-card-avatar-wrap:hover .voice-card-avatar-mask,
.voice-card-avatar-wrap.is-audio-playing .voice-card-avatar-mask {
  opacity: 1;
}
.voice-card-play-inner {
  position: absolute;
  inset: 0;
  z-index: 4;
  display: flex;
  align-items: center;
  justify-content: center;
  opacity: 0;
  transition: opacity 0.2s;
  pointer-events: none;
}
.voice-card-play-icon {
  display: block;
  width: 24px;
  height: 24px;
}
.voice-card-avatar-wrap:hover .voice-card-play-inner,
.voice-card-avatar-wrap.is-audio-playing .voice-card-play-inner {
  opacity: 1;
}
.voice-card-pause {
  opacity: 1 !important;
}
.voice-card-eq {
  display: flex;
  align-items: flex-end;
  gap: 3px;
  height: 16px;
}
.eq-bar {
  width: 3px;
  background: var(--ant-color-fill-tertiary);
  border-radius: 2px;
  transform-origin: center bottom;
  animation: voice-eq 0.45s ease-in-out infinite alternate;
}
.eq-bar-1 {
  height: 8px;
  animation-delay: 0s;
}
.eq-bar-2 {
  height: 16px;
  animation-delay: 0.12s;
}
.eq-bar-3 {
  height: 11px;
  animation-delay: 0.24s;
}
@keyframes voice-eq {
  0% {
    transform: scaleY(0.35);
    opacity: 0.7;
  }
  100% {
    transform: scaleY(1);
    opacity: 1;
  }
}
.voice-card-text {
  min-width: 0;
  flex: 1;
}
.voice-card-name {
  font-weight: 600;
  color: var(--ant-color-text);
  font-size: 14px;
  line-height: 1.35;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.voice-card-tags {
  font-size: 12px;
  color: var(--ant-color-text-secondary);
  margin-top: 4px;
  line-height: 1.3;
}
.voice-card-select-btn {
  flex-shrink: 0;
  padding: 4px 12px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 6px;
  background: transparent;
  color: var(--ant-color-text);
  font-size: 13px;
  line-height: 1.5;
  cursor: pointer;
  white-space: nowrap;
  transition: border-color 0.2s, color 0.2s, background 0.2s;
}
.voice-card-select-btn:hover {
  background: var(--ant-color-fill-secondary);
  color: var(--ant-color-primary);
}
.voice-card-select-btn.is-active {
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-primary);
}
.voice-picker-audio {
  position: absolute;
  width: 0;
  height: 0;
  opacity: 0;
  pointer-events: none;
}
.voice-timbre-picker-wrap .voice-picker-role-hint {
  margin: 0 0 12px;
  color: var(--ant-color-text-secondary);
  font-size: 13px;
  line-height: 1.5;
}
.voice-timbre-picker-modal .voice-picker-source-tabs {
  position: relative;
  isolation: isolate;
  display: inline-flex;
  gap: 2px;
  max-width: 100%;
  margin-bottom: 14px;
  padding: 3px;
  border-radius: 10px;
  background: var(--ant-color-fill-tertiary);
}
.voice-timbre-picker-modal .voice-picker-source-tabs .home-seg__thumb {
  position: absolute;
  inset: 3px auto 3px 0;
  z-index: 0;
  border-radius: 7px;
  background: var(--ant-color-primary);
  pointer-events: none;
  transition: transform 160ms ease-out, width 160ms ease-out;
}
.voice-timbre-picker-modal .voice-picker-source-tabs > button {
  position: relative;
  z-index: 1;
  min-height: 34px;
  padding: 0 16px;
  border: 0;
  border-radius: 7px;
  background: transparent;
  white-space: nowrap;
  font: inherit;
  font-size: 13px;
  cursor: pointer;
}
.voice-timbre-picker-modal .voice-picker-source-tabs > button > span {
  color: var(--ant-color-text-tertiary);
}
.voice-timbre-picker-modal .voice-picker-source-tabs > button[aria-pressed='true'] > span {
  color: var(--ant-color-text-light-solid);
  font-weight: 600;
}
.voice-timbre-picker-modal .voice-picker-source-tabs > button:focus-visible {
  outline: 2px solid var(--ant-color-primary);
  outline-offset: 2px;
}
@media (prefers-reduced-motion: reduce) {
  .voice-timbre-picker-modal .voice-picker-source-tabs .home-seg__thumb {
    transition: none;
  }
}
`

registerGlobalStyle('components/steps/voice-timbre-picker-modal-styles', OwnStyles)
