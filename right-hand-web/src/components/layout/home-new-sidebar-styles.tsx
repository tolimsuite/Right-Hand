import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.home-new-sidebar.app-home-sidebar {
  width: var(--home-new-sidebar-w, 224px);
  min-width: 0;
  align-self: stretch;
  align-items: stretch;
  padding: 0;
  overflow: hidden;
  background: var(--home-bg);
  color: var(--home-text);
  border-right: 0;
  border-radius: 0;
  box-shadow: none;
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
  transition: width 220ms var(--home-ease, cubic-bezier(0.2, 0.7, 0.2, 1));
}
.home-new-sidebar.app-home-sidebar[data-home-theme] {
  background: var(--home-bg);
  border-right: 0;
}
.app-home-sidebar__brand-row {
  display: flex;
  min-height: 56px;
  flex: 0 0 auto;
  align-items: center;
  gap: 2px;
  padding: 8px 12px 0;
}
.home-new-sidebar.app-home-sidebar.is-collapsed .app-home-sidebar__brand-row {
  flex-direction: column;
  justify-content: center;
  gap: 6px;
  padding: 10px 0 0;
}
.app-home-sidebar__brand {
  display: flex;
  min-width: 0;
  min-height: 36px;
  flex: 1 1 auto;
  align-items: center;
  justify-content: flex-start;
  gap: 8px;
  border: 0;
  border-radius: 12px;
  padding: 0 8px;
  background: transparent;
  color: var(--home-text);
  text-align: left;
  text-decoration: none;
  cursor: pointer;
  transition: background-color 160ms cubic-bezier(0.16, 1, 0.3, 1);
}
.app-home-sidebar__brand:hover,
.app-home-sidebar__brand:focus-visible {
  background: color-mix(in srgb, var(--home-text) 5%, transparent);
}
.home-new-sidebar.app-home-sidebar.is-collapsed .app-home-sidebar__brand {
  flex: 0 0 auto;
  width: 40px;
  min-height: 40px;
  justify-content: center;
  padding: 0;
}
.app-home-sidebar .app-home-sidebar__mark {
  width: 28px;
  min-width: 28px;
  height: 28px;
}
.app-home-sidebar__wordmark {
  overflow: hidden;
  color: var(--home-text);
  font-size: 14px;
  font-weight: 600;
  letter-spacing: -0.01em;
  white-space: nowrap;
  text-overflow: ellipsis;
}
.app-home-sidebar__collapse {
  display: grid;
  width: 30px;
  height: 30px;
  flex: 0 0 30px;
  place-items: center;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: color-mix(in srgb, var(--home-text) 42%, transparent);
  font-size: 15px;
  cursor: pointer;
  transition: background-color 160ms cubic-bezier(0.16, 1, 0.3, 1), color 160ms cubic-bezier(0.16, 1, 0.3, 1);
}
.app-home-sidebar__collapse:hover,
.app-home-sidebar__collapse:focus-visible {
  background: color-mix(in srgb, var(--home-text) 7%, transparent);
  color: var(--home-text);
}
.app-home-sidebar__scroll {
  display: flex;
  min-height: 0;
  flex: 1 1 auto;
  flex-direction: column;
  gap: 18px;
  overflow-y: auto;
  overflow-x: hidden;
  padding: 16px 12px 12px;
  scrollbar-width: thin;
  scrollbar-color: color-mix(in srgb, var(--home-text) 16%, transparent) transparent;
}
.home-new-sidebar.app-home-sidebar.is-collapsed .app-home-sidebar__scroll {
  align-items: center;
  gap: 12px;
  padding: 14px 8px 12px;
}
.app-home-sidebar__nav {
  display: flex;
  width: 100%;
  flex-direction: column;
  gap: 2px;
}
.app-home-sidebar__heading {
  padding: 0 10px 6px;
  color: var(--home-text-3);
  font-size: 11px;
  font-weight: 500;
  letter-spacing: 0.04em;
  line-height: 1.3;
}
.app-home-sidebar__item {
  display: flex;
  width: 100%;
  min-height: 36px;
  align-items: center;
  gap: 10px;
  border: 0;
  border-radius: 12px;
  padding: 0 10px;
  background: transparent;
  color: color-mix(in srgb, var(--home-text) 68%, transparent);
  font-size: 13px;
  font-weight: 500;
  line-height: 1.2;
  text-align: left;
  text-decoration: none;
  white-space: nowrap;
  cursor: pointer;
  transition: background-color 160ms cubic-bezier(0.16, 1, 0.3, 1), color 160ms cubic-bezier(0.16, 1, 0.3, 1);
}
.app-home-sidebar__item:hover {
  background: color-mix(in srgb, var(--home-text) 5%, transparent);
  color: var(--home-text);
}
.app-home-sidebar__item.is-active {
  background: linear-gradient(135deg, rgba(96, 165, 250, 0.2) 0%, rgba(167, 139, 250, 0.15) 100%);
  color: var(--home-text);
  font-weight: 560;
}
.app-home-sidebar[data-home-theme='paper'] .app-home-sidebar__item.is-active {
  background: linear-gradient(135deg, rgba(59, 130, 246, 0.12) 0%, rgba(124, 58, 237, 0.09) 100%);
}
.app-home-sidebar__icon {
  display: inline-flex;
  width: 18px;
  min-width: 18px;
  justify-content: center;
  color: currentColor;
  font-size: 17px;
  opacity: 0.78;
  transition: opacity 160ms cubic-bezier(0.16, 1, 0.3, 1);
}
.app-home-sidebar__item.is-active .app-home-sidebar__icon,
.app-home-sidebar__item:hover .app-home-sidebar__icon {
  opacity: 1;
}
.app-home-sidebar__label {
  overflow: hidden;
  text-overflow: ellipsis;
}
.home-new-sidebar.app-home-sidebar.is-collapsed .app-home-sidebar__item {
  width: 48px;
  flex-direction: column;
  justify-content: center;
  gap: 2px;
  min-height: 52px;
  padding: 6px 0;
}
.home-new-sidebar.app-home-sidebar.is-collapsed .app-home-sidebar__label {
  max-width: 100%;
  color: var(--home-text-2);
  font-size: 11px;
  line-height: 1.1;
}
.home-new-sidebar.app-home-sidebar.is-collapsed .app-home-sidebar__item.is-active .app-home-sidebar__label {
  color: var(--home-text);
}
.app-home-sidebar__spacer {
  flex: 0 0 auto;
}
.app-home-sidebar__footer {
  display: flex;
  flex: 0 0 auto;
  flex-direction: column;
  gap: 8px;
  padding: 12px 12px 14px;
  border-top: 0;
}
.home-new-sidebar.app-home-sidebar.is-collapsed .app-home-sidebar__footer {
  align-items: center;
  padding: 10px 8px 12px;
  gap: 6px;
}
.app-home-sidebar__invite {
  display: flex;
  width: 100%;
  height: 36px;
  align-items: center;
  justify-content: center;
  gap: 6px;
  border: 0;
  border-radius: 12px;
  background: color-mix(in srgb, var(--home-text) 4.5%, transparent);
  color: var(--home-text);
  font-size: 12px;
  cursor: pointer;
}
.app-home-sidebar__invite:hover {
  background: color-mix(in srgb, var(--home-text) 8%, transparent);
}
.app-home-sidebar__credits {
  display: flex;
  height: 36px;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  border-radius: 12px;
  padding: 0 8px 0 10px;
  background: color-mix(in srgb, var(--home-text) 4.5%, transparent);
}
.app-home-sidebar__credits.is-collapsed {
  width: 48px;
  height: 34px;
  justify-content: center;
  padding: 0;
}
.app-home-sidebar__balance {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--home-text);
  font-size: 12.5px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}
.app-home-sidebar__coin {
  display: block;
  width: 14px;
  height: 14px;
}
.app-home-sidebar__recharge {
  display: inline-flex;
  height: 24px;
  align-items: center;
  border: 0;
  border-radius: 999px;
  padding: 0 9px;
  background: color-mix(in srgb, var(--home-text) 8%, transparent);
  color: var(--home-text);
  font-size: 11px;
  font-weight: 500;
  white-space: nowrap;
  cursor: pointer;
  transition: background-color 160ms cubic-bezier(0.16, 1, 0.3, 1);
}
.app-home-sidebar__recharge:hover {
  background: color-mix(in srgb, var(--home-text) 13%, transparent);
}
.app-home-sidebar__profile {
  display: flex;
  width: 100%;
  min-height: 44px;
  align-items: center;
  gap: 10px;
  border: 0;
  border-radius: 12px;
  padding: 6px 8px;
  background: transparent;
  color: var(--home-text);
  text-align: left;
  cursor: pointer;
  transition: background-color 160ms cubic-bezier(0.16, 1, 0.3, 1);
}
.app-home-sidebar__profile:hover,
.app-home-sidebar__profile:focus-visible {
  background: color-mix(in srgb, var(--home-text) 5%, transparent);
}
.app-home-sidebar__profile.is-collapsed {
  width: 48px;
  min-height: 44px;
  justify-content: center;
  padding: 6px 0;
}
.app-home-sidebar__avatar-frame {
  position: relative;
  display: flex;
  width: 32px;
  height: 32px;
  flex: 0 0 32px;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
}
.app-home-sidebar__avatar-img {
  display: block;
  width: 32px;
  height: 32px;
  border-radius: 50%;
  object-fit: cover;
  background: var(--home-s3);
  box-shadow: 0 0 0 1px var(--home-line-strong);
}
.app-home-sidebar__profile-copy {
  display: flex;
  min-width: 0;
  flex: 1 1 auto;
  flex-direction: column;
  gap: 1px;
}
.app-home-sidebar__profile-copy strong {
  overflow: hidden;
  color: var(--home-text);
  font-size: 13px;
  font-weight: 600;
  line-height: 1.3;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.app-home-sidebar__profile-copy span {
  overflow: hidden;
  color: var(--home-text-2);
  font-size: 11px;
  line-height: 1.3;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.app-home-sidebar__profile-caret {
  color: var(--home-text-3);
  font-size: 10px;
}
.app-home-sidebar__skeleton-brand,
.app-home-sidebar__skeleton-row,
.app-home-sidebar__skeleton-footer {
  border-radius: 12px;
  background: color-mix(in srgb, var(--home-text) 6%, transparent);
}
.app-home-sidebar__skeleton-brand {
  width: calc(100% - 24px);
  height: 36px;
  margin: 12px 12px 0;
}
.app-home-sidebar__skeleton-row {
  width: calc(100% - 24px);
  height: 36px;
  margin: 0 12px;
  flex: 0 0 36px;
}
.app-home-sidebar__skeleton-footer {
  width: calc(100% - 24px);
  height: 44px;
  margin: 0 12px 14px;
  flex: 0 0 44px;
}
.home-new-sidebar.app-home-sidebar.create-sidebar--skeleton {
  padding: 0;
}
.app-home-sidebar__group {
  display: flex;
  width: 100%;
  flex-direction: column;
  gap: 2px;
}
.app-home-sidebar__group-toggle {
  display: flex;
  width: 100%;
  min-height: 26px;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  border: 0;
  padding: 0 10px 4px;
  background: transparent;
  color: var(--home-text-3);
  font-size: 11px;
  font-weight: 500;
  letter-spacing: 0.04em;
  line-height: 1.3;
  cursor: pointer;
  transition: color 160ms cubic-bezier(0.16, 1, 0.3, 1);
}
.app-home-sidebar__group-toggle:hover {
  color: var(--home-text-2);
}
.app-home-sidebar__group-toggle .app-home-sidebar__heading {
  padding: 0;
  color: inherit;
}
.app-home-sidebar__group-chevron {
  font-size: 10px;
  opacity: 0.55;
  transition: transform 160ms cubic-bezier(0.16, 1, 0.3, 1), opacity 160ms cubic-bezier(0.16, 1, 0.3, 1);
}
.app-home-sidebar__group-chevron.is-open {
  transform: rotate(90deg);
}
.app-home-sidebar__history {
  display: flex;
  width: 100%;
  min-width: 0;
  flex-direction: column;
  gap: 14px;
}
.app-home-sidebar__history-section {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 2px;
}
.app-home-sidebar__history-head {
  display: flex;
  min-height: 30px;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 0 10px;
  color: var(--home-text-3);
}
.app-home-sidebar__history-heading {
  margin: 0;
  color: inherit;
  font-size: 11px;
  font-weight: 500;
  letter-spacing: 0.04em;
}
.app-home-sidebar__history-action {
  display: grid;
  width: 24px;
  height: 24px;
  place-items: center;
  border-radius: 8px;
  color: var(--home-text-2);
  font-size: 13px;
  text-decoration: none;
  transition: background-color 160ms cubic-bezier(0.16, 1, 0.3, 1), color 160ms cubic-bezier(0.16, 1, 0.3, 1);
}
.app-home-sidebar__history-action:hover,
.app-home-sidebar__history-action:focus-visible {
  background: color-mix(in srgb, var(--home-text) 7%, transparent);
  color: var(--home-text);
}
.app-home-sidebar__history-all {
  border-radius: 6px;
  padding: 2px 4px;
  color: var(--home-text-2);
  font-size: 11.5px;
  text-decoration: none;
  transition: color 160ms cubic-bezier(0.16, 1, 0.3, 1);
}
.app-home-sidebar__history-all:hover,
.app-home-sidebar__history-all:focus-visible {
  color: var(--home-text);
}
.app-home-sidebar__history-list {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 2px;
  margin: 0;
  padding: 0;
  list-style: none;
}
.app-home-sidebar__history-list li {
  min-width: 0;
}
.app-home-sidebar__history-item {
  display: flex;
  width: 100%;
  min-width: 0;
  min-height: 36px;
  align-items: center;
  gap: 8px;
  border-radius: 10px;
  padding: 4px 8px;
  color: color-mix(in srgb, var(--home-text) 74%, transparent);
  font-size: 12.5px;
  font-weight: 450;
  line-height: 1.3;
  text-align: left;
  text-decoration: none;
  cursor: pointer;
  transition: background-color 160ms cubic-bezier(0.16, 1, 0.3, 1), color 160ms cubic-bezier(0.16, 1, 0.3, 1);
}
.app-home-sidebar__history-item:hover,
.app-home-sidebar__history-item:focus-visible {
  background: color-mix(in srgb, var(--home-text) 5%, transparent);
  color: var(--home-text);
}
.app-home-sidebar__history-thumb {
  display: grid;
  width: 26px;
  height: 26px;
  flex: 0 0 26px;
  place-items: center;
  overflow: hidden;
  border-radius: 8px;
  background: color-mix(in srgb, var(--home-text) 6%, transparent);
  color: var(--home-text-2);
  font-size: 13px;
}
.app-home-sidebar__history-title {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.app-home-sidebar__history-empty {
  margin: 0;
  padding: 2px 10px 4px;
  color: var(--home-text-3);
  font-size: 11.5px;
  line-height: 1.5;
}
.app-home-sidebar__history-more {
  display: inline-flex;
  align-self: flex-start;
  align-items: center;
  gap: 4px;
  height: 26px;
  margin-left: 4px;
  border: 0;
  border-radius: 8px;
  padding: 0 8px;
  background: transparent;
  color: var(--home-text-2);
  font-size: 11.5px;
  cursor: pointer;
  transition: background-color 160ms cubic-bezier(0.16, 1, 0.3, 1), color 160ms cubic-bezier(0.16, 1, 0.3, 1);
}
.app-home-sidebar__history-more:hover,
.app-home-sidebar__history-more:focus-visible {
  background: color-mix(in srgb, var(--home-text) 5%, transparent);
  color: var(--home-text);
}
.app-home-sidebar__history-more svg {
  font-size: 9px;
}
@media (max-width: 960px) {
  .home-new-sidebar.app-home-sidebar {
    width: var(--home-new-sidebar-w, 224px);
  }
}
@media (prefers-reduced-motion: reduce) {
  .home-new-sidebar.app-home-sidebar,
  .app-home-sidebar__brand,
  .app-home-sidebar__collapse,
  .app-home-sidebar__item,
  .app-home-sidebar__icon,
  .app-home-sidebar__recharge,
  .app-home-sidebar__profile {
    transition: none;
  }
}
`

registerGlobalStyle('components/layout/home-new-sidebar-styles', OwnStyles)
