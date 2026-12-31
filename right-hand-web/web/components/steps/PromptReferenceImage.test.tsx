import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { PromptReferenceImage } from './PromptReferenceImage'

afterEach(() => {
  vi.unstubAllEnvs()
})

describe('PromptReferenceImage', () => {
  it('renders profile dictionary images through the shared preview thumbnail with the legacy classes', () => {
    const html = renderToStaticMarkup(createElement(PromptReferenceImage, {
      src: '/aid/storyboard/img/2026/06/07/angle.png',
      label: '平视'
    }))
    expect(html).toContain('src="/profile/aid/storyboard/img/2026/06/07/angle.thumb.jpg"')
    expect(html).toContain('option-thumb-img')
    expect(html).toContain('setting-select-option-thumb__shimmer')
  })

  it('renders video dictionary covers with the shared thumbnail poster and preload none', () => {
    const html = renderToStaticMarkup(createElement(PromptReferenceImage, {
      src: '/aid/storyboard/img/2026/06/07/固定机位.mp4',
      label: '固定机位'
    }))
    expect(html).toContain('<video')
    expect(html).toContain('poster="/profile/aid/storyboard/img/2026/06/07/固定机位.thumb.jpg"')
    expect(html).toContain('preload="none"')
    expect(html).toContain('option-thumb-img')
    expect(html).not.toContain('<img')
  })

  it('normalizes legacy /aid paths once in development without a duplicated /url prefix', () => {
    vi.stubEnv('NODE_ENV', 'development')
    const html = renderToStaticMarkup(createElement(PromptReferenceImage, {
      src: '/aid/storyboard/img/2026/06/07/8_05%20广角.jpg',
      label: '广角'
    }))
    expect(html).toContain('src="/url/profile/aid/storyboard/img/2026/06/07/8_05%20广角.thumb.jpg"')
    expect(html).not.toContain('/url/url/')
  })
})
