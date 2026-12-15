import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.history-set-main-btn--floating {
  position: fixed;
  transform: translateY(-50%);
  z-index: 10050;
  pointer-events: auto;
}
`

registerGlobalStyle('components/share/feedback/history-record-wrap-styles', OwnStyles)
