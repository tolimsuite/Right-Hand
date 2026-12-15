import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.edit-storyboard-image-modal .storyboard-config-footer .generate-btn {
  margin: 0;
  flex: 1 1 auto;
  width: auto !important;
  min-width: calc(140px * var(--create-editor-scale, 1));
  height: calc(46px * var(--create-editor-scale, 1));
  border-radius: calc(8px * var(--create-editor-scale, 1)) !important;
  font-size: calc(16px * var(--create-editor-scale, 1));
  box-shadow: var(--ant-box-shadow);
  border: none !important;
  outline: none !important;
  display: flex;
  align-items: center;
  justify-content: center;
}
.edit-storyboard-image-modal .storyboard-config-footer .generate-btn:hover,
.edit-storyboard-image-modal .storyboard-config-footer .generate-btn:focus,
.edit-storyboard-image-modal .storyboard-config-footer .generate-btn:active {
  border: none !important;
  outline: none !important;
  filter: brightness(1.06);
  box-shadow: var(--ant-box-shadow) !important;
}
.edit-storyboard-image-modal .storyboard-config-body {
  flex: 1 1 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  padding: 0 calc(2px * var(--create-editor-scale, 1)) calc(2px * var(--create-editor-scale, 1));
  min-height: 0;
}
.edit-storyboard-image-modal .storyboard-config-body .storyboard-left {
  padding: 0;
  gap: 0;
  min-height: 0;
  flex: 1 1 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.edit-storyboard-image-modal .storyboard-config-body .storyboard-left .storyboard-generate-panel {
  flex: 1 1 0;
  min-height: 0;
}
.edit-storyboard-image-modal .storyboard-config-below-tabs .storyboard-generate-panel {
  height: auto !important;
  max-height: none !important;
  overflow: visible !important;
}
.edit-storyboard-image-modal .storyboard-config-below-tabs .storyboard-generate-panel.use-param-modal {
  height: 100% !important;
  flex: 1 1 0;
  min-height: 0;
  overflow: hidden !important;
}
.edit-storyboard-image-modal .storyboard-config-below-tabs .storyboard-generate-panel.is-compact-height {
  overflow-y: visible !important;
}
@media (max-height: 900px) {
  .edit-storyboard-image-modal .storyboard-stage-config {
    padding: calc(8px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1));
  }
  .edit-storyboard-image-modal .config-tabs--three {
    margin-bottom: calc(8px * var(--create-editor-scale, 1));
  }
  .edit-storyboard-image-modal .config-tabs--three .config-tab {
    height: calc(28px * var(--create-editor-scale, 1));
    font-size: calc(13px * var(--create-editor-scale, 1));
  }
}
.edit-storyboard-image-modal .tab-placeholder {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ant-color-text-secondary);
  font-size: calc(0.875rem * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .dialogue-tab {
  width: 100%;
  min-height: 0;
}
.edit-storyboard-image-modal .dialogue-tab .dialogue-draw-panel {
  height: 100%;
}
.edit-storyboard-image-modal .dialogue-upload-strip {
  width: 100%;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: calc(10px * var(--create-editor-scale, 1));
  min-height: calc(64px * var(--create-editor-scale, 1));
  padding: calc(10px * var(--create-editor-scale, 1));
  border-radius: calc(12px * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-layout);
}
.edit-storyboard-image-modal .dialogue-upload-thumb {
  position: relative;
  width: calc(48px * var(--create-editor-scale, 1));
  height: calc(48px * var(--create-editor-scale, 1));
  border-radius: 50%;
  overflow: hidden;
  border: calc(2px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-layout);
  flex-shrink: 0;
}
.edit-storyboard-image-modal .dialogue-upload-thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.edit-storyboard-image-modal .dialogue-upload-thumb__remove {
  position: absolute;
  top: calc(2px * var(--create-editor-scale, 1));
  right: calc(2px * var(--create-editor-scale, 1));
  width: calc(18px * var(--create-editor-scale, 1));
  height: calc(18px * var(--create-editor-scale, 1));
  border: 0;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--ant-color-error);
  color: var(--ant-color-text);
  cursor: pointer;
  font-size: calc(10px * var(--create-editor-scale, 1));
  line-height: 1;
  opacity: 0;
  transform: scale(0.9);
  transition: opacity 0.2s ease, transform 0.2s ease;
  z-index: 2;
}
.edit-storyboard-image-modal .dialogue-upload-thumb:hover .dialogue-upload-thumb__remove {
  opacity: 1;
  transform: scale(1);
}
.edit-storyboard-image-modal .dialogue-upload-thumb--adder {
  border: calc(1px * var(--create-editor-scale, 1)) dashed var(--ant-color-border-secondary);
  background: transparent;
  color: var(--ant-color-text);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}
.edit-storyboard-image-modal .dialogue-upload-thumb--adder:hover {
  border-color: var(--ant-color-primary-border);
  color: var(--ant-color-primary);
}
.edit-storyboard-image-modal .dialogue-upload-empty-hint {
  margin-left: calc(4px * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
  font-size: calc(12px * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .dialogue-instruction {
  border-radius: calc(12px * var(--create-editor-scale, 1));
}
.edit-storyboard-image-modal .dialogue-instruction .rich-text-editor__host {
  border-radius: calc(12px * var(--create-editor-scale, 1));
  overflow: hidden;
}
.edit-storyboard-image-modal .right-panel.storyboard-right-panel {
  width: 100%;
  flex: 1;
  display: flex;
  flex-direction: column;
  background: transparent;
  overflow: hidden;
  min-width: 0;
  min-height: 0;
}
.edit-storyboard-image-modal .right-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: calc(1rem * var(--create-editor-scale, 1)) calc(1.5rem * var(--create-editor-scale, 1));
  border-bottom: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  flex-shrink: 0;
  background: var(--ant-color-bg-container);
}
.edit-storyboard-image-modal .panel-skeleton {
  flex: 1;
  overflow: auto;
  padding: calc(1rem * var(--create-editor-scale, 1)) calc(1.25rem * var(--create-editor-scale, 1));
  min-height: calc(200px * var(--create-editor-scale, 1));
  background: transparent;
}
.edit-storyboard-image-modal .panel-skeleton .ant-skeleton-content .ant-skeleton-title,
.edit-storyboard-image-modal .panel-skeleton .ant-skeleton-content .ant-skeleton-paragraph > li {
  background: var(--ant-color-bg-container) !important;
  background-size: 300% 100% !important;
  animation: storyboard-skeleton-shimmer 1.4s linear infinite !important;
}
.edit-storyboard-image-modal .left-panel-skeleton {
  border-bottom: none;
}
`

registerGlobalStyle('components/steps/edit-storyboard-image/edit-storyboard-image-modal-generate-btn-styles', OwnStyles)
