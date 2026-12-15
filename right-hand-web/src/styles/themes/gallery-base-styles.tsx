import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
:root,
.account-settings-drawer {
  --home-bg-solid: var(--ui-bg, #060a12);
  --home-bg-gradient: var(--ui-surface, linear-gradient(165deg, #001731 0%, #0d0d0f 42%, #121212 100%));
  --home-main-wrap-bg: var(--ui-surface, linear-gradient(180deg, rgba(6, 10, 18, 0.4) 0%, rgba(8, 10, 14, 0.95) 100%));
  --home-cyan: var(--ui-brand, #4ae7fd);
  --home-muted: var(--ui-muted, #8E97A5);
  --home-white: var(--ui-text, #ffffff);
  --home-text: var(--ui-text, #e6edf3);
  --home-surface: var(--ui-surface, rgba(18, 22, 30, 0.92));
  --home-surface-soft: var(--ui-surface, rgba(18, 22, 30, 0.6));
  --home-border: var(--ui-hair, rgba(74, 231, 253, 0.28));
  --home-border-subtle: var(--ui-hair, rgba(74, 231, 253, 0.1));
  --home-border-input: var(--ui-hair, rgba(7, 63, 86, 1));
  --home-border-strong: var(--ui-hair, #006c8f);
  --home-grad: var(--ui-primary, linear-gradient(270deg, #0e59fa 0%, #00abd8 100%));
  --home-grad-btn: var(--ui-primary, linear-gradient(90deg, #0e59fa 0%, #00abd8 100%));
  --home-grad-tab: var(--ui-surface, linear-gradient(90deg, rgba(14, 89, 250, 0.3) 0%, rgba(0, 171, 216, 0.1) 100%));
  --home-shadow-card: 0 20px 40px var(--ui-bg, rgba(0, 0, 0, 0.3));
  --home-radius-panel: 12px;
  --home-radius-input: 10px;
  --home-radius-btn: 8px;
  --login-modal-overlay: var(--ui-bg, rgba(18, 18, 18, 0.8));
  --login-modal-bg: var(--ui-surface, #191a1d);
  --login-modal-input-fill: var(--ui-soft, rgba(18, 18, 18, 0.1));
  --login-modal-input-border: var(--ui-hair, #8e97a5);
  --login-modal-input-hover: var(--ui-raised, #ffffff);
  --login-modal-muted: var(--ui-muted, #8e97a5);
  --login-modal-divider: var(--ui-raised, rgba(142, 151, 165, 0.5));
  --login-modal-btn-text: var(--ui-text, #121212);
}
html.app-shell-create,
html.app-shell-create body,
html.app-shell-login,
html.app-shell-login body {
  background: var(--home-bg-solid);
  color: var(--home-text);
  min-height: 100vh;
}
html.app-shell-login .ant-message-notice,
html.app-shell-login .ant-message-notice-content,
html.app-shell-login .ant-notification-notice {
  background: var(--ui-raised, rgba(34, 44, 64, 0.96)) !important;
  border: 1px solid var(--ui-hair, rgba(74, 231, 253, 0.09)) !important;
  color: var(--ui-text, #e6edf3) !important;
  box-shadow: var(--ui-no-shadow, 0 12px 40px rgba(8, 12, 24, 0.4)) !important;
}
html.app-shell-login .ant-message .anticon {
  color: var(--ui-brand, #4ae7fd) !important;
}
.home-theme-page {
  box-sizing: border-box;
  width: 100%;
  padding: 2% 24px 0 34px;
  min-height: 100%;
  color: var(--home-cyan);
  --home-muted: var(--ui-muted, #8e97a5);
}
.home-theme-page .page-header {
  margin-bottom: 24px;
}
.home-theme-page .header-content {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 20px;
  flex-wrap: wrap;
}
.home-theme-page .page-title {
  font-size: 24px;
  font-weight: 700;
  color: var(--ui-text, #fff);
  margin: 0 0 8px 0;
  display: flex;
  align-items: center;
  gap: 10px;
  letter-spacing: -0.02em;
}
.home-theme-page .title-icon {
  font-size: 24px;
  color: var(--home-cyan);
}
.home-theme-page .page-subtitle {
  font-size: 14px;
  color: var(--home-muted);
  margin: 0;
  font-weight: 500;
}
.home-theme-page .create-btn,
.home-theme-page .upload-btn {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 12px 24px;
  background: var(--home-grad);
  color: var(--ui-on-primary, #fff);
  border: none;
  border-radius: var(--home-radius-btn);
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s ease;
}
.home-theme-page .create-btn:hover,
.home-theme-page .upload-btn:hover {
  filter: brightness(1.1);
  transform: translateY(-2px);
}
.home-theme-page .filter-section {
  background: var(--home-surface-soft);
  padding: 20px;
  border-radius: var(--home-radius-panel);
  border: 1px solid var(--home-border-subtle);
  margin-bottom: 24px;
}
.home-theme-page .filter-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
  flex-wrap: wrap;
  gap: 16px;
}
.home-theme-page .filter-bar--no-bottom {
  margin-bottom: 0;
}
.home-theme-page .status-filter {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.home-theme-page .status-btn {
  padding: 8px 16px;
  background: var(--home-surface-soft);
  border: 1px solid var(--home-border-input);
  border-radius: var(--home-radius-btn);
  color: var(--home-muted);
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s ease;
}
.home-theme-page .status-btn:hover {
  color: var(--ui-text, #c9d1d9);
  border-color: var(--ui-ring, rgba(74, 231, 253, 0.4));
}
.home-theme-page .status-btn.active {
  background: var(--home-grad-tab);
  border-color: var(--ui-ring, rgba(0, 171, 216, 0.5));
  color: var(--home-cyan);
}
.home-theme-page .works-count {
  font-size: 14px;
  color: var(--home-muted);
  padding-top: 16px;
  border-top: 1px solid var(--home-border-subtle);
}
.home-theme-page .count-number {
  font-size: 18px;
  font-weight: 700;
  color: var(--home-cyan);
  margin: 0 4px;
}
.home-theme-page .work-meta--simple {
  border: none;
  border-image: none;
  padding-bottom: 0;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
  gap: 12px;
}
.home-theme-page .work-description {
  color: var(--home-muted);
  margin-bottom: 12px;
  font-size: 13px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  font-weight: 500;
}
.home-theme-page .work-progress {
  margin-bottom: 12px;
}
.home-theme-page .progress-label {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  color: var(--home-muted);
  margin-bottom: 8px;
}
.home-theme-page .progress-bar {
  height: 6px;
  background: var(--ui-soft, rgba(74, 231, 253, 0.1));
  border-radius: 3px;
  overflow: hidden;
}
`

registerGlobalStyle('styles/themes/gallery-base-styles', OwnStyles)
