import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.app-loading-screen {
  position: fixed;
  inset: 0;
  z-index: 9999;
  display: grid;
  place-items: center;
  background: var(--ant-color-bg-layout);
  backdrop-filter: none;
}
.route-overlay.app-loading-screen {
  z-index: 9998;
}
.app-retired-flow-entry {
  min-height: 100dvh;
  display: grid;
  place-items: center;
  background: var(--ant-color-bg-layout);
}
.app-loading-indicator {
  --app-loader-mark-size: 56px;
  --app-loader-mark-logo-size: 32px;
  --app-loader-signal-width: 112px;
  --app-loader-signal-height: 2px;
  --app-loader-signal-ink: color-mix(in srgb, var(--ant-color-primary) 80%, transparent);
  --app-loader-signal-track: color-mix(in srgb, var(--ant-color-text) 10%, transparent);
  position: relative;
  box-sizing: border-box;
  display: grid;
  grid-template-rows: minmax(0, 1fr) auto minmax(0, 1fr);
  justify-items: center;
  width: 100%;
  min-height: 100dvh;
  padding-inline: 24px;
  overflow: hidden;
  background: var(--ant-color-bg-layout);
  color: var(--ant-color-text);
  font-family: var(--ant-font-family);
  text-align: center;
}
.app-loading-indicator__mark {
  display: grid;
  grid-row: 1;
  align-self: end;
  width: var(--app-loader-mark-size);
  height: var(--app-loader-mark-size);
  margin-bottom: 32px;
  place-items: center;
  border: 1px solid color-mix(in srgb, var(--ant-color-text) 10%, transparent);
  border-radius: 16px;
  background: var(--ant-color-bg-container);
  animation: app-loading-mark-enter 560ms var(--ant-motion-ease-in-out) 40ms both;
}
.app-loading-indicator__mark .right-hand-mark {
  width: var(--app-loader-mark-logo-size);
  min-width: var(--app-loader-mark-logo-size);
  height: var(--app-loader-mark-logo-size);
}
.app-loading-indicator__signal {
  position: relative;
  display: block;
  grid-row: 2;
  width: var(--app-loader-signal-width);
  height: var(--app-loader-signal-height);
  flex: none;
  overflow: hidden;
  border-radius: 999px;
  background: var(--app-loader-signal-track);
}
.app-loading-indicator__signal i {
  position: absolute;
  inset: 0 auto 0 0;
  width: 40%;
  background: linear-gradient(90deg, transparent, var(--app-loader-signal-ink) 25%, var(--app-loader-signal-ink) 75%, transparent);
  transform: translateX(-100%);
  animation: app-loading-signal-sweep 1500ms cubic-bezier(0.35, 0.05, 0.65, 0.95) calc(-1 * var(--app-loader-clock, 0ms)) infinite;
}
.app-loading-indicator__copy {
  display: flex;
  grid-row: 3;
  align-self: start;
  max-width: 320px;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  margin-top: 24px;
  text-wrap: balance;
  animation: app-loading-copy-enter 560ms var(--ant-motion-ease-in-out) 120ms both;
}
.app-loading-indicator__label {
  color: var(--ant-color-text);
  font-size: 14px;
  font-weight: 500;
  line-height: 20px;
}
.app-loading-indicator__detail {
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  line-height: 18px;
}
.app-loading-indicator--inline {
  --app-loader-mark-size: 36px;
  --app-loader-mark-logo-size: 16px;
  --app-loader-signal-width: 64px;
  display: flex;
  width: 360px;
  min-height: 0;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  padding: 16px 24px;
  overflow: visible;
  background: transparent;
}
.app-loading-indicator--inline .app-loading-indicator__mark {
  grid-row: auto;
  align-self: auto;
  margin-bottom: 0;
  border-radius: 12px;
}
.app-loading-indicator--inline .app-loading-indicator__signal {
  grid-row: auto;
}
.app-loading-indicator--inline .app-loading-indicator__copy {
  grid-row: auto;
  align-self: auto;
  margin-top: 0;
  animation: none;
}
.app-loading-indicator--inline .app-loading-indicator__label {
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  font-weight: 400;
  line-height: 18px;
}
@keyframes app-loading-mark-enter {
  from {
    opacity: 0;
    transform: scale(0.94);
  }
  to {
    opacity: 1;
    transform: none;
  }
}
@keyframes app-loading-copy-enter {
  from {
    opacity: 0;
    transform: translateY(4px);
  }
  to {
    opacity: 1;
    transform: none;
  }
}
@keyframes app-loading-fade {
  from {
    opacity: 0;
  }
  to {
    opacity: 1;
  }
}
@keyframes app-loading-signal-sweep {
  from {
    transform: translateX(-100%);
  }
  to {
    transform: translateX(250%);
  }
}
@keyframes app-loading-signal-breathe {
  0%,
  100% {
    opacity: 0.35;
  }
  50% {
    opacity: 1;
  }
}
@media (prefers-reduced-motion: reduce) {
  .app-loading-indicator__mark,
  .app-loading-indicator__copy {
    animation-name: app-loading-fade;
  }
  .app-loading-indicator__signal {
    animation: app-loading-signal-breathe 1500ms ease-in-out calc(-1 * var(--app-loader-clock, 0ms)) infinite;
  }
  .app-loading-indicator__signal i {
    transform: translateX(75%);
    animation: none;
  }
}
`

registerGlobalStyle('components/share/feedback/app-loading-indicator-styles', OwnStyles)
