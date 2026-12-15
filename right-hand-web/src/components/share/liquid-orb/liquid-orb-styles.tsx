import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.liquid-orb {
  position: relative;
  display: inline-flex;
  width: var(--liquid-orb-size, 68px);
  height: var(--liquid-orb-size, 68px);
  min-width: var(--liquid-orb-size, 68px);
  min-height: var(--liquid-orb-size, 68px);
  overflow: visible;
  flex-shrink: 0;
  isolation: isolate;
  border-radius: 50%;
  box-sizing: border-box;
  background: transparent;
}
.liquid-orb__halo {
  position: absolute;
  inset: -14%;
  z-index: 0;
  border-radius: inherit;
  background: conic-gradient(from 120deg, transparent, color-mix(in srgb, var(--ant-cyan-5) 42%, transparent), color-mix(in srgb, var(--ant-magenta-5) 38%, transparent), color-mix(in srgb, var(--ant-gold-5) 28%, transparent), color-mix(in srgb, var(--ant-blue-5) 32%, transparent), transparent);
  filter: blur(12px);
  opacity: 0.58;
  animation: liquid-orb-halo 8.5s linear infinite;
  pointer-events: none;
}
.liquid-orb[data-theme='dark'] {
  overflow: hidden;
}
.liquid-orb[data-theme='dark'] .liquid-orb__halo {
  inset: -6%;
  filter: blur(7px);
  opacity: 0.32;
}
.liquid-orb__fallback,
.liquid-orb canvas {
  position: absolute;
  inset: 0;
  border-radius: inherit;
  pointer-events: none;
}
.liquid-orb__fallback {
  z-index: 1;
  overflow: hidden;
  background: radial-gradient(ellipse 72% 12% at 50% 46%, color-mix(in srgb, var(--ant-color-white) 92%, transparent), color-mix(in srgb, var(--ant-cyan-5) 48%, transparent) 45%, transparent 74%), linear-gradient(180deg, color-mix(in srgb, var(--ant-color-bg-container) 94%, transparent) 0%, color-mix(in srgb, var(--ant-color-bg-container) 76%, transparent) 35%, color-mix(in srgb, var(--ant-color-bg-elevated) 20%, transparent) 54%, color-mix(in srgb, var(--ant-color-white) 8%, transparent) 72%, color-mix(in srgb, var(--ant-color-white) 16%, transparent) 100%);
  box-shadow: inset 0 0 0 1px color-mix(in srgb, var(--ant-color-white) 16%, transparent), inset 0 -8px 18px color-mix(in srgb, var(--ant-cyan-5) 16%, transparent), 0 16px 34px color-mix(in srgb, var(--ant-color-shadow) 28%, transparent);
  animation: liquid-orb-fallback 5.6s ease-in-out infinite;
}
.liquid-orb[data-theme='dark'] .liquid-orb__fallback {
  box-shadow: inset 0 0 0 1px color-mix(in srgb, var(--ant-color-white) 14%, transparent), inset 0 -6px 14px color-mix(in srgb, var(--ant-cyan-5) 10%, transparent);
}
.liquid-orb.is-webgl-ready .liquid-orb__fallback {
  opacity: 0;
}
.liquid-orb.is-interactive {
  padding: 0;
  border: 0;
  background: transparent;
  cursor: pointer;
  touch-action: manipulation;
}
.liquid-orb.is-interactive:focus-visible {
  outline: 2px solid var(--ant-color-primary);
  outline-offset: 4px;
}
.canvas-liquid-orb {
  padding: 0;
  border: 0;
  border-radius: 50%;
  background: transparent;
  appearance: none;
  position: absolute;
  z-index: 24;
  top: 0;
  left: 0;
  display: flex;
  opacity: 0;
  pointer-events: none;
  touch-action: none;
  cursor: grab;
  user-select: none;
  will-change: transform;
}
html[data-canvas-free-theme] .canvas-workspace--free button.canvas-liquid-orb.is-ready:not(.is-dragging),
html[data-canvas-free-theme] .canvas-workspace--free button.canvas-liquid-orb.is-ready:not(.is-dragging):active {
  scale: 1;
  transition: transform 180ms cubic-bezier(0.22, 0.8, 0.32, 1);
}
html[data-canvas-free-theme] .canvas-workspace--free button.canvas-liquid-orb.is-dragging,
html[data-canvas-free-theme] .canvas-workspace--free button.canvas-liquid-orb.is-dragging:active,
html[data-canvas-free-theme] .canvas-workspace--free button.canvas-liquid-orb:not(.is-ready),
html[data-canvas-free-theme] .canvas-workspace--free button.canvas-liquid-orb:not(.is-ready):active {
  scale: 1;
  transition: none;
}
.canvas-liquid-orb[hidden] {
  display: none;
}
.canvas-liquid-orb.is-ready {
  opacity: 1;
  pointer-events: auto;
}
.canvas-liquid-orb.is-dragging {
  cursor: grabbing;
}
.canvas-liquid-orb:focus-visible {
  outline: 2px solid var(--ant-color-primary);
  outline-offset: 4px;
}
.canvas-liquid-orb__hit {
  pointer-events: none;
}
.liquid-orb[data-mode='thinking'] .liquid-orb__halo {
  animation-duration: 4.8s;
}
.liquid-orb[data-mode='thinking'] .liquid-orb__fallback {
  background: radial-gradient(circle at 50% 22%, color-mix(in srgb, var(--ant-gold-5) 72%, transparent) 0 4px, transparent 7px), radial-gradient(circle at 78% 38%, color-mix(in srgb, var(--ant-magenta-5) 70%, transparent) 0 4px, transparent 7px), radial-gradient(circle at 78% 68%, color-mix(in srgb, var(--ant-blue-5) 70%, transparent) 0 4px, transparent 7px), radial-gradient(circle at 50% 82%, color-mix(in srgb, var(--ant-cyan-5) 72%, transparent) 0 4px, transparent 7px), radial-gradient(circle at 22% 68%, color-mix(in srgb, var(--ant-magenta-5) 66%, transparent) 0 4px, transparent 7px), radial-gradient(circle at 22% 38%, color-mix(in srgb, var(--ant-cyan-5) 70%, transparent) 0 4px, transparent 7px), linear-gradient(180deg, color-mix(in srgb, var(--ant-color-bg-container) 94%, transparent) 0%, color-mix(in srgb, var(--ant-color-bg-container) 76%, transparent) 40%, color-mix(in srgb, var(--ant-color-white) 12%, transparent) 100%);
}
@keyframes liquid-orb-halo {
  to {
    transform: rotate(360deg);
  }
}
@keyframes liquid-orb-fallback {
  0%,
  100% {
    filter: saturate(1) brightness(1);
    transform: scale(1);
  }
  50% {
    filter: saturate(1.18) brightness(1.08);
    transform: scale(1.03);
  }
}
@media (prefers-reduced-motion: reduce) {
  html[data-canvas-free-theme] .canvas-workspace--free button.canvas-liquid-orb.is-ready:not(.is-dragging),
  html[data-canvas-free-theme] .canvas-workspace--free button.canvas-liquid-orb.is-ready:not(.is-dragging):active,
  .liquid-orb__halo,
  .liquid-orb__fallback {
    animation: none !important;
    transition: none;
  }
}
`

registerGlobalStyle('components/share/liquid-orb/liquid-orb-styles', OwnStyles)
