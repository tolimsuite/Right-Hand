import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.create-page .placeholder-icon {
  font-size: 4rem;
  margin-bottom: 1rem;
  color: var(--ant-color-primary);
}
@media (max-width: 768px) {
  .create-page .main-layout {
    flex-direction: column;
    height: auto;
    min-height: 100vh;
    min-height: 100dvh;
  }
  .create-page .create-workflow {
    flex-wrap: wrap;
    padding: 0.5rem 0.75rem;
  }
  .create-page .create-workflow__meta {
    width: 100%;
    padding-left: 0;
    padding-top: 0.25rem;
  }
  .create-page .preview-panel {
    margin: 0 1rem 1rem;
  }
  .create-page .preview-header {
    flex-direction: column;
    align-items: flex-start;
    gap: 1rem;
  }
  .create-page .preview-actions {
    width: 100%;
  }
  .create-page .preview-actions .ant-btn {
    flex: 1;
  }
  .create-page .toolbar {
    flex-direction: column;
    gap: 1rem;
    align-items: flex-start;
  }
  .create-page .toolbar-right {
    width: 100%;
  }
  .create-page .toolbar-right .ant-btn {
    flex: 1;
  }
  .create-page .toolbar-title-input-wrap {
    width: 100% !important;
    max-width: none !important;
  }
  .create-page .title-input {
    width: 100% !important;
  }
  .create-page .assets-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
@media (max-width: 480px) {
  .create-page .flow-step-pill--strip {
    min-width: auto;
    max-width: none;
    padding: 0 0.5rem;
  }
  .create-page .preview-content {
    padding: 1rem;
  }
  .create-page .assets-grid {
    grid-template-columns: 1fr;
  }
}
.preview-export-dropdown-overlay,
.preview-export-dropdown-overlay .ant-dropdown-menu {
  background: transparent !important;
  box-shadow: none !important;
  padding: 0 !important;
  border: none !important;
}
.preview-export-menu {
  width: 230px;
  padding: 12px 24px 16px;
  border-radius: 8px;
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-layout);
  box-shadow: var(--ant-box-shadow);
  display: flex;
  flex-direction: column;
  gap: 8px;
  box-sizing: border-box;
}
.preview-export-menu__btn-wrap {
  display: block;
  width: 182px;
  max-width: 100%;
}
.preview-export-menu__btn-wrap .preview-export-menu__btn {
  width: 100%;
}
.preview-export-menu__title {
  color: var(--ant-color-text-secondary);
  font-size: 14px;
  font-weight: 400;
  line-height: 20px;
  text-align: left;
  margin-bottom: 0;
}
.preview-export-menu__btn {
  width: 182px;
  max-width: 100%;
  min-height: 32px;
  padding: 0 12px;
  border-radius: 8px;
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-layout);
  color: transparent;
  font-size: 14px;
  line-height: 20px;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  transition: background 0.18s ease, border-color 0.18s ease;
}
.preview-export-menu__btn .text-gradient,
.preview-export-menu__btn-text {
  display: inline;
  white-space: nowrap;
  line-height: 1.2;
  color: var(--ant-color-text);
  -webkit-text-fill-color: var(--ant-color-text);
  background: none;
  -webkit-background-clip: unset;
  background-clip: unset;
}
.preview-export-menu__btn:hover:not(:disabled) {
  background: var(--ant-color-fill-secondary);
  border-color: var(--ant-color-primary-border);
}
.preview-export-menu__btn:hover:not(:disabled) .text-gradient,
.preview-export-menu__btn:hover:not(:disabled) .preview-export-menu__btn-text {
  color: var(--ant-color-text);
  -webkit-text-fill-color: var(--ant-color-text);
}
.preview-export-menu__btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
.toolbar-right .toolbar-btn-export.ant-btn-primary:hover,
.toolbar-right .toolbar-btn-export.ant-btn-primary:focus {
  transform: none !important;
  box-shadow: none !important;
  background: var(--ant-color-primary) !important;
  color: var(--ant-color-text-light-solid) !important;
}
.toolbar-right .toolbar-btn-export.ant-btn-primary:active {
  transform: none !important;
}
.toolbar-right .toolbar-btn-guide-breathing.ant-btn-primary,
.flow-step-pill--guide-breathing {
  animation: publishGuideBreathing 1.6s ease-in-out infinite;
}
.flow-step-pill--guide-breathing {
  position: relative;
  z-index: 2;
  border-radius: 10px;
}
@keyframes publishGuideBreathing {
  0%,
  100% {
    box-shadow: none;
  }
  50% {
    box-shadow: none;
  }
}
.publish-guide-tooltip .ant-tooltip-inner {
  padding: 6px 12px;
  border-radius: 8px;
  background: var(--ant-color-fill-tertiary);
  border: 1px solid var(--ant-color-border-secondary);
  box-shadow: var(--ant-box-shadow);
  color: var(--ant-color-text);
  font-size: 13px;
  line-height: 1.4;
  white-space: nowrap;
  min-height: 0;
}
`

registerGlobalStyle('components/create/create-flow-shell/create-flow-shell-steps-placeholder-icon-styles', OwnStyles)
