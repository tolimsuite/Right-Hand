import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.case-media-loading {
  position: absolute;
  inset: 0;
  z-index: 2;
  display: grid;
  place-items: center;
  overflow: hidden;
  border-radius: inherit;
  pointer-events: none;
  color: var(--ant-color-text-secondary);
  background: var(--ant-color-fill-tertiary);
}
.case-media-loading.is-cover {
  background: var(--ant-color-fill-secondary);
}
.case-media-loading.is-cover:not(.is-error) {
  color: var(--ant-color-text-tertiary);
}
.case-media-loading.is-cover:not(.is-error)::before {
  position: absolute;
  inset: 0;
  content: "";
  background: linear-gradient(110deg, transparent 25%, color-mix(in srgb, currentColor 10%, transparent) 48%, transparent 70%);
  transform: translateX(-100%);
  animation: case-media-sweep 1.8s ease-in-out infinite;
}
.case-media-loading__sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  margin: -1px;
  overflow: hidden;
  clip-path: inset(50%);
  white-space: nowrap;
  border: 0;
}
.case-media-loading__content {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 14px;
  padding: 16px;
  font-size: 13px;
  line-height: 1.5;
  text-align: center;
}
.case-media-loading__message {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 9px;
}
.case-media-loading__spinner {
  width: 16px;
  height: 16px;
  box-sizing: border-box;
  flex: none;
  border: 1.5px solid color-mix(in srgb, currentColor 18%, transparent);
  border-top-color: currentColor;
  border-radius: 50%;
  animation: case-media-spin 0.9s linear infinite;
}
.case-media-loading.is-compact {
  inset: auto auto 10px 10px;
  border-radius: 7px;
  background: var(--ant-color-bg-mask);
  color: var(--ant-color-text-light-solid);
}
.case-media-loading.is-compact.is-centered {
  inset: 50% auto auto 50%;
  transform: translate(-50%, -50%);
  white-space: nowrap;
}
.case-media-loading.is-compact .case-media-loading__content {
  padding: 6px 9px;
  font-size: 11px;
}
.case-media-loading.is-compact .case-media-loading__message {
  gap: 6px;
}
.case-media-loading.is-compact .case-media-loading__spinner {
  width: 11px;
  height: 11px;
}
.case-media-loading.is-error:has(button) {
  pointer-events: auto;
}
.case-media-loading button {
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  padding: 6px 13px;
  color: inherit;
  background: var(--ant-color-bg-container);
  font: inherit;
  font-size: 12px;
  cursor: pointer;
  transition: background 0.18s ease;
}
.case-media-loading button:hover {
  background: var(--ant-color-fill-secondary);
}
.case-media-loading button:focus-visible {
  outline: 2px solid currentColor;
  outline-offset: 3px;
}
.case-decoded-image {
  opacity: 0;
  transition: opacity 0.2s ease;
}
.case-decoded-image[data-ready="true"] {
  opacity: 1;
}
@keyframes case-media-sweep {
  to {
    transform: translateX(100%);
  }
}
@keyframes case-media-spin {
  to {
    transform: rotate(360deg);
  }
}
@media (prefers-reduced-motion: reduce) {
  .case-media-loading.is-cover:not(.is-error)::before,
  .case-media-loading__spinner {
    animation: none;
  }
  .case-decoded-image,
  .case-media-loading button {
    transition: none;
  }
}
`

registerGlobalStyle('components/case/case-media-loading-styles', OwnStyles)
