import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.open-source-panel {
  position: fixed;
  z-index: 1000;
  box-sizing: border-box;
  width: 626px;
  padding: 24px 24px 28px;
  border-radius: 12px;
  background: var(--ant-color-bg-elevated);
  box-shadow: var(--ant-box-shadow);
  display: flex;
  flex-direction: column;
  gap: 24px;
}
.open-source-panel__title {
  margin: 0;
  font-size: 16px;
  font-weight: 400;
  line-height: 22px;
  color: var(--ant-color-text);
}
.open-source-panel__field {
  display: flex;
  flex-direction: column;
  gap: 13px;
}
.open-source-panel__label {
  font-size: 14px;
  font-weight: 400;
  line-height: 20px;
  color: var(--ant-color-text);
}
.open-source-panel__input {
  display: flex;
  align-items: center;
  gap: 12px;
  box-sizing: border-box;
  width: 100%;
  height: 48px;
  padding: 0 16px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  background: var(--ant-color-bg-elevated);
}
.open-source-panel__link {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 12px;
  line-height: 16px;
  color: var(--ant-color-primary);
  text-decoration: none;
}
.open-source-panel__link:hover {
  text-decoration: underline;
}
.open-source-panel__copy {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 20px;
  height: 20px;
  padding: 0;
  border: none;
  background: transparent;
  color: var(--ant-color-text-secondary);
  font-size: 16px;
  cursor: pointer;
  transition: color 0.2s ease;
}
.open-source-panel__copy:hover {
  color: var(--ant-color-primary);
}
.open-source-panel-pop-enter-active,
.open-source-panel-pop-leave-active {
  transition: opacity 0.18s ease, transform 0.18s ease;
}
.open-source-panel-pop-enter-from,
.open-source-panel-pop-leave-to {
  opacity: 0;
  transform: translateX(-6px);
}
@media (prefers-reduced-motion: reduce) {
  .open-source-panel-pop-enter-active,
  .open-source-panel-pop-leave-active {
    transition: none;
  }
}
@media (max-width: 900px) {
  .open-source-panel {
    width: 626px;
    min-height: auto;
  }
}
`

registerGlobalStyle('components/share/panels/open-source-panel-styles', OwnStyles)
