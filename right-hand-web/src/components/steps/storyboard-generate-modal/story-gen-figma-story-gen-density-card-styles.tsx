import {createGlobalStyle} from '@/styles/antd-style'
import {registerGlobalStyle} from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.story-gen-density-card {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 6px;
  min-height: 82px;
  padding: 14px 16px;
  width: 100%;
  text-align: left;
  border: 2px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  background: var(--ant-color-bg-container);
  color: var(--ant-color-text);
  cursor: pointer;
  transition: border-color 0.2s ease, background 0.2s ease, box-shadow 0.2s ease;
}
.story-gen-density-card:hover:not(.story-gen-density-card--active) {
  border-color: var(--ant-color-primary-border);
  background: var(--ant-color-fill-tertiary);
}
.story-gen-density-card--active {
  border-color: var(--ant-color-primary-border);
  background: var(--ant-color-fill-tertiary);
  box-shadow: none;
}
.story-gen-density-card__title {
  font-size: 16px;
  font-weight: 600;
  color: var(--ant-color-text);
  line-height: 1.375;
}
.story-gen-density-card__desc {
  font-size: 14px;
  line-height: 1.45;
  color: var(--ant-color-text-secondary);
}
.story-gen-density-card--active .story-gen-density-card__desc {
  color: var(--ant-color-text-secondary);
}
.story-gen-vm-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}
.story-gen-vm-card {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 8px;
  min-height: 148px;
  padding: 12px 12px 14px;
  text-align: left;
  border: 3px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  background: var(--ant-color-bg-container);
  color: var(--ant-color-text);
  cursor: pointer;
  transition: border-color 0.2s ease, background 0.2s ease, box-shadow 0.2s ease;
}
.story-gen-vm-card:hover:not(.story-gen-vm-card--active) {
  border-color: var(--ant-color-primary-border);
  background: var(--ant-color-fill-tertiary);
}
.story-gen-vm-card--active {
  border-color: var(--ant-color-primary-border);
  background: var(--ant-color-fill-tertiary);
  box-shadow: none;
}
.story-gen-vm-card__top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
  min-height: 28px;
}
.story-gen-vm-card__tag {
  font-size: 11px;
  line-height: 1.2;
  font-weight: 600;
  color: var(--ant-color-primary);
  background: var(--ant-color-fill-tertiary);
  padding: 3px 8px;
  border-radius: 4px;
  border: 1px solid var(--ant-color-border-secondary);
}
.story-gen-vm-card__tag-spacer {
  flex-shrink: 0;
  width: 1px;
  height: 1px;
  opacity: 0;
}
.story-gen-vm-card__icon-wrap {
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 8px;
  overflow: hidden;
}
.story-gen-vm-card__icon-el {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
}
.story-gen-vm-card__name {
  font-size: 15px;
  font-weight: 700;
  color: var(--ant-color-text);
  line-height: 1.35;
}
.story-gen-vm-card__desc {
  font-size: 13px;
  line-height: 1.45;
  color: var(--ant-color-text-secondary);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.story-gen-vm-card__costs {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 8px;
  margin-top: auto;
  padding-top: 4px;
}
.story-gen-vm-card__cost {
  font-size: 11px;
  line-height: 1.3;
  color: var(--ant-color-text-secondary);
  padding: 3px 8px;
  border-radius: 4px;
  background: var(--ant-color-bg-layout);
  border: 1px solid var(--ant-color-border-secondary);
}
.story-gen-video-select-row {
  margin-top: 18px;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  align-items: end;
}
.story-gen-video-field--select {
  min-width: 0;
}
.story-gen-video-field--select .story-gen-video-field__label {
  font-size: 14px;
  font-weight: 500;
  color: var(--ant-color-text-secondary);
  margin-bottom: 8px;
  line-height: 1.4;
}
.story-gen-video-select {
  width: 100%;
}
.story-gen-figma .story-gen-video-select .ant-select-selector {
  background: var(--ant-color-bg-layout) !important;
  border: none !important;
  box-shadow: none !important;
  border-radius: 8px !important;
  color: var(--ant-color-text) !important;
  min-height: 40px !important;
  padding: 4px 11px !important;
  align-items: center !important;
}
.story-gen-figma .story-gen-video-select:hover .ant-select-selector,
.story-gen-figma .story-gen-video-select.ant-select-focused .ant-select-selector,
.story-gen-figma .story-gen-video-select.ant-select-open .ant-select-selector {
  background: var(--ant-color-bg-layout) !important;
  border: none !important;
  box-shadow: none !important;
}
.story-gen-figma .story-gen-video-select .ant-select-selection-item,
.story-gen-figma .story-gen-video-select .ant-select-selection-placeholder {
  color: var(--ant-color-text) !important;
  line-height: 30px !important;
}
.story-gen-figma .story-gen-video-select .ant-select-arrow {
  color: var(--ant-color-text-secondary);
}
@media (max-width: 960px) {
  .story-gen-vm-grid {
    grid-template-columns: 1fr;
  }
}
`

registerGlobalStyle(
    'components/steps/storyboard-generate-modal/story-gen-figma-story-gen-density-card-styles',
    OwnStyles
)
