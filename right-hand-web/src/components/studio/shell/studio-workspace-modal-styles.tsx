import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.canvas-workspace-modal {
  --workspace-dialog-gutter: 22px;
}
.canvas-workspace-modal .ant-modal-container.canvas-workspace-modal__container {
  padding: 0;
}
.canvas-workspace-modal .ant-modal-header.canvas-workspace-modal__header {
  display: flex;
  align-items: center;
  min-height: 56px;
  margin: 0;
  padding: 12px 56px 12px var(--workspace-dialog-gutter) !important;
  border-bottom: 0;
  background: transparent;
}
.canvas-workspace-modal .ant-modal-title.canvas-workspace-modal__title {
  min-width: 0;
  font-size: 15px;
  font-weight: 600;
  line-height: 32px;
  padding: 0;
  color: var(--studio-ui-text);
}
.canvas-workspace-modal .ant-modal-close.canvas-workspace-modal__close {
  top: 12px;
  inset-inline-end: 12px;
  width: 32px;
  height: 32px;
  margin: 0;
  border-radius: 9px;
  color: var(--studio-ui-muted);
  display: grid;
  place-items: center;
}
.canvas-workspace-modal .ant-modal-close:hover {
  color: var(--studio-ui-text);
  background: var(--studio-ui-hover);
}
.canvas-workspace-modal .ant-modal-body.canvas-workspace-modal__body {
  padding: 12px var(--workspace-dialog-gutter) var(--workspace-dialog-gutter);
}
.canvas-workspace-modal .ant-modal-footer.canvas-workspace-modal__footer {
  padding: 0 var(--workspace-dialog-gutter) 20px;
  margin: 0;
}
.canvas-workspace-modal .ant-modal-confirm .ant-modal-body {
  padding: 8px var(--workspace-dialog-gutter) 20px;
}
.canvas-workspace-modal .ant-modal-confirm:has(.canvas-workspace-modal__header) .ant-modal-confirm-title {
  display: none;
}
@media (max-width: 600px) {
  .canvas-workspace-modal {
    --workspace-dialog-gutter: 16px;
  }
}
`

registerGlobalStyle('components/studio/shell/studio-workspace-modal-styles', OwnStyles)
