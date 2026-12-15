import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.setting-card-popover-root {
  display: inline-flex;
  vertical-align: middle;
}
.setting-card-popover-trigger {
  display: inline-flex;
}
.setting-card-popover-trigger.is-disabled {
  cursor: not-allowed;
}
.setting-card-panel {
  display: flex;
  flex-direction: column;
  padding: calc(8px * var(--create-editor-scale, 1)) calc(10px * var(--create-editor-scale, 1));
  border-radius: calc(12px * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-container);
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  box-shadow: none;
  box-sizing: border-box;
  max-height: 62vh;
  overflow: hidden;
}
.setting-card-panel.is-open-down {
  border-top-left-radius: calc(10px * var(--create-editor-scale, 1));
  border-top-right-radius: calc(10px * var(--create-editor-scale, 1));
}
.setting-card-panel.is-open-up {
  border-bottom-left-radius: calc(10px * var(--create-editor-scale, 1));
  border-bottom-right-radius: calc(10px * var(--create-editor-scale, 1));
}
.setting-card-alert {
  flex-shrink: 0;
  margin-bottom: 0;
}
.setting-card-scroll {
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow-x: hidden;
  overflow-y: auto;
  margin: 0 calc(-2px * var(--create-editor-scale, 1));
  padding: 0 calc(2px * var(--create-editor-scale, 1)) calc(2px * var(--create-editor-scale, 1));
  scrollbar-width: thin;
  scrollbar-color: var(--ant-color-fill) transparent;
}
.setting-card-scroll::-webkit-scrollbar {
  width: calc(4px * var(--create-editor-scale, 1));
}
.setting-card-scroll::-webkit-scrollbar-thumb {
  background: var(--ant-color-fill-tertiary);
  border-radius: calc(4px * var(--create-editor-scale, 1));
}
.setting-card-section-label {
  flex-shrink: 0;
  margin: calc(6px * var(--create-editor-scale, 1)) 0 calc(4px * var(--create-editor-scale, 1));
  padding: 0 calc(2px * var(--create-editor-scale, 1));
  font-size: calc(12px * var(--create-editor-scale, 1));
  font-weight: 600;
  color: var(--ant-color-text-secondary);
}
.setting-card-section-label:first-of-type {
  margin-top: 0;
}
.setting-card-list {
  display: flex;
  flex-direction: column;
  gap: calc(2px * var(--create-editor-scale, 1));
}
.setting-card-empty {
  padding: calc(12px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1));
  font-size: calc(13px * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
  text-align: center;
}
.setting-card-item {
  display: flex;
  align-items: flex-start;
  gap: calc(10px * var(--create-editor-scale, 1));
  width: 100%;
  padding: calc(8px * var(--create-editor-scale, 1));
  margin: 0;
  border: none;
  border-radius: calc(8px * var(--create-editor-scale, 1));
  background: transparent;
  cursor: pointer;
  text-align: left;
  color: var(--ant-color-text);
  transition: background 0.15s ease;
  box-sizing: border-box;
}
.setting-card-item:hover:not(:disabled) {
  background: var(--ant-color-fill-secondary);
}
.setting-card-item:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}
.setting-card-thumb {
  position: relative;
  flex-shrink: 0;
  width: calc(44px * var(--create-editor-scale, 1));
  height: calc(44px * var(--create-editor-scale, 1));
  border-radius: calc(8px * var(--create-editor-scale, 1));
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--ant-color-fill-tertiary);
}
.setting-card-thumb--agent {
  background: var(--ant-color-bg-container);
}
.setting-card-thumb__shimmer {
  width: 100%;
  height: 100%;
}
.setting-card-thumb .setting-card-thumb__shimmer {
  width: 100%;
  height: 100%;
}
.setting-card-thumb__img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.setting-card-thumb__letter {
  line-height: 1;
  font-weight: 600;
}
.setting-card-body {
  flex: 1;
  min-width: 0;
}
.setting-card-title-row {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: calc(4px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1));
  font-size: calc(14px * var(--create-editor-scale, 1));
  font-weight: 600;
  line-height: 1.35;
}
.setting-card-title {
  color: var(--ant-color-text);
}
.setting-card-tag {
  font-size: calc(12px * var(--create-editor-scale, 1));
  font-weight: 500;
  color: var(--ant-color-text-secondary);
}
.setting-card-desc {
  margin: calc(4px * var(--create-editor-scale, 1)) 0 0;
  font-size: calc(12px * var(--create-editor-scale, 1));
  line-height: 1.4;
  color: var(--ant-color-text-secondary);
}
.setting-card-fade-enter-active,
.setting-card-fade-leave-active {
  transition: opacity 0.15s ease, transform 0.15s ease;
}
.setting-card-fade-enter-from,
.setting-card-fade-leave-to {
  opacity: 0;
  transform: translateY(calc(4px * var(--create-editor-scale, 1)));
}
.setting-card-panel.is-open-up.setting-card-fade-enter-from,
.setting-card-panel.is-open-up.setting-card-fade-leave-to {
  transform: translateY(calc(-4px * var(--create-editor-scale, 1)));
}
`

registerGlobalStyle('components/steps/setting-card-image-popover-styles', OwnStyles)
