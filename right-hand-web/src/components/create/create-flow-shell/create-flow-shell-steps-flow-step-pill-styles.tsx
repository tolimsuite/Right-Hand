import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.create-page .flow-step-pill {
  display: flex;
  align-items: flex-start;
  gap: 0.5rem;
  width: 100%;
  margin: 0;
  padding: 0.5rem 0.625rem;
  min-height: 2.5rem;
  text-align: left;
  cursor: pointer;
  border: 1px solid transparent;
  border-radius: 8px;
  background: none;
  color: var(--ant-color-text-secondary);
  transition: background 0.2s ease, border-color 0.2s ease, box-shadow 0.2s ease, color 0.2s ease;
  font: inherit;
  box-sizing: border-box;
}
.create-page .flow-step-pill-wrap {
  flex: 0 0 auto;
  display: inline-flex;
  max-width: 100%;
}
.create-page .flow-step-pill--strip {
  width: auto;
  min-width: auto;
  max-width: none;
  flex: 0 0 auto;
  flex-direction: row;
  align-items: center;
  justify-content: center;
  gap: 0.45rem;
  min-height: 40px;
  padding: 0 28px;
}
.create-page .flow-step-pill--strip .flow-step-pill__title {
  flex-shrink: 0;
  white-space: nowrap;
  overflow: visible;
  text-overflow: clip;
}
.create-page .flow-step-connector--h {
  width: 28px;
  height: 10px;
  min-width: 28px;
  margin: 0 2px;
  align-self: center;
  display: flex;
  align-items: center;
  justify-content: center;
}
.create-page .flow-step-connector__img {
  width: 100%;
  height: 100%;
  display: block;
  object-fit: contain;
}
.create-page .flow-step-connector__img--next {
  opacity: 0.35;
}
.create-page .flow-step-connector--next {
  position: relative;
}
.create-page .flow-step-connector__march {
  position: absolute;
  inset: 0;
  display: block;
  pointer-events: none;
}
.create-page .march-chevron {
  --size: 7px;
  --stroke: 2px;
  position: absolute;
  top: 50%;
  left: -2px;
  width: var(--size);
  height: var(--size);
  transform: translateY(-50%) rotate(45deg);
  border-top: var(--stroke) solid var(--ant-color-border-secondary);
  border-right: var(--stroke) solid var(--ant-color-border-secondary);
  border-radius: 1px;
  opacity: 0;
  box-shadow: none;
  animation: connectorChevronMarch 1.2s linear infinite;
}
.create-page .march-chevron.c2 {
  animation-delay: 0.4s;
}
.create-page .march-chevron.c3 {
  animation-delay: 0.8s;
}
.create-page .flow-step-connector--done .march-chevron {
  border-top-color: var(--ant-color-border-secondary);
  border-right-color: var(--ant-color-border-secondary);
}
.create-page .flow-step-pill--active {
  border: none;
  background: var(--ant-color-primary-bg);
  backdrop-filter: blur(16px) saturate(1.55);
  -webkit-backdrop-filter: blur(16px) saturate(1.55);
  box-shadow: none;
  color: var(--ant-color-primary);
  border-radius: 100px;
  padding: 0 28px;
}
.create-page .flow-step-pill--completed:not(.flow-step-pill--active) {
  color: var(--ant-color-text);
}
.create-page .flow-step-pill--disabled {
  opacity: 0.45;
}
.create-page .flow-step-pill--locked-ahead:not(:disabled) {
  cursor: pointer;
}
.create-page .flow-step-pill:disabled {
  cursor: wait;
  opacity: 0.7;
}
.create-page .flow-step-pill__icon {
  flex-shrink: 0;
  width: 24px;
  height: 24px;
  display: flex;
  align-items: center;
  justify-content: center;
}
.create-page .flow-step-pill__img {
  width: 24px;
  height: 24px;
  object-fit: contain;
  display: block;
  opacity: 0.92;
  filter: grayscale(0.15);
  margin-top: 2px;
}
.create-page .flow-step-pill--pending:not(.flow-step-pill--active) .flow-step-pill__img {
  opacity: 0.75;
}
.create-page .flow-step-pill__img--active {
  opacity: 1;
  filter: none;
}
.create-page .flow-step-pill__loading {
  font-size: 1.125rem;
  color: var(--ant-color-primary);
}
.create-page .flow-step-pill__check {
  font-size: 1rem;
  color: var(--ant-color-primary);
}
.create-page .flow-step-pill--active .flow-step-pill__check {
  color: var(--ant-color-text);
}
.create-page .flow-step-pill__text {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
}
.create-page .flow-step-pill__title {
  font-size: 14px;
  line-height: 1.35;
  font-weight: 600;
  color: inherit;
}
.create-page .flow-step-pill--active .flow-step-pill__title {
  font-weight: 600;
  color: var(--ant-color-primary);
}
.create-page .flow-step-pill--completed:not(.flow-step-pill--active) .flow-step-pill__title {
  color: var(--ant-color-text);
}
.create-page .flow-step-pill__guide {
  font-size: 12px;
  line-height: 1.45;
  color: var(--ant-color-text-secondary);
  font-weight: 400;
}
.create-page .flow-step-pill--active .flow-step-pill__guide {
  color: var(--ant-color-primary);
}
.create-page .flow-step-pill--entry-breathing {
  position: relative;
  z-index: 2;
  animation: flowStepEntryBreathing 1.6s ease-in-out infinite;
}
@keyframes flowStepEntryBreathing {
  0%,
  100% {
    box-shadow: none;
  }
  50% {
    box-shadow: none;
  }
}
@media (prefers-reduced-motion: reduce) {
  .create-page .flow-step-pill--entry-breathing {
    animation: none;
    box-shadow: none;
  }
}
`

registerGlobalStyle('components/create/create-flow-shell/create-flow-shell-steps-flow-step-pill-styles', OwnStyles)
