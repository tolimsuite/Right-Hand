import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
html:where(:not([data-canvas-free-theme])).app-shell-create,
.account-settings-drawer {
  --gray-100: var(--ui-soft, rgba(104, 132, 168, 0.12));
  --gray-200: var(--ui-soft, rgba(96, 124, 158, 0.22));
  --create-border-dashed: var(--ui-hair, rgba(74, 168, 188, 0.38));
  --create-surface-modal: var(--ui-surface, rgba(25, 26, 29, 1));
  --create-surface-panel: var(--ui-bg, rgba(18, 18, 18, 1));
  --create-surface-canvas: var(--ui-raised, rgba(30, 40, 58, 0.9));
  --create-surface-input: var(--ui-raised, rgba(28, 38, 54, 0.92));
  --create-border-custom: var(--ui-hair, rgba(18, 18, 18, 1));
  --accent-50: var(--ui-soft, rgba(74, 231, 253, 0.06));
  --accent-100: var(--ui-soft, rgba(74, 231, 253, 0.1));
  --accent-200: var(--ui-soft, rgba(74, 231, 253, 0.16));
  --accent-300: var(--ui-raised, rgba(74, 231, 253, 0.28));
  --accent-400: var(--ui-raised, rgba(74, 231, 253, 0.42));
  --accent-500: var(--ui-raised, #4ae7fd);
  --accent-600: var(--ui-raised, #00abd8);
  --accent-700: var(--ui-raised, #007ea8);
  --accent-800: var(--ui-hover, #005f7a);
  --accent-900: var(--ui-hover, #004052);
  --gradient-primary: var(--ui-primary, linear-gradient(270deg, #0e59fa 0%, #00abd8 100%));
  --gradient-accent: var(--ui-primary, linear-gradient(270deg, #2563eb 0%, #4ae7fd 100%));
  --gradient-warm: var(--ui-primary, linear-gradient(270deg, #0e59fa 0%, #00abd8 100%));
  --gradient-warm-glow: var(--ui-surface, linear-gradient(135deg, rgba(14, 89, 250, 0.2) 0%, rgba(0, 171, 216, 0.12) 100%));
  --shadow-glow: 0 0 40px var(--ui-soft, rgba(14, 89, 250, 0.22));
  --shadow-warm: 0 8px 32px var(--ui-soft, rgba(0, 171, 216, 0.18));
}
html.app-shell-create .ant-btn-primary {
  overflow: hidden;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-btn-primary {
  background: var(--ui-primary, var(--home-grad-btn, var(--home-grad, linear-gradient(90deg, #0e59fa 0%, #00abd8 100%))));
  border: none !important;
  color: var(--ui-on-primary, #fff);
}
html:where(:not([data-canvas-free-theme])).app-shell-create .create-flow-modal .ant-btn-primary,
html:where(:not([data-canvas-free-theme])).app-shell-create .create-flow-modal .ant-btn-primary:hover,
html:where(:not([data-canvas-free-theme])).app-shell-create .create-flow-modal .ant-btn-primary:focus,
html:where(:not([data-canvas-free-theme])).app-shell-create .create-flow-modal .ant-btn-primary:active {
  border: none !important;
  box-shadow: none !important;
}
html.app-shell-create .create-flow-modal .ant-btn-primary:focus-visible {
  outline-offset: 2px;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .create-flow-modal .ant-btn-primary:focus-visible {
  outline: 2px solid var(--ui-ring, rgba(52, 209, 255, 0.72));
}
html.app-shell-create .edit-scene-image-modal .generate-btn.ant-btn-primary,
html.app-shell-create .edit-scene-image-modal .generate-btn.ant-btn-primary:hover,
html.app-shell-create .edit-scene-image-modal .generate-btn.ant-btn-primary:focus,
html.app-shell-create .edit-scene-image-modal .generate-btn.ant-btn-primary:active,
html.app-shell-create .edit-scene-image-modal .dubbing-start-btn.ant-btn-primary,
html.app-shell-create .edit-scene-image-modal .dubbing-start-btn.ant-btn-primary:hover,
html.app-shell-create .edit-scene-image-modal .dubbing-start-btn.ant-btn-primary:focus,
html.app-shell-create .edit-scene-image-modal .dubbing-start-btn.ant-btn-primary:active {
  border-radius: 8px !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .edit-scene-image-modal .generate-btn.ant-btn-primary,
html:where(:not([data-canvas-free-theme])).app-shell-create .edit-scene-image-modal .generate-btn.ant-btn-primary:hover,
html:where(:not([data-canvas-free-theme])).app-shell-create .edit-scene-image-modal .generate-btn.ant-btn-primary:focus,
html:where(:not([data-canvas-free-theme])).app-shell-create .edit-scene-image-modal .generate-btn.ant-btn-primary:active,
html:where(:not([data-canvas-free-theme])).app-shell-create .edit-scene-image-modal .dubbing-start-btn.ant-btn-primary,
html:where(:not([data-canvas-free-theme])).app-shell-create .edit-scene-image-modal .dubbing-start-btn.ant-btn-primary:hover,
html:where(:not([data-canvas-free-theme])).app-shell-create .edit-scene-image-modal .dubbing-start-btn.ant-btn-primary:focus,
html:where(:not([data-canvas-free-theme])).app-shell-create .edit-scene-image-modal .dubbing-start-btn.ant-btn-primary:active {
  border: none !important;
  outline: none !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .scp-actions .ant-btn-primary:focus:not(:focus-visible) {
  box-shadow: none !important;
  outline: none !important;
}
html.app-shell-create .create-step-scp .character-add-form .ant-btn-primary,
html.app-shell-create .create-step-scp .character-add-form .ant-btn-primary:not(:disabled):not(.ant-btn-disabled):hover,
html.app-shell-create .create-step-scp .character-add-form .ant-btn-primary:not(:disabled):not(.ant-btn-disabled):focus,
html.app-shell-create .create-step-scp .character-add-form .ant-btn-primary:not(:disabled):not(.ant-btn-disabled):active {
  border-radius: 8px !important;
  transform: none !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .create-step-scp .character-add-form .ant-btn-primary,
html:where(:not([data-canvas-free-theme])).app-shell-create .create-step-scp .character-add-form .ant-btn-primary:not(:disabled):not(.ant-btn-disabled):hover,
html:where(:not([data-canvas-free-theme])).app-shell-create .create-step-scp .character-add-form .ant-btn-primary:not(:disabled):not(.ant-btn-disabled):focus,
html:where(:not([data-canvas-free-theme])).app-shell-create .create-step-scp .character-add-form .ant-btn-primary:not(:disabled):not(.ant-btn-disabled):active {
  background: transparent !important;
  border: 1px solid var(--ui-ring, rgba(74, 231, 253, 0.3)) !important;
  box-shadow: none !important;
  outline: none !important;
  color: inherit !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .create-step-scp .character-add-form .ant-btn-primary:not(:disabled):not(.ant-btn-disabled):hover,
html:where(:not([data-canvas-free-theme])).app-shell-create .create-step-scp .character-add-form .ant-btn-primary:not(:disabled):not(.ant-btn-disabled):focus {
  background: var(--ui-soft-hover, rgba(14, 89, 250, 0.12)) !important;
  border-color: var(--ui-ring, rgba(74, 231, 253, 0.55)) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-btn-default {
  background: var(--create-surface-panel, var(--ui-hover, rgba(38, 50, 72, 0.92))) !important;
  border-color: var(--ui-hair, rgba(74, 231, 253, 0.3)) !important;
  color: var(--ui-text, #e6edf3) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-btn-default:hover {
  border-color: var(--ui-ring, rgba(74, 231, 253, 0.55)) !important;
  color: var(--ui-brand, #4ae7fd) !important;
  background: var(--ui-soft-hover, rgba(14, 89, 250, 0.15)) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-btn-text:not(:disabled):hover {
  color: var(--ui-brand, #4ae7fd) !important;
  background: var(--ui-soft-hover, rgba(14, 89, 250, 0.12)) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-btn-link {
  color: var(--ui-brand, #4ae7fd) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-btn-link:hover {
  color: var(--ui-brand, #7ef0ff) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-btn-dangerous.ant-btn-default:hover {
  color: var(--ui-danger, #ff7875) !important;
  border-color: rgba(255, 77, 79, 0.45) !important;
  background: var(--ui-bg, rgba(40, 10, 10, 0.35)) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input-affix-wrapper,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input-textarea textarea {
  background: none !important;
  color: var(--ui-text, #e6edf3) !important;
  border-color:transparent !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input::placeholder,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input-textarea textarea::placeholder {
  color: var(--ui-muted, #8e97a5) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input:hover:not(.ant-input-borderless),
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input-affix-wrapper:hover:not(.ant-input-affix-wrapper-borderless),
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input-textarea:hover textarea {
  border-color: var(--ui-ring, rgba(74, 231, 253, 0.45)) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input:focus:not(.ant-input-borderless),
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input:focus-visible:not(.ant-input-borderless),
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input-affix-wrapper:focus:not(.ant-input-affix-wrapper-borderless),
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input-affix-wrapper:focus-visible:not(.ant-input-affix-wrapper-borderless),
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input-affix-wrapper-focused:not(.ant-input-affix-wrapper-borderless),
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input-textarea-focused textarea {
  border-color: var(--ui-ring, rgba(0, 171, 216, 0.65)) !important;
  box-shadow: var(--ui-no-shadow, 0 0 0 2px rgba(14, 89, 250, 0.2)) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input-borderless:hover,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input-affix-wrapper-borderless:hover {
  border-color: transparent !important;
  box-shadow: none !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input-borderless:focus,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input-borderless:focus-visible,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input-affix-wrapper-borderless:focus,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input-affix-wrapper-borderless:focus-visible,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input-affix-wrapper-borderless.ant-input-affix-wrapper-focused {
  border-color: transparent !important;
  box-shadow: none !important;
  outline: none !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input-textarea-show-count::after,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-input-data-count {
  color: var(--ui-muted, #8e97a5) !important;
}
 .ant-dropdown-menu{
  border-radius: 8px !important;
}
 :where(html:not([data-canvas-free-theme])) .ant-dropdown-menu{
  background: var(--ui-surface, rgba(17, 24, 39, 0.98)) !important;
  border: 1px solid var(--ui-hair, rgba(74, 231, 253, 0.22)) !important;
  box-shadow: var(--ui-shadow, 0 10px 28px rgba(0, 0, 0, 0.45)) !important;
}
 .ant-dropdown-menu-item {
  line-height: 36px;
  height: 36px;
}
 :where(html:not([data-canvas-free-theme])) .ant-dropdown-menu-item {
  color: var(--ui-text, rgba(225, 239, 255, 0.9)) !important;
}
 :where(html:not([data-canvas-free-theme])) .ant-dropdown-menu-item:hover,
:where(html:not([data-canvas-free-theme])) .ant-dropdown-menu-item-active,
:where(html:not([data-canvas-free-theme])) .ant-dropdown-menu-item-selected {
  background: var(--ui-soft-hover, rgba(74, 231, 253, 0.12)) !important;
  color: var(--ui-brand, #4ae7fd) !important;
}
:where(html:not([data-canvas-free-theme])) .studio-canvas-menu-overlay .ant-dropdown-menu-item:hover,
:where(html:not([data-canvas-free-theme])) .studio-canvas-menu-overlay .ant-dropdown-menu-item-active,
:where(html:not([data-canvas-free-theme])) .studio-canvas-menu-overlay .ant-dropdown-menu-item-selected:hover,
:where(html:not([data-canvas-free-theme])) .studio-canvas-menu-overlay .ant-dropdown-menu-submenu-title:hover,
:where(html:not([data-canvas-free-theme])) .studio-canvas-menu-overlay .ant-dropdown-menu-submenu-title-active,
:where(html:not([data-canvas-free-theme])) .studio-toolbar-more-menu--canvas > .ant-dropdown-menu-item:hover,
:where(html:not([data-canvas-free-theme])) .studio-toolbar-more-menu--canvas > .ant-dropdown-menu-item-active,
:where(html:not([data-canvas-free-theme])) .studio-toolbar-more-menu--canvas > .ant-dropdown-menu-submenu > .ant-dropdown-menu-submenu-title:hover,
:where(html:not([data-canvas-free-theme])) .studio-toolbar-more-menu--canvas > .ant-dropdown-menu-submenu > .ant-dropdown-menu-submenu-title-active,
:where(html:not([data-canvas-free-theme])) .studio-add-menu--canvas .ant-dropdown-menu-item:hover,
:where(html:not([data-canvas-free-theme])) .studio-add-menu--canvas .ant-dropdown-menu-item-active {
  color: var(--ui-text, #edf1f6) !important;
  background: var(--ui-soft-hover, rgba(255, 255, 255, 0.05)) !important;
}
:where(html:not([data-canvas-free-theme])) .studio-canvas-menu-overlay .ant-dropdown-menu-item-selected,
:where(html:not([data-canvas-free-theme])) .studio-toolbar-more-menu--canvas .ant-dropdown-menu-item-selected {
  color: var(--ui-text, #d7dde6) !important;
  background: transparent !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-select:not(.ant-select-disabled):hover .ant-select-selector {
  border-color: var(--ui-ring, rgba(74, 231, 253, 0.45)) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-select-focused:not(.ant-select-disabled).ant-select:not(.ant-select-customize-input) .ant-select-selector {
  border-color: var(--ui-ring, rgba(0, 171, 216, 0.65)) !important;
  box-shadow: var(--ui-no-shadow, 0 0 0 2px rgba(14, 89, 250, 0.2)) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-select .ant-select-selector {
  color: var(--ui-text, #e6edf3) !important;
  border-color: var(--ui-hair, rgba(74, 231, 253, 0.16)) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-wrap.project-gen-config-modal-wrap .pgc-select--param.ant-select {
  --ant-select-selector-bg: var(--ui-bg, #121212);
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-wrap.project-gen-config-modal-wrap .pgc-select--param.ant-select .ant-select-selector {
  background: var(--ui-raised, #1e2028) !important;
  background-color: var(--ui-raised, #1e2028) !important;
  border-color: var(--ui-hair, #30363d) !important;
  color: var(--ui-muted, #c0c4cc) !important;
  box-shadow: none !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-wrap.project-gen-config-modal-wrap .pgc-select--param.ant-select:not(.ant-select-disabled):hover .ant-select-selector,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-wrap.project-gen-config-modal-wrap .pgc-select--param.ant-select-focused:not(.ant-select-disabled).ant-select:not(.ant-select-customize-input) .ant-select-selector,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-wrap.project-gen-config-modal-wrap .pgc-select--param.ant-select-open .ant-select-selector {
  background: var(--ui-raised, #1e2028) !important;
  background-color: var(--ui-raised, #1e2028) !important;
  border-color: var(--ui-ring, #4a5560) !important;
  box-shadow: none !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-wrap.project-gen-config-modal-wrap .pgc-select--param .ant-select-selection-item,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-wrap.project-gen-config-modal-wrap .pgc-select--param .ant-select-arrow {
  color: var(--ui-muted, #c0c4cc) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-wrap.batch-generate-storyboard-wrap .bgsm-select.ant-select {
  --ant-select-selector-bg: var(--ui-bg, #0a0d12);
  --ant-color-border: var(--ui-hair, rgba(78, 94, 122, 0.42));
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-wrap.batch-generate-storyboard-wrap .bgsm-select.ant-select .ant-select-selector {
  background: var(--ui-bg, #0a0d12) !important;
  background-color: var(--ui-bg, #0a0d12) !important;
  border-color: var(--ui-hair, rgba(78, 94, 122, 0.42)) !important;
  box-shadow: none !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-wrap.batch-generate-storyboard-wrap .bgsm-select.ant-select:not(.ant-select-disabled):hover .ant-select-selector,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-wrap.batch-generate-storyboard-wrap .bgsm-select.ant-select-focused:not(.ant-select-disabled).ant-select:not(.ant-select-customize-input) .ant-select-selector,
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-wrap.batch-generate-storyboard-wrap .bgsm-select.ant-select-open .ant-select-selector {
  background: var(--ui-bg, #0a0d12) !important;
  background-color: var(--ui-bg, #0a0d12) !important;
  border-color: var(--ui-ring, rgba(120, 140, 170, 0.45)) !important;
  box-shadow: none !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-modal-wrap.batch-generate-storyboard-wrap .bgsm-field--video-model .model-select-dropdown .selected-model {
  background: var(--ui-bg, #0a0d12) !important;
  border: 1px solid var(--ui-ring, rgba(78, 94, 122, 0.42)) !important;
  box-shadow: none !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-select-dropdown {
  background: var(--create-surface-panel, var(--ui-hover, rgba(38, 50, 72, 0.98))) !important;
  border: 1px solid var(--ui-hair, rgba(74, 231, 253, 0.1)) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-select-item {
  color: var(--ui-text, #e6edf3) !important;
}
html.app-shell-create .ant-select-item-option-selected:not(.ant-select-item-option-disabled) {
  font-weight: 600;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-select-item-option-selected:not(.ant-select-item-option-disabled) {
  background: var(--ui-soft, rgba(14, 89, 250, 0.22)) !important;
  color: var(--ui-brand, #4ae7fd) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-select-item-option-active:not(.ant-select-item-option-disabled) {
  background: var(--ui-soft, rgba(14, 89, 250, 0.12)) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-cascader-dropdown .ant-cascader-menu {
  background: var(--ui-surface, rgba(18, 22, 30, 0.98)) !important;
  border-color: var(--ui-hair, rgba(74, 231, 253, 0.12)) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-cascader-menu-item:hover {
  background: var(--ui-soft-hover, rgba(14, 89, 250, 0.12)) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-tabs-tab:hover {
  color: var(--ui-brand, #4ae7fd) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-tabs-tab.ant-tabs-tab-active .ant-tabs-tab-btn {
  color: var(--ui-brand, #4ae7fd) !important;
}
html:where(:not([data-canvas-free-theme])).app-shell-create .ant-tabs-ink-bar {
  background: var(--ui-surface, linear-gradient(270deg, #0e59fa 0%, #00abd8 100%)) !important;
}
`

registerGlobalStyle('styles/steps/ant-overrides/app-shell-styles', OwnStyles)
