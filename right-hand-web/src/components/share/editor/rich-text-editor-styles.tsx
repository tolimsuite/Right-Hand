import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.rich-text-editor {
  width: 100%;
  display: flex;
  flex-direction: column;
  position: relative;
}
.rich-text-editor__host {
  width: 100%;
  min-width: 0;
}
.rich-text-editor__host.ql-container.ql-snow {
  border: 1px solid transparent;
  border-radius: var(--ant-border-radius);
  min-height: var(--rte-min-height, 120px);
  max-height: var(--rte-max-height, none);
  overflow-y: auto;
  transition: border-color 0.2s ease, box-shadow 0.2s ease;
  font-family: var(--ant-font-family);
}
.rich-text-editor__host.ql-container.ql-snow:hover {
  border-color: var(--ant-color-primary-border);
}
.rich-text-editor__host .ql-editor,
.rich-text-editor__host .ql-editor * {
  color: var(--ant-color-text) !important;
  -webkit-text-fill-color: var(--ant-color-text) !important;
}
.rich-text-editor__host .ql-editor *:not(.scp-prompt-asset-ref):not(.scp-prompt-param-ref) {
  background: transparent !important;
  background-color: transparent !important;
}
.rich-text-editor--lock-char-keys .rich-text-editor__host .ql-editor .scp-char-setting-section {
  color: var(--ant-color-primary) !important;
}
.rich-text-editor__host .ql-editor {
  min-height: var(--rte-min-height, 120px);
  max-height: none;
  overflow: visible;
  padding: 10px 12px;
  line-height: 1.6;
  font-size: inherit;
}
.rich-text-editor__footer {
  position: absolute;
  right: 12px;
  bottom: 10px;
  z-index: 2;
  display: flex;
  align-items: center;
  gap: 10px;
  pointer-events: none;
}
.rich-text-editor__footer-hint {
  font-size: 12px;
  line-height: 1;
  color: var(--ant-color-text-secondary);
  font-family: var(--ant-font-family);
  white-space: nowrap;
}
.rich-text-editor__footer-hint.is-error,
.rich-text-editor__footer-hint.is-conflict {
  color: var(--ant-color-error);
}
.rich-text-editor__count {
  position: static;
  right: auto;
  bottom: auto;
  z-index: auto;
  pointer-events: none;
  font-size: 12px;
  color: var(--ant-color-text-tertiary);
  padding: 2px 6px;
  font-family: var(--ant-font-family);
  border-radius: 4px;
  background: var(--ant-color-bg-elevated);
}
.rich-text-editor__count--limit {
  color: var(--ant-color-error);
}
.rich-text-editor:has(.rich-text-editor__footer) .rich-text-editor__host .ql-editor {
  padding-bottom: 28px;
}
.rich-text-editor__host .ql-editor.ql-blank::before {
  color: var(--ant-color-text-tertiary);
  -webkit-text-fill-color: currentColor;
  font-style: normal;
}
.rich-text-editor__host .ql-editor.ql-blank:is(:focus, [data-rte-composing])::before {
  content: none;
}
.rich-text-editor__host .ql-editor .scp-prompt-asset-ref {
  display: inline-block;
  margin: 0 2px;
  padding: 2px 8px;
  border: none;
  border-radius: 4px;
  vertical-align: baseline;
  cursor: pointer;
  user-select: none;
  line-height: 1.5;
  white-space: nowrap;
  background: color-mix(in srgb, var(--ant-blue-6) 22%, transparent);
  background-color: color-mix(in srgb, var(--ant-blue-6) 22%, transparent);
  color: var(--ant-color-text);
}
.rich-text-editor__host .ql-editor .scp-prompt-asset-ref--scene {
  background: color-mix(in srgb, var(--ant-blue-6) 22%, transparent) !important;
  background-color: color-mix(in srgb, var(--ant-blue-6) 22%, transparent) !important;
}
.rich-text-editor__host .ql-editor .scp-prompt-asset-ref--character {
  background: color-mix(in srgb, var(--ant-purple-6) 22%, transparent) !important;
  background-color: color-mix(in srgb, var(--ant-purple-6) 22%, transparent) !important;
}
.rich-text-editor__host .ql-editor .scp-prompt-asset-ref--prop {
  background: color-mix(in srgb, var(--ant-gold-6) 22%, transparent) !important;
  background-color: color-mix(in srgb, var(--ant-gold-6) 22%, transparent) !important;
}
.rich-text-editor__host .ql-editor .scp-prompt-asset-ref--audio {
  background: color-mix(in srgb, var(--ant-color-info) 10%, transparent) !important;
  background-color: color-mix(in srgb, var(--ant-color-info) 10%, transparent) !important;
  border: 1px solid color-mix(in srgb, var(--ant-color-info) 42%, transparent) !important;
  color: var(--ant-color-info) !important;
}
.rich-text-editor__host .ql-editor .scp-prompt-asset-ref--video {
  background: color-mix(in srgb, var(--ant-color-info) 10%, transparent) !important;
  background-color: color-mix(in srgb, var(--ant-color-info) 10%, transparent) !important;
  border: 1px solid color-mix(in srgb, var(--ant-color-info) 42%, transparent) !important;
  color: var(--ant-color-info) !important;
}
.rich-text-editor__host .ql-editor .scp-prompt-asset-ref--other {
  background: color-mix(in srgb, var(--ant-color-info) 16%, transparent) !important;
  background-color: color-mix(in srgb, var(--ant-color-info) 16%, transparent) !important;
}
.rich-text-editor__host .ql-editor .scp-prompt-asset-ref__thumb {
  display: none !important;
}
.rich-text-editor__host .ql-editor .scp-prompt-asset-ref__label {
  display: inline;
  font-size: 12px;
  background: transparent !important;
  background-color: transparent !important;
  color: var(--ant-color-text) !important;
  -webkit-text-fill-color: var(--ant-color-text) !important;
}
.rich-text-editor__host .ql-editor .scp-prompt-asset-ref--audio .scp-prompt-asset-ref__label {
  color: var(--ant-color-info) !important;
  -webkit-text-fill-color: var(--ant-color-info) !important;
}
.rich-text-editor__host .ql-editor .scp-prompt-asset-ref--video .scp-prompt-asset-ref__label {
  color: var(--ant-color-info) !important;
  -webkit-text-fill-color: var(--ant-color-info) !important;
}
.rich-text-editor__host .ql-editor .scp-prompt-param-ref {
  display: inline-block;
  margin: 0 2px;
  padding: 2px 8px;
  border: none;
  border-radius: 4px;
  vertical-align: baseline;
  cursor: pointer;
  user-select: none;
  line-height: 1.5;
  white-space: nowrap;
  background: color-mix(in srgb, var(--ant-blue-6) 24%, transparent);
  background-color: color-mix(in srgb, var(--ant-blue-6) 24%, transparent);
  color: var(--ant-color-text);
}
.rich-text-editor__host .ql-editor .scp-prompt-param-ref--composition {
  background: color-mix(in srgb, var(--ant-blue-6) 24%, transparent) !important;
  background-color: color-mix(in srgb, var(--ant-blue-6) 24%, transparent) !important;
}
.rich-text-editor__host .ql-editor .scp-prompt-param-ref--shot_size {
  background: color-mix(in srgb, var(--ant-purple-6) 24%, transparent) !important;
  background-color: color-mix(in srgb, var(--ant-purple-6) 24%, transparent) !important;
}
.rich-text-editor__host .ql-editor .scp-prompt-param-ref--camera_angle {
  background: color-mix(in srgb, var(--ant-green-6) 22%, transparent) !important;
  background-color: color-mix(in srgb, var(--ant-green-6) 22%, transparent) !important;
}
.rich-text-editor__host .ql-editor .scp-prompt-param-ref--focal_length {
  background: color-mix(in srgb, var(--ant-orange-6) 22%, transparent) !important;
  background-color: color-mix(in srgb, var(--ant-orange-6) 22%, transparent) !important;
}
.rich-text-editor__host .ql-editor .scp-prompt-param-ref--color_tone {
  background: color-mix(in srgb, var(--ant-magenta-6) 22%, transparent) !important;
  background-color: color-mix(in srgb, var(--ant-magenta-6) 22%, transparent) !important;
}
.rich-text-editor__host .ql-editor .scp-prompt-param-ref--lighting {
  background: color-mix(in srgb, var(--ant-gold-6) 22%, transparent) !important;
  background-color: color-mix(in srgb, var(--ant-gold-6) 22%, transparent) !important;
}
.rich-text-editor__host .ql-editor .scp-prompt-param-ref--exposure_blur {
  background: color-mix(in srgb, var(--ant-cyan-6) 22%, transparent) !important;
  background-color: color-mix(in srgb, var(--ant-cyan-6) 22%, transparent) !important;
}
.rich-text-editor__host .ql-editor .scp-prompt-param-ref--camera_movement {
  background: color-mix(in srgb, var(--ant-geekblue-6) 22%, transparent) !important;
  background-color: color-mix(in srgb, var(--ant-geekblue-6) 22%, transparent) !important;
}
.rich-text-editor__host .ql-editor .scp-prompt-param-ref--shooting_technique {
  background: color-mix(in srgb, var(--ant-purple-6) 24%, transparent) !important;
  background-color: color-mix(in srgb, var(--ant-purple-6) 24%, transparent) !important;
}
.rich-text-editor__host .ql-editor .scp-prompt-param-ref__label {
  display: inline;
  font-size: 12px;
  background: transparent !important;
  background-color: transparent !important;
  color: var(--ant-color-text) !important;
  -webkit-text-fill-color: var(--ant-color-text) !important;
}
`

registerGlobalStyle('components/share/editor/rich-text-editor-styles', OwnStyles)
