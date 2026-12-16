import {createGlobalStyle} from '@/styles/antd-style'
import {registerGlobalStyle} from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.storyboard-generate-panel {
  display: flex;
  flex-direction: column;
  gap: var(--storyboard-block-gap, calc(4px * var(--create-editor-scale, 1)));
  overflow: hidden;
  height: 100%;
  min-height: 0;
}
.storyboard-generate-panel .asset-panel .asset-reference-placeholder {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: calc(0.35rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
  padding: calc(10px * var(--create-editor-scale, 1));
}
.storyboard-generate-panel .asset-panel .asset-reference-placeholder span {
  color: var(--ant-color-text-secondary) !important;
}
.storyboard-generate-panel .storyboard-generate-panel.is-compact-height {
  overflow-y: scroll !important;
  overflow-x: hidden;
  padding-right: calc(3px * var(--create-editor-scale, 1));
  max-height: 100%;
  min-height: 0;
}
.storyboard-generate-panel .storyboard-generate-panel.is-compact-height::-webkit-scrollbar {
  width: calc(6px * var(--create-editor-scale, 1));
}
.storyboard-generate-panel .storyboard-generate-panel.is-compact-height::-webkit-scrollbar-thumb {
  background: var(--ant-color-fill-tertiary);
  border-radius: calc(4px * var(--create-editor-scale, 1));
}
.storyboard-generate-panel .asset-reference-single {
  grid-column: 1 / -1;
  min-height: calc(120px * var(--create-editor-scale, 1));
}
.storyboard-generate-panel .storyboard-top {
  display: grid;
  grid-template-columns: calc(174px * var(--create-editor-scale, 1)) minmax(0, 1fr);
  width: 100%;
  gap: var(--storyboard-row-gap, calc(12px * var(--create-editor-scale, 1)));
  min-height: 0;
  flex: 0 0 auto;
  align-items: stretch;
}
.storyboard-generate-panel .storyboard-top:not(.storyboard-top-expanded) {
  grid-template-rows: var(--storyboard-top-collapsed-height, calc(290px * var(--create-editor-scale, 1)));
}
.storyboard-generate-panel .storyboard-top-expanded {
  grid-template-columns: calc(174px * var(--create-editor-scale, 1)) minmax(0, 1fr);
  grid-template-rows: var(--storyboard-top-expanded-height, calc(450px * var(--create-editor-scale, 1)));
}
.storyboard-generate-panel .storyboard-left-col {
  display: flex;
  flex-direction: column;
  gap: var(--storyboard-row-gap, calc(12px * var(--create-editor-scale, 1)));
  min-height: 0;
  min-width: 0;
  overflow: hidden;
  align-self: stretch;
}
.storyboard-generate-panel .storyboard-top:not(.storyboard-top-expanded) .storyboard-left-col {
  max-height: var(--storyboard-top-collapsed-height, calc(290px * var(--create-editor-scale, 1)));
}
.storyboard-generate-panel .storyboard-top-expanded .storyboard-left-col {
  height: 100%;
  max-height: 100%;
}
.storyboard-generate-panel .asset-dot {
  display: inline-block;
  width: calc(6px * var(--create-editor-scale, 1));
  height: calc(6px * var(--create-editor-scale, 1));
  border-radius: 50%;
  background: var(--ant-color-primary);
  margin-right: calc(0.35rem * var(--create-editor-scale, 1));
  vertical-align: middle;
}
.storyboard-generate-panel .asset-panel .asset-row-switch .asset-label {
  display: flex;
  align-items: center;
  margin-bottom: 0;
  color: var(--ant-color-text-secondary) !important;
}
.storyboard-generate-panel .asset-row-switch .ant-switch {
  flex-shrink: 0;
  background: var(--ant-color-fill-tertiary) !important;
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
}
.storyboard-generate-panel .asset-row-switch .ant-switch.ant-switch-checked {
  background: var(--ant-color-bg-container) !important;
  border-color: var(--ant-color-primary-border);
}
.storyboard-generate-panel .asset-row-switch .ant-switch .ant-switch-handle::before {
  background: var(--ant-color-fill-tertiary) !important;
}
.storyboard-generate-panel .asset-reference-item {
  aspect-ratio: 1;
  max-width: calc(100px * var(--create-editor-scale, 1));
  min-height: calc(50px * var(--create-editor-scale, 1));
  border-radius: var(--ant-border-radius);
  overflow: hidden;
  border: calc(1px * var(--create-editor-scale, 1)) dashed var(--ant-color-border);
  background: none;
  display: flex;
  align-items: center;
  justify-content: center;
  position: relative;
  cursor: pointer;
}
.storyboard-generate-panel .asset-reference-item:hover {
  border-color: var(--ant-color-border-secondary);
}
.storyboard-generate-panel .asset-reference-item .shimmer-image {
  width: 100%;
  height: 100%;
}
.storyboard-generate-panel .asset-reference-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.storyboard-generate-panel .asset-reference-remove {
  position: absolute;
  top: calc(0.25rem * var(--create-editor-scale, 1));
  right: calc(0.25rem * var(--create-editor-scale, 1));
  width: calc(1.25rem * var(--create-editor-scale, 1));
  height: calc(1.25rem * var(--create-editor-scale, 1));
  border-radius: 50%;
  background: var(--ant-color-bg-layout);
  color: var(--ant-color-text);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: calc(0.75rem * var(--create-editor-scale, 1));
  cursor: pointer;
}
.storyboard-generate-panel .asset-reference-remove:hover {
  background: var(--ant-color-bg-layout);
}
.storyboard-generate-panel .asset-plus {
  font-size: calc(1.5rem * var(--create-editor-scale, 1));
}
.storyboard-generate-panel .setting-input-with-actions {
  width: 100%;
}
.storyboard-generate-panel .input-action {
  margin-left: calc(0.35rem * var(--create-editor-scale, 1));
  cursor: pointer;
  color: var(--ant-color-text-secondary) !important;
}
.storyboard-generate-panel .asset-panel {
  display: flex;
  flex-direction: column;
  padding: var(--storyboard-panel-padding-y, calc(6px * var(--create-editor-scale, 1))) var(--storyboard-panel-padding-x, calc(8px * var(--create-editor-scale, 1)));
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  border-radius: var(--ant-border-radius-lg);
  flex-shrink: 0;
  min-height: 0;
  scrollbar-width: thin;
  scrollbar-color: var(--ant-color-fill) transparent;
}
.storyboard-generate-panel .asset-panel::-webkit-scrollbar {
  width: calc(4px * var(--create-editor-scale, 1));
}
.storyboard-generate-panel .asset-panel::-webkit-scrollbar-track {
  background: transparent;
}
.storyboard-generate-panel .asset-panel::-webkit-scrollbar-thumb {
  background: var(--ant-color-fill-tertiary);
  border-radius: calc(3px * var(--create-editor-scale, 1));
}
.storyboard-generate-panel .asset-panel::-webkit-scrollbar-thumb:hover {
  background: var(--ant-color-fill-tertiary);
}
.storyboard-generate-panel .asset-panel .asset-row {
  display: grid;
  grid-template-columns: calc(20px * var(--create-editor-scale, 1)) 1fr;
  gap: var(--storyboard-row-gap, calc(12px * var(--create-editor-scale, 1)));
  align-items: center;
}
.storyboard-generate-panel .asset-panel .asset-row-switch {
  grid-template-columns: calc(112px * var(--create-editor-scale, 1)) 1fr;
  align-items: center;
  margin-bottom: var(--storyboard-panel-padding-y, calc(8px * var(--create-editor-scale, 1)));
}
`

registerGlobalStyle(
    'components/steps/storyboard-generate-panel/storyboard-generate-panel-storyboard-generate-panel-styles',
    OwnStyles
)
