import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.saim-cat {
  width: 100%;
  text-align: left;
  padding: 8px 10px;
  border: none;
  border-radius: 0;
  background: transparent !important;
  color: var(--ant-color-text-secondary) !important;
  font-size: 14px;
  line-height: 1.4;
  word-break: break-word;
  cursor: pointer;
  transition: color 0.2s;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.saim-cat:hover {
  color: var(--ant-color-primary) !important;
  background: transparent !important;
}
.saim-cat--active {
  color: var(--ant-color-primary) !important;
  font-weight: 600;
  background: transparent !important;
}
.saim-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  min-height: 0;
}
.saim-main-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
  padding: 14px;
  scrollbar-width: none;
  -ms-overflow-style: none;
}
.saim-main-scroll::-webkit-scrollbar {
  width: 0;
  background: transparent;
}
.saim-main-scroll:hover {
  scrollbar-width: thin;
  scrollbar-color: var(--ant-color-fill) transparent;
}
.saim-main-scroll:hover::-webkit-scrollbar {
  width: 4px;
}
.saim-main-scroll:hover::-webkit-scrollbar-track {
  background: transparent;
}
.saim-main-scroll:hover::-webkit-scrollbar-thumb {
  background: var(--ant-color-fill-tertiary);
  border-radius: 4px;
}
.saim-main-scroll:hover::-webkit-scrollbar-thumb:hover {
  background: var(--ant-color-fill-tertiary);
}
.saim-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-height: 260px;
  color: var(--ant-color-text-secondary);
}
.saim-empty__ico-img {
  margin-bottom: 12px;
  opacity: 0.88;
}
.saim-empty__ico {
  font-size: 48px;
  margin-bottom: 12px;
  opacity: 0.35;
  color: var(--ant-color-text-secondary);
}
.saim-empty__text {
  margin: 0;
  font-size: 14px;
  text-align: center;
  max-width: 280px;
  line-height: 1.5;
}
.saim-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}
.saim-card {
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 10px;
  overflow: hidden;
  cursor: pointer;
  background: var(--ant-color-bg-layout);
  height: 132px;
  transition: border-color 0.2s, box-shadow 0.2s;
}
.saim-card-select {
  position: absolute;
  top: 4px;
  right: 4px;
  width: 24px;
  height: 24px;
  display: block;
  object-fit: contain;
  pointer-events: none;
  z-index: 2;
}
.saim-card:hover:not(.saim-card--selected) {
  border-color: var(--ant-color-primary-border);
}
.saim-card--selected {
  border: 1px solid var(--ant-color-primary-border);
  box-shadow: none;
}
.saim-card__media {
  height: 100px;
  position: relative;
  background: var(--ant-color-bg-layout);
}
.saim-card__shimmer {
  width: 100%;
  height: 100%;
}
.saim-card__media .shimmer-image {
  width: 100%;
  height: 100%;
}
.saim-card__img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.saim-card__media .shimmer-image__img.saim-card__img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.saim-card__placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ant-color-text-secondary);
  font-size: 2rem;
}
.saim-card__title,
.saim-card__meta {
  display: flex;
  justify-content: flex-end;
  padding: 6px 8px;
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.saim-card__title {
  color: var(--ant-color-text);
  font-weight: 500;
}
.saim-card__meta {
  color: var(--ant-color-text-secondary);
}
.saim-footer {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 1rem 0 0;
  border-top: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
  flex-shrink: 0;
}
.saim-pending-wrap {
  width: 100%;
  padding: 0 0 4px;
}
.saim-pending-title {
  font-size: 12px;
  color: var(--ant-color-text-secondary);
  margin-bottom: 8px;
}
`

registerGlobalStyle('components/steps/select-asset-image/select-asset-image-modal-saim-cat-styles', OwnStyles)
