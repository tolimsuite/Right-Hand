import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.saim-pending-list {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  max-height: 120px;
  overflow-y: auto;
  padding: 2px 0;
}
.saim-pending-item {
  display: flex;
  align-items: center;
  gap: 8px;
  max-width: 200px;
  padding: 4px 8px 4px 4px;
  border-radius: 8px;
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-layout);
}
.saim-pending-item--audio {
  gap: 12px;
  padding-left: 6px;
}
.saim-pending-thumb {
  width: 40px;
  height: 40px;
  padding: 0;
  border: none;
  border-radius: 6px;
  overflow: hidden;
  flex-shrink: 0;
  cursor: pointer;
  background: var(--ant-color-bg-layout);
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ant-color-text-secondary);
}
.saim-pending-thumb__shimmer {
  width: 100%;
  height: 100%;
}
.saim-pending-thumb .shimmer-image {
  width: 100%;
  height: 100%;
}
.saim-pending-thumb .shimmer-image__img.saim-pending-thumb__img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.saim-pending-thumb--audio {
  position: relative;
  border-radius: 8px;
  overflow: hidden;
  background: var(--ant-color-primary-bg);
  border: 1px solid var(--ant-color-primary-border);
}
.saim-pending-thumb--audio.is-playing {
  box-shadow: none;
}
.saim-pending-audio-icon {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: contain;
  padding: 8px;
  box-sizing: border-box;
  display: block;
  pointer-events: none;
  filter: brightness(0) saturate(100%) invert(78%) sepia(42%) saturate(548%) hue-rotate(143deg) brightness(101%) contrast(101%);
  opacity: 0.95;
}
.saim-pending-audio-mask {
  position: absolute;
  inset: 0;
  z-index: 1;
  background: var(--ant-color-bg-layout);
  pointer-events: none;
}
.saim-pending-audio-overlay {
  position: absolute;
  inset: 0;
  z-index: 2;
  display: flex;
  align-items: center;
  justify-content: center;
  pointer-events: none;
}
.saim-pending-audio-play {
  display: block;
  width: 16px;
  height: 16px;
  object-fit: contain;
}
.saim-pending-audio-eq {
  display: flex;
  align-items: flex-end;
  gap: 2px;
  height: 12px;
}
.saim-pending-eq-bar {
  width: 2px;
  background: var(--ant-color-primary);
  border-radius: 1px;
  transform-origin: center bottom;
  animation: saim-pending-voice-eq 0.45s ease-in-out infinite alternate;
}
.saim-pending-eq-bar-1 {
  height: 5px;
  animation-delay: 0s;
}
.saim-pending-eq-bar-2 {
  height: 11px;
  animation-delay: 0.12s;
}
.saim-pending-eq-bar-3 {
  height: 7px;
  animation-delay: 0.24s;
}
@keyframes saim-pending-voice-eq {
  0% {
    transform: scaleY(0.35);
    opacity: 0.7;
  }
  100% {
    transform: scaleY(1);
    opacity: 1;
  }
}
.saim-pending-name {
  flex: 1;
  min-width: 0;
  font-size: 12px;
  color: var(--ant-color-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.saim-pending-name--audio {
  border: none;
  background: transparent;
  padding: 0;
  text-align: left;
  cursor: pointer;
  font: inherit;
  color: var(--ant-color-primary);
}
.saim-pending-name--audio:hover {
  text-decoration: underline;
}
.saim-pending-remove {
  flex-shrink: 0;
  width: 22px;
  height: 22px;
  padding: 0;
  border: none;
  border-radius: 4px;
  background: transparent;
  color: var(--ant-color-text-secondary);
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
}
.saim-pending-remove:hover {
  color: var(--ant-color-error);
  background: color-mix(in srgb, var(--ant-color-error) 12%, transparent);
}
.saim-footer__row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  width: 100%;
}
.saim-footer__left,
.saim-footer__right {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}
.saim-btn-tool.ant-btn {
  height: 40px;
  padding: 0 16px;
  border-radius: 10px !important;
  border: 1px solid var(--ant-color-border-secondary) !important;
  background: var(--ant-color-bg-layout) !important;
  color: var(--ant-color-text) !important;
  font-size: 13px;
}
.saim-btn-tool.ant-btn:hover {
  border-color: var(--ant-color-primary-border) !important;
  color: var(--ant-color-primary) !important;
}
`

registerGlobalStyle('components/steps/select-asset-image/select-asset-image-modal-saim-pending-list-styles', OwnStyles)
