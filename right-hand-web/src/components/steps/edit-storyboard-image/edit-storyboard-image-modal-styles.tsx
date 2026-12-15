import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'
import './edit-storyboard-image-modal-storyboard-left-styles'
import './edit-storyboard-image-modal-panel-title-styles'
import './edit-storyboard-image-modal-canvas-toolbar-styles'
import './edit-storyboard-image-modal-canvas-empty-styles'
import './edit-storyboard-image-modal-generate-btn-styles'
import './edit-storyboard-image-modal-right-panel-skeleton-styles'
import './edit-storyboard-image-modal-empty-content-styles'
import './edit-storyboard-image-modal-card-action-btn-styles'

const OwnStyles = createGlobalStyle`
@charset "UTF-8";
`

registerGlobalStyle('components/steps/edit-storyboard-image/edit-storyboard-image-modal-styles', OwnStyles)
