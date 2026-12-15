import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.create-page .toolbar-right .toolbar-btn-draft {
  background: none !important;
  border-color: var(--ant-color-border-secondary) !important;
  color: var(--ant-color-text) !important;
  display: inline-flex !important;
  flex-direction: row !important;
  flex-wrap: nowrap !important;
  align-items: center !important;
  justify-content: center;
  white-space: nowrap;
  vertical-align: middle;
}
.create-page .toolbar-right .toolbar-btn-draft .text-gradient {
  display: inline;
  white-space: nowrap;
  line-height: 1.2;
}
.create-page .toolbar-right .toolbar-btn-draft .ant-btn-loading-icon {
  display: inline-flex !important;
  align-items: center;
  flex-shrink: 0;
}
.create-page .back-btn {
  background: none;
  border: none;
  color: var(--ant-color-text-secondary);
  cursor: pointer;
  display: flex;
  align-items: center;
  gap: 0.5rem;
  font-size: 20px;
  border-radius: var(--ant-border-radius);
  transition: all 0.15s ease;
}
.create-page .back-btn:hover {
  background: var(--ant-color-fill-secondary);
  color: var(--ant-color-text);
}
.create-page .toolbar .toolbar-left .title-input {
  width: 100% !important;
  font-size: 1.25rem;
  font-weight: 600;
  color: var(--ant-color-text) !important;
  background: none !important;
}
.create-page .title-input::placeholder {
  color: var(--ant-color-text-secondary) !important;
}
.create-page .toolbar-right {
  display: flex;
  gap: 14px;
}
.create-page .toolbar-right button {
  font-size: 14px;
  height: 32px;
  padding: 0 12px;
}
.create-page .toolbar--series-upload {
  min-height: 48px;
  padding: 0 20px 0 16px;
  flex-shrink: 0;
}
.create-page .toolbar--series-episode-list {
  justify-content: space-between;
  gap: 12px;
}
.create-page--series-upload .preview_bg_box {
  margin-top: 0;
  margin-bottom: 8px;
}
.create-page--series-upload .preview-panel {
  margin-bottom: 8px;
}
.create-page .toolbar-left--wrap {
  flex: 1;
  min-width: 0;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 12px;
}
.create-page .toolbar-left--wrap .toolbar-title-block {
  flex: 0 1 auto;
  width: auto;
}
.create-page .toolbar-series-episode-count {
  font-size: 14px;
  font-weight: 500;
  color: var(--ant-color-text-secondary);
  white-space: nowrap;
}
.create-page .main-layout {
  display: flex;
  align-items: stretch;
  flex: 1 1 auto;
  overflow: hidden;
  min-height: 0;
  height: 100%;
  position: relative;
  z-index: 1;
}
.create-page .create-main__embed-scroll {
  flex: 1;
  min-height: 0;
  overflow: auto;
  padding: 0 0.5rem 1rem;
  display: flex;
  flex-direction: column;
}
.create-page .create-main__embed-scroll > .home-new-sub-page {
  flex: 1 0 auto;
  min-height: 0;
}
.create-page .create-main__flow-stack {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
  min-width: 0;
  padding-right: 24px;
  position: relative;
}
.create-page .create-main-switch-enter-active,
.create-page .create-main-switch-leave-active {
  transition: opacity 0.2s ease, transform 0.28s cubic-bezier(0.22, 1, 0.36, 1);
}
.create-page .create-main-switch-enter-from {
  opacity: 0;
  transform: translateY(12px);
}
.create-page .create-main-switch-leave-to {
  opacity: 0;
  transform: translateY(-10px);
}
.create-page .create-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.create-page .create-main__transition-wrap {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.create-page .create-workflow {
  flex-shrink: 0;
  display: flex;
  flex-direction: row;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  position: relative;
  z-index: 1;
  margin-bottom: 10px;
}
.create-page .create-workflow__scroll {
  display: flex;
  flex-direction: row;
  flex-wrap: nowrap;
  align-items: center;
  justify-content: space-between;
  gap: 0;
  overflow-x: auto;
  overflow-y: hidden;
  min-width: 0;
  flex: 1;
  padding: 4px 24px;
  scrollbar-width: thin;
  position: relative;
  isolation: isolate;
  z-index: 2;
  border: none;
  border-radius: 8px 8px 0 0;
  background: var(--ant-color-bg-container);
  box-shadow: none;
}
`

registerGlobalStyle('components/create/create-flow-shell/create-flow-shell-toolbar-btn-draft-styles', OwnStyles)
