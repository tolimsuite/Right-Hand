import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
.home-new-index {
  box-sizing: border-box;
  width: 100%;
  min-height: 0;
  color: var(--home-cyan);
}
.home-new-index .page-content {
  max-width: 100%;
  box-sizing: border-box;
}
.home-new-sub-page {
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  flex: 1 0 auto;
  width: 100%;
  min-height: 0;
  padding: 24px 32px 32px;
  color: var(--home-cyan);
  --home-muted: var(--ui-muted, #8e97a5);
}
.home-new-sub-page.works-library-figma {
  min-height: min(100%, auto);
}
.home-new-sub-page .page-content {
  max-width: 100%;
  width: 100%;
  box-sizing: border-box;
}
.home-new-sub-page.about-page,
.home-new-sub-page.help-center-page,
.home-new-sub-page.billing-page,
.home-new-sub-page.invite-page {
  width: 100%;
  flex: 1 0 auto;
  min-width: 0;
}
.home-new-sub-page.about-page {
  padding: 0;
  background: var(--ui-bg, #121212);
}
.home-new-sub-page.invite-page {
  min-height: 100%;
  background-color: var(--ui-bg, #0d0d0f);
  background-image: var(--ui-no-image, linear-gradient(to bottom right, #141f47 0%, rgba(20, 31, 71, 0.3) 50%));
}
.home-new-sub-page.about-page .page-content,
.home-new-sub-page.help-center-page .page-content,
.home-new-sub-page.billing-page .page-content,
.home-new-sub-page.invite-page .page-content {
  width: 100%;
  max-width: none;
}
.home-new-sub-page .works-library-figma__inner,
.home-new-sub-page .assets-library-figma__inner {
  display: flex;
  flex-direction: column;
  flex: 1 0 auto;
  min-height: 0;
}
html.layout-home-new .home-new-main:has(.assets-library-figma) {
  overflow: hidden;
}
html.layout-home-new .home-route-transition-host:has(.assets-library-figma),
html.layout-home-new .home-main-route:has(.assets-library-figma) {
  flex: 1 1 auto;
  min-height: 0;
  height: 100%;
}
html.layout-home-new .home-new-sub-page.assets-library-figma,
html.app-shell-create .home-new-sub-page.assets-library-figma {
  flex: 1 1 auto;
  min-height: 0;
  height: 100%;
  overflow: hidden;
}
html.layout-home-new .home-new-sub-page.assets-library-figma .assets-library-figma__inner,
html.app-shell-create .home-new-sub-page.assets-library-figma .assets-library-figma__inner {
  flex: 1 1 auto;
  min-height: 0;
}
.home-new-sub-page.assets-library-figma .works-lib-grid:has(> .works-lib-empty--full) {
  display: flex;
  flex-direction: column;
}
.home-new-sub-page.assets-library-figma .works-lib-empty--full {
  flex: 1;
  min-height: 0;
  box-sizing: border-box;
}
.home-new-sub-page.assets-library-figma .works-lib-grid {
  flex: 1 1 auto;
  min-height: 0;
  width: 100%;
  grid-auto-rows: max-content;
  align-content: start;
  overflow-y: auto;
  overflow-x: hidden;
  overscroll-behavior: contain;
  -webkit-overflow-scrolling: touch;
  -ms-overflow-style: none;
  scrollbar-width: none;
}
.home-new-sub-page.assets-library-figma .works-lib-card,
.home-new-sub-page.works-library-figma .works-lib-card {
  align-self: start;
  height: auto;
}
.home-new-sub-page.assets-library-figma .works-lib-add-card,
.home-new-sub-page.works-library-figma .works-lib-add-card {
  align-self: start;
  height: auto;
  position: relative;
}
.home-new-sub-page.assets-library-figma .works-lib-card__cover,
.home-new-sub-page.works-library-figma .works-lib-card__cover {
  min-height: unset;
  flex: 0 0 auto;
  height: auto;
  aspect-ratio: var(--works-lib-cover-ratio, 16 / 10);
  max-height: 200px;
}
.home-new-sub-page.assets-library-figma .works-lib-add-card__cover,
.home-new-sub-page.works-library-figma .works-lib-add-card__cover {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  aspect-ratio: auto;
  max-height: none;
  min-height: 0;
}
.home-new-sub-page.assets-library-figma .works-lib-add-card__sizer,
.home-new-sub-page.works-library-figma .works-lib-add-card__sizer {
  aspect-ratio: var(--works-lib-cover-ratio, 16 / 10);
  max-height: 200px;
}
.home-new-sub-page.assets-library-figma .works-lib-card__body,
.home-new-sub-page.assets-library-figma .works-lib-add-card__body,
.home-new-sub-page.works-library-figma .works-lib-card__body,
.home-new-sub-page.works-library-figma .works-lib-add-card__body {
  height: var(--works-lib-body-h, 68px);
  min-height: var(--works-lib-body-h, 68px);
}
.home-new-sub-page.works-library-figma .canvas-project-grid > :is(.works-lib-card, .works-lib-add-card) {
  align-self: stretch;
}
.home-new-sub-page.works-library-figma .canvas-project-card > .works-lib-card__body {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  align-content: center;
  gap: 3px;
}
.home-new-sub-page.assets-library-figma .works-lib-grid::-webkit-scrollbar {
  display: none;
  width: 0;
  height: 0;
}
.home-new-sub-page.works-library-figma .works-lib-grid {
  flex: 0 0 auto;
  width: 100%;
  grid-auto-rows: max-content;
  align-content: start;
}
`

registerGlobalStyle('styles/base/gallery-page-base-styles', OwnStyles)
