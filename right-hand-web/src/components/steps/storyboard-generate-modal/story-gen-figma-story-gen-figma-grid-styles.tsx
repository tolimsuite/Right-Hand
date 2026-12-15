import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.story-gen-figma__grid {
  display: grid;
  grid-template-columns: 350px minmax(0, 1fr);
  gap: 0;
  padding: 0 1.5rem 1rem;
  align-items: start;
}
.story-gen-figma__col--density,
.story-gen-figma__col--video {
  border-left: 1px solid var(--ant-color-border-secondary);
  padding-left: 1rem;
  margin-left: 1rem;
  min-width: 0;
}
@media (max-width: 960px) {
  .story-gen-figma__grid {
    grid-template-columns: 1fr;
  }
  .story-gen-figma__col--density,
  .story-gen-figma__col--video {
    border-left: none;
    margin-left: 0;
    padding-left: 0;
    border-top: 1px solid var(--ant-color-border-secondary);
    padding-top: 1rem;
    margin-top: 1rem;
  }
}
.story-gen-figma__label {
  font-size: 14px;
  font-weight: 500;
  color: var(--ant-color-text);
  margin-bottom: 10px;
  line-height: 1.4;
}
.story-gen-extract-columns.extract-columns {
  display: grid;
  gap: 0;
  border-radius: 8px;
  overflow: hidden;
  background: var(--ant-color-bg-container);
  border: 1px solid var(--ant-color-border-secondary);
}
.story-gen-extract-columns.extract-columns--1 {
  grid-template-columns: minmax(0, 1fr);
}
.story-gen-figma .extract-col {
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.story-gen-figma .extract-col__head {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 2px;
  margin-bottom: 0.5rem;
  background: var(--ant-color-fill-tertiary);
  height: 40px;
}
.story-gen-figma .extract-col__head-ico {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  color: var(--ant-color-text);
  flex-shrink: 0;
}
.story-gen-figma .extract-col__head-ico img {
  width: 14px;
  height: 14px;
}
.story-gen-figma .extract-col__head-text {
  font-size: 16px;
  font-weight: 600;
  color: var(--ant-color-text);
}
.story-gen-figma .extract-col__figure {
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  width: 100%;
}
.story-gen-figma .extract-col__box {
  padding: 22px 12px 12px;
}
.story-gen-figma .extract-col__card {
  flex: 1;
  display: block;
  width: 100%;
  margin: 0;
  padding: 12px 0;
  border-radius: 12px;
  border: 1px solid transparent;
  overflow: hidden;
  cursor: pointer;
  background: var(--ant-color-bg-container);
  transition: border-color 0.2s ease, box-shadow 0.2s ease, background 0.2s ease;
}
.story-gen-figma .extract-col__card:hover {
  border: 1px solid var(--ant-color-primary-border);
  box-shadow: none;
  background: var(--ant-color-fill-tertiary);
}
.story-gen-figma .extract-col__card:focus-visible {
  outline: 2px solid var(--ant-color-primary-border);
  outline-offset: 2px;
}
.story-gen-figma .extract-col__img-wrap {
  position: relative;
  width: 80px;
  height: 80px;
  margin: 0 auto;
  aspect-ratio: 1 / 1;
  border-radius: 14px;
  overflow: hidden;
  background: var(--ant-color-bg-layout);
  border: 1px solid var(--ant-color-border-secondary);
}
.story-gen-figma .extract-col__img-shimmer {
  width: 100%;
  height: 100%;
}
.story-gen-figma .extract-col__img-wrap .extract-col__img-shimmer {
  width: 100%;
  height: 100%;
}
.story-gen-figma .extract-col__img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.story-gen-figma .extract-col__img-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ant-color-primary);
  font-size: 2rem;
}
.story-gen-figma .extract-col__caption {
  margin-top: 0.75rem;
  width: 100%;
  text-align: center;
  background: var(--ant-color-bg-layout);
  padding: 10px 0;
}
.story-gen-figma .extract-col__name {
  font-size: 0.875rem;
  font-weight: 700;
  color: var(--ant-color-text);
  line-height: 1.4;
  margin: 0 0 0.4rem;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.story-gen-figma .extract-col__desc {
  margin: 0;
  font-size: 0.75rem;
  line-height: 1.55;
  color: var(--ant-color-text-secondary);
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.story-gen-dict-placeholder {
  margin: 0;
  padding: 12px 0;
  font-size: 14px;
  color: var(--ant-color-text-secondary);
  line-height: 1.5;
}
.story-gen-density-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
`

registerGlobalStyle('components/steps/storyboard-generate-modal/story-gen-figma-story-gen-figma-grid-styles', OwnStyles)
