import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.generate-source-images-strip {
  padding: 8px 10px;
  background: var(--ant-color-bg-layout);
  border-radius: 10px;
  margin-bottom: 4px;
}
.generate-source-images-strip--i2v {
  flex-shrink: 0;
}
.generate-source-images-strip .generate-source-images-list {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}
.generate-source-images-strip--i2v .generate-source-images-list {
  gap: 4px;
}
.generate-source-images-strip .generate-source-thumb {
  position: relative;
  width: 64px;
  height: 64px;
  border-radius: 8px;
  overflow: hidden;
  border: 1px dashed var(--ant-color-border-secondary);
  background: var(--ant-color-bg-layout);
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-direction: column;
  gap: 4px;
}
.generate-source-images-strip .generate-source-thumb.is-clickable {
  cursor: pointer;
}
.generate-source-images-strip .generate-source-thumb--audio {
  border-style: solid;
  border-color: var(--ant-color-primary-border);
  background: var(--ant-color-primary-bg);
  padding: 6px 4px 5px;
  gap: 6px;
  justify-content: flex-end;
}
.generate-source-images-strip .generate-source-thumb--audio.is-playing {
  box-shadow: 0 0 0 1px var(--ant-color-primary);
}
.generate-source-images-strip .generate-source-audio-duration {
  position: absolute;
  top: 3px;
  left: 4px;
  z-index: 1;
  padding: 0 4px;
  border-radius: 4px;
  background: var(--ant-color-bg-layout);
  color: var(--ant-color-text);
  font-size: 10px;
  line-height: 16px;
  font-variant-numeric: tabular-nums;
  pointer-events: none;
}
.generate-source-images-strip .generate-source-audio-icon {
  display: block;
  width: 22px;
  height: 22px;
  object-fit: contain;
  flex-shrink: 0;
  filter: brightness(0) saturate(100%) invert(78%) sepia(42%) saturate(548%) hue-rotate(143deg) brightness(101%) contrast(101%);
}
.generate-source-images-strip .generate-source-audio-eq {
  display: flex;
  align-items: flex-end;
  justify-content: center;
  gap: 3px;
  height: 18px;
  flex-shrink: 0;
}
.generate-source-images-strip .generate-source-eq-bar {
  width: 3px;
  background: var(--ant-color-primary);
  border-radius: 1px;
  transform-origin: center bottom;
  animation: generate-source-voice-eq 0.45s ease-in-out infinite alternate;
}
.generate-source-images-strip .generate-source-eq-bar-1 {
  height: 8px;
  animation-delay: 0s;
}
.generate-source-images-strip .generate-source-eq-bar-2 {
  height: 16px;
  animation-delay: 0.12s;
}
.generate-source-images-strip .generate-source-eq-bar-3 {
  height: 11px;
  animation-delay: 0.24s;
}
@keyframes generate-source-voice-eq {
  0% {
    transform: scaleY(0.35);
    opacity: 0.7;
  }
  100% {
    transform: scaleY(1);
    opacity: 1;
  }
}
.generate-source-images-strip .generate-source-audio-name {
  max-width: 100%;
  padding: 0 2px;
  margin-top: 0;
  font-size: 10px;
  line-height: 1.2;
  color: var(--ant-color-primary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.generate-source-images-strip .generate-source-thumb .shimmer-image {
  width: 100%;
  height: 100%;
}
.generate-source-images-strip .generate-source-thumb img,
.generate-source-images-strip .generate-source-thumb .generate-source-thumb__image {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.generate-source-images-strip .generate-source-thumb--audio img.generate-source-audio-icon {
  width: 22px;
  height: 22px;
  object-fit: contain;
}
.generate-source-images-strip .generate-source-thumb__remove {
  position: absolute;
  top: 2px;
  right: 2px;
  width: 18px;
  height: 18px;
  border: 0;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--ant-color-error);
  color: var(--ant-color-text);
  cursor: pointer;
  font-size: 10px;
  line-height: 1;
  opacity: 0;
  transform: scale(0.9);
  transition: opacity 0.2s ease, transform 0.2s ease;
  z-index: 2;
}
.generate-source-images-strip .generate-source-thumb:hover .generate-source-thumb__remove {
  opacity: 1;
  transform: scale(1);
}
.generate-source-images-strip .generate-source-thumb--adder {
  width: auto;
  min-width: 64px;
  padding: 0 6px;
  box-sizing: border-box;
  border: 1px dashed var(--ant-color-border-secondary);
  background: transparent;
  color: var(--ant-color-text);
  cursor: pointer;
  font-size: 18px;
}
.generate-source-images-strip .generate-source-thumb--adder:hover {
  border-color: var(--ant-color-primary-border);
  color: var(--ant-color-primary);
}
.generate-source-images-strip .generate-source-thumb--adder .adder-text {
  font-size: 12px;
  margin-top: 2px;
  line-height: 1.2;
  white-space: nowrap;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
}
.generate-source-images-strip .generate-source-empty-hint {
  margin-left: 4px;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
}
.generate-source-images-strip .generate-source-collapse-toggle {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border: 0;
  border-radius: 6px;
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text);
  cursor: pointer;
  font-size: 12px;
  flex-shrink: 0;
  align-self: center;
  transition: background 0.2s ease, color 0.2s ease;
}
.generate-source-images-strip .generate-source-collapse-toggle:hover {
  background: var(--ant-color-fill-secondary);
  color: var(--ant-color-primary);
}
`

registerGlobalStyle('components/steps/generate-source-images-strip-styles', OwnStyles)
