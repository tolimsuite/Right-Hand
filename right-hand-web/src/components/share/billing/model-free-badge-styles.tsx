import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.model-free-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: none;
  flex-shrink: 0;
  box-sizing: border-box;
  min-height: calc(20px * var(--create-editor-scale, 1));
  padding: calc(2px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1));
  border: calc(1px * var(--create-editor-scale, 1)) solid color-mix(in srgb, var(--ant-color-success) 30%, transparent);
  border-radius: calc(999px * var(--create-editor-scale, 1));
  background: linear-gradient(135deg, color-mix(in srgb, var(--ant-color-success) 18%, transparent), color-mix(in srgb, var(--ant-color-success) 10%, transparent));
  color: var(--ant-color-success);
  box-shadow: inset 0 0 0 calc(1px * var(--create-editor-scale, 1)) color-mix(in srgb, var(--ant-color-text-light-solid) 2.5%, transparent);
  font-size: calc(11px * var(--create-editor-scale, 1));
  font-weight: 650;
  line-height: 1.2;
  letter-spacing: 0.04em;
  white-space: nowrap;
}
`

registerGlobalStyle('components/share/billing/model-free-badge-styles', OwnStyles)
