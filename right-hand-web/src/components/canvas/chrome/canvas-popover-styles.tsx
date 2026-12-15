import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.canvas-popover--content-surface.ant-popover :is(.ant-popover-container, .ant-popover-inner) {
  padding: 0;
  border: 0;
  border-radius: inherit;
  background: transparent;
  box-shadow: none;
}
.canvas-popover--content-surface :is(.ant-popover-content, .ant-popover-inner-content) {
  padding: 0;
  border-radius: inherit;
}
.composer-popup-fit {
  display: flow-root;
  overflow: auto;
  overscroll-behavior: contain;
}
.canvas-popover-motion {
  --popup-origin: center bottom;
  --popup-start: scaleY(0.8);
}
.canvas-popover-motion[class*='-placement-bottom'] {
  --popup-origin: center top;
}
.canvas-popover-motion[class*='-placement-left'] {
  --popup-origin: right center;
  --popup-start: scaleX(0.8);
}
.canvas-popover-motion[class*='-placement-right'] {
  --popup-origin: left center;
  --popup-start: scaleX(0.8);
}
.canvas-popover-in-enter,
.canvas-popover-in-appear {
  opacity: 0;
}
.canvas-popover-in-enter-active,
.canvas-popover-in-appear-active,
.canvas-popover-in-leave-active {
  opacity: 1;
}
.canvas-popover-motion .ant-popover-container {
  transform-origin: var(--popup-origin);
}
.canvas-popover-in-enter-active .ant-popover-container,
.canvas-popover-in-appear-active .ant-popover-container {
  animation: popup-expand var(--ant-motion-duration-mid) var(--ant-motion-ease-out) both;
}
.canvas-popover-in-leave-active {
  pointer-events: none;
}
.canvas-popover-in-leave-active .ant-popover-container {
  animation: popup-collapse var(--ant-motion-duration-mid) var(--ant-motion-ease-in-out) both;
}
@keyframes popup-expand {
  from {
    opacity: 0;
    transform: var(--popup-start);
  }
  to {
    opacity: 1;
    transform: none;
  }
}
@keyframes popup-collapse {
  from {
    opacity: 1;
    transform: none;
  }
  to {
    opacity: 0;
    transform: var(--popup-start);
  }
}
.canvas-popover-in-enter[style*='-1000vw'],
.canvas-popover-in-appear[style*='-1000vw'] {
  visibility: hidden;
}
@media (prefers-reduced-motion: reduce) {
  .canvas-popover-in-enter,
  .canvas-popover-in-appear {
    opacity: 1;
  }
  .canvas-popover-motion,
  .canvas-popover-motion .ant-popover-container {
    animation: none !important;
  }
}
`

registerGlobalStyle('components/canvas/chrome/canvas-popover-styles', OwnStyles)
