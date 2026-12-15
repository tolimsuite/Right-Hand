import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.right-hand-mark {
  --mark-duration: 620ms;
  --mark-ease: cubic-bezier(0.2, 0.78, 0.22, 1);
  display: block;
  width: 54px;
  min-width: 54px;
  height: auto;
  overflow: visible;
  flex-shrink: 0;
}
.right-hand-mark__svg {
  width: 100%;
  height: auto;
  display: block;
  overflow: visible;
  shape-rendering: geometricPrecision;
}
.right-hand-mark__piece {
  opacity: 1;
  transform-box: fill-box;
  transform-origin: center;
}
.right-hand-mark__piece--capsule {
  fill: var(--right-hand-violet, #757cff);
}
.right-hand-mark__piece--block {
  fill: var(--right-hand-yellow, #fff191);
}
.right-hand-mark__piece--fold {
  fill: var(--right-hand-blue, #3842ff);
}
@media (prefers-reduced-motion: no-preference) {
  .right-hand-mark__group.is-intro .right-hand-mark__piece {
    animation: right-hand-mark-piece-in var(--mark-duration) var(--mark-ease) var(--mark-delay) both;
  }
  .right-hand-mark__group.is-hover {
    transform-box: fill-box;
    transform-origin: center;
    animation: right-hand-mark-hover 460ms var(--mark-ease) both;
  }
}
@keyframes right-hand-mark-piece-in {
  from {
    opacity: 0.2;
    transform: translate3d(var(--mark-x), var(--mark-y), 0) rotate(var(--mark-rotate)) scale(var(--mark-scale));
  }
  to {
    opacity: 1;
    transform: translate3d(0, 0, 0) rotate(0deg) scale(1);
  }
}
@keyframes right-hand-mark-hover {
  0%,
  100% {
    transform: translate3d(0, 0, 0) rotate(0deg) scale(1);
  }
  45% {
    transform: translate3d(0, -2px, 0) rotate(-1.5deg) scale(1.04);
  }
}
@media (prefers-reduced-motion: reduce) {
  .right-hand-mark__piece {
    animation: none;
    opacity: 1;
    transform: none;
  }
  .right-hand-mark__group.is-hover {
    animation: none;
    transform: none;
  }
}
`

registerGlobalStyle('components/atoms/right-hand-mark-styles', OwnStyles)
