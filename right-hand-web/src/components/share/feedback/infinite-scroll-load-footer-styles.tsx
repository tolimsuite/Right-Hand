import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.infinite-scroll-load-footer__dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--ant-color-primary);
  animation: infinite-scroll-load-dot 0.9s ease-in-out infinite;
}
.infinite-scroll-load-footer__dot:nth-child(2) {
  animation-delay: 0.15s;
}
.infinite-scroll-load-footer__dot:nth-child(3) {
  animation-delay: 0.3s;
}
@keyframes infinite-scroll-load-dot {
  0%,
  80%,
  100% {
    opacity: 0.35;
    transform: translateY(0);
  }
  40% {
    opacity: 1;
    transform: translateY(-4px);
  }
}
`

registerGlobalStyle('components/share/feedback/infinite-scroll-load-footer-styles', OwnStyles)
