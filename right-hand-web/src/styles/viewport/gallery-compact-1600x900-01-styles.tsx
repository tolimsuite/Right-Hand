import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
@media (max-width: 1600px) and (max-height: 900px) {
  :is(html.layout-home-new, html.app-shell-create) {
    --hn-c-btn-h: 30px;
    --hn-c-btn-h-sm: 28px;
    --hn-c-btn-fs: 13px;
    --hn-c-btn-fs-lg: 14px;
    --hn-c-btn-pad-x: 20px;
    --hn-c-btn-pad-y: 6px;
    --hn-c-input-h: 30px;
    --hn-c-input-fs: 13px;
    --hn-c-icon-sm: 14px;
    --hn-c-icon-md: 16px;
    --hn-c-fs-xs: 12Px;
    --hn-c-fs-sm: 12Px;
    --hn-c-fs-base: 13px;
    --hn-c-fs-md: 14px;
    --hn-c-fs-lg: 15px;
    --hn-c-fs-xl: 18px;
    --hn-c-fs-title: 20px;
    --hn-c-fs-page-title: 16px;
    --hn-c-fs-stat: 26px;
    --hn-c-gap: 10px;
    --hn-c-gap-md: 12px;
    --hn-c-gap-lg: 16px;
    --hn-c-page-pad-y: 16px;
    --hn-c-page-pad-x: 20px;
    --hn-c-section-mb: 14px;
    --hn-c-grid-gap: 12px;
    --hn-c-radius: 8px;
    --hn-c-card-cover-min: 130px;
    --hn-c-card-cover-max: 142px;
    --hn-c-card-row-min: 220px;
    --hn-c-cover-btn: 28px;
    --home-gallery-cover-ratio: 16 / 10;
    --hn-c-gallery-body-pad: 8px 10px 9px;
    --hn-c-gallery-title-mb: 6px;
    --hn-c-gallery-stats-gap: 4px;
    --hn-c-hero-h: auto;
  }
  :is(html.layout-home-new, html.app-shell-create) .home-new-sub-page {
    padding: var(--hn-c-page-pad-y) var(--hn-c-page-pad-x) var(--hn-c-page-pad-x);
  }
  :is(html.layout-home-new, html.app-shell-create) .works-lib-header {
    margin-bottom: var(--hn-c-gap-lg);
    gap: var(--hn-c-gap-md);
  }
  :is(html.layout-home-new, html.app-shell-create) .works-lib-header__title {
    font-size: var(--hn-c-fs-page-title);
  }
  :is(html.layout-home-new, html.app-shell-create) .works-lib-stats {
    gap: var(--hn-c-gap-md);
    margin-bottom: var(--hn-c-gap-lg);
  }
  :is(html.layout-home-new, html.app-shell-create) .works-lib-stat-card {
    width: 220px;
    height: 96px;
    padding: 12px 14px 10px;
    border-radius: var(--hn-c-radius);
  }
  :is(html.layout-home-new, html.app-shell-create) .works-lib-stat-card__label {
    font-size: var(--hn-c-fs-md);
  }
  :is(html.layout-home-new, html.app-shell-create) .works-lib-stat-card__value {
    font-size: var(--hn-c-fs-stat);
  }
  :is(html.layout-home-new, html.app-shell-create) .works-lib-toolbar {
    gap: var(--hn-c-gap-lg);
    margin-bottom: var(--hn-c-gap-lg);
    height: var(--hn-c-input-h);
  }
  :is(html.layout-home-new, html.app-shell-create) .works-lib-type-tabs {
    border-radius: 8px;
  }
  :is(html.layout-home-new, html.app-shell-create) .works-lib-type-tabs__btn {
    height: var(--hn-c-input-h);
    padding: 0 14px;
    font-size: var(--hn-c-input-fs);
    border-radius: 6px;
  }
  :is(html.layout-home-new, html.app-shell-create) .works-lib-search {
    min-width: 160px;
    height: var(--hn-c-input-h);
    padding: 0 12px;
    gap: 8px;
    border-radius: 8px;
  }
  :is(html.layout-home-new, html.app-shell-create) .works-lib-search__ico {
    font-size: var(--hn-c-icon-sm);
  }
  :is(html.layout-home-new, html.app-shell-create) .works-lib-search__input {
    font-size: var(--hn-c-input-fs);
  }
  :is(html.layout-home-new, html.app-shell-create) .works-lib-grid {
    gap: var(--hn-c-grid-gap);
    grid-auto-rows: max-content;
    --works-lib-body-h: 60px;
  }
  :is(html.layout-home-new, html.app-shell-create) .works-lib-card {
    border-radius: var(--hn-c-radius);
  }
  :is(html.layout-home-new, html.app-shell-create) .works-lib-card__cover {
    aspect-ratio: 16 / 10;
    height: auto;
    min-height: unset;
    max-height: min(200px, 42vw);
  }
  :is(html.layout-home-new, html.app-shell-create) .works-lib-add-card__sizer {
    aspect-ratio: 16 / 10;
    max-height: min(200px, 42vw);
  }
  :is(html.layout-home-new, html.app-shell-create) .works-lib-add-card__cover {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    aspect-ratio: auto;
    max-height: none;
    min-height: 0;
  }
}
`

registerGlobalStyle('styles/viewport/gallery-compact-1600x900-01-styles', OwnStyles)
