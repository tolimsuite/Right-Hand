import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
#app-portal-root {
  position: relative;
  z-index: 5000;
  pointer-events: none;
}
#app-portal-root > * {
  pointer-events: auto;
}
#app-portal-root > .ant-drawer {
  pointer-events: none;
}
`

registerGlobalStyle('styles/base/portal-root-styles', OwnStyles)
