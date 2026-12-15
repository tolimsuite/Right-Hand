import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.sidebar-nav-hover-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  color: var(--ant-color-text-light-solid);
  flex-shrink: 0;
}
.sidebar-nav-hover-icon__svg {
  display: block;
  width: 24px;
  height: 24px;
  overflow: visible;
}
.sidebar-nav-hover-icon--gallery .sidebar-nav-hover-icon__draw-flap {
  transform-origin: 12px 6px;
}
.sidebar-nav-hover-icon--works .sidebar-nav-hover-icon__draw-flap {
  transform-origin: 12px 4px;
}
.sidebar-nav-hover-icon--assets .sidebar-nav-hover-icon__draw-flap {
  transform-origin: 4px 11px;
}
.sidebar-nav-hover-icon--previz .sidebar-nav-hover-icon__draw-flap,
.sidebar-nav-hover-icon--open-source .sidebar-nav-hover-icon__draw-flap,
.sidebar-nav-hover-icon--discussion .sidebar-nav-hover-icon__draw-flap {
  transform-origin: 12px 12px;
}
.sidebar-nav-hover-icon__fill {
  fill: currentColor;
}
.sidebar-nav-hover-icon__stroke-trace {
  fill: none;
  stroke: currentColor;
  stroke-width: 1;
  vector-effect: non-scaling-stroke;
  opacity: 0;
  pointer-events: none;
}
.sidebar-nav-hover-icon__stroke {
  fill: none;
  stroke: currentColor;
  stroke-width: 1;
  vector-effect: non-scaling-stroke;
  transition: stroke-width 0.2s ease;
}
`

registerGlobalStyle('components/atoms/sidebar-nav-hover-icon-styles', OwnStyles)
