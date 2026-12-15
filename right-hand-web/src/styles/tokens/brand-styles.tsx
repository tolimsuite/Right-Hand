import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
:root {
  --right-hand-violet: ${({ theme }) => theme.rightHandBrandViolet};
  --right-hand-blue: ${({ theme }) => theme.rightHandBrandBlue};
  --right-hand-yellow: ${({ theme }) => theme.rightHandBrandYellow};
}
`

registerGlobalStyle('styles/tokens/brand-styles', OwnStyles)
