import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.skill-picker-trigger {
  display: grid;
  width: 32px;
  height: 32px;
  padding: 0;
  place-items: center;
  border: 0;
  border-radius: 8px;
  background: transparent;
  cursor: pointer;
}
.skill-picker-trigger img {
  display: block;
  width: 24px;
  height: 24px;
  opacity: 1;
}
.skill-picker-trigger:hover,
.skill-picker-trigger.is-open {
  background: var(--ant-color-fill-tertiary);
}
.skill-picker-trigger:hover img,
.skill-picker-trigger.is-open img {
  opacity: 1;
}
.skill-picker-trigger:disabled {
  cursor: not-allowed;
  opacity: 0.45;
}
.skill-picker-popover {
  filter: none !important;
}
.skill-picker-popover .ant-popover-container {
  padding: 0 !important;
  overflow: hidden;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 16px;
  background: var(--ant-color-bg-elevated) !important;
  box-shadow: var(--ant-box-shadow);
  backdrop-filter: none;
}
.skill-picker-popover .ant-popover-content {
  padding: 0 !important;
}
.skill-picker-popover__panel {
  display: flex;
  width: 360px;
  max-width: 360px;
  max-height: 360px;
  flex-direction: column;
}
.skill-picker-popover__head {
  flex: 0 0 auto;
  padding: 14px 16px 8px;
  color: var(--ant-color-text-secondary);
  font-size: 13px;
  font-weight: 500;
  line-height: 20px;
}
.skill-picker-popover__list {
  display: flex;
  min-height: 0;
  flex: 1 1 auto;
  flex-direction: column;
  gap: 2px;
  overflow: auto;
  padding: 0 8px 8px;
}
.skill-picker-popover__hint {
  margin: 0;
  padding: 16px 8px;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  line-height: 18px;
  text-align: center;
}
.skill-picker-popover__retry {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  margin: 0 8px 10px;
  padding: 14px 12px;
  border: 0;
  border-radius: 10px;
  color: var(--ant-color-text-secondary);
  background: var(--ant-color-fill-tertiary);
  font-size: 12px;
  cursor: pointer;
}
.skill-picker-popover__retry strong {
  color: var(--ant-color-text);
  font-weight: 500;
}
.skill-picker-popover__retry:hover {
  background: var(--ant-color-fill-secondary);
}
.skill-picker-popover__item {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  width: 100%;
  padding: 10px 12px;
  border: 0;
  border-radius: 12px;
  background: transparent;
  text-align: left;
  cursor: pointer;
  transition: background 0.15s ease;
}
.skill-picker-popover__item:hover,
.skill-picker-popover__item.is-active {
  background: var(--ant-color-fill-secondary);
}
.skill-picker-popover__glyph {
  display: grid;
  width: 36px;
  height: 36px;
  flex: 0 0 36px;
  place-items: center;
  border-radius: 10px;
  background: var(--ant-color-fill-tertiary);
}
.skill-picker-popover__glyph img {
  display: block;
  width: 16px;
  height: 16px;
  object-fit: contain;
  opacity: 0.92;
}
.skill-picker-popover__meta {
  display: flex;
  min-width: 0;
  flex: 1;
  flex-direction: column;
  gap: 4px;
  padding-top: 1px;
}
.skill-picker-popover__title {
  display: flex;
  min-width: 0;
  align-items: baseline;
  gap: 6px;
}
.skill-picker-popover__title strong {
  overflow: hidden;
  color: var(--ant-color-text);
  font-size: 14px;
  font-style: normal;
  font-weight: 500;
  line-height: 20px;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.skill-picker-popover__title em {
  overflow: hidden;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  font-style: normal;
  font-weight: 400;
  line-height: 18px;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.skill-picker-popover__meta small {
  overflow: hidden;
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  font-weight: 400;
  line-height: 18px;
  text-overflow: ellipsis;
  white-space: nowrap;
}
`

registerGlobalStyle('components/share/picker/skill-picker-popover-styles', OwnStyles)
