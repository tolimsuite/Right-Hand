import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'
import './typography-styles'

const jetbrainsMonoUrl = new URL('./jetbrains-mono-regular.ttf', import.meta.url).href
const alimamaShuHeiTiUrl = new URL('./alimama-shu-hei-ti-bold.otf', import.meta.url).href

const OwnStyles = createGlobalStyle`
@font-face {
    font-family: 'JetBrainsMono-Regular';
    src: url(${jetbrainsMonoUrl});
    font-weight: normal;
    font-style: normal;
}
@font-face {
    font-family: 'AlimamaShuHeiTi-Bold';
    src: url(${alimamaShuHeiTiUrl});
    font-weight: normal;
    font-style: normal;
}
`

registerGlobalStyle('styles/fonts/index', OwnStyles)
