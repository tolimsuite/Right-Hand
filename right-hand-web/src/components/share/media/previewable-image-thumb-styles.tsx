import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.previewable-image-thumb {
  position: relative;
  width: 100%;
  height: 100%;
  cursor: zoom-in;
  overflow: hidden;
}
.previewable-image-thumb--disabled {
  cursor: default;
}
.previewable-image-thumb__shimmer {
  width: 100%;
  height: 100%;
}
.previewable-image-thumb .previewable-image-thumb__img {
  width: 100%;
  height: 100%;
  min-width: 100%;
  display: block;
  object-position: center;
}
.previewable-image-thumb__overlay {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--ant-color-bg-mask);
  opacity: 0;
  transition: opacity 0.2s ease;
  pointer-events: none;
}
.previewable-image-thumb:hover .previewable-image-thumb__overlay {
  opacity: 1;
}
.previewable-image-thumb__zoom {
  font-size: 28px;
  color: var(--ant-color-text-light-solid);
}
`

registerGlobalStyle('components/share/media/previewable-image-thumb-styles', OwnStyles)
