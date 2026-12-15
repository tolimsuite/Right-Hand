import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.empty-image-icon {
  display: block;
  object-fit: contain;
  flex-shrink: 0;
}
.empty-image-icon--xs {
  width: 20px;
  height: 20px;
}
.empty-image-icon--sm {
  width: 88px;
  height: 88px;
}
.empty-image-icon--md {
  width: 48px;
  height: 48px;
}
.empty-image-icon--lg {
  width: 56px;
  height: 56px;
}
.empty-image-icon--xl {
  width: 88px;
  height: 88px;
}
.card-cover-placeholder-icon {
  position: absolute;
  left: 50%;
  top: 50%;
  z-index: 0;
  transform: translate(-50%, -50%);
  object-fit: contain !important;
  pointer-events: none;
}
`

registerGlobalStyle('styles/feedback/empty-image-icon-styles', OwnStyles)
