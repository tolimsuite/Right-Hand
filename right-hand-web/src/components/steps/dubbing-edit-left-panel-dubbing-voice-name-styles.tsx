import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.dubbing-edit-left .dubbing-voice-name {
  flex: 1;
  font-size: 0.9rem;
  color: var(--ant-color-text);
}
.dubbing-edit-left .dubbing-voice-arrow {
  color: var(--ant-color-text-secondary);
  font-size: 0.75rem;
}
.dubbing-edit-left .dubbing-emotion-field {
  display: flex;
  flex-direction: column;
  gap: 0.45rem;
}
.dubbing-edit-left .dubbing-emotion-header {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 0.75rem;
}
.dubbing-edit-left .dubbing-emotion-header .dubbing-field-label {
  margin-bottom: 0;
}
.dubbing-edit-left .dubbing-emotion-count {
  font-size: 0.72rem;
  letter-spacing: 0.02em;
  color: var(--ant-color-text-secondary);
  white-space: nowrap;
}
.dubbing-edit-left .dubbing-emotion-shell {
  position: relative;
}
.dubbing-edit-left .dubbing-emotion-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 0.5rem;
}
.dubbing-edit-left .dubbing-emotion-btn {
  padding: 0.45rem 0.35rem;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: var(--ant-border-radius);
  background: var(--ant-color-bg-container);
  font-size: 0.8rem;
  cursor: pointer;
  color: var(--ant-color-text);
  line-height: 1.1;
  min-height: 2rem;
  transition: border-color 0.18s ease, background 0.18s ease, color 0.18s ease;
}
.dubbing-edit-left .dubbing-emotion-btn:hover {
  border-color: var(--ant-color-primary-border);
  background: var(--ant-color-fill-secondary);
}
.dubbing-edit-left .dubbing-emotion-btn.active {
  border-color: var(--ant-color-primary-border);
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text);
  box-shadow: none;
}
.dubbing-edit-left .dubbing-emotion-fade {
  pointer-events: none;
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  height: 1.6rem;
  background: var(--ant-color-bg-container);
}
.dubbing-edit-left .dubbing-emotion-toggle {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 0.35rem;
  align-self: center;
  margin-top: 0.1rem;
  padding: 0.28rem 0.85rem;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 999px;
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text-secondary);
  font-size: 0.75rem;
  cursor: pointer;
  transition: color 0.18s ease, border-color 0.18s ease, background 0.18s ease;
}
.dubbing-edit-left .dubbing-emotion-toggle:hover {
  color: var(--ant-color-text);
  border-color: var(--ant-color-primary-border);
  background: var(--ant-color-fill-secondary);
}
.dubbing-edit-left .dubbing-emotion-toggle-icon {
  font-size: 0.65rem;
}
.dubbing-edit-left .dubbing-lip-row {
  display: flex;
  flex: 1 0 100%;
  align-items: center;
  justify-content: space-between;
  min-height: 44px;
}
.dubbing-edit-left .dubbing-lip-label {
  font-size: 0.9rem;
  font-weight: 600;
  color: var(--ant-color-text);
}
.dubbing-edit-left .dubbing-lip-switch {
  display: grid;
  place-items: center;
  flex: 0 0 44px;
  min-height: 44px;
  padding: 0;
  border: 0;
  border-radius: 8px;
  background: transparent;
  cursor: pointer;
}
.dubbing-edit-left .dubbing-lip-switch:focus-visible {
  outline: 2px solid var(--ant-color-text);
  outline-offset: 2px;
}
.dubbing-edit-left .dubbing-lip-switch__track {
  display: flex;
  align-items: center;
  width: 42px;
  height: 22px;
  padding-inline: 3px;
  border: 1px solid var(--ant-color-text-secondary);
  border-radius: 999px;
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text);
}
.dubbing-edit-left .dubbing-lip-switch__track::before {
  width: 14px;
  height: 14px;
  border-radius: 50%;
  background: currentColor;
  content: '';
}
.dubbing-edit-left .dubbing-lip-switch[aria-checked='true'] .dubbing-lip-switch__track {
  justify-content: flex-end;
  border-color: var(--ant-color-primary);
  background: var(--ant-color-primary);
  color: var(--ant-color-bg-layout);
}
.dubbing-edit-left .dubbing-start-btn {
  flex: 1 1 auto;
  width: auto !important;
  min-width: 140px;
  height: 44px;
  font-size: 14px;
  border-radius: 8px !important;
  border: none !important;
  outline: none !important;
}
.dubbing-edit-left .dubbing-start-btn:hover,
.dubbing-edit-left .dubbing-start-btn:focus,
.dubbing-edit-left .dubbing-start-btn:active {
  border: none !important;
  outline: none !important;
}
.dubbing-edit-left .dubbing-bottom-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
  flex-shrink: 0;
  margin-top: auto;
  padding: 0.75rem 0 0.25rem;
  background: var(--ant-color-bg-container);
  border-top: 1px solid var(--ant-color-border-secondary);
}
.dubbing-edit-left .dubbing-bottom-actions .billing-quote-hint {
  flex: 0 0 auto;
  width: max-content;
}
.dubbing-edit-left .dubbing-upload-name {
  font-size: 0.85rem;
  color: var(--ant-color-text-secondary);
  margin: 0;
}
.dubbing-edit-left .ant-upload-wrapper .ant-upload-drag,
.dubbing-edit-left .ant-upload.ant-upload-drag {
  background: var(--ant-color-fill-tertiary) !important;
  border-color: var(--ant-color-border-secondary) !important;
}
.dubbing-edit-left .ant-upload-wrapper .ant-upload-drag:hover {
  border-color: color-mix(in srgb, var(--ant-color-primary) 36%, transparent) !important;
}
.dubbing-edit-left .ant-upload-text {
  color: var(--ant-color-text) !important;
}
.dubbing-edit-left .ant-upload-hint {
  color: var(--ant-color-text-secondary) !important;
}
.dubbing-edit-left .ant-upload-drag-icon .anticon {
  color: color-mix(in srgb, var(--ant-color-primary) 36%, transparent) !important;
}
.dubbing-edit-left .dubbing-recording-player {
  display: block;
  width: 100%;
  margin-top: 12px;
}
`

registerGlobalStyle('components/steps/dubbing-edit-left-panel-dubbing-voice-name-styles', OwnStyles)
