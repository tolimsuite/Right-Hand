import {createGlobalStyle} from '@/styles/antd-style'
import {registerGlobalStyle} from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
@media (max-width: 720px) {
  .story-gen-video-select-row {
    grid-template-columns: 1fr;
  }
}
.story-gen-figma__footer {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
  padding: 1rem 0 0;
  border-top: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
}
.story-gen-figma__footer-cost {
  font-size: 14px;
  color: var(--ant-color-text-secondary);
  line-height: 40px;
}
.story-gen-figma__footer-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}
.story-gen-figma__btn-cancel {
  min-width: 104px;
  border-radius: 10px !important;
  border: 1px solid var(--ant-color-border-secondary) !important;
  background: var(--ant-color-bg-layout) !important;
  color: var(--ant-color-text) !important;
  height: 40px;
}
.story-gen-figma__btn-cancel:hover {
  border-color: var(--ant-color-primary-border) !important;
  color: var(--ant-color-primary) !important;
}
.story-gen-figma__btn-ok {
  min-width: 104px;
  height: 40px;
  border-radius: 10px !important;
  border: none !important;
  font-weight: 600;
  background: var(--ant-color-bg-container) !important;
  color: var(--ant-color-text) !important;
  box-shadow: none !important;
}
.story-gen-figma__btn-ok:hover:not(:disabled) {
  background: var(--ant-color-bg-container) !important;
  color: var(--ant-color-text) !important;
}
`

registerGlobalStyle(
    'components/steps/storyboard-generate-modal/story-gen-figma-responsive-max-width-720-styles',
    OwnStyles
)
