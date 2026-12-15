import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.model-select-dropdown-portal .option-tag.best {
  background: color-mix(in srgb, var(--ant-gold-6) 18%, transparent);
  color: var(--ant-color-warning);
  border: calc(1px * var(--create-editor-scale, 1)) solid color-mix(in srgb, var(--ant-gold-6) 28%, transparent);
}
.model-select-dropdown-portal .option-tag.cost-effective {
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text);
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
}
.model-select-dropdown-portal .option-tag.default {
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text-secondary);
}
.model-select-dropdown-portal .option-meta-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: calc(8px * var(--create-editor-scale, 1)) calc(10px * var(--create-editor-scale, 1));
  margin-top: calc(8px * var(--create-editor-scale, 1));
  margin-bottom: calc(2px * var(--create-editor-scale, 1));
  min-width: 0;
}
.model-select-dropdown-portal .option-desc {
  font-size: calc(0.8125rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text);
  line-height: 1.55;
  margin: 0;
  flex: 1 1 auto;
  min-width: 0;
}
.model-select-dropdown-portal .option-capability {
  display: inline-flex;
  align-items: center;
  gap: calc(5px * var(--create-editor-scale, 1));
  flex-shrink: 0;
  padding: calc(2px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1)) calc(2px * var(--create-editor-scale, 1)) calc(6px * var(--create-editor-scale, 1));
  border-radius: calc(999px * var(--create-editor-scale, 1));
  font-size: calc(0.6875rem * var(--create-editor-scale, 1));
  font-weight: 500;
  letter-spacing: 0.02em;
  line-height: 1.4;
  white-space: nowrap;
}
.model-select-dropdown-portal .option-capability--audio {
  color: var(--ant-color-primary);
  background: var(--ant-color-bg-container);
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  box-shadow: var(--ant-box-shadow);
}
.model-select-dropdown-portal .option-capability__waves {
  display: inline-flex;
  align-items: flex-end;
  gap: calc(2px * var(--create-editor-scale, 1));
  height: calc(10px * var(--create-editor-scale, 1));
  width: calc(12px * var(--create-editor-scale, 1));
}
.model-select-dropdown-portal .option-capability__waves i {
  display: block;
  width: calc(2px * var(--create-editor-scale, 1));
  border-radius: calc(1px * var(--create-editor-scale, 1));
  background: currentColor;
  opacity: 0.9;
}
.model-select-dropdown-portal .option-capability__waves i:nth-child(1) {
  height: calc(4px * var(--create-editor-scale, 1));
}
.model-select-dropdown-portal .option-capability__waves i:nth-child(2) {
  height: calc(9px * var(--create-editor-scale, 1));
}
.model-select-dropdown-portal .option-capability__waves i:nth-child(3) {
  height: calc(6px * var(--create-editor-scale, 1));
}
.model-select-dropdown-portal .option-item.selected .option-capability--audio {
  color: var(--ant-color-primary);
  border-color: var(--ant-color-primary-border);
  background: var(--ant-color-primary-bg);
}
.model-select-dropdown-portal .option-prices {
  display: flex;
  gap: calc(8px * var(--create-editor-scale, 1));
  flex-wrap: wrap;
  align-items: center;
  margin-top: calc(8px * var(--create-editor-scale, 1));
}
.model-select-dropdown-portal .price-item {
  font-size: calc(0.6875rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text);
  padding: calc(4px * var(--create-editor-scale, 1)) calc(10px * var(--create-editor-scale, 1));
  background: var(--ant-color-fill-tertiary);
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  border-radius: calc(6px * var(--create-editor-scale, 1));
}
.model-select-dropdown-portal .check-icon {
  font-size: calc(1rem * var(--create-editor-scale, 1));
  color: var(--ant-color-primary);
  flex-shrink: 0;
}
.model-select-dropdown-portal.dropdown-enter-active,
.model-select-dropdown-portal.dropdown-leave-active {
  transition: opacity 0.2s ease, transform 0.2s ease;
}
.options-list.model-select-dropdown-portal.is-open-down.dropdown-enter-active,
.options-list.model-select-dropdown-portal.is-open-down.dropdown-leave-active {
  transform-origin: top center;
}
.options-list.model-select-dropdown-portal.is-open-up.dropdown-enter-active,
.options-list.model-select-dropdown-portal.is-open-up.dropdown-leave-active {
  transform-origin: bottom center;
}
.model-select-dropdown-portal.dropdown-enter-from {
  opacity: 0;
  transform: scaleY(0.96);
}
.model-select-dropdown-portal.dropdown-leave-to {
  opacity: 0;
  transform: scaleY(0.96);
}
`

registerGlobalStyle('components/steps/model-select-dropdown-best-styles', OwnStyles)
