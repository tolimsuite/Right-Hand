import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.video-poster-thumb .shimmer-image,
.video-poster-thumb .shimmer-video {
  width: 100%;
  height: 100%;
}
.video-poster-thumb__empty {
  background: var(--ant-color-fill-tertiary);
}
`

registerGlobalStyle('components/share/media/video-poster-thumb-styles', OwnStyles)
