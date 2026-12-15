import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.billing-quote-hint {
  display: inline-flex;
  align-items: center;
  flex: 0 0 auto;
  width: max-content;
  max-width: 100%;
  min-width: 0;
  gap: calc(6px * var(--create-editor-scale, 1));
  color: var(--ant-color-text);
  font-size: calc(13px * var(--create-editor-scale, 1));
  line-height: calc(18px * var(--create-editor-scale, 1));
  white-space: nowrap;
}
.billing-quote-hint__label {
  color: var(--ant-color-text-secondary);
  font-size: calc(12px * var(--create-editor-scale, 1));
}
.billing-quote-hint__coin {
  display: block;
  width: calc(14px * var(--create-editor-scale, 1));
  height: calc(14px * var(--create-editor-scale, 1));
  flex: 0 0 auto;
  object-fit: contain;
}
.billing-quote-hint__value {
  color: var(--ant-color-primary);
  font-size: calc(14px * var(--create-editor-scale, 1));
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  letter-spacing: 0.01em;
}
.billing-quote-hint.is-loading,
.billing-quote-hint.is-unavailable,
.billing-quote-hint.is-idle {
  color: var(--ant-color-text-secondary);
  font-size: calc(12px * var(--create-editor-scale, 1));
}
.billing-quote-hint.is-free {
  color: var(--ant-color-success);
}
.billing-quote-hint.is-free .billing-quote-hint__coin {
  filter: saturate(0.85) brightness(1.05);
}
.billing-quote-hint--submit {
  display: inline-flex;
  flex: 0 0 auto;
  width: max-content;
  margin: 0;
}
.billing-quote-rule-preview {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  align-items: start;
  gap: calc(8px * var(--create-editor-scale, 1));
  width: 100%;
  flex-basis: 100%;
  min-width: 0;
  margin: 0 0 calc(8px * var(--create-editor-scale, 1));
  padding: calc(5px * var(--create-editor-scale, 1)) calc(8px * var(--create-editor-scale, 1));
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border);
  border-radius: calc(7px * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-container);
}
.billing-quote-rule-preview__label {
  color: var(--ant-color-text);
  font-size: calc(11px * var(--create-editor-scale, 1));
  line-height: calc(16px * var(--create-editor-scale, 1));
  white-space: nowrap;
}
.billing-quote-rule-preview .model-billing-rules {
  margin-top: 0;
}
.workflow-quote-error {
  flex: 0 0 100%;
  margin: 0;
  color: var(--ant-color-error);
  font-size: 13px;
  line-height: 1.5;
  overflow-wrap: anywhere;
}
.workflow-quote-error button {
  padding: 2px 4px;
  border: 0;
  background: transparent;
  color: inherit;
  text-decoration: underline;
  cursor: pointer;
}
`

registerGlobalStyle('components/share/billing/billing-quote-hint-styles', OwnStyles)
