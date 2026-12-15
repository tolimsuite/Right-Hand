import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
@property --home-composer-angle {
  syntax: '<angle>';
  inherits: false;
  initial-value: 0deg;
}
@keyframes home-composer-flow {
  to {
    --home-composer-angle: 360deg;
  }
}
.home-composer-flow {
  position: relative;
  isolation: isolate;
}
.home-composer-flow::before {
  content: '';
  position: absolute;
  inset: 0;
  z-index: 2;
  border-radius: inherit;
  padding: 1.5px;
  background: linear-gradient(90deg, var(--ant-cyan-5) 0%, var(--ant-blue-5) 50%, var(--ant-green-5) 100%);
  pointer-events: none;
  -webkit-mask: linear-gradient(var(--ant-color-white) 0 0) content-box, linear-gradient(var(--ant-color-white) 0 0);
  -webkit-mask-composite: xor;
  mask: linear-gradient(var(--ant-color-white) 0 0) content-box, linear-gradient(var(--ant-color-white) 0 0);
  mask-composite: exclude;
}
.home-composer-flow.is-flowing::before,
.home-composer-flow:hover::before,
.home-composer-flow:focus-within::before {
  background: conic-gradient(from var(--home-composer-angle), transparent 0deg, color-mix(in srgb, var(--ant-cyan-5) 25%, transparent) 40deg, var(--ant-cyan-5) 80deg, var(--ant-blue-5) 140deg, var(--ant-green-5) 200deg, color-mix(in srgb, var(--ant-cyan-5) 20%, transparent) 250deg, transparent 310deg);
  box-shadow: 0 0 18px color-mix(in srgb, var(--ant-cyan-5) 28%, transparent);
  animation: home-composer-flow 2.4s linear infinite;
}
.home-composer-flow--dialog {
  --home-composer-flow-from: var(--ant-color-border-secondary);
  --home-composer-flow-to: var(--ant-color-text-tertiary);
}
.home-composer-flow--dialog::before {
  background: conic-gradient(from 135deg, var(--home-composer-flow-from), var(--home-composer-flow-to), var(--home-composer-flow-from));
}
.home-composer-flow--dialog.is-flowing::before,
.home-composer-flow--dialog:hover::before,
.home-composer-flow--dialog:focus-within::before {
  background: conic-gradient(from var(--home-composer-angle), var(--home-composer-flow-from) 0deg, var(--home-composer-flow-to) 120deg, var(--home-composer-flow-from) 240deg, var(--home-composer-flow-to) 300deg, var(--home-composer-flow-from) 360deg);
  box-shadow: 0 0 18px color-mix(in srgb, var(--ant-color-text-tertiary) 28%, transparent);
}
.home-composer-flow > * {
  position: relative;
  z-index: 1;
}
@media (prefers-reduced-motion: reduce) {
  .home-composer-flow.is-flowing::before,
  .home-composer-flow:hover::before,
  .home-composer-flow:focus-within::before {
    animation: none;
    background: linear-gradient(90deg, var(--ant-cyan-5), var(--ant-blue-5), var(--ant-green-5));
  }
  .home-composer-flow--dialog.is-flowing::before,
  .home-composer-flow--dialog:hover::before,
  .home-composer-flow--dialog:focus-within::before {
    background: conic-gradient(from 135deg, var(--home-composer-flow-from), var(--home-composer-flow-to), var(--home-composer-flow-from));
  }
}
`

registerGlobalStyle('components/share/composer-send/home-composer-flow-styles', OwnStyles)
