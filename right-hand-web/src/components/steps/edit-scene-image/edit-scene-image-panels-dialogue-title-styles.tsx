import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.dialogue-title {
  font-size: calc(1.125rem * var(--create-editor-scale, 1));
  font-weight: 600;
  color: var(--ant-color-text);
  margin: 0;
}
.dialogue-desc {
  color: var(--ant-color-text-secondary);
  font-size: calc(0.875rem * var(--create-editor-scale, 1));
  margin: 0;
}
.dialogue-input-area {
  display: flex;
  flex-direction: column;
  gap: calc(1rem * var(--create-editor-scale, 1));
  flex: 1;
  min-height: 0;
}
.dialogue-messages {
  flex: 1;
  overflow-y: auto;
  padding: calc(1rem * var(--create-editor-scale, 1));
  background: var(--ant-color-bg-layout);
  border-radius: var(--ant-border-radius-lg);
  display: flex;
  flex-direction: column;
  gap: calc(1rem * var(--create-editor-scale, 1));
  min-height: calc(200px * var(--create-editor-scale, 1));
  max-height: calc(400px * var(--create-editor-scale, 1));
}
.dialogue-message {
  display: flex;
  gap: calc(0.75rem * var(--create-editor-scale, 1));
  align-items: flex-start;
}
.dialogue-message.user {
  flex-direction: row-reverse;
}
.message-avatar {
  width: calc(32px * var(--create-editor-scale, 1));
  height: calc(32px * var(--create-editor-scale, 1));
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.dialogue-message.user .message-avatar {
  background: var(--ant-color-fill-secondary);
  color: var(--ant-color-text);
}
.dialogue-message.assistant .message-avatar {
  background: var(--ant-color-text-tertiary);
  color: var(--ant-color-text);
}
.message-content {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: calc(0.25rem * var(--create-editor-scale, 1));
}
.dialogue-message.user .message-content {
  align-items: flex-end;
}
.message-content p {
  margin: 0;
  padding: calc(0.75rem * var(--create-editor-scale, 1)) calc(1rem * var(--create-editor-scale, 1));
  border-radius: var(--ant-border-radius-lg);
  max-width: 80%;
  word-wrap: break-word;
}
.dialogue-message.user .message-content p {
  background: var(--ant-color-fill-secondary);
  color: var(--ant-color-text);
}
.dialogue-message.assistant .message-content p {
  background: var(--ant-color-bg-container);
  color: var(--ant-color-text);
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
}
.message-time {
  font-size: calc(0.75rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text-secondary);
  padding: 0 calc(0.5rem * var(--create-editor-scale, 1));
}
.dialogue-input-wrapper {
  display: flex;
  flex-direction: column;
  gap: calc(0.75rem * var(--create-editor-scale, 1));
}
.dialogue-actions {
  display: flex;
  gap: calc(0.75rem * var(--create-editor-scale, 1));
  justify-content: flex-end;
}
.dialogue-settings {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: calc(1rem * var(--create-editor-scale, 1));
}
.images-container-card {
  display: grid;
  grid-template-columns: repeat(auto-fill, calc(286px * var(--create-editor-scale, 1)));
  gap: calc(1.5rem * var(--create-editor-scale, 1));
}
.image-card-view {
  width: calc(286px * var(--create-editor-scale, 1));
  height: calc(130px * var(--create-editor-scale, 1));
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  border-radius: var(--ant-border-radius-lg);
  background: var(--ant-color-bg-container);
  overflow: hidden;
  transition: all 0.2s ease;
  cursor: pointer;
  display: flex;
  flex-direction: column;
}
.image-card-view:hover {
  border-color: var(--ant-color-border);
  box-shadow: var(--ant-box-shadow);
}
.image-card-view.active {
  border-color: var(--ant-color-primary);
  box-shadow: 0 0 0 calc(3px * var(--create-editor-scale, 1)) color-mix(in srgb, var(--ant-color-primary) 10%, transparent);
}
.card-image-wrapper {
  position: relative;
  width: 100%;
  height: calc(calc(130px * var(--create-editor-scale, 1)) - calc(40px * var(--create-editor-scale, 1)));
  overflow: hidden;
  background: var(--ant-color-bg-layout);
}
.card-image-top-actions {
  position: absolute;
  top: calc(0.75rem * var(--create-editor-scale, 1));
  right: calc(0.75rem * var(--create-editor-scale, 1));
  display: flex;
  gap: calc(0.5rem * var(--create-editor-scale, 1));
  z-index: 10;
}
.card-image-top-actions .card-action-btn {
  background: var(--ant-color-fill-tertiary);
  backdrop-filter: blur(calc(4px * var(--create-editor-scale, 1)));
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  color: var(--ant-color-text);
  transition: all 0.2s ease;
}
.card-image-top-actions .card-action-btn:hover {
  background: var(--ant-color-bg-container);
  border-color: color-mix(in srgb, var(--ant-color-primary) 20%, transparent);
  color: var(--ant-color-primary);
}
.card-bottom-right .card-action-btn {
  width: calc(28px * var(--create-editor-scale, 1));
  height: calc(28px * var(--create-editor-scale, 1));
  padding: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: transparent;
  border: calc(1px * var(--create-editor-scale, 1)) solid var(--ant-color-border-secondary);
  color: var(--ant-color-text);
  transition: all 0.2s ease;
}
.card-bottom-right .card-action-btn:hover {
  background: color-mix(in srgb, var(--ant-color-primary) 5%, transparent);
  border-color: color-mix(in srgb, var(--ant-color-primary) 20%, transparent);
  color: var(--ant-color-primary);
}
.card-image-body {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
}
.card-main-image {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.card-image-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: calc(1rem * var(--create-editor-scale, 1));
  color: var(--ant-color-text-tertiary);
}
.card-image-placeholder .anticon {
  font-size: calc(3rem * var(--create-editor-scale, 1));
}
`

registerGlobalStyle('components/steps/edit-scene-image/edit-scene-image-panels-dialogue-title-styles', OwnStyles)
