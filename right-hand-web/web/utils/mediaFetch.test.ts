import { afterEach, describe, expect, it, vi } from 'vitest'
import { resolveMediaPlaybackUrl, resolveStudioVideoFilmstripSource } from './mediaFetch'

const localWindow = {
  location: { protocol: 'http:', hostname: '127.0.0.1', port: '3100', href: 'http://127.0.0.1:3100/create/studio' }
}
const publicWindow = {
  location: { protocol: 'https:', hostname: 'app.example.com', port: '', href: 'https://app.example.com/create/studio' }
}

afterEach(() => {
  vi.unstubAllEnvs()
  vi.unstubAllGlobals()
})

describe('resolveMediaPlaybackUrl', () => {
  it('returns local loopback video and audio URLs when the page runs on a loopback dev origin', () => {
    vi.stubEnv('NODE_ENV', 'development')
    vi.stubGlobal('window', localWindow)

    const video = 'http://127.0.0.1:8080/profile/upload/2026/12/28/demo.mp4'
    const audio = 'http://127.0.0.1:8080/profile/upload/2026/12/28/demo.mp3'
    expect(resolveMediaPlaybackUrl(video)).toBe(video)
    expect(resolveMediaPlaybackUrl(audio)).toBe(audio)
    expect(resolveMediaPlaybackUrl('/profile/upload/demo.png')).toBe('/profile/upload/demo.png')
  })

  it('keeps blocking loopback media from non-loopback origins and in SSR/node context', () => {
    vi.stubEnv('NODE_ENV', 'development')
    vi.stubGlobal('window', publicWindow)
    expect(resolveMediaPlaybackUrl('http://127.0.0.1:8080/profile/upload/demo.mp4')).toBe('')
    expect(resolveMediaPlaybackUrl('http://192.168.1.2:8080/profile/upload/demo.mp4')).toBe('')
    expect(resolveMediaPlaybackUrl('https://media.example.com/demo.mp4')).toBe('https://media.example.com/demo.mp4')

    vi.unstubAllGlobals()
    expect(resolveMediaPlaybackUrl('http://127.0.0.1:8080/profile/upload/demo.mp4')).toBe('')
  })

  it('keeps public CDN audio playable while blocking private LAN audio URLs', () => {
    vi.stubEnv('NODE_ENV', 'development')
    vi.stubGlobal('window', localWindow)
    const publicAudio = 'https://media.example.com/profile/upload/demo.mp3'
    expect(resolveMediaPlaybackUrl(publicAudio)).toBe(publicAudio)
    expect(resolveMediaPlaybackUrl('http://192.168.1.2:8080/profile/upload/demo.mp3')).toBe('')
    expect(resolveMediaPlaybackUrl('http://10.0.0.8:8080/profile/upload/demo.mp3')).toBe('')
  })

  it('keeps production builds and strict env mode blocking loopback even on a loopback page', () => {
    vi.stubGlobal('window', localWindow)
    vi.stubEnv('NODE_ENV', 'production')
    expect(resolveMediaPlaybackUrl('http://127.0.0.1:8080/profile/upload/demo.mp3')).toBe('')
    vi.unstubAllEnvs()

    vi.stubEnv('NODE_ENV', 'test')
    vi.stubEnv('NEXT_PUBLIC_MEDIA_URL_STRICT', '1')
    expect(resolveMediaPlaybackUrl('http://127.0.0.1:8080/profile/upload/demo.mp3')).toBe('')
  })

  it('still allows safe relative, blob and media data URLs and rejects dangerous data types', () => {
    vi.stubGlobal('window', publicWindow)
    expect(resolveMediaPlaybackUrl('/profile/a.png')).toBe('/profile/a.png')
    expect(resolveMediaPlaybackUrl('blob:https://app.example.com/id')).toBe('blob:https://app.example.com/id')
    expect(resolveMediaPlaybackUrl('data:audio/mpeg;base64,AAAA')).toBe('data:audio/mpeg;base64,AAAA')
    expect(resolveMediaPlaybackUrl('data:text/html,<script>alert(1)</script>')).toBe('')
    expect(resolveMediaPlaybackUrl('')).toBe('')
  })

  it('returns an empty string without throwing for malformed or policy-blocked URLs', () => {
    vi.stubGlobal('window', publicWindow)
    for (const value of [
      'not a url',
      'javascript:alert(1)',
      'data:text/html,<script>alert(1)</script>',
      'http://192.168.1.2:8080/demo.mp3'
    ]) {
      expect(() => resolveMediaPlaybackUrl(value)).not.toThrow()
      expect(resolveMediaPlaybackUrl(value)).toBe('')
    }
  })

  it('serves filmstrip sources from local loopback video in dev and marks cross-origin media', () => {
    vi.stubEnv('NODE_ENV', 'development')
    vi.stubGlobal('window', localWindow)
    const video = 'http://127.0.0.1:8080/profile/upload/demo.mp4'
    expect(resolveStudioVideoFilmstripSource(video)).toEqual({ src: video, crossOrigin: 'anonymous' })
  })
})
