import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.sb-left {
  height: 100%;
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
  color: var(--ant-color-text);
}
.sb-left .sb-left-tabs {
  display: grid;
  grid-template-columns: 1fr 1fr 1fr;
  gap: 0.5rem;
  background: var(--ant-color-fill-tertiary);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 10px;
  padding: 0.35rem;
}
.sb-left .sb-left-tab {
  height: 34px;
  border-radius: 8px;
  border: 1px solid transparent;
  background: transparent;
  color: var(--ant-color-text);
  font-weight: 600;
  cursor: pointer;
}
.sb-left .sb-left-tab.active {
  background: color-mix(in srgb, var(--ant-color-success) 12%, transparent);
  border-color: color-mix(in srgb, var(--ant-color-success) 35%, transparent);
  color: var(--ant-color-text);
}
.sb-left .sb-left-section {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
}
.sb-left .sb-left-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  padding: 0.5rem 0.75rem;
  border-radius: 12px;
  border: 1px solid color-mix(in srgb, var(--ant-color-success) 25%, transparent);
  background: color-mix(in srgb, var(--ant-color-success) 10%, transparent);
}
.sb-left .sb-left-title {
  display: inline-flex;
  align-items: center;
  gap: 0.4rem;
  color: var(--ant-color-text);
  font-weight: 700;
}
.sb-left .sb-badge {
  opacity: 0.9;
}
.sb-left .sb-generate-prompt {
  height: 30px;
  border-radius: 10px;
}
.sb-left .sb-left-grid {
  display: grid;
  grid-template-columns: 42px 1fr 1fr;
  gap: 0.75rem;
}
.sb-left .sb-left-grid-col-labels {
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
  padding-top: 0.4rem;
}
.sb-left .sb-left-label {
  color: var(--ant-color-text-secondary);
  font-weight: 700;
  font-size: 0.82rem;
  line-height: 42px;
}
.sb-left .sb-import-card {
  width: 100%;
  height: 46px;
  border-radius: 12px;
  border: 1px dashed var(--ant-color-border-secondary);
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 0.5rem;
}
.sb-left .sb-import-icon {
  width: 22px;
  height: 22px;
  border-radius: 7px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--ant-color-border-secondary);
  font-weight: 800;
}
.sb-left .sb-import-text {
  font-weight: 700;
  font-size: 0.85rem;
}
.sb-left .sb-other-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0.5rem;
}
.sb-left .sb-other-card {
  height: 40px;
  border-radius: 12px;
  border: 1px dashed var(--ant-color-border-secondary);
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 0.4rem;
}
.sb-left .sb-left-side {
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
}
.sb-left .sb-select {
  border-radius: 12px;
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-fill-tertiary);
  padding: 0.6rem;
  display: flex;
  flex-direction: column;
  gap: 0.45rem;
}
.sb-left .sb-select-label {
  font-size: 0.8rem;
  font-weight: 800;
  color: var(--ant-color-text);
}
.sb-left .sb-select-btn {
  height: 34px;
  border-radius: 10px;
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 0.7rem;
  cursor: pointer;
}
.sb-left .sb-select-actions {
  display: flex;
  justify-content: flex-end;
  gap: 0.25rem;
}
.sb-left .sb-expand {
  height: 34px;
  border-radius: 10px;
  border: 1px solid var(--ant-color-border-secondary);
  background: transparent;
  color: var(--ant-color-text-secondary);
  font-weight: 700;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 0.35rem;
}
.sb-left .sb-expand-icon--open {
  transform: rotate(180deg);
}
.sb-left .sb-composition-desc textarea {
  background: var(--ant-color-fill-tertiary) !important;
  border-color: var(--ant-color-border-secondary) !important;
  color: var(--ant-color-text) !important;
}
.sb-left .sb-left-side--dict .setting-select {
  height: 34px;
  border-radius: 10px;
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text);
}
.sb-left .sb-left-side--dict .setting-select span {
  color: var(--ant-color-text);
}
.sb-left .sb-prompt {
  border-radius: 12px;
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-fill-tertiary);
  padding: 0.6rem;
}
.sb-left .sb-char-count {
  text-align: right;
  margin-top: 0.4rem;
  color: var(--ant-color-text-secondary);
  font-size: 0.75rem;
}
.sb-left .sb-bottom {
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
}
.sb-left .sb-bottom-row {
  display: grid;
  grid-template-columns: 1.2fr 0.8fr 0.7fr 0.6fr;
  gap: 0.5rem;
}
.sb-left .sb-pill {
  height: 34px;
  border-radius: 10px;
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text);
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
  font-size: 0.82rem;
}
.sb-left .sb-generate-btn {
  height: 44px;
  border-radius: 12px;
  font-weight: 800;
}
`

registerGlobalStyle('components/steps/storyboard-left-panel-styles', OwnStyles)
