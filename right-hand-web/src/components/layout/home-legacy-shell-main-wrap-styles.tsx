import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.home-page .main-wrap {
  flex: 1;
  min-width: 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  padding: 8px 20px 18px;
}
.home-page .main {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
  padding: 0;
  position: relative;
}
.home-page .home-route-transition-host {
  position: relative;
  min-height: 100%;
  isolation: isolate;
}
.home-page .home-main-route {
  min-height: 100%;
}
@keyframes home-route-enter-opacity {
  from {
    opacity: 0;
  }
  to {
    opacity: 1;
  }
}
@keyframes home-route-enter-transform {
  from {
    transform: translateY(10px);
  }
  to {
    transform: translateY(0);
  }
}
.home-page .home-main-route {
  animation: home-route-enter-opacity 0.26s ease, home-route-enter-transform 0.3s cubic-bezier(0.22, 1, 0.36, 1);
}
@media (prefers-reduced-motion: reduce) {
  .home-page .home-main-route {
    animation: none;
  }
}
@media (max-width: 900px) {
  .home-page {
    flex-direction: column;
  }
  .home-page .sidebar {
    width: 100%;
    flex-direction: row;
    flex-wrap: wrap;
    align-items: center;
    border-right: none;
    border-bottom: 1px solid var(--home-border);
    padding: 0 14px 16px;
  }
  .home-page .sidebar .brand {
    margin-bottom: 0;
    margin-right: 12px;
  }
  .home-page .sidebar .logo-img {
    width: 80px;
    height: auto;
  }
  .home-page .sidebar .nav {
    flex-direction: row;
    flex: 1;
    flex-wrap: wrap;
    gap: 6px;
  }
  .home-page .sidebar .spacer {
    display: none;
  }
  .home-page .sidebar .wallet {
    width: 100%;
    order: 10;
    margin-top: 8px;
    margin-bottom: 0;
  }
  .home-page .sidebar .user {
    width: 100%;
    order: 11;
    margin-top: 10px;
  }
}
.home-confirm-wrap .ant-modal-content,
.home-confirm-modal .ant-modal-content {
  background: var(--create-surface-modal, var(--ui-surface, #191a1d)) !important;
  border: 1px solid var(--ui-hair, rgba(74, 231, 253, 0.09)) !important;
  box-shadow: var(--ui-shadow, 0 24px 56px rgba(8, 12, 24, 0.45)) !important;
  border-radius: 8px !important;
}
.home-confirm-wrap .ant-modal-confirm-body,
.home-confirm-modal .ant-modal-confirm-body {
  color: var(--ui-text, #e6edf3) !important;
}
.home-confirm-wrap .ant-modal-confirm-title,
.home-confirm-modal .ant-modal-confirm-title {
  color: var(--ui-text, #fff) !important;
}
.home-confirm-wrap .ant-modal-confirm-content,
.home-confirm-modal .ant-modal-confirm-content {
  color: var(--ui-muted, #a8b4c4) !important;
}
.home-confirm-wrap .ant-modal-confirm-body > .anticon,
.home-confirm-modal .ant-modal-confirm-body > .anticon {
  color: var(--ui-brand, #4ae7fd) !important;
}
.home-confirm-wrap .ant-modal-confirm-btns .ant-btn,
.home-confirm-modal .ant-modal-confirm-btns .ant-btn {
  border-radius: 8px;
}
`

registerGlobalStyle('components/layout/home-legacy-shell-main-wrap-styles', OwnStyles)
