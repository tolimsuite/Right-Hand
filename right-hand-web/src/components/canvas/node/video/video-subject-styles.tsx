import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.subject-modal .ant-modal-container {
  padding: 16px;
  background: var(--ant-color-bg-container);
  border: 1px solid var(--ant-color-border-secondary);
}
.subject {
  color: var(--ant-color-text);
  font-size: 13px;
}
.subject button {
  display: inline-flex;
  justify-content: center;
  align-items: center;
  gap: 4px;
  min-width: 30px;
  min-height: 30px;
  padding: 5px 8px;
  border: 0;
  border-radius: 7px;
  background: transparent;
  color: inherit;
  cursor: pointer;
}
.subject button:hover:not(:disabled),
.subject button.is-active {
  background: var(--ant-color-primary-bg);
}
.subject button:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}
.subject button:focus-visible,
.subject input:focus-visible {
  outline: 2px solid var(--ant-color-primary);
  outline-offset: 2px;
}
.subject__toolbar {
  display: flex;
  justify-content: center;
  align-items: center;
  flex-wrap: wrap;
  gap: 5px;
  width: fit-content;
  max-width: 100%;
  margin: 0 auto 16px;
  padding: 8px 12px;
  background: var(--ant-color-bg-elevated);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 12px;
}
.subject__toolbar strong {
  font-size: 13px;
}
.subject__toolbar small {
  color: var(--ant-color-text-secondary);
  font-weight: 400;
}
.subject__toolbar > i {
  width: 1px;
  height: 24px;
  background: var(--ant-color-bg-container);
  margin: 0 4px;
}
.subject input[type=range] {
  accent-color: var(--ant-color-primary);
  min-width: 0;
}
.subject__toolbar input {
  width: 80px;
}
.subject__stage {
  position: relative;
  margin: auto;
  border-radius: 9px;
  background: var(--ant-color-bg-container);
  overflow: hidden;
}
.subject__stage > video {
  width: 100%;
  height: 100%;
  display: block;
  object-fit: contain;
}
.subject__title {
  position: absolute;
  top: 8px;
  left: 8px;
  max-width: 75%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  padding: 3px 6px;
  background: var(--ant-color-bg-container);
  pointer-events: none;
}
.subject__overlay {
  position: absolute;
  inset: 0;
  touch-action: none;
  cursor: crosshair;
}
.subject__box,
.subject__draft {
  position: absolute;
  border: 1px solid var(--ant-color-primary);
  background: color-mix(in srgb, var(--ant-color-primary) 13%, transparent);
  pointer-events: none;
}
.subject__box.is-active {
  background: color-mix(in srgb, var(--ant-color-primary) 22%, transparent);
}
.subject__draft {
  border: 1px dashed var(--ant-color-white);
  box-shadow: 0 0 0 1600px var(--ant-color-bg-mask);
}
.subject .subject__badge {
  position: absolute;
  top: 0;
  left: 50%;
  transform: translate(-50%, 0);
  min-width: 23px;
  min-height: 23px;
  height: 23px;
  padding: 0;
  border: 1px solid var(--ant-color-white);
  border-radius: 50%;
  background: var(--ant-color-primary);
  color: var(--ant-color-white);
  pointer-events: auto;
}
.subject .subject__delete {
  position: absolute;
  right: 0;
  top: 0;
  padding: 2px;
  min-width: 20px;
  min-height: 20px;
  background: var(--ant-color-bg-container);
  pointer-events: auto;
}
.subject__paint {
  position: absolute;
  width: 100%;
  height: 100%;
  pointer-events: none;
}
.subject__analysis,
.subject__draft-actions {
  position: absolute;
  transform: translateX(-50%);
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 10px;
  border-radius: 10px;
  background: var(--ant-color-bg-container);
}
.subject__analysis {
  left: 50%;
  bottom: 12px;
}
.subject__analysis .node-card__loader {
  display: inline-block;
  width: 18px;
  height: 18px;
}
.subject .subject__draft-actions button {
  color: var(--ant-color-text-secondary);
  background: var(--ant-color-bg-container);
}
.subject .subject__draft-actions button:hover:not(:disabled) {
  color: var(--ant-color-text);
  background: var(--ant-color-fill-secondary);
}
.subject__timeline-loading {
  height: 74px;
  display: grid;
  place-items: center;
  color: var(--ant-color-text-secondary);
}
.subject__region-menu {
  position: absolute;
  z-index: 2;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  max-width: min(430px, 95%);
  padding: 6px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 10px;
  background: var(--ant-color-bg-elevated);
  cursor: default;
}
.subject__region-menu input {
  width: 185px;
  min-width: 65px;
  max-width: 100%;
  padding: 6px;
  background: transparent;
  border: 0;
  color: var(--ant-color-text);
}
.subject__region-menu img {
  width: 36px;
  height: 36px;
  object-fit: cover;
  border-radius: 5px;
}
.subject__region-menu .canvas-dropdown-popover__trigger > button {
  max-width: 160px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  background: var(--ant-color-bg-container);
}
.subject__playback {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 0;
}
.subject__playback input {
  flex: 1;
}
.subject__playback span {
  white-space: nowrap;
  color: var(--ant-color-text-secondary);
  font-size: 11px;
}
.subject__bottom {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 12px;
  background: var(--ant-color-bg-container);
}
.subject__timeline {
  position: relative;
  flex: 1;
  min-width: 0;
}
.subject__bottom[aria-busy=true] .subject__timeline {
  pointer-events: none;
  opacity: 0.6;
}
.subject__timeline .video-clip {
  width: 100%;
  margin: 0;
}
.subject__markers {
  position: absolute;
  top: -9px;
  left: 12px;
  right: 12px;
  height: 0;
}
.subject__markers button {
  position: absolute;
  transform: translateX(-50%);
  min-width: 21px;
  min-height: 21px;
  height: 21px;
  padding: 0;
  border: 1px solid var(--ant-color-white);
  border-radius: 50%;
  background: var(--ant-color-primary);
  font-size: 11px;
}
.subject .subject__submit {
  min-width: 38px;
  height: 36px;
  background: var(--ant-color-primary);
  color: var(--ant-color-text-light-solid);
}
.subject__hint {
  margin: 8px 0 0;
  color: var(--ant-color-text-secondary);
  text-align: center;
  font-size: 11px;
}
.subject-prompt {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 5px;
  line-height: 1.9;
}
.subject-prompt img {
  width: 23px;
  height: 23px;
  object-fit: cover;
  border-radius: 4px;
  vertical-align: middle;
}
.subject-prompt span {
  background: var(--ant-color-fill-tertiary);
  border-radius: 4px;
  padding: 0 3px;
}
@media (max-width: 600px) {
  .subject-modal .ant-modal-container {
    padding: 8px;
  }
  .subject__toolbar {
    gap: 0;
    padding: 5px;
    margin-bottom: 8px;
  }
  .subject__region-menu {
    max-width: 95%;
    left: 2% !important;
  }
}
`

registerGlobalStyle('components/canvas/node/video/video-subject-styles', OwnStyles)
