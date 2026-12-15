import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.agent-dropdown {
  position: relative;
  width: 100%;
}
.agent-dropdown .selected-agent {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 1rem;
  background: var(--ant-color-fill-tertiary);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: var(--ant-border-radius-lg);
  cursor: pointer;
  transition: all 0.2s ease;
}
.agent-dropdown .selected-agent:hover {
  border-color: color-mix(in srgb, var(--ant-color-primary) 36%, transparent);
  box-shadow: var(--ant-box-shadow);
}
.agent-dropdown .selected-agent.expanded {
  border-color: var(--ant-color-primary);
  background: var(--ant-color-bg-container);
  border-bottom-left-radius: 0;
  border-bottom-right-radius: 0;
}
.agent-dropdown .agent-preview {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  flex: 1;
  min-width: 0;
}
.agent-dropdown .agent-thumbnail {
  width: 48px;
  height: 48px;
  border-radius: 50%;
  object-fit: cover;
  flex-shrink: 0;
  background: var(--ant-color-bg-layout);
  overflow: hidden;
}
.agent-dropdown .agent-preview .agent-thumbnail__img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.agent-dropdown .agent-thumbnail.placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--ant-color-primary);
  color: var(--ant-color-text-light-solid);
  font-weight: 600;
  font-size: 1.125rem;
}
.agent-dropdown .agent-info {
  flex: 1;
  min-width: 0;
}
.agent-dropdown .agent-name {
  font-size: 0.9375rem;
  font-weight: 600;
  color: var(--ant-color-text);
  margin-bottom: 0.25rem;
}
.agent-dropdown .agent-desc {
  font-size: 0.8125rem;
  color: var(--ant-color-text-secondary);
  line-height: 1.5;
}
.agent-dropdown .expand-icon {
  font-size: 0.875rem;
  color: var(--ant-color-text-secondary);
  flex-shrink: 0;
  margin-left: 0.5rem;
}
.agent-dropdown .options-list {
  position: absolute;
  top: 100%;
  left: 0;
  right: 0;
  background: var(--ant-color-bg-container);
  border: 1px solid var(--ant-color-border-secondary);
  border-top: none;
  border-radius: 0 0 var(--ant-border-radius-lg) var(--ant-border-radius-lg);
  box-shadow: var(--ant-box-shadow);
  z-index: 100;
  max-height: 400px;
  overflow-y: auto;
  padding-top: 0;
}
.agent-dropdown .option-item {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  padding: 1rem;
  cursor: pointer;
  transition: all 0.2s ease;
  position: relative;
  border-bottom: 1px solid var(--ant-color-border-secondary);
  border-left: 3px solid transparent;
}
.agent-dropdown .option-item:last-child {
  border-bottom: none;
}
.agent-dropdown .option-item:hover {
  background: var(--ant-color-fill-secondary);
}
.agent-dropdown .option-item.selected {
  background: var(--ant-color-fill-tertiary);
  border-left-color: var(--ant-color-primary);
}
.agent-dropdown .option-item.selected:first-child {
  border-top: none;
}
.agent-dropdown .option-thumbnail {
  width: 48px;
  height: 48px;
  border-radius: 50%;
  object-fit: cover;
  flex-shrink: 0;
  background: var(--ant-color-bg-layout);
  overflow: hidden;
}
.agent-dropdown .option-item .option-thumbnail__img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.agent-dropdown .option-thumbnail.placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--ant-color-fill-tertiary);
  color: var(--ant-color-text);
  font-weight: 600;
  font-size: 1.125rem;
}
.agent-dropdown .option-info {
  flex: 1;
  min-width: 0;
}
.agent-dropdown .option-name {
  font-size: 0.9375rem;
  font-weight: 600;
  color: var(--ant-color-text);
  margin-bottom: 0.25rem;
}
.agent-dropdown .option-desc {
  font-size: 0.8125rem;
  color: var(--ant-color-text-secondary);
  line-height: 1.5;
}
.agent-dropdown .check-icon {
  font-size: 1.125rem;
  color: var(--ant-color-primary);
  flex-shrink: 0;
}
.agent-dropdown .more-option {
  border-top: 1px solid var(--ant-color-border-secondary);
  border-left: 3px solid transparent;
  margin-top: 0.5rem;
  padding-top: 1rem;
}
.agent-dropdown .more-icon {
  width: 48px;
  height: 48px;
  border-radius: 50%;
  background: var(--ant-color-bg-layout);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  color: var(--ant-color-text-secondary);
  font-size: 1.25rem;
}
.agent-dropdown .arrow-icon {
  font-size: 0.875rem;
  color: var(--ant-color-text-secondary);
  flex-shrink: 0;
}
.agent-dropdown .dropdown-enter-active,
.agent-dropdown .dropdown-leave-active {
  transition: all 0.2s ease;
  transform-origin: top;
}
.agent-dropdown .dropdown-enter-from {
  opacity: 0;
  transform: scaleY(0.95);
}
.agent-dropdown .dropdown-leave-to {
  opacity: 0;
  transform: scaleY(0.95);
}
`

registerGlobalStyle('components/steps/agent-dropdown-styles', OwnStyles)
