import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
@media (max-width: 1600px) and (max-height: 900px) {
  html.app-shell-create {
    --cf-c-modal-edge: 12px;
    --cf-c-modal-w: calc(100vw - 24px);
    --cf-c-modal-w-xl: min(1100px, calc(100vw - 24px));
    --cf-c-modal-w-lg: min(1000px, calc(100vw - 24px));
    --cf-c-modal-w-md: min(860px, calc(100vw - 24px));
    --cf-c-modal-w-sm: min(520px, calc(100vw - 24px));
    --cf-c-modal-w-xs: min(472px, calc(100vw - 24px));
    --cf-c-modal-shell-h: min(620px, calc(100dvh - 24px));
    --cf-c-modal-header-h: 48px;
    --cf-c-modal-title-fs: var(--hn-c-fs-lg, 15px);
    --cf-c-modal-body-fs: var(--hn-c-fs-base, 13px);
    --cf-c-modal-btn-h: var(--hn-c-btn-h, 30px);
    --cf-c-modal-btn-fs: var(--hn-c-btn-fs, 13px);
    --cf-c-modal-pad: var(--hn-c-gap-md, 12px);
    --cf-c-modal-pad-lg: var(--hn-c-gap-lg, 16px);
    --cf-c-modal-gap: var(--hn-c-gap, 10px);
    --cf-c-picker-edge: calc(var(--cf-c-modal-edge) * 2);
    --cf-c-picker-viewport-h: calc(100dvh - var(--cf-c-picker-edge));
    --cf-c-scene-picker-chrome: 176px;
    --cf-c-asset-picker-chrome: 168px;
    --cf-c-scene-picker-list-h: calc(var(--cf-c-picker-viewport-h) - var(--cf-c-scene-picker-chrome));
    --cf-c-asset-picker-list-h: calc(var(--cf-c-picker-viewport-h) - var(--cf-c-asset-picker-chrome));
  }
  html.app-shell-create .ant-modal-wrap.create-flow-modal.edit-scene-image-modal,
  html.app-shell-create .ant-modal-wrap.create-flow-modal.touch-edit-modal-wrap {
    align-items: stretch !important;
    justify-content: stretch !important;
  }
  html.app-shell-create .ant-modal-wrap.create-flow-modal.edit-scene-image-modal .ant-modal,
  html.app-shell-create .ant-modal-wrap.create-flow-modal.touch-edit-modal-wrap .ant-modal {
    width: 100% !important;
    max-width: none !important;
    height: 100dvh !important;
    max-height: 100dvh !important;
    margin: 0 !important;
    top: 0 !important;
    padding: 0 !important;
  }
  html.app-shell-create .ant-modal-wrap.create-flow-modal.edit-scene-image-modal .ant-modal-content,
  html.app-shell-create .ant-modal-wrap.create-flow-modal.touch-edit-modal-wrap .ant-modal-content {
    height: 100dvh !important;
    max-height: 100dvh !important;
    border-radius: 0 !important;
  }
  html.app-shell-create .ant-modal-wrap.create-flow-modal.edit-scene-image-modal .edit-scene-image-container {
    height: calc(100dvh - 8px) !important;
    max-height: 100dvh !important;
  }
  html.app-shell-create .ant-modal-wrap.create-flow-modal.touch-edit-modal-wrap .touch-edit {
    height: calc(100dvh - 24px) !important;
    max-height: calc(100dvh - 16px) !important;
  }
  html.app-shell-create
    .ant-modal-wrap.create-flow-modal:not(.edit-scene-image-modal):not(.touch-edit-modal-wrap):not(
      .home-confirm-wrap
    ):not(.app-confirm-wrap):not(.recharge-confirm-wrap):not(.recharge-modal-wrap)
    .ant-modal {
    top: var(--cf-c-modal-edge) !important;
    padding-bottom: var(--cf-c-modal-edge);
    max-height: calc(100dvh - var(--cf-c-modal-edge) * 2) !important;
  }
  html.app-shell-create
    .ant-modal-wrap.create-flow-modal:not(.edit-scene-image-modal):not(.touch-edit-modal-wrap):not(
      .music-picker-wrap
    ):not(.voice-timbre-picker-wrap):not(.speaker-role-picker-wrap):not(.extract-agent-modal-wrap):not(
      .preview-export-success-modal-wrap
    ):not(.publish-case-plaza-modal-wrap):not(.home-confirm-wrap):not(.app-confirm-wrap):not(
      .recharge-confirm-wrap
    ):not(.recharge-modal-wrap):not(.style-analysis-modal-wrap)
    .ant-modal {
    width: var(--cf-c-modal-w-xl) !important;
    max-width: var(--cf-c-modal-w-xl) !important;
  }
  html.app-shell-create
    .ant-modal-wrap.create-flow-modal.extract-agent-modal-wrap:not(.extract-agent-modal-wrap--all)
    .ant-modal {
    width: min(420px, calc(100vw - 24px)) !important;
    max-width: min(420px, calc(100vw - 24px)) !important;
  }
  html.app-shell-create .ant-modal-wrap.create-flow-modal.extract-agent-modal-wrap--all .ant-modal {
    width: var(--cf-c-modal-w-md) !important;
    max-width: var(--cf-c-modal-w-md) !important;
  }
  html.app-shell-create .ant-modal-wrap.create-flow-modal.preview-export-success-modal-wrap .ant-modal {
    width: min(420Px, calc(100vw - 32Px)) !important;
    max-width: min(420Px, calc(100vw - 32Px)) !important;
  }
  html.app-shell-create .ant-modal-wrap.create-flow-modal.publish-case-plaza-modal-wrap .ant-modal {
    width: min(680Px, calc(100vw - 32Px)) !important;
    max-width: min(680Px, calc(100vw - 32Px)) !important;
  }
  html.app-shell-create .publish-case-plaza-modal-wrap .ant-modal-footer {
    display: flex !important;
    flex-direction: row !important;
    flex-wrap: nowrap !important;
    justify-content: flex-end !important;
    gap: 8px !important;
  }
  html.app-shell-create .publish-case-plaza-modal-wrap .ant-modal-footer .ant-btn {
    display: inline-flex !important;
    width: auto !important;
    flex: 0 0 auto !important;
  }
  html.app-shell-create .batch-generate-asset-wrap .bgam-card-media,
  html.app-shell-create .batch-generate-storyboard-wrap .bgsm-card-media {
    height: clamp(132px, 18dvh, 180px) !important;
  }
  html.app-shell-create .ant-modal-wrap.create-flow-modal.music-picker-wrap .ant-modal,
  html.app-shell-create .ant-modal-wrap.create-flow-modal.voice-timbre-picker-wrap .ant-modal {
    width: var(--cf-c-modal-w-md) !important;
    max-width: var(--cf-c-modal-w-md) !important;
  }
  html.app-shell-create .ant-modal-wrap.create-flow-modal.speaker-role-picker-wrap .ant-modal {
    width: var(--cf-c-modal-w-xs) !important;
    max-width: var(--cf-c-modal-w-xs) !important;
  }
  html.app-shell-create
    .ant-modal-wrap.create-flow-modal:not(.edit-scene-image-modal):not(.touch-edit-modal-wrap):not(
      .home-confirm-wrap
    ):not(.app-confirm-wrap):not(.recharge-confirm-wrap):not(.recharge-modal-wrap):not(
      .preview-export-success-modal-wrap
    ):not(.publish-case-plaza-modal-wrap)
    .ant-modal-content {
    max-height: calc(100dvh - var(--cf-c-modal-edge) * 2);
    display: flex;
    flex-direction: column;
    overflow: hidden;
  }
  html.app-shell-create
    .ant-modal-wrap.create-flow-modal:not(.edit-scene-image-modal):not(.touch-edit-modal-wrap):not(
      .home-confirm-wrap
    ):not(.app-confirm-wrap):not(.recharge-confirm-wrap):not(.recharge-modal-wrap):not(
      .preview-export-success-modal-wrap
    ):not(.publish-case-plaza-modal-wrap)
    .ant-modal-body {
    flex: 1 1 auto;
    min-height: 0;
    overflow: hidden !important;
    display: flex !important;
    flex-direction: column !important;
    font-size: var(--cf-c-modal-body-fs);
  }
  html.app-shell-create .create-flow-modal .ant-modal-header {
    padding: var(--cf-c-modal-pad) var(--cf-c-modal-pad-lg) !important;
    min-height: var(--cf-c-modal-header-h);
    flex-shrink: 0;
  }
  html.app-shell-create .create-flow-modal .ant-modal-title {
    font-size: var(--cf-c-modal-title-fs) !important;
    line-height: 1.35 !important;
  }
  html.app-shell-create .create-flow-modal .ant-modal-footer {
    padding: var(--cf-c-modal-pad) var(--cf-c-modal-pad-lg) !important;
    flex-shrink: 0;
  }
  html.app-shell-create .ant-modal.import-script-modal .modal-header,
  html.app-shell-create .ant-modal.import-script-modal .modal-footer,
  html.app-shell-create .import-script-modal-wrap .modal-header,
  html.app-shell-create .import-script-modal-wrap .modal-footer,
  html.app-shell-create .ant-modal.select-scene-image-modal .modal-header,
  html.app-shell-create .ant-modal.select-scene-image-modal .modal-footer,
  html.app-shell-create .select-scene-image-modal-wrap .modal-header,
  html.app-shell-create .select-scene-image-modal-wrap .modal-footer,
  html.app-shell-create .scene-setting-modal-wrap .setting-modal-header,
  html.app-shell-create .storyboard-script-modal-wrap .setting-modal-header,
  html.app-shell-create .scene-setting-modal .modal-footer,
  html.app-shell-create .storyboard-script-modal .modal-footer,
  html.app-shell-create .import-scene-image-modal-wrap .import-scene-header,
  html.app-shell-create .import-scene-image-modal-wrap .import-tab-bar,
  html.app-shell-create .import-scene-image-modal-wrap .import-footer,
  html.app-shell-create .multi-angle-modal .ant-modal-header,
  html.app-shell-create .select-asset-image-modal-wrap .saim-header,
  html.app-shell-create .select-asset-image-modal-wrap .saim-footer,
  html.app-shell-create .storyboard-param-settings-modal-wrap .spsm-header,
  html.app-shell-create .storyboard-param-settings-modal-wrap .spsm-footer,
  html.app-shell-create .batch-regenerate-dubbing-wrap .brdm-header,
  html.app-shell-create .batch-regenerate-dubbing-wrap .brdm-toolbar,
  html.app-shell-create .batch-regenerate-dubbing-wrap .brdm-footer,
  html.app-shell-create .multi-angle-modal-wrap .ma-header,
  html.app-shell-create .multi-angle-modal-wrap .footer-actions,
  html.app-shell-create .batch-generate-storyboard-wrap .bgsm-header,
  html.app-shell-create .batch-generate-storyboard-wrap .bgsm-toolbar,
  html.app-shell-create .batch-generate-storyboard-wrap .bgsm-footer,
  html.app-shell-create .create-first-step-wrap .modal-title,
  html.app-shell-create .create-first-step-wrap .modal-actions,
  html.app-shell-create .batch-generate-asset-wrap .bgam-toolbar,
  html.app-shell-create .batch-generate-asset-wrap .bgam-header,
  html.app-shell-create .batch-generate-asset-wrap .bgam-footer,
  html.app-shell-create .create-flow-modal .asset-form-modal__footer {
    flex-shrink: 0;
  }
}
`

registerGlobalStyle('styles/create-flow/compact-viewport/compact-1600x900-01-styles', OwnStyles)
