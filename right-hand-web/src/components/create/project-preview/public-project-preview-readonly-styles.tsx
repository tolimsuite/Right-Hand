import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.create-page--public-readonly .public-project-readonly-badge,
.public-project-readonly-badge {
  align-items: center;
  background: var(--ant-color-fill-tertiary);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 999px;
  color: var(--ant-color-primary);
  display: inline-flex;
  font-size: 14px;
  font-weight: 600;
  gap: 6px;
  line-height: 32px;
  padding: 0 14px;
  white-space: nowrap;
}
.create-page--public-readonly .title-input,
html[data-public-project-preview-readonly='true'] .ant-modal-root input,
html[data-public-project-preview-readonly='true'] .ant-modal-root textarea,
html[data-public-project-preview-readonly='true'] .ant-drawer input,
html[data-public-project-preview-readonly='true'] .ant-drawer textarea {
  cursor: default;
}
.create-page--public-readonly [contenteditable='true'],
.canvas-workspace--public-readonly [contenteditable='true'],
html[data-public-project-preview-readonly='true'] .ant-modal-root [contenteditable='true'] {
  caret-color: transparent;
}
.canvas-workspace--public-readonly input,
.canvas-workspace--public-readonly textarea,
.canvas-workspace--public-readonly [contenteditable='true'] {
  cursor: default;
}
html[data-public-project-preview-readonly='true'] [data-public-preview-disabled='true'] {
  cursor: not-allowed !important;
  opacity: 0.52;
}
.public-project-preview-error {
  align-items: center;
  display: flex;
  justify-content: center;
}
`

registerGlobalStyle('components/create/project-preview/public-project-preview-readonly-styles', OwnStyles)
