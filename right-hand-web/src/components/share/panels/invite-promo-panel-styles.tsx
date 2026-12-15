import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.invite-promo-panel {
  position: fixed;
  inset-inline-start: calc(var(--home-new-sidebar-w, 0px) + 12px);
  inset-block-end: 16px;
  z-index: 1000;
  box-sizing: border-box;
  width: 264px;
  padding: 16px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 16px;
  background: var(--ant-color-bg-elevated);
  box-shadow: var(--ant-box-shadow);
  color: var(--ant-color-text);
}
.invite-promo-panel__icon {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-primary);
  font-size: 18px;
}
.invite-promo-panel h3 {
  margin: 10px 0 4px;
  color: inherit;
  font-size: 16px;
  font-weight: 650;
}
.invite-promo-panel p {
  margin: 0;
  color: var(--ant-color-text-secondary);
  font-size: 13px;
  line-height: 1.55;
}
.invite-promo-panel strong {
  color: var(--ant-color-text);
  font-variant-numeric: tabular-nums;
}
.invite-promo-panel button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 0;
  font: inherit;
  cursor: pointer;
}
.invite-promo-panel__close {
  position: absolute;
  top: 8px;
  right: 8px;
  width: 36px;
  height: 36px;
  border-radius: 8px;
  background: transparent;
  color: var(--ant-color-text-secondary);
}
.invite-promo-panel__close:hover {
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text);
}
.invite-promo-panel .invite-promo-panel__cta {
  gap: 8px;
  width: 100%;
  min-height: 44px;
  margin-top: 14px;
  border-radius: 9px;
  background: var(--ant-color-primary);
  color: var(--ant-color-text-light-solid);
  font-size: 13px;
  font-weight: 650;
}
.invite-promo-panel__cta:hover {
  background: var(--ant-color-primary-hover);
}
.invite-promo-panel button:focus-visible {
  outline: 2px solid var(--ant-color-primary);
  outline-offset: 2px;
}
`

registerGlobalStyle('components/share/panels/invite-promo-panel-styles', OwnStyles)
