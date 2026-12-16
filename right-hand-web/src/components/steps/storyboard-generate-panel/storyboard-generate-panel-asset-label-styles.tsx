import {createGlobalStyle} from '@/styles/antd-style'
import {registerGlobalStyle} from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.storyboard-generate-panel .asset-panel .asset-label {
  color: var(--ant-color-text-secondary) !important;
  font-weight: 600;
  text-align: center;
}
.storyboard-generate-panel .storyboard-top:not(.storyboard-top-expanded) .storyboard-left-col .asset-panel {
  flex: 1;
  overflow-y: auto;
  flex-shrink: 1;
}
.storyboard-generate-panel .storyboard-top-expanded .asset-panel {
  flex: 1;
  min-height: 0;
  overflow-y: hidden;
  overflow-x: hidden;
  flex-shrink: 1;
}
@media (min-height: 1080px) {
  .storyboard-generate-panel .storyboard-top:not(.storyboard-top-expanded) {
    grid-template-rows: var(--storyboard-top-collapsed-height, calc(290px * var(--create-editor-scale, 1)));
  }
  .storyboard-generate-panel .storyboard-top-expanded {
    grid-template-rows: var(--storyboard-top-expanded-height, calc(450px * var(--create-editor-scale, 1)));
  }
  .storyboard-generate-panel .storyboard-top:not(.storyboard-top-expanded) .storyboard-left-col .asset-panel {
    overflow-y: hidden;
  }
  .storyboard-generate-panel .storyboard-top-expanded .asset-panel {
    overflow-y: hidden;
  }
  .storyboard-generate-panel .setting-panel:not(.expanded) .setting-body,
  .storyboard-generate-panel .setting-panel.expanded .setting-body {
    overflow-y: hidden;
  }
}
@media (max-height: 900px) {
  .storyboard-generate-panel .storyboard-top-expanded .asset-panel {
    overflow-y: auto;
  }
}
.storyboard-generate-panel .asset-card {
  height: var(--storyboard-card-height, calc(50px * var(--create-editor-scale, 1)));
  border-radius: var(--ant-border-radius);
  border: calc(1px * var(--create-editor-scale, 1)) dashed var(--ant-color-border);
  background: var(--ant-color-bg-layout);
  color: var(--ant-color-text);
  width: 40%;
  cursor: pointer;
  transition: all 0.15s ease;
}
.storyboard-generate-panel .asset-card span {
  color: var(--ant-color-text-secondary) !important;
  font-size: calc(12px * var(--create-editor-scale, 1));
}
.storyboard-generate-panel .asset-card:hover {
  border-color: color-mix(in srgb, var(--ant-color-primary) 20%, transparent);
  background: color-mix(in srgb, var(--ant-color-primary) 5%, transparent);
  color: var(--ant-color-primary-hover);
}
.storyboard-generate-panel .asset-card.small {
  height: var(--storyboard-card-small-height, calc(44px * var(--create-editor-scale, 1)));
}
.storyboard-generate-panel .asset-icon {
  font-size: calc(1rem * var(--create-editor-scale, 1));
  font-weight: 700;
  line-height: calc(14px * var(--create-editor-scale, 1));
}
.storyboard-generate-panel .asset-row-other .asset-grid-other-top {
  display: flex;
  flex-wrap: wrap;
  gap: calc(0.35rem * var(--create-editor-scale, 1));
}
.storyboard-generate-panel .asset-thumb-item--removable {
  position: relative;
}
.storyboard-generate-panel .asset-thumb-remove {
  position: absolute;
  top: calc(2px * var(--create-editor-scale, 1));
  right: calc(2px * var(--create-editor-scale, 1));
  width: calc(18px * var(--create-editor-scale, 1));
  height: calc(18px * var(--create-editor-scale, 1));
  padding: 0;
  line-height: calc(16px * var(--create-editor-scale, 1));
  font-size: calc(14px * var(--create-editor-scale, 1));
  border: none;
  border-radius: calc(4px * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-layout);
  color: var(--ant-color-text);
  cursor: pointer;
  z-index: 2;
}
.storyboard-generate-panel .asset-thumb-remove:hover {
  background: color-mix(in srgb, var(--ant-color-error) 90%, transparent);
}
.storyboard-generate-panel .asset-horizontal-wrap {
  display: flex;
  align-items: center;
  gap: var(--storyboard-block-gap, calc(6px * var(--create-editor-scale, 1)));
  min-width: 0;
}
.storyboard-generate-panel .asset-arrow {
  flex-shrink: 0;
  width: calc(28px * var(--create-editor-scale, 1));
  height: var(--storyboard-card-height, calc(36px * var(--create-editor-scale, 1)));
  display: flex;
  align-items: center;
  justify-content: center;
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  border-radius: calc(4px * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-container);
  cursor: pointer;
  color: var(--ant-color-text-secondary);
}
.storyboard-generate-panel .asset-arrow:hover {
  border-color: var(--ant-color-border);
  color: var(--ant-color-text-secondary);
}
.storyboard-generate-panel .asset-horizontal {
  display: flex;
  align-items: center;
  gap: var(--storyboard-block-gap, calc(6px * var(--create-editor-scale, 1)));
  overflow-x: auto;
  overflow-y: hidden;
  padding: calc(4px * var(--create-editor-scale, 1)) 0;
  min-width: 0;
  flex: 1;
  scrollbar-width: none;
  -ms-overflow-style: none;
}
.storyboard-generate-panel .asset-horizontal::-webkit-scrollbar {
  display: none;
}
.storyboard-generate-panel .asset-thumb-item {
  flex-shrink: 0;
  width: calc(72px * var(--create-editor-scale, 1));
  height: var(--storyboard-thumb-height, calc(52px * var(--create-editor-scale, 1)));
  cursor: pointer;
  border-radius: var(--ant-border-radius);
  overflow: hidden;
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  transition: border-color 0.2s;
  display: flex;
  flex-direction: column;
}
.storyboard-generate-panel .asset-thumb-item:hover {
  border-color: var(--ant-color-border);
}
.storyboard-generate-panel .asset-thumb-item .shimmer-image {
  width: 100%;
  flex-shrink: 0;
}
.storyboard-generate-panel .asset-thumb-img {
  width: 100%;
  height: var(--storyboard-thumb-img-height, calc(36px * var(--create-editor-scale, 1)));
  min-height: var(--storyboard-thumb-img-height, calc(36px * var(--create-editor-scale, 1)));
  object-fit: cover;
  display: block;
}
.storyboard-generate-panel .asset-thumb-name {
  display: block;
  padding: calc(2px * var(--create-editor-scale, 1)) calc(4px * var(--create-editor-scale, 1));
  font-size: calc(0.65rem * var(--create-editor-scale, 1));
  line-height: 1.2;
  color: var(--ant-color-text-secondary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  flex: 1;
  min-height: 0;
}
.storyboard-generate-panel .asset-card-inline {
  flex-shrink: 0;
  width: calc(72px * var(--create-editor-scale, 1));
  height: var(--storyboard-thumb-height, calc(52px * var(--create-editor-scale, 1)));
  margin: 0;
}
.storyboard-generate-panel .asset-other-content {
  display: flex;
  flex-direction: column;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  min-width: 0;
}
.storyboard-generate-panel .asset-card-import-other {
  width: 30%;
  max-width: calc(140px * var(--create-editor-scale, 1));
}
`

registerGlobalStyle(
    'components/steps/storyboard-generate-panel/storyboard-generate-panel-asset-label-styles',
    OwnStyles
)
