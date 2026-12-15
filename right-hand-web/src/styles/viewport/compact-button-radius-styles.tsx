import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
@media (max-width: 1600px) and (max-height: 900px) {
  :is(html.layout-home-new, html.app-shell-create) {
    --compact-btn-radius-from-10: 6px;
  }
  html.app-shell-create .create-first-step-wrap .btn,
  html.app-shell-create .generate-btn,
  html.app-shell-create .skeleton-primary-btn,
  html.app-shell-create :is(
      .story-gen-figma__btn-cancel,
      .story-gen-figma__btn-ok,
      .extract-btn-cancel,
      .extract-btn-ok,
      .picker-btn-cancel,
      .picker-btn-ok,
      .import-btn-cancel,
      .import-btn-ok,
      .saim-btn-tool,
      .saim-btn-cancel,
      .saim-btn-ok,
      .bgam-btn-cancel,
      .bgam-btn-ok,
      .bgsm-btn-cancel,
      .bgsm-btn-ok,
      .spsm-btn-cancel,
      .spsm-btn-ok,
      .speaker-picker-btn-cancel,
      .speaker-picker-btn-ok,
      .pgc-btn-cancel,
      .pgc-btn-ok,
      .publish-case-plaza__btn-cancel,
      .publish-case-plaza__btn-ok
    ),
  html.app-shell-create .import-script-modal .footer-right .ant-btn,
  html.app-shell-create .select-scene-image-modal .footer-left .ant-btn,
  html.app-shell-create .select-scene-image-modal .footer-right .ant-btn,
  html.app-shell-create .prompt-script-file-header--panel .generate-prompt-btn,
  html.app-shell-create .prompt-script-file-header--scene-modal .prompt-row-actions .ant-btn,
  html.app-shell-create .asset-generate-card__action.ant-btn,
  html.app-shell-create .create-step-scp .scp-asset-empty .scp-actions .ant-btn.btn-primary,
  html.app-shell-create .enhance-mode-item,
  html.app-shell-create .sb-generate-prompt,
  html.app-shell-create .sb-select-btn,
  html.app-shell-create .sb-expand,
  html.app-shell-create .sb-pill,
  html.app-shell-create .model-select-dropdown .selected-model,
  html.app-shell-create .footer-model-select .model-select-dropdown .selected-model {
    border-radius: var(--compact-btn-radius-from-10) !important;
  }
}
`

registerGlobalStyle('styles/viewport/compact-button-radius-styles', OwnStyles)
