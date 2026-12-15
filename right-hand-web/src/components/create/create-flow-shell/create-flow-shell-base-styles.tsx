import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.create-page .home-theme-page {
  padding: 0 !important;
}
.create-page {
  height: 100dvh;
  max-height: 100dvh;
  overflow: hidden;
  background: var(--ant-color-bg-container);
  background-color: var(--ant-color-bg-layout);
  display: flex;
  flex-direction: column;
  position: relative;
  color: var(--ant-color-text);
}
.create-page::before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  background-image: radial-gradient(circle at 10% 20%, color-mix(in srgb, var(--ant-color-primary) 8%, transparent) 0%, transparent 50%), radial-gradient(circle at 90% 80%, color-mix(in srgb, var(--ant-color-info) 5%, transparent) 0%, transparent 50%);
  pointer-events: none;
  z-index: 0;
}
.create-page--series-upload {
  background: var(--ant-color-bg-container);
  background-color: var(--ant-color-bg-layout);
}
.create-page .skeleton-title,
.create-page .skeleton-subtitle,
.create-page .skeleton-line,
.create-page .skeleton-circle,
.create-page .skeleton-btn,
.create-page .skeleton-block,
.create-page .skeleton-back,
.create-page .skeleton-title-input,
.create-page .skeleton-btn-toolbar {
  position: relative;
  overflow: hidden;
  background-color: var(--ant-color-fill-tertiary);
  background-color: color-mix(in srgb, var(--ant-color-text) 8%, var(--ant-color-bg-container));
}
.create-page .skeleton-title {
  width: 120px;
  height: 18px;
  border-radius: 999px;
  margin-bottom: 0.5rem;
}
.create-page .skeleton-title-lg {
  width: 160px;
  height: 22px;
}
.create-page .skeleton-subtitle {
  width: 80px;
  height: 12px;
  border-radius: 999px;
}
.create-page .skeleton-step {
  cursor: default;
}
.create-page .skeleton-circle {
  width: 28px;
  height: 28px;
  border-radius: 999px;
}
.create-page .skeleton-line {
  height: 10px;
  border-radius: 999px;
  margin-bottom: 6px;
}
.create-page .skeleton-line-lg {
  width: 70%;
}
.create-page .skeleton-line-sm {
  width: 50%;
}
.create-page .skeleton-btn {
  width: 80px;
  height: 32px;
  border-radius: 999px;
}
.create-page .skeleton-btn-primary {
  width: 96px;
}
.create-page .skeleton-block {
  width: 100%;
  height: 100%;
  min-height: 360px;
  border-radius: var(--ant-border-radius-lg);
}
.create-page .skeleton-back {
  width: 72px;
  height: 40px;
  border-radius: var(--ant-border-radius);
}
.create-page .skeleton-title-input {
  width: 300px;
  height: 40px;
  border-radius: var(--ant-border-radius);
}
.create-page .skeleton-btn-toolbar {
  width: 100px;
  height: 40px;
  border-radius: var(--ant-border-radius);
}
.create-page .skeleton-btn-toolbar-primary {
  width: 110px;
}
.create-page .skeleton-title::after,
.create-page .skeleton-subtitle::after,
.create-page .skeleton-line::after,
.create-page .skeleton-circle::after,
.create-page .skeleton-btn::after,
.create-page .skeleton-back::after,
.create-page .skeleton-title-input::after,
.create-page .skeleton-btn-toolbar::after {
  content: '';
  position: absolute;
  inset: 0;
  transform: translateX(-100%);
  background: linear-gradient(90deg, transparent 0%, color-mix(in srgb, var(--ant-color-text) 28%, transparent) 50%, transparent 100%);
  animation: skeleton-shimmer 1.4s infinite;
}
.create-page .skeleton-block::after {
  content: '';
  position: absolute;
  inset: 0;
  transform: none;
  background: color-mix(in srgb, var(--ant-color-text) 14%, transparent);
  animation: skeleton-block-breathe 1.8s ease-in-out infinite;
}
@keyframes skeleton-shimmer {
  0% {
    transform: translateX(-100%);
  }
  100% {
    transform: translateX(100%);
  }
}
@keyframes skeleton-block-breathe {
  0%,
  100% {
    opacity: 0.2;
  }
  50% {
    opacity: 0.85;
  }
}
@media (prefers-reduced-motion: reduce) {
  .create-page .skeleton-title::after,
  .create-page .skeleton-subtitle::after,
  .create-page .skeleton-line::after,
  .create-page .skeleton-circle::after,
  .create-page .skeleton-btn::after,
  .create-page .skeleton-back::after,
  .create-page .skeleton-title-input::after,
  .create-page .skeleton-btn-toolbar::after,
  .create-page .skeleton-block::after {
    animation: none;
  }
}
.create-page .toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  position: sticky;
  top: 0;
  padding: 4px 14px 0;
}
.create-page .toolbar-left {
  display: flex;
  align-items: center;
  gap: 4px;
}
.create-page .toolbar-title-block {
  display: flex;
  align-items: baseline;
  gap: 0.75rem;
  flex-wrap: wrap;
  min-width: 0;
}
.create-page .toolbar-title-input-wrap {
  position: relative;
  display: inline-flex;
  flex-shrink: 0;
  max-width: min(50vw, 560px);
  vertical-align: middle;
}
.create-page .toolbar-title-input-wrap .ant-input,
.create-page .toolbar-title-input-wrap .ant-input-affix-wrapper {
  width: 100%;
  padding-inline: 10px;
}
.create-page .title-input-measure {
  position: absolute;
  left: 0;
  top: 0;
  z-index: -1;
  visibility: hidden;
  white-space: pre;
  font-size: 1.25rem;
  font-weight: 600;
  line-height: 1.5;
  font-family: inherit;
  pointer-events: none;
}
.create-page .toolbar-episode {
  font-size: 0.875rem;
  font-weight: 500;
  color: var(--ant-color-text-secondary);
  white-space: nowrap;
}
`

registerGlobalStyle('components/create/create-flow-shell/create-flow-shell-base-styles', OwnStyles)
