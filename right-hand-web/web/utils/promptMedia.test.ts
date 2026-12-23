import { afterEach, describe, expect, it, vi } from 'vitest'
import { resolvePromptMediaUrl } from './promptMedia'

describe('resolvePromptMediaUrl', () => {
  afterEach(() => {
    vi.unstubAllEnvs()
  })

  it('routes RightHand profile and legacy prompt covers through the dev proxy', () => {
    vi.stubEnv('NODE_ENV', 'development')
    expect(resolvePromptMediaUrl('/profile/aid/storyboard/img/a%20b.jpg'))
      .toBe('/url/profile/aid/storyboard/img/a%20b.jpg')
    expect(resolvePromptMediaUrl('/aid/storyboard/video/demo.mp4'))
      .toBe('/url/profile/aid/storyboard/video/demo.mp4')
  })

  it('keeps production profile paths and leaves external media URLs untouched', () => {
    vi.stubEnv('NODE_ENV', 'production')
    expect(resolvePromptMediaUrl('/profile/aid/storyboard/img/a.jpg'))
      .toBe('/profile/aid/storyboard/img/a.jpg')
    expect(resolvePromptMediaUrl('https://media.example.test/a.jpg'))
      .toBe('https://media.example.test/a.jpg')
  })

  it('returns an empty value for a missing cover', () => {
    expect(resolvePromptMediaUrl('')).toBe('')
  })
})
