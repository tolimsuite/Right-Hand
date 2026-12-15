import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'
import './batch-generate-storyboard-modal-base-styles'
import './batch-generate-storyboard-modal-bgsm-card-name-styles'

const OwnStyles = createGlobalStyle`
.batch-generate-storyboard-wrap .bgsm-footer {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: end;
}
.batch-generate-storyboard-wrap .bgsm-footer-left--video {
  flex-wrap: wrap;
  gap: 12px 10px;
}
.batch-generate-storyboard-wrap .bgsm-field--video-param {
  width: 96px;
  flex: 0 0 96px;
}
.batch-generate-storyboard-wrap .bgsm-video-ratio {
  width: 84px;
  flex: 0 0 84px;
}
.batch-generate-storyboard-wrap .bgsm-field--video-audio {
  width: 120px;
  flex: 0 0 120px;
}
.batch-generate-storyboard-wrap .bgsm-readonly {
  height: 40px;
  box-sizing: border-box;
  padding: 0 11px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  background: var(--ant-color-bg-layout);
  color: var(--ant-color-text);
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  font-size: 14px;
  white-space: nowrap;
}
.batch-generate-storyboard-wrap .bgsm-fee-value {
  display: flex;
  align-items: center;
  height: 40px;
  max-width: 160px;
  min-width: 0;
}
.batch-generate-storyboard-wrap .bgsm-fee-value .billing-quote-hint {
  width: 100%;
  overflow: hidden;
}
.batch-generate-storyboard-wrap .bgsm-fee-value .billing-quote-hint > span:not(.billing-quote-hint__dot) {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
}
.batch-generate-storyboard-wrap .bgsm-fee-value .billing-quote-hint__sku {
  display: none;
}
.batch-generate-storyboard-wrap .bgsm-ratio-info {
  margin-left: auto;
  padding: 2px;
  border: 0;
  background: transparent;
  color: var(--ant-color-error);
  cursor: pointer;
  display: inline-flex;
}
.batch-generate-storyboard-wrap .bgsm-readonly:focus-visible,
.batch-generate-storyboard-wrap .bgsm-fee-value:focus-visible,
.batch-generate-storyboard-wrap .bgsm-ratio-info:focus-visible {
  outline: 2px solid var(--ant-color-primary-border);
  outline-offset: 2px;
}
.batch-generate-storyboard-wrap .bgsm-field--video-model .selected-model {
  gap: 8px;
}
.batch-generate-storyboard-wrap .bgsm-field--video-model .model-name-row {
  width: 100%;
}
.batch-generate-storyboard-wrap .bgsm-field--video-model .expand-icon {
  margin-left: 0;
}
@media (max-width: 800px) {
  .batch-generate-storyboard-wrap .bgsm-footer {
    grid-template-columns: minmax(0, 1fr);
  }
  .batch-generate-storyboard-wrap .bgsm-actions {
    justify-self: end;
  }
}
`

registerGlobalStyle('components/steps/batch-generate-storyboard-modal-styles', OwnStyles)
