import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.audio-preview {
  padding: 8px;
  width: 100%;
  color: var(--ant-color-text);
}
.audio-preview > audio {
  display: none;
}
.audio-preview__wave {
  position: relative;
  height: 64px;
  overflow: hidden;
  background: var(--ant-color-bg-container);
  border-radius: 5px;
  touch-action: none;
  cursor: crosshair;
}
.audio-preview__wave svg {
  width: 100%;
  height: 100%;
  display: block;
}
.audio-preview__wave line {
  stroke: var(--ant-color-text-secondary);
  stroke-width: 1;
}
.audio-preview__playhead {
  position: absolute;
  top: 0;
  bottom: 0;
  width: 2px;
  background: var(--ant-color-error);
  pointer-events: none;
}
.audio-preview__range {
  position: absolute;
  top: 0;
  bottom: 0;
  border: 2px solid var(--ant-color-primary);
  background: color-mix(in srgb, var(--ant-color-primary) 9%, transparent);
  box-shadow: 0 0 0 600px var(--ant-color-bg-mask), inset 0 0 0 1px color-mix(in srgb, var(--ant-color-white) 35%, transparent);
  cursor: grab;
  display: grid;
  place-items: center;
}
.audio-preview__range[data-dragging] {
  cursor: grabbing;
  background: color-mix(in srgb, var(--ant-color-primary) 16%, transparent);
}
.audio-preview__range span {
  color: var(--ant-color-white);
  font-size: 11px;
  padding: 2px 4px;
  background: var(--ant-color-bg-spotlight);
  border-radius: 4px;
  pointer-events: none;
  white-space: nowrap;
}
.audio-preview__range button {
  position: absolute;
  top: 50%;
  width: 18px;
  height: 44px;
  padding: 0;
  border: 1px solid color-mix(in srgb, var(--ant-color-white) 82%, transparent);
  border-radius: 6px;
  background: var(--ant-color-primary);
  box-shadow: 0 2px 8px color-mix(in srgb, var(--ant-color-shadow) 34%, transparent);
  cursor: ew-resize;
  touch-action: none;
  transform: translateY(-50%);
}
.audio-preview__range button::before {
  content: '';
  position: absolute;
  top: 50%;
  left: 50%;
  width: 2px;
  height: 18px;
  border-radius: 2px;
  background: color-mix(in srgb, var(--ant-color-white) 92%, transparent);
  box-shadow: -4px 0 0 color-mix(in srgb, var(--ant-color-white) 68%, transparent), 4px 0 0 color-mix(in srgb, var(--ant-color-white) 68%, transparent);
  transform: translate(-50%, -50%);
}
.audio-preview__range button:hover,
.audio-preview__range button:focus-visible {
  filter: brightness(1.1);
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--ant-color-primary) 25%, transparent), 0 2px 8px color-mix(in srgb, var(--ant-color-shadow) 34%, transparent);
}
.audio-preview__range button:focus-visible {
  outline: 2px solid var(--ant-color-text);
  outline-offset: 2px;
}
.audio-preview__range .is-start {
  left: 4px;
}
.audio-preview__range .is-end {
  right: 4px;
}
.audio-preview__transport {
  position: relative;
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 25px;
}
.audio-preview__transport span {
  font-size: 10px;
}
.audio-preview__transport button {
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 50%;
  width: 24px;
  height: 24px;
  min-width: 24px;
  padding: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  line-height: 1;
  color: var(--ant-color-text);
  background: transparent;
  cursor: pointer;
}
.audio-preview__transport button .anticon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 12px;
  height: 12px;
  line-height: 0;
}
.audio-preview__transport button .anticon > svg {
  display: block;
  width: 12px;
  height: 12px;
}
.audio-preview__transport button[data-state='play'] .anticon {
  transform: translateX(0.5px);
}
.audio-preview__transport button:focus-visible {
  outline: 2px solid var(--ant-color-border);
  outline-offset: 2px;
}
.audio-preview__transport button:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
.audio-edit {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 12px;
  color: var(--ant-color-text);
  background: var(--ant-color-bg-elevated);
  font-size: 12px;
}
.audio-edit header {
  display: flex;
  align-items: center;
  gap: 6px;
  flex: 0 0 auto;
}
.audio-edit button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 32px;
  padding: 5px 10px;
  color: var(--ant-color-text);
  background: var(--ant-color-bg-container);
  border: 0;
  border-radius: 7px;
  cursor: pointer;
}
.audio-edit button:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}
.audio-edit button:hover:not(:disabled) {
  filter: brightness(1.12);
}
.audio-edit button:focus-visible {
  outline: 2px solid var(--ant-color-border);
  outline-offset: 2px;
}
.audio-edit .audio-edit__submit {
  color: var(--ant-color-text-light-solid);
  background: var(--ant-color-primary);
  white-space: nowrap;
}
.audio-edit__speed {
  display: flex;
  align-items: center;
  gap: 5px;
  flex: 1;
  min-width: 0;
}
.audio-edit__speed input[type=range] {
  accent-color: var(--ant-color-primary);
  width: 100%;
  min-width: 30px;
}
.audio-edit .ant-input-number {
  background: var(--ant-color-fill-tertiary);
  border-color: var(--ant-color-border-secondary);
  color: var(--ant-color-text);
  width: 78px;
  flex: 0 0 78px;
}
.audio-edit .ant-input-number-input {
  color: var(--ant-color-text);
}
.audio-edit__range {
  display: flex;
  align-items: center;
  gap: 6px;
  flex: 1;
}
.audio-edit__range label {
  display: flex;
  align-items: center;
  gap: 3px;
}
.audio-edit footer {
  display: flex;
  gap: 8px;
}
.audio-edit--custom {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 12px;
}
.audio-edit--custom header {
  flex-direction: row-reverse;
  justify-content: space-between;
}
.audio-edit--custom textarea {
  width: 100%;
  min-height: 140px;
  resize: vertical;
  max-height: 220px;
  padding: 10px;
  color: var(--ant-color-text);
  background: var(--ant-color-fill-tertiary);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 7px;
  line-height: 1.7;
}
.audio-edit--custom footer > button,
.audio-edit--custom footer > span {
  flex: 1;
}
.audio-edit--custom footer .audio-edit__submit {
  width: 100%;
}
.audio-operation-error {
  display: flex;
  height: 100%;
  min-height: 112px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 18px;
  color: var(--ant-color-text);
  text-align: center;
}
.audio-operation-error > .anticon {
  display: grid;
  place-items: center;
  width: 30px;
  height: 30px;
  color: var(--ant-color-error);
  font-size: 26px;
  line-height: 1;
}
.audio-operation-error strong {
  font-size: 14px;
}
.audio-operation-error span {
  max-width: 28em;
  color: var(--ant-color-error);
  font-size: 12px;
  line-height: 1.55;
}
.node-agent-dock__box--audio {
  padding: 0;
  background: none;
}
@media (max-width: 520px) {
  .audio-edit:not(.audio-edit--custom) {
    flex-wrap: wrap;
  }
  .audio-edit__speed {
    flex-basis: 65%;
  }
}
`

registerGlobalStyle('components/canvas/node/audio/audio-tools-styles', OwnStyles)
