import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.canvas-collapse {
  display: grid;
  grid-template-rows: 0fr;
  opacity: 0;
  transition: grid-template-rows 220ms ease, opacity 180ms ease;
}
.canvas-collapse.is-open {
  grid-template-rows: 1fr;
  opacity: 1;
}
.canvas-collapse > div {
  min-height: 0;
  overflow: hidden;
}
@media (prefers-reduced-motion: reduce) {
  .canvas-collapse {
    transition: none;
  }
}
`

registerGlobalStyle('components/canvas/chrome/canvas-collapse-styles', OwnStyles)
