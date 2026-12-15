import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.extract-agent-modal .ant-modal {
  background: transparent !important;
}
.extract-agent-modal .ant-modal-content {
  padding: 0;
  overflow: hidden;
  border-radius: 12px;
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
  box-shadow: var(--ant-box-shadow);
}
.extract-agent-modal .ant-modal-header {
  margin: 0;
  padding: 1.25rem 1.5rem 1rem;
  border-bottom: none !important;
  background: var(--ant-color-bg-container);
}
.extract-agent-modal .ant-modal-title {
  width: 100%;
}
.extract-agent-modal .ant-modal-close {
  top: 1rem;
  inset-inline-end: 1rem;
  color: var(--ant-color-text);
}
.extract-agent-modal .ant-modal-close:hover {
  color: var(--ant-color-primary);
}
.extract-agent-modal .ant-modal-body {
  padding: 0;
  background: var(--ant-color-bg-container);
}
.extract-body {
  background: var(--ant-color-bg-container);
}
.extract-progress {
  width: 100%;
}
.extract-progress__track {
  height: 4px;
  width: 100%;
  background: var(--ant-color-bg-layout);
  border-radius: 2px;
  overflow: hidden;
}
.extract-progress__fill {
  height: 100%;
  width: 0%;
  border-radius: 2px;
  background: var(--ant-color-bg-container);
  box-shadow: none;
  transition: width 1.4s cubic-bezier(0.33, 1, 0.68, 1);
  will-change: width;
}
.extract-shell {
  padding: 0 0 1.25rem;
  background: var(--ant-color-bg-container);
}
.extract-subtitle {
  margin: 0 0 1rem;
  font-size: 0.875rem;
  color: var(--ant-color-text-secondary);
  font-weight: 500;
  text-align: center;
}
.extract-columns {
  display: grid;
  gap: 0;
  border-radius: 8px;
  overflow: hidden;
  background: var(--ant-color-bg-container);
  border-bottom: 1px solid var(--ant-color-border-secondary);
  border-left: 1px solid var(--ant-color-border-secondary);
  border-right: 1px solid var(--ant-color-border-secondary);
}
.extract-columns--3 {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}
.extract-columns--2 {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}
.extract-columns--1 {
  grid-template-columns: minmax(0, 1fr);
}
.extract-col {
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.extract-col:not(:last-child) {
  border-right: 1px solid var(--ant-color-border-secondary);
}
.extract-col__head {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 2px;
  margin-bottom: 0.5rem;
  background: var(--ant-color-fill-tertiary);
  height: 40px;
  border-bottom: 1px solid var(--ant-color-border-secondary);
}
.extract-col__head-ico {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  color: var(--ant-color-text);
  flex-shrink: 0;
  cursor: pointer;
}
.extract-col__head-ico img {
  width: 14px;
  height: 14px;
}
.extract-col__head-text {
  font-size: 16px;
  font-weight: 600;
  color: var(--ant-color-text);
}
.extract-col__figure {
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  width: 100%;
}
.extract-col__box {
  padding: 22px 12px 12px;
}
.extract-col__box .extract-col__card {
  flex: 1;
  display: block;
  width: 100%;
  margin: 0;
  border: 1px solid transparent;
  overflow: hidden;
  cursor: pointer;
  background: var(--ant-color-bg-container);
  transition: border-color 0.2s ease, box-shadow 0.2s ease, background 0.2s ease;
}
.extract-col__img-wrap {
  position: relative;
  width: 80px;
  height: 80px;
  margin: 0 auto;
  aspect-ratio: 1 / 1;
  border-radius: 14px;
  overflow: hidden;
  background: var(--ant-color-bg-layout);
  border: 1px solid var(--ant-color-border-secondary);
}
.extract-col__img-shimmer {
  width: 100%;
  height: 100%;
}
.extract-col__img-wrap .extract-col__img-shimmer {
  width: 100%;
  height: 100%;
}
.extract-col__img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.extract-col__img-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ant-color-primary);
  font-size: 2rem;
}
`

registerGlobalStyle('components/steps/extract-agent-modal-base-styles', OwnStyles)
