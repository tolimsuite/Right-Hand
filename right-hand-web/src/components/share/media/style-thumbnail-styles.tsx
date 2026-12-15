import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.style-thumb .style-thumbnail__empty {
  position: absolute;
  inset: 0;
  display: grid;
  place-content: center;
  justify-items: center;
  gap: 4px;
  color: var(--ant-color-text-secondary);
  background: var(--ant-color-fill-tertiary);
  font-size: 11px;
}
.style-thumbnail__empty .anticon {
  font-size: 17px;
}
`

registerGlobalStyle('components/share/media/style-thumbnail-styles', OwnStyles)
