import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.extract-col__caption {
  margin-top: 0.75rem;
  width: 100%;
  padding: 14px 0;
  text-align: center;
  background: var(--ant-color-bg-layout);
}
.extract-col__name {
  font-size: 0.875rem;
  font-weight: 700;
  color: var(--ant-color-text);
  line-height: 1.4;
  margin: 0 0 0.4rem;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.extract-col__desc {
  margin: 0;
  font-size: 0.75rem;
  line-height: 1.55;
  color: var(--ant-color-text-secondary);
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.extract-footer {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  align-items: center;
  gap: 12px;
  background: var(--ant-color-bg-container);
}
.extract-footer .extract-btn-cancel {
  min-width: 96px;
  border-radius: 10px !important;
  border: 1px solid var(--ant-color-border-secondary) !important;
  background: var(--ant-color-bg-layout) !important;
  color: var(--ant-color-text) !important;
}
.extract-btn-cancel:hover {
  border-color: var(--ant-color-primary-border) !important;
  color: var(--ant-color-primary) !important;
}
.extract-btn-ok {
  min-width: 120px;
  border-radius: 10px !important;
  border: none !important;
  background: var(--ant-color-bg-container) !important;
  color: var(--ant-color-text) !important;
  box-shadow: none !important;
  display: flex;
  align-items: center;
  gap: 8px;
}
.extract-btn-ok img {
  width: 16px;
  height: 16px;
}
.extract-btn-ok:hover:not(:disabled) {
  background: var(--ant-color-bg-container) !important;
  color: var(--ant-color-text) !important;
}
.extract-btn-reextract {
  min-width: 120px;
  border-radius: 10px !important;
  border: 1px solid var(--ant-color-border-secondary) !important;
  background: transparent !important;
  color: var(--ant-color-primary) !important;
}
.extract-btn-reextract:hover:not(:disabled) {
  border-color: var(--ant-color-primary-border) !important;
  color: var(--ant-color-primary) !important;
}
@media (max-width: 900px) {
  .extract-columns--2,
  .extract-columns--3 {
    grid-template-columns: 1fr;
  }
  .extract-columns--2 .extract-col:not(:last-child),
  .extract-columns--3 .extract-col:not(:last-child) {
    border-right: none;
    border-bottom: 1px solid var(--ant-color-border-secondary);
  }
}
`

registerGlobalStyle('components/steps/extract-agent-modal-extract-col-caption-styles', OwnStyles)
