import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.smart-edit-node {
  display: flex;
  flex-direction: column;
  gap: 0;
  height: 100%;
  min-height: 0;
  color: var(--ant-color-text);
  background: var(--ant-color-bg-container);
}
.smart-edit-node small {
  color: var(--ant-color-text-secondary);
  font-size: 11px;
}
.smart-edit-node__empty {
  display: grid;
  place-content: center;
  justify-items: center;
  flex: 1;
  text-align: center;
  gap: 12px;
  color: var(--ant-color-text-secondary);
}
.smart-edit-node__empty > .anticon {
  font-size: 32px;
  opacity: 0.65;
}
.smart-edit-node__empty p {
  font-size: 12px;
  line-height: 1.8;
  max-width: 230px;
}
.smart-edit-node button {
  color: inherit;
  cursor: pointer;
  border-radius: 8px;
}
.smart-edit-node button:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
.smart-edit-node button:focus-visible {
  outline: 2px solid var(--ant-color-text);
  outline-offset: 2px;
}
.smart-edit-node__playbooks {
  display: flex;
  flex: none;
  align-items: center;
  gap: 4px;
  padding: 8px;
  border-bottom: 1px solid var(--ant-color-border-secondary);
}
.smart-edit-node__playbooks .composer-chip {
  flex: 1;
  justify-content: center;
  min-width: 0;
  min-height: 32px;
  padding: 4px;
  font-size: 11px;
  white-space: nowrap;
  background: transparent;
  border: 1px solid transparent;
}
.smart-edit-node__playbooks .composer-chip.is-active {
  background: var(--ant-color-fill-tertiary);
  border-color: var(--ant-color-border);
}
.smart-edit-node__preview {
  position: relative;
  display: grid;
  place-items: center;
  flex: 1;
  min-height: 0;
  overflow: hidden;
  background: var(--ant-color-bg-spotlight);
}
.smart-edit-node__open-label {
  position: absolute;
  inset: 50% auto auto 50%;
  transform: translate(-50%, -50%);
  display: flex;
  align-items: center;
  gap: 7px;
  white-space: nowrap;
  font-size: 12px;
  min-height: 36px;
  padding: 8px 14px;
  border: 1px solid var(--ant-color-border);
  background: var(--ant-color-bg-container);
  box-shadow: var(--ant-box-shadow-tertiary);
  transition: background 0.15s, box-shadow 0.15s;
}
.smart-edit-node__open-label:hover {
  background: var(--ant-color-fill-secondary);
  box-shadow: var(--ant-box-shadow-secondary);
}
.smart-edit-node__hint {
  padding: 20px;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
}
.smart-edit-viewport {
  width: 100%;
  height: 100%;
  min-width: 0;
  min-height: 0;
  container-type: size;
  display: grid;
  place-items: center;
}
.smart-edit-preview {
  position: relative;
  overflow: hidden;
  width: 100cqw;
  aspect-ratio: var(--smart-edit-ratio, 1.777778);
  background: var(--ant-color-bg-spotlight);
  container-type: inline-size;
  color: var(--ant-color-white);
}
.smart-edit-preview--source {
  width: 100%;
  height: 100%;
  aspect-ratio: auto;
}
.smart-edit-preview__layer {
  position: absolute;
  inset: 0;
}
.smart-edit-preview video {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: contain;
}
.smart-edit-preview__subtitles {
  position: absolute;
  inset: 78% 8% 6%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  font-size: 2.5cqw;
  font-weight: 500;
  line-height: 1.35;
  text-align: center;
  white-space: pre-wrap;
  overflow: hidden;
  text-shadow: 0 1px 3px var(--ant-color-bg-mask), 1px 0 2px var(--ant-color-bg-mask);
  pointer-events: none;
}
.smart-edit-preview__text {
  position: absolute;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  text-align: center;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  line-height: 1.35;
  font-weight: 500;
  pointer-events: none;
}
.smart-edit-preview__error,
.smart-edit-preview__loading {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  font-size: 12px;
  color: var(--ant-color-text-light-solid);
  background: var(--ant-color-bg-spotlight);
}
.smart-edit-preview__loading.is-buffering {
  inset: auto 8px 8px auto;
  flex-direction: row;
  padding: 5px 8px;
  border-radius: 4px;
  background: var(--ant-color-bg-spotlight);
  pointer-events: none;
}
.smart-edit-preview__error {
  color: var(--ant-color-error-text);
}
.smart-edit-preview__error button {
  border: 1px solid currentColor;
  border-radius: 6px;
  padding: 6px 10px;
  background: transparent;
  color: inherit;
  cursor: pointer;
}
.smart-edit-editor {
  position: fixed;
  inset: 0;
  z-index: 110;
  width: 100%;
  max-width: none;
  height: 100dvh;
  max-height: none;
  margin: 0;
  padding: 0;
  border: 0;
  color: var(--ant-color-text);
  font-size: 12px;
  background: var(--ant-color-bg-container);
  overflow: visible;
  box-sizing: border-box;
}
.smart-edit-editor[open] {
  display: flex;
  flex-direction: column;
  transform-origin: center bottom;
  animation: surface-expand var(--ant-motion-duration-mid) var(--ant-motion-ease-out) both;
}
.smart-edit-editor::backdrop {
  background: var(--ant-color-bg-container);
}
.smart-edit-editor.is-docked {
  top: auto;
  height: var(--smart-edit-dock-height);
  border-top: 1px solid var(--ant-color-border);
  border-radius: 16px 16px 0 0;
  box-shadow: 0 -12px 40px var(--ant-color-shadow);
}
.smart-edit-editor[open].is-closing {
  animation: surface-collapse var(--ant-motion-duration-mid) var(--ant-motion-ease-in-out) both;
  pointer-events: none;
}
.smart-edit-editor__header {
  display: flex;
  flex: none;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  min-height: 56px;
  padding: 10px 20px;
  background: var(--ant-color-bg-container);
  border-bottom: 1px solid var(--ant-color-border-secondary);
  border-radius: inherit;
  box-sizing: border-box;
}
.smart-edit-editor.is-docked .smart-edit-editor__header {
  cursor: ns-resize;
  touch-action: none;
  user-select: none;
}
.smart-edit-editor__identity {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}
.smart-edit-editor__identity strong {
  font-size: 14px;
  white-space: nowrap;
}
.smart-edit-editor__identity > span:last-child {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--ant-color-text-secondary);
}
.smart-edit-editor__resize {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--ant-color-text-secondary);
}
.smart-edit-editor__resize [role=separator] {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 4px 8px;
}
.smart-edit-editor__resize .anticon {
  opacity: 0;
  transition: opacity 0.15s;
}
.smart-edit-editor__header:hover .smart-edit-editor__resize .anticon,
.smart-edit-editor__resize:focus-within .anticon {
  opacity: 1;
}
.smart-edit-editor__loading {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  color: var(--ant-color-text-secondary);
}
.smart-edit-editor__feedback {
  display: flex;
  flex: none;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 8px 20px;
  background: var(--ant-color-fill-tertiary);
  border-bottom: 1px solid var(--ant-color-border-secondary);
}
.smart-edit-editor button,
.smart-edit-editor input,
.smart-edit-editor textarea,
.smart-edit-editor select {
  font: inherit;
}
.smart-edit-editor .ant-btn-default {
  color: var(--ant-color-text);
  background: var(--ant-color-fill-tertiary);
  border-color: var(--ant-color-border-secondary);
}
.smart-edit-editor .ant-btn-default:not(:disabled):hover {
  color: var(--ant-color-text);
  background: var(--ant-color-fill-secondary);
  border-color: var(--ant-color-border);
}
.smart-edit-editor .ant-btn:disabled {
  color: var(--ant-color-text-disabled);
  background: var(--ant-color-fill-tertiary);
}
.smart-edit-editor .ant-input-number {
  color: var(--ant-color-text);
  background: var(--ant-color-fill-tertiary);
  border-color: var(--ant-color-border-secondary);
}
.smart-edit-editor .ant-input-number-input {
  color: var(--ant-color-text);
}
.smart-edit-editor button:focus-visible,
.smart-edit-editor [tabindex]:focus-visible {
  outline: 2px solid var(--ant-color-text);
  outline-offset: 2px;
}
.smart-edit-editor__dock {
  flex: none;
  height: clamp(180px, 38dvh, 360px);
  min-height: 0;
  display: flex;
  flex-direction: column;
  background: var(--ant-color-bg-container);
  border-top: 1px solid var(--ant-color-border-secondary);
}
.smart-edit-editor.is-docked .smart-edit-editor__dock {
  flex: 1;
  height: auto;
}
.smart-edit-editor__toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px 16px;
  padding: 12px 16px;
  border-bottom: 1px solid var(--ant-color-border-secondary);
}
.smart-edit-editor__group,
.smart-edit-editor__transport {
  display: flex;
  align-items: center;
  gap: 6px;
}
.smart-edit-editor__group {
  min-width: 0;
  flex-wrap: wrap;
}
.smart-edit-editor__transport {
  gap: 12px;
  font-variant-numeric: tabular-nums;
}
.smart-edit-editor__transport time:last-child {
  color: var(--ant-color-text-secondary);
}
.smart-edit-editor__zoom {
  width: 80px;
  margin: 8px;
}
.smart-edit-editor__content {
  display: flex;
  flex: 1;
  min-height: 0;
  overflow: hidden;
}
.smart-edit-editor__timeline {
  min-width: 0;
  flex: 1;
  display: flex;
  flex-direction: column;
}
.smart-edit-editor__lane-tools {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 8px 16px;
  gap: 12px;
  height: 40px;
  flex: none;
  border-bottom: 1px solid var(--ant-color-border-secondary);
}
.smart-edit-editor__lane-tools small {
  margin-left: 12px;
  color: var(--ant-color-text-secondary);
  font-size: 11px;
}
.smart-edit-editor__notice {
  padding: 7px 16px;
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text-secondary);
}
.smart-edit-tracks {
  flex: 1;
  min-height: 0;
  display: flex;
  overflow-y: auto;
}
.smart-edit-tracks__labels {
  position: sticky;
  left: 0;
  width: 116px;
  flex: none;
  border-right: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
  z-index: 2;
}
.smart-edit-tracks__labels > div {
  height: 40px;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 10px;
  border-bottom: 1px solid var(--ant-color-border-secondary);
  white-space: nowrap;
}
.smart-edit-tracks__labels button {
  min-width: 24px;
  min-height: 24px;
  cursor: pointer;
  color: var(--ant-color-text-secondary);
}
.smart-edit-tracks__labels button {
  background: transparent;
}
.smart-edit-tracks__labels button:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}
.smart-edit-tracks__labels .smart-edit-tracks__ruler-label {
  height: 28px;
  font-size: 10px;
  color: var(--ant-color-text-secondary);
}
.smart-edit-tracks__scroll {
  overflow-x: auto;
  flex: 1;
  min-width: 0;
}
.smart-edit-tracks__content {
  position: relative;
  min-width: 100%;
  min-height: 228px;
}
.smart-edit-tracks__ruler {
  position: relative;
  height: 28px;
  border-bottom: 1px solid var(--ant-color-border-secondary);
  touch-action: none;
  cursor: crosshair;
}
.smart-edit-tracks__ruler span {
  position: absolute;
  height: 28px;
  padding: 3px 5px;
  border-left: 1px solid var(--ant-color-border-secondary);
  color: var(--ant-color-text-secondary);
  font-size: 10px;
  font-variant-numeric: tabular-nums;
}
.smart-edit-tracks__lane {
  position: relative;
  height: 40px;
  border-bottom: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-fill-tertiary);
}
.smart-edit-tracks__lane.is-hidden {
  opacity: 0.35;
}
.smart-edit-tracks__clip {
  position: absolute;
  top: 5px;
  height: 30px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  overflow: hidden;
  border-radius: 5px;
  border: 1px solid var(--ant-color-success-border);
  color: var(--ant-color-text);
  background: color-mix(in srgb, var(--ant-color-success) 32%, var(--ant-color-bg-container));
  cursor: grab;
  touch-action: none;
  user-select: none;
  font-size: 11px;
}
.is-audio .smart-edit-tracks__clip {
  border-color: var(--ant-color-info-border);
  background: color-mix(in srgb, var(--ant-color-info) 30%, var(--ant-color-bg-container));
}
.is-text .smart-edit-tracks__clip,
.is-subtitle .smart-edit-tracks__clip {
  border-color: var(--ant-color-warning-border);
  background: color-mix(in srgb, var(--ant-color-warning) 30%, var(--ant-color-bg-container));
}
.is-overlay .smart-edit-tracks__clip {
  border-color: var(--ant-purple-5);
  background: color-mix(in srgb, var(--ant-purple-6) 30%, var(--ant-color-bg-container));
}
.smart-edit-tracks__clip.is-selected {
  outline: 2px solid var(--ant-color-text);
  outline-offset: -2px;
}
.smart-edit-tracks__clip.is-invalid {
  border-color: var(--ant-color-error);
  background: color-mix(in srgb, var(--ant-color-error) 30%, var(--ant-color-bg-container));
}
.smart-edit-tracks__clip > span:not(.smart-edit-tracks__handle) {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  flex: 1;
  padding: 0 2px;
}
.smart-edit-tracks__drop {
  position: absolute;
  top: 3px;
  bottom: 3px;
  width: 2px;
  margin-left: -1px;
  border-radius: 1px;
  background: var(--ant-color-text);
  pointer-events: none;
  z-index: 1;
}
.smart-edit-tracks__handle {
  height: 100%;
  width: 9px;
  flex: none;
  cursor: ew-resize;
  border-inline: 2px solid color-mix(in srgb, var(--ant-color-white) 15%, transparent);
}
.smart-edit-tracks__playhead {
  position: absolute;
  top: 0;
  bottom: 0;
  width: 1px;
  background: var(--ant-color-warning);
  pointer-events: none;
  z-index: 3;
}
.smart-edit-tracks__playhead::before {
  content: '';
  position: absolute;
  top: 0;
  left: -4px;
  width: 9px;
  height: 10px;
  background: var(--ant-color-warning);
  clip-path: polygon(0 0, 100% 0, 100% 60%, 50% 100%, 0 60%);
}
.smart-edit-inspector {
  width: 230px;
  flex: none;
  border-left: 1px solid var(--ant-color-border-secondary);
  padding: 14px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  overflow-y: auto;
  background: var(--ant-color-bg-container);
}
.smart-edit-inspector strong {
  font-size: 12px;
}
.smart-edit-inspector p {
  color: var(--ant-color-text-secondary);
  line-height: 1.8;
}
.smart-edit-inspector label {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  color: var(--ant-color-text-secondary);
  font-size: 11px;
}
.smart-edit-inspector .ant-input-number {
  width: 92px;
}
.smart-edit-inspector textarea,
.smart-edit-inspector select {
  color: var(--ant-color-text);
  background: var(--ant-color-fill-tertiary);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 6px;
  padding: 5px;
}
.smart-edit-inspector textarea {
  width: 100%;
  min-height: 56px;
  resize: vertical;
}
.smart-edit-inspector__rect {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}
.smart-edit-inspector__rect .ant-input-number {
  width: 100%;
}
.smart-edit-inspector__delete {
  min-height: 28px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 6px;
  color: var(--ant-color-error);
  background: var(--ant-color-fill-tertiary);
  cursor: pointer;
}
.smart-edit-inspector__delete:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}
.smart-edit-editor__screen {
  min-height: 0;
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 16px 24px;
  background: var(--ant-color-bg-layout);
}
.smart-edit-editor__screen .smart-edit-preview {
  border-radius: 8px;
  box-shadow: var(--ant-box-shadow-tertiary);
}
.composer-chip.smart-edit-composer-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  min-height: 28px;
  padding: 4px 8px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 7px;
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text);
  font-size: 11px;
}
@media (max-width: 900px) {
  .smart-edit-inspector {
    width: 180px;
  }
  .smart-edit-editor__toolbar {
    padding: 8px;
    gap: 8px;
  }
  .smart-edit-editor__lane-tools small {
    display: none;
  }
  .smart-edit-editor__zoom {
    width: 55px;
  }
}
@media (max-width: 640px) {
  .smart-edit-inspector {
    width: 150px;
    padding: 8px;
  }
  .smart-edit-tracks__labels {
    width: 90px;
  }
  .smart-edit-editor__header {
    padding: 8px;
    gap: 8px;
  }
  .smart-edit-editor__identity > span:last-child,
  .smart-edit-editor__resize [role=separator] > span:last-child {
    display: none;
  }
  .smart-edit-editor__screen {
    padding: 8px;
  }
}
@media (prefers-reduced-motion: reduce) {
  .smart-edit-editor[open],
  .smart-edit-editor[open].is-closing {
    animation: none;
  }
  .smart-edit-node__open-label,
  .smart-edit-editor__resize .anticon {
    transition: none;
  }
}
@keyframes surface-expand {
  from {
    opacity: 0;
    transform: scaleY(0.8);
  }
  to {
    opacity: 1;
    transform: scaleY(1);
  }
}
@keyframes surface-collapse {
  from {
    opacity: 1;
    transform: scaleY(1);
  }
  to {
    opacity: 0;
    transform: scaleY(0.8);
  }
}
`

registerGlobalStyle('components/canvas/node/smart-edit/smart-edit-editor-styles', OwnStyles)
