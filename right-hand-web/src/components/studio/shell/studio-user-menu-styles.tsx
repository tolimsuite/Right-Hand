import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.studio-credit-menu__trigger {
  height: 34px;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 0 11px;
  color: var(--studio-text);
  border: 1px solid var(--studio-theme-control-border);
  border-radius: 999px;
  outline: none;
  background: var(--studio-theme-control);
  box-shadow: inset 0 1px 0 color-mix(in srgb, var(--studio-theme-shine) 24%, transparent);
  cursor: pointer;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}
.studio-credit-menu__trigger:hover,
.studio-credit-menu__trigger:focus-visible,
.studio-credit-menu__trigger[aria-expanded='true'] {
  border-color: var(--studio-border-strong);
  background: var(--studio-theme-control-hover);
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--studio-accent) 12%, transparent);
}
.studio-credit-menu__trigger-icon {
  color: var(--studio-accent);
  font-size: 13px;
}
.studio-user-menu-popover .ant-popover-inner {
  padding: 0;
  overflow: hidden;
  border: 1px solid var(--studio-theme-control-border);
  border-radius: var(--studio-theme-radius, 18px);
  background: var(--studio-ui-panel);
  box-shadow: 0 24px 64px -22px var(--studio-theme-shadow-strong), inset 0 1px color-mix(in srgb, var(--studio-theme-shine) 42%, transparent);
  backdrop-filter: blur(var(--studio-ui-blur)) saturate(var(--studio-ui-saturation));
  -webkit-backdrop-filter: blur(var(--studio-ui-blur)) saturate(var(--studio-ui-saturation));
}
.studio-credit-menu {
  width: 276px;
  box-sizing: border-box;
  padding: var(--studio-ui-panel-inset, 16px);
  color: var(--studio-text);
}
.studio-credit-menu__header {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--studio-border);
}
.studio-credit-menu__header span {
  color: var(--studio-text);
  font-size: 13px;
  font-weight: 600;
}
.studio-credit-menu__header small {
  color: var(--studio-muted);
  font-size: 10px;
}
.studio-credit-menu__balance {
  display: flex;
  align-items: baseline;
  gap: 7px;
  padding: 18px 0 12px;
}
.studio-credit-menu__coin {
  align-self: center;
  display: grid;
  width: 22px;
  height: 22px;
  place-items: center;
  color: var(--studio-accent);
  font-size: 19px;
}
.studio-credit-menu__balance strong {
  color: var(--studio-text);
  font-size: 30px;
  font-weight: 650;
  font-variant-numeric: tabular-nums;
  line-height: 1;
}
.studio-credit-menu__balance small {
  color: var(--studio-muted);
  font-size: 11px;
}
.studio-credit-menu__note {
  margin: 0;
  color: var(--studio-muted);
  font-size: 11px;
  line-height: 1.6;
}
@media (max-width: 720px) {
  .studio-credit-menu {
    width: 260px;
  }
}
`

registerGlobalStyle('components/studio/shell/studio-user-menu-styles', OwnStyles)
