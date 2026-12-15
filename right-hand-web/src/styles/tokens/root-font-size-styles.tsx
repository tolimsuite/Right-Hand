import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
html {
  font-size: 16px;
}
@media (max-width: 1600px) and (max-height: 900px) {
  html:not([data-viewport-compact-scale='1']):not(.layout-home-new):not(.app-shell-login) {
    font-size: 14px;
  }
}
@media (max-width: 1600px) and (max-height: 768px) {
  html:not([data-viewport-compact-scale='1']):not(.layout-home-new):not(.app-shell-login) {
    font-size: 14px;
  }
}
`

registerGlobalStyle('styles/tokens/root-font-size-styles', OwnStyles)
