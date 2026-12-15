import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.discussion-group-panel {
  position: fixed;
  z-index: 1000;
  box-sizing: border-box;
  width: 280px;
  padding: 24px;
  border-radius: 12px;
  background: var(--ant-color-bg-elevated);
  box-shadow: var(--ant-box-shadow);
  display: flex;
  flex-direction: column;
  gap: 20px;
}
.discussion-group-panel__title {
  margin: 0;
  font-size: 16px;
  font-weight: 400;
  line-height: 22px;
  color: var(--ant-color-text);
}
.discussion-group-panel__qrcode {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
}
.discussion-group-panel__qrcode-img {
  display: block;
  width: 180px;
  height: 180px;
  border-radius: 8px;
  object-fit: contain;
  background: var(--ant-color-white);
}
.discussion-group-panel__qrcode-img--placeholder {
  background: var(--ant-color-fill-secondary);
}
.discussion-group-panel__hint {
  margin: 0;
  font-size: 14px;
  line-height: 20px;
  color: var(--ant-color-text-secondary);
}
.discussion-group-panel-pop-enter-active,
.discussion-group-panel-pop-leave-active {
  transition: opacity 0.18s ease, transform 0.18s ease;
}
.discussion-group-panel-pop-enter-from,
.discussion-group-panel-pop-leave-to {
  opacity: 0;
  transform: translateX(-6px);
}
@media (prefers-reduced-motion: reduce) {
  .discussion-group-panel-pop-enter-active,
  .discussion-group-panel-pop-leave-active {
    transition: none;
  }
}
@media (max-width: 900px) {
  .discussion-group-panel {
    width: 280px;
  }
}
`

registerGlobalStyle('components/share/panels/discussion-group-panel-styles', OwnStyles)
