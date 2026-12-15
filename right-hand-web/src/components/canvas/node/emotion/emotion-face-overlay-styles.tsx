import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.emotion-overlay {
  position: absolute;
  z-index: 12;
  touch-action: none;
}
.emotion-overlay[data-manual-mode] {
  cursor: crosshair;
  user-select: none;
}
.emotion-face {
  position: absolute;
  padding: 0;
  background: transparent;
  border: 1px solid var(--ant-color-primary-border);
  border-radius: 10px;
  cursor: pointer;
  box-shadow: 0 0 0 1px var(--ant-color-border);
  transition: border-color 150ms, box-shadow 150ms;
}
.emotion-face:hover,
.emotion-face:focus-visible {
  border-color: var(--ant-color-error);
  box-shadow: 0 0 0 3px var(--ant-color-error);
  outline: none;
}
.emotion-face.is-selected {
  border-width: 2px;
  border-color: var(--ant-color-white);
}
.emotion-face > span {
  position: absolute;
  bottom: -25px;
  left: 0;
  white-space: nowrap;
  padding: 3px 6px;
  border-radius: 4px;
  background: var(--ant-color-bg-spotlight);
  color: var(--ant-color-white);
  font-size: 12px;
}
.emotion-face.is-draft {
  border-style: dashed;
  pointer-events: none;
}
@media (prefers-reduced-motion: reduce) {
  .emotion-face {
    transition: none;
  }
}
`

registerGlobalStyle('components/canvas/node/emotion/emotion-face-overlay-styles', OwnStyles)
