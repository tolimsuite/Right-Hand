import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.import-reference-content {
  padding: 1rem 0;
}
.import-reference-content .upload-tip {
  margin-top: 1rem;
  color: var(--ant-color-text-secondary);
  font-size: 0.875rem;
  text-align: center;
}
`

registerGlobalStyle('components/steps/import-reference-image-modal-styles', OwnStyles)
