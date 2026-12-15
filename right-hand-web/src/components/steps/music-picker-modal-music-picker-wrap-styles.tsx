import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.music-picker-wrap .music-picker-volume-slider .ant-slider-rail {
  background: var(--ant-color-fill-tertiary) !important;
}
.music-picker-wrap .music-picker-volume-slider .ant-slider-track {
  background: var(--ant-color-primary) !important;
}
.music-picker-wrap .music-picker-volume-slider .ant-slider-handle::after {
  box-shadow: 0 0 0 2px var(--ant-color-primary) !important;
}
.music-picker-shell {
  display: flex;
  flex-direction: column;
}
.music-picker-list {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 220px), 1fr));
  grid-auto-rows: max-content;
  align-content: start;
  gap: 12px;
  max-height: min(48dvh, 420px);
  overflow-y: auto;
}
.music-picker-footer {
  display: flex;
  align-items: center;
  justify-content: flex-start;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 16px;
  padding-top: 12px;
  flex-shrink: 0;
}
.music-picker-volume-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 12px;
  background: var(--ant-color-bg-layout);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  min-width: 0;
  width: min(100%, 220px);
}
.music-picker-volume-label,
.music-picker-volume-value {
  flex-shrink: 0;
  font-size: 13px;
  color: var(--ant-color-text);
  min-width: 28px;
}
.music-picker-volume-value {
  text-align: right;
  font-variant-numeric: tabular-nums;
  color: var(--ant-color-text-secondary);
  min-width: 36px;
}
.music-picker-volume-slider {
  flex: 1;
  min-width: 80px;
  margin: 0;
}
.music-picker-upload {
  display: inline-flex;
  flex-direction: row;
  align-items: center;
  justify-content: center;
  gap: 8px;
  flex-shrink: 0;
  padding: 8px 14px;
  border: 1px dashed var(--ant-color-border-secondary);
  border-radius: 8px;
  background: var(--ant-color-bg-layout);
  color: var(--ant-color-text);
  cursor: pointer;
  white-space: nowrap;
  transition: border-color 0.2s, background 0.2s;
}
.music-picker-upload:hover:not(:disabled) {
  border-color: var(--ant-color-primary-border);
  background: var(--ant-color-fill-secondary);
}
.music-picker-upload:disabled {
  opacity: 0.55;
  cursor: not-allowed;
  pointer-events: none;
}
.music-picker-upload-icon {
  font-size: 18px;
  color: var(--ant-color-primary);
}
.music-picker-upload-text {
  font-size: 13px;
  font-weight: 500;
}
.music-picker-file-input {
  position: absolute;
  width: 0;
  height: 0;
  opacity: 0;
  pointer-events: none;
}
.music-card {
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
.music-card.is-selected {
  border-color: var(--ant-color-primary-border);
}
.music-card-icon-wrap {
  position: relative;
  width: 44px;
  height: 44px;
  flex-shrink: 0;
  border-radius: 8px;
  overflow: hidden;
  cursor: pointer;
  background: color-mix(in srgb, var(--ant-orange-6) 15%, transparent);
}
.music-card-icon-wrap-none {
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: default;
  background: var(--ant-color-fill-tertiary);
}
.music-card-none-icon {
  font-size: 20px;
  color: var(--ant-color-text-secondary);
}
.music-card-cover {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.music-card-cover-fallback {
  object-fit: contain;
  padding: 8px;
  box-sizing: border-box;
}
.music-card-icon-mask {
  position: absolute;
  inset: 0;
  background: var(--ant-color-bg-layout);
  opacity: 0;
  transition: opacity 0.2s;
  pointer-events: none;
}
.music-card-icon-wrap:hover .music-card-icon-mask,
.music-card-icon-wrap.is-audio-playing .music-card-icon-mask {
  opacity: 1;
}
`

registerGlobalStyle('components/steps/music-picker-modal-music-picker-wrap-styles', OwnStyles)
