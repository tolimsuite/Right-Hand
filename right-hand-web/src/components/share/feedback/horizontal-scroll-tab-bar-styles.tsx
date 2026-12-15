import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.h-scroll-tab-bar {
  display: flex;
  align-items: center;
  flex: 1;
  min-width: 0;
  gap: calc(4px * var(--create-editor-scale, 1));
}
.h-scroll-tab-bar__viewport {
  flex: 1;
  min-width: 0;
  overflow-x: auto;
  overflow-y: hidden;
  scroll-behavior: smooth;
  scrollbar-width: none;
}
.h-scroll-tab-bar__viewport::-webkit-scrollbar {
  display: none;
}
.h-scroll-tab-bar__track {
  display: inline-flex;
  flex-wrap: nowrap;
  align-items: stretch;
  width: max-content;
  flex-shrink: 0;
}
.h-scroll-tab-bar__track > * {
  flex-shrink: 0;
}
.h-scroll-tab-bar__arrow {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: calc(28px * var(--create-editor-scale, 1));
  height: calc(28px * var(--create-editor-scale, 1));
  padding: 0;
  border: none;
  border-radius: calc(6px * var(--create-editor-scale, 1));
  color: var(--ant-color-text);
  background: var(--ant-color-fill-tertiary);
  cursor: pointer;
  transition: color 0.2s ease, background 0.2s ease;
}
.h-scroll-tab-bar__arrow:hover {
  color: var(--ant-color-primary);
  background: var(--ant-color-fill-secondary);
}
.h-scroll-tab-bar__suffix {
  flex-shrink: 0;
  margin-left: calc(8px * var(--create-editor-scale, 1));
}
`

registerGlobalStyle('components/share/feedback/horizontal-scroll-tab-bar-styles', OwnStyles)
