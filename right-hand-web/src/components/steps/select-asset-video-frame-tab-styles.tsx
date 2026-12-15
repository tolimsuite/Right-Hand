import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.savft-root {
  display: flex;
  min-height: 0;
  flex: 1 1 auto;
  overflow: hidden;
  border-right: 1px solid var(--ant-color-border-secondary);
  border-bottom: 1px solid var(--ant-color-border-secondary);
  border-left: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
}
.savft-scroll {
  min-height: 0;
  flex: 1 1 auto;
  overflow-x: hidden;
  overflow-y: auto;
  padding: 14px;
  scrollbar-color: var(--ant-color-fill) transparent;
  scrollbar-width: thin;
}
.savft-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(176px, 1fr));
  gap: 12px;
}
.savft-add-card,
.savft-card {
  height: 132px;
  overflow: hidden;
  border-radius: 10px;
  background: var(--ant-color-bg-layout);
  cursor: pointer;
  transition: border-color 0.2s, box-shadow 0.2s, color 0.2s;
}
.savft-add-card {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  border: 1px dashed var(--ant-color-border-secondary);
  color: var(--ant-color-text-secondary);
}
.savft-add-card:hover {
  border-color: var(--ant-color-primary);
  color: var(--ant-color-primary);
  background: var(--ant-color-fill-secondary);
}
.savft-add-card__icon {
  font-size: 28px;
}
.savft-card {
  padding: 0;
  border: 1px solid var(--ant-color-border-secondary);
  color: var(--ant-color-text-secondary);
}
.savft-card:hover:not(.is-selected) {
  border-color: var(--ant-color-primary-border);
}
.savft-card.is-selected {
  border-color: var(--ant-color-primary);
  box-shadow: none;
}
.savft-card__media {
  position: relative;
  height: 100px;
  background: var(--ant-color-bg-layout);
}
.savft-card__shimmer,
.savft-card__media .shimmer-image {
  width: 100%;
  height: 100%;
}
.savft-card__img,
.savft-card__media .shimmer-image__img.savft-card__img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.savft-card__select {
  position: absolute;
  top: 4px;
  right: 4px;
  z-index: 2;
  display: block;
  width: 24px;
  height: 24px;
  object-fit: contain;
  pointer-events: none;
}
.savft-card__meta {
  display: block;
  padding: 6px 8px;
  overflow: hidden;
  font-size: 12px;
  line-height: 20px;
  text-align: right;
  text-overflow: ellipsis;
  white-space: nowrap;
}
@media (max-width: 760px) {
  .savft-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
`

registerGlobalStyle('components/steps/select-asset-video-frame-tab-styles', OwnStyles)
