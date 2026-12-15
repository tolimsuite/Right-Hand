import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.batch-regenerate-dubbing-wrap .brdm-card-field {
  display: flex;
  align-items: center;
  gap: 4px;
  width: 100%;
  height: 30px;
  padding: 0 8px;
  border: none;
  border-radius: 4px;
  background: var(--ant-color-fill-tertiary);
  text-align: left;
  font-size: 12px;
}
.batch-regenerate-dubbing-wrap .brdm-card-field--static {
  cursor: default;
  pointer-events: none;
}
.batch-regenerate-dubbing-wrap .brdm-card-field--no-dubbing {
  color: var(--ant-color-text-secondary);
}
.batch-regenerate-dubbing-wrap .brdm-field-label {
  color: var(--ant-color-text-secondary);
  flex-shrink: 0;
}
.batch-regenerate-dubbing-wrap .brdm-field-value {
  flex: 1;
  min-width: 0;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--ant-color-text);
}
.batch-regenerate-dubbing-wrap .brdm-voice-placeholder {
  width: 16px;
  height: 16px;
  border-radius: 50%;
  background: var(--ant-color-fill-tertiary);
  flex-shrink: 0;
}
.batch-regenerate-dubbing-wrap .brdm-no-dialogue-tip {
  margin: 0;
  font-size: 12px;
  color: var(--ant-color-text-secondary);
  line-height: 18px;
}
.batch-regenerate-dubbing-wrap .brdm-footer {
  flex-shrink: 0;
  border-top: 1px solid var(--ant-color-border-secondary);
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 16px 0 0;
}
.batch-regenerate-dubbing-wrap .brdm-submit-btn {
  width: 126px;
  height: 40px;
  border-radius: 6px !important;
  border: none !important;
  background: var(--ant-color-primary) !important;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
`

registerGlobalStyle('components/steps/batch-regenerate-dubbing-modal-brdm-card-field-styles', OwnStyles)
