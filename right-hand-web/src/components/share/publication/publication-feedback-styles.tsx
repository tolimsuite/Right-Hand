import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.publication-form-feedback {
  min-height: 42px;
  max-height: 96px;
  overflow-y: auto;
  margin: 0 0 10px;
  text-align: left;
}
.publication-form-feedback p {
  margin: 0;
  font-size: 13px;
  line-height: 1.6;
  color: var(--ant-color-text-secondary);
}
.publication-form-feedback [role="alert"] {
  color: var(--ant-color-error);
}
.publication-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  line-height: 1.5;
  padding: 4px 8px;
  border-radius: 6px;
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text-secondary);
  flex-shrink: 0;
}
.publication-badge.is-success {
  color: var(--ant-color-success);
  background: color-mix(in srgb, var(--ant-color-success) 12%, transparent);
}
.publication-badge.is-danger {
  color: var(--ant-color-error);
  background: color-mix(in srgb, var(--ant-color-error) 12%, transparent);
}
.publication-badge.is-info {
  color: var(--ant-color-primary);
  background: color-mix(in srgb, var(--ant-color-primary) 12%, transparent);
}
.publication-badge.is-warning {
  color: var(--ant-color-warning);
  background: color-mix(in srgb, var(--ant-color-warning) 12%, transparent);
}
.publication-summary p {
  margin: 8px 0 0;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.publication-summary.is-danger p {
  color: var(--ant-color-error);
}
.publication-summary small {
  color: var(--ant-color-text-secondary);
}
.publication-history {
  display: flex;
  flex-direction: column;
  gap: 12px;
  max-height: 65dvh;
  overflow: auto;
  padding: 4px 2px;
}
.publication-history__item {
  padding: 16px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 12px;
  background: var(--ant-color-bg-container);
}
.publication-history__heading {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  justify-content: space-between;
}
.publication-history__heading strong {
  font-size: 14px;
  line-height: 1.6;
  overflow-wrap: anywhere;
}
.publication-history__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 14px;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  margin: 8px 0;
}
.publication-history__reason {
  margin: 12px 0;
  font-size: 13px;
}
.publication-history__reason summary {
  cursor: pointer;
}
.publication-history__reason p {
  margin: 8px 0;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  line-height: 1.6;
}
.publication-history__reason.is-danger {
  color: var(--ant-color-error);
}
.publication-history__link {
  display: inline-flex;
  align-items: center;
  min-height: 44px;
  color: var(--ant-color-text);
  font-size: 13px;
}
.publication-history__link:focus-visible {
  outline: 2px solid var(--ant-color-primary);
  outline-offset: 2px;
}
.publication-history__empty {
  padding: 48px 12px;
  text-align: center;
  color: var(--ant-color-text-secondary);
}
@media (max-width: 420px) {
  .publication-history__heading {
    flex-direction: column;
    gap: 6px;
  }
}
`

registerGlobalStyle('components/share/publication/publication-feedback-styles', OwnStyles)
