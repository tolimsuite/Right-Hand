import {createGlobalStyle} from '@/styles/antd-style'
import {registerGlobalStyle} from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.publish-guide-tooltip .ant-tooltip-arrow::before,
.publish-guide-tooltip .ant-tooltip-arrow::after {
  background: var(--ant-color-fill-tertiary);
}
`

registerGlobalStyle(
    'components/create/create-flow-shell/create-flow-shell-steps-publish-guide-tooltip-styles',
    OwnStyles
)
