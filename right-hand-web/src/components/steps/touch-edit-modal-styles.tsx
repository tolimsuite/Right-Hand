import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.touch-edit-modal-wrap .ant-modal-content {
  padding: 0 !important;
}
.touch-edit {
  display: flex;
  flex-direction: column;
  height: calc(100vh - 32px);
  background: var(--ant-color-bg-layout);
}
.touch-edit__header {
  padding: 8px 12px;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.touch-edit__back {
  color: var(--ant-color-text-secondary);
}
.touch-edit__close {
  width: 22px;
  height: 22px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 4px;
  background: transparent;
  color: var(--ant-color-text-secondary);
  cursor: pointer;
  line-height: 1;
}
.touch-edit__stage {
  flex: 1;
  min-height: 0;
  padding: 0 14px 14px;
  display: flex;
  gap: 12px;
}
.touch-edit__canvas-wrap {
  flex: 1;
  min-width: 0;
  display: flex;
  position: relative;
}
.touch-edit__canvas-wrap .close-icon {
  position: absolute;
  right: 26px;
  top: 24px;
  cursor: pointer;
  width: 24px;
  height: 24px;
}
.touch-edit__viewport {
  position: relative;
  width: 100%;
  height: 100%;
  overflow: hidden;
  border-radius: 10px;
  cursor: pointer;
  margin-top: 20px;
  display: flex;
  align-items: center;
}
.touch-edit__viewport:active {
  cursor: pointer;
}
.touch-edit__viewport.is-grab {
  cursor: grab;
}
.touch-edit__viewport.is-grabbing {
  cursor: grabbing;
}
.touch-edit__image {
  width: 100%;
  height: 100%;
  object-fit: contain;
  user-select: none;
  transition: transform 0.08s linear;
  transform-origin: center center;
}
.touch-edit__mark {
  position: absolute;
  width: 24px;
  height: 24px;
  transform: translate(-50%, -50%);
  border-radius: 999px;
  background: var(--ant-color-bg-container);
  color: var(--ant-color-text);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  z-index: 4;
  font-size: 14px;
}
.touch-edit__tip {
  position: absolute;
  transform: translate(12px, -28px);
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text) !important;
  border-radius: 999px;
  font-size: 12px;
  padding: 6px 12px;
}
.touch-edit__side {
  width: 400px;
  flex-shrink: 0;
  border-left: var(--ant-color-border-secondary) 1px solid;
  padding: 10px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.touch-edit__tags {
  display: flex;
  gap: 8px;
  min-height: 30px;
  overflow-x: auto;
  flex-wrap: wrap;
  padding-bottom: 2px;
}
.touch-edit__tag {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  background: var(--ant-color-fill-tertiary);
  border-radius: 8px;
  padding: 3px 8px 3px 3px;
  position: relative;
}
.touch-edit__tag-thumb-wrap {
  width: 24px;
  height: 24px;
  border-radius: 6px;
  overflow: hidden;
  flex-shrink: 0;
}
.touch-edit__tag-thumb {
  width: 100%;
  height: 100%;
  border-radius: 6px;
  overflow: hidden;
  background-color: var(--ant-color-fill-tertiary);
  position: relative;
  transition: transform 0.18s ease;
  will-change: transform;
}
.touch-edit__tag:hover .touch-edit__tag-thumb {
  transform: scale(1.06);
}
.touch-edit__tag-thumb-img {
  position: absolute;
  inset: 0;
  border-radius: 6px;
  transition: background-position 0.32s ease, background-size 0.32s ease;
  will-change: background-position, background-size;
  user-select: none;
}
.touch-edit__tag-order {
  font-weight: 700;
  font-size: 12px;
  width: 24px;
  height: 24px;
  text-align: center;
  line-height: 24px;
  background: var(--ant-color-bg-container);
  border-radius: 999px;
}
.touch-edit__tag-name {
  color: var(--ant-color-text);
  font-size: 12px;
}
.touch-edit__tag-loading {
  width: 14px;
  height: 14px;
  border-radius: 999px;
  border: 2px solid var(--ant-color-border-secondary);
  border-top-color: var(--ant-color-border-secondary);
  animation: touch-spin 0.8s linear infinite;
}
@keyframes touch-spin {
  to {
    transform: rotate(360deg);
  }
}
.touch-edit__hover-preview {
  position: fixed;
  width: 180px;
  height: 180px;
  border-radius: 12px;
  border: 1px solid var(--ant-color-primary-border);
  overflow: hidden;
  z-index: 9999;
  box-shadow: none;
  background-color: var(--ant-color-bg-layout);
  animation: touch-pop 0.18s ease;
}
@keyframes touch-pop {
  from {
    transform: scale(0.92);
    opacity: 0.4;
  }
  to {
    transform: scale(1);
    opacity: 1;
  }
}
.touch-edit__hover-preview-img {
  position: absolute;
  inset: 0;
  transition: background-position 0.32s ease, background-size 0.32s ease;
  will-change: background-position, background-size;
  user-select: none;
}
.touch-edit__input-wrap {
  display: flex;
  align-items: center;
  gap: 10px;
  border-radius: 8px;
  padding: 8px 10px;
  background: var(--ant-color-bg-layout);
}
.touch-edit__input {
  flex: 1;
  min-height: 120px;
  border-radius: 8px;
  border: none;
  outline: none;
  background: transparent;
  color: var(--ant-color-text);
  font-size: 13px;
  line-height: 1.5;
  resize: none;
}
.touch-edit__submit-btn {
  margin-top: auto;
  width: 100%;
  height: 38px;
  border: none;
  border-radius: 8px;
  background: var(--ant-color-primary);
  color: var(--ant-color-text-light-solid);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
}
.touch-edit__submit-btn img {
  width: 18px;
  height: 18px;
}
`

registerGlobalStyle('components/steps/touch-edit-modal-styles', OwnStyles)
