import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.dialogue-draw-panel {
  width: 100%;
  min-height: 0;
}
.dialogue-draw-panel .dialogue-instruction {
  flex: 1 1 0;
  min-height: 0;
  height: 100%;
}
`

registerGlobalStyle('components/steps/dialogue-draw-panel-styles', OwnStyles)
