import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.create-page .create-workflow__scroll::before {
  content: '';
  position: absolute;
  inset: 0;
  border-radius: inherit;
  pointer-events: none;
  background: var(--ant-color-bg-container);
  z-index: 0;
}
.create-page .create-workflow__scroll > * {
  position: relative;
  z-index: 1;
}
.create-page .create-workflow__scroll::-webkit-scrollbar {
  height: 4px;
}
.create-page .create-workflow__scroll::-webkit-scrollbar-thumb {
  background: var(--ant-color-fill-tertiary);
  border-radius: 4px;
}
.create-page .create-workflow__meta {
  flex-shrink: 0;
  padding-left: 0.5rem;
}
.create-page .create-workflow__progress {
  font-size: 12px;
  font-weight: 600;
  color: var(--ant-color-text-secondary);
  white-space: nowrap;
}
.create-page .create-workflow--skeleton .create-workflow__scroll {
  gap: 0.5rem;
}
.create-page .flow-step-block {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  width: 100%;
}
`

registerGlobalStyle('components/create/create-flow-shell/create-flow-shell-create-workflow-scroll-styles', OwnStyles)
