import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.upscale-model-popover-root {
  display: inline-flex;
  vertical-align: middle;
}
.upscale-model-popover-trigger {
  display: inline-flex;
}
.upscale-model-popover-trigger.is-disabled {
  cursor: not-allowed;
}
.upscale-model-panel {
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
.upscale-model-panel.is-open-down {
  border-top-left-radius: calc(10px * var(--create-editor-scale, 1));
  border-top-right-radius: calc(10px * var(--create-editor-scale, 1));
}
.upscale-model-panel.is-open-up {
  border-bottom-left-radius: calc(10px * var(--create-editor-scale, 1));
  border-bottom-right-radius: calc(10px * var(--create-editor-scale, 1));
}
.upscale-model-list {
  display: flex;
  flex-direction: column;
  gap: calc(8px * var(--create-editor-scale, 1));
  min-height: 0;
  overflow-x: hidden;
  overflow-y: auto;
  margin: 0 calc(-2px * var(--create-editor-scale, 1));
  padding: 0 calc(2px * var(--create-editor-scale, 1)) calc(2px * var(--create-editor-scale, 1));
  scrollbar-width: thin;
  scrollbar-color: var(--ant-color-fill) transparent;
}
.upscale-model-list::-webkit-scrollbar {
  width: calc(4px * var(--create-editor-scale, 1));
}
.upscale-model-list::-webkit-scrollbar-thumb {
  background: var(--ant-color-fill-tertiary);
  border-radius: calc(4px * var(--create-editor-scale, 1));
}
.upscale-model-empty {
  padding: calc(12px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1));
  font-size: calc(13px * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
  text-align: center;
}
.upscale-model-billing-preview {
  flex: 0 0 auto;
  display: grid;
  gap: calc(5px * var(--create-editor-scale, 1));
  margin: calc(8px * var(--create-editor-scale, 1)) 0 0;
  padding: calc(8px * var(--create-editor-scale, 1));
  border-top: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  min-width: 0;
}
.upscale-model-billing-preview__name {
  overflow: hidden;
  color: var(--ant-color-text);
  font-size: calc(12px * var(--create-editor-scale, 1));
  line-height: calc(16px * var(--create-editor-scale, 1));
  text-overflow: ellipsis;
  white-space: nowrap;
}
.upscale-model-billing-preview .model-billing-rules {
  margin-top: 0;
}
.upscale-model-item {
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
.upscale-model-item:hover:not(:disabled) {
  background: var(--ant-color-fill-secondary);
}
.upscale-model-item:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}
.upscale-model-thumb {
  flex-shrink: 0;
  width: calc(22px * var(--create-editor-scale, 1));
  height: calc(22px * var(--create-editor-scale, 1));
  border-radius: calc(8px * var(--create-editor-scale, 1));
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ant-color-text);
  font-size: calc(14px * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-layout);
  font-weight: 600;
}
.upscale-model-thumb__img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.upscale-model-thumb__letter {
  line-height: 1;
}
.upscale-model-body {
  flex: 1;
  min-width: 0;
}
.upscale-model-title-row {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: calc(4px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1));
  font-size: calc(14px * var(--create-editor-scale, 1));
  font-weight: 600;
  line-height: 1.35;
}
.upscale-model-title {
  color: var(--ant-color-text);
}
.upscale-model-tag {
  font-size: calc(12px * var(--create-editor-scale, 1));
  font-weight: 500;
  color: var(--ant-color-primary);
}
.upscale-model-desc {
  margin: calc(4px * var(--create-editor-scale, 1)) 0 0;
  font-size: calc(12px * var(--create-editor-scale, 1));
  line-height: 1.4;
  color: var(--ant-color-text-secondary);
}
.upscale-model-fade-enter-active,
.upscale-model-fade-leave-active {
  transition: opacity 0.15s ease, transform 0.15s ease;
}
.upscale-model-fade-enter-from,
.upscale-model-fade-leave-to {
  opacity: 0;
  transform: translateY(calc(4px * var(--create-editor-scale, 1)));
}
.upscale-model-panel.is-open-up.upscale-model-fade-enter-from,
.upscale-model-panel.is-open-up.upscale-model-fade-leave-to {
  transform: translateY(calc(-4px * var(--create-editor-scale, 1)));
}
`

registerGlobalStyle('components/steps/upscale-model-popover-styles', OwnStyles)
