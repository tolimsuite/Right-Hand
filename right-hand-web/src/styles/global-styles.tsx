import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
html,
body,
#root {
  height: 100%;
  margin: 0;
}
`

registerGlobalStyle('styles/global-styles', OwnStyles)
