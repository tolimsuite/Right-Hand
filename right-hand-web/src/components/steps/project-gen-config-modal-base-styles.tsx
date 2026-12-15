import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.project-gen-config-modal .ant-modal-container {
  display: flex;
  flex-direction: column;
  padding: 20px 24px;
  overflow: hidden;
  height: 740px;
  max-height: calc(100dvh - 48px);
}
.project-gen-config-modal .ant-modal-content {
  display: flex;
  flex-direction: column;
  padding: 0;
  overflow: hidden;
  border-radius: 12px;
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
  height: 100%;
  max-height: 100%;
}
.project-gen-config-modal .ant-modal-header {
  margin: 0;
  padding: 1.25rem 1.5rem 0.75rem;
  background: var(--ant-color-bg-container);
  border-bottom: none;
  flex-shrink: 0;
}
.project-gen-config-modal .ant-modal-body {
  padding: 0;
  background: var(--ant-color-bg-container);
  flex: 1 1 auto;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}
.project-gen-config-modal .pgc-shell {
  display: flex;
  flex-direction: column;
  flex: 1 1 auto;
  min-height: 0;
  height: 100%;
}
.project-gen-config-modal .pgc-body {
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.project-gen-config-modal .pgc-desc {
  flex-shrink: 0;
  margin: 0 0 16px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--ant-color-text-secondary) !important;
  text-align: center;
}
.project-gen-config-modal .pgc-fallback-note {
  margin: 16px 0 0;
  padding: 9px 12px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 6px;
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  line-height: 1.55;
}
.project-gen-config-modal .pgc-loading {
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  padding: 24px;
  text-align: center;
}
.project-gen-config-modal .pgc-loading__icon {
  font-size: 28px;
  color: var(--ant-color-primary);
}
.project-gen-config-modal .pgc-loading__text {
  margin: 0;
  font-size: 14px;
  line-height: 1.5;
  color: var(--ant-color-text);
}
.project-gen-config-modal .header-tabs {
  flex-shrink: 0;
  display: flex;
  justify-content: center;
  width: 100%;
  margin-bottom: 0.875rem;
}
.project-gen-config-modal .import-tab-bar__inner {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 0;
  padding: 6px 16px;
  background: var(--ant-color-fill-tertiary);
  border-radius: 8px;
}
.project-gen-config-modal .import-tab-bar__inner .import-tab-inner {
  display: inline-flex;
  flex-shrink: 0;
  max-width: 100%;
  background: var(--ant-color-fill-secondary);
  border-radius: 8px;
}
.project-gen-config-modal .import-tab-bar__inner .import-tab-inner .import-tab--active {
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text) !important;
}
.project-gen-config-modal .import-tab {
  position: relative;
  margin: 0;
  padding: 0.25rem 1rem;
  border: none;
  border-radius: 8px;
  font-size: 14px;
  font-weight: 500;
  color: var(--ant-color-text);
  cursor: pointer;
  background: transparent;
  flex-shrink: 0;
  white-space: nowrap;
  transition: color 0.2s ease, background 0.2s ease;
}
.project-gen-config-modal .import-tab:hover:not(.import-tab--active) {
  color: var(--ant-color-text);
}
.project-gen-config-modal .pgc-scenes-scroll {
  flex: 1 1 auto;
  min-height: 0;
  overflow-y: auto;
  padding-bottom: 1rem;
  scrollbar-width: none;
  -ms-overflow-style: none;
}
.project-gen-config-modal .pgc-scenes-scroll::-webkit-scrollbar {
  display: none;
}
.project-gen-config-modal .pgc-scenes {
  display: flex;
  flex-direction: column;
  gap: 24px;
}
.project-gen-config-modal .pgc-scene-panel {
  display: grid;
  grid-template-columns: 64px minmax(0, 1fr);
  gap: 0;
  align-items: stretch;
  border-radius: 8px;
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-layout);
  overflow: hidden;
}
.project-gen-config-modal .pgc-scene-label {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  min-height: 100%;
  padding: 12px 6px;
  background: var(--ant-color-fill-tertiary);
  font-size: 16px;
  font-weight: 500;
  color: var(--ant-color-text);
  line-height: 1.25;
  text-align: center;
  border-right: 1px solid var(--ant-color-border-secondary);
}
.project-gen-config-modal .pgc-scene-label__line {
  display: block;
  white-space: nowrap;
}
.project-gen-config-modal .pgc-scene-config {
  min-width: 0;
  padding: 0.875rem 1rem;
}
.project-gen-config-modal .pgc-scene-config--image .pgc-config-head-row,
.project-gen-config-modal .pgc-scene-config--image .pgc-config-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 108px 108px;
  gap: 0.625rem;
  align-items: end;
}
.project-gen-config-modal .pgc-scene-config--image .pgc-config-row {
  align-items: stretch;
}
.project-gen-config-modal .pgc-config-head-row {
  margin-bottom: 0.5rem;
}
.project-gen-config-modal .pgc-config-head {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
}
.project-gen-config-modal .pgc-config-head--param {
  justify-content: flex-start;
}
.project-gen-config-modal .pgc-config-head__text {
  font-size: 16px;
  color: var(--ant-color-text-secondary) !important;
}
.project-gen-config-modal .pgc-config-source {
  display: inline-flex;
  align-items: center;
  min-height: 20px;
  margin-left: 8px;
  padding: 0 7px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 999px;
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text-secondary);
  font-size: 11px;
  line-height: 18px;
  white-space: nowrap;
}
.project-gen-config-modal .pgc-config-source.is-project {
  border-color: color-mix(in srgb, var(--ant-color-success) 25%, transparent);
  background: color-mix(in srgb, var(--ant-color-success) 8%, transparent);
  color: var(--ant-color-success);
}
.project-gen-config-modal .pgc-config-source.is-draft {
  border-color: color-mix(in srgb, var(--ant-color-warning) 28%, transparent);
  background: color-mix(in srgb, var(--ant-color-warning) 8%, transparent);
  color: var(--ant-color-warning);
}
.project-gen-config-modal .pgc-config-source.is-empty {
  border-color: color-mix(in srgb, var(--ant-color-error) 28%, transparent);
  background: color-mix(in srgb, var(--ant-color-error) 8%, transparent);
  color: var(--ant-color-error);
}
`

registerGlobalStyle('components/steps/project-gen-config-modal-base-styles', OwnStyles)
