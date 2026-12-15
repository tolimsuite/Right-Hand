import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
:root {
  --app-font-sans: -apple-system, BlinkMacSystemFont, "Segoe UI", "Inter", "SF Pro Display", Roboto, "Helvetica Neue", Arial, sans-serif;
  --ui-font: var(--app-font-sans);
}
html,
body {
  font-family: var(--app-font-sans);
  letter-spacing: -0.01em;
}
html body :is(button, input, select, optgroup, [class^="ant-"], [class*=" ant-"]):not(code, kbd, pre, samp, textarea) {
  font-family: var(--app-font-sans);
}
.font-sans {
  font-family: var(--app-font-sans);
}
`

registerGlobalStyle('styles/fonts/typography-styles', OwnStyles)
