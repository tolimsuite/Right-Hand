import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.model-billing-rules {
  display: grid;
  gap: calc(4px * var(--create-editor-scale, 1));
  width: 100%;
  min-width: 0;
  margin-top: calc(6px * var(--create-editor-scale, 1));
}
.model-billing-rules__row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: calc(10px * var(--create-editor-scale, 1));
  min-width: 0;
  font-size: calc(11px * var(--create-editor-scale, 1));
  line-height: calc(16px * var(--create-editor-scale, 1));
}
.model-billing-rules__condition {
  min-width: 0;
  overflow: hidden;
  color: var(--ant-color-text-secondary);
  text-overflow: ellipsis;
  white-space: nowrap;
}
.model-billing-rules__price {
  flex: 0 0 auto;
  color: var(--ant-color-primary);
  font-weight: 600;
  white-space: nowrap;
}
.model-billing-rules__more {
  color: var(--ant-color-text-secondary);
  font-size: calc(11px * var(--create-editor-scale, 1));
  line-height: calc(15px * var(--create-editor-scale, 1));
}
`

registerGlobalStyle('components/share/billing/model-billing-rules-styles', OwnStyles)
