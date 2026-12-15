import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
html[data-canvas-free-theme],
[data-canvas-free-theme-scope] {
  --studio-ui-font-control: 14px;
  --studio-ui-font-caption: 12px;
  --studio-ui-icon-control: 16px;
  --studio-ui-menu-min-width: 180px;
  --studio-ui-model-menu-width: 360px;
}
:root[data-canvas-free-theme='soft-mist'],
[data-canvas-free-theme-scope='soft-mist'],
.studio-free-theme-scope--soft-mist {
  --studio-theme-placeholder-font-size: 12px;
  --studio-theme-placeholder-icon-size: 40px;
  --studio-theme-placeholder-icon-radius: 11px;
  --studio-theme-placeholder-icon-font-size: 18px;
  --studio-theme-placeholder-border-width: 1px;
  --studio-theme-placeholder-ring-width: 1.5px;
  --studio-theme-placeholder-ring-offset: -5px;
}
`

registerGlobalStyle('components/studio/theme/studio-free-control-tokens-styles', OwnStyles)
