import { afterEach, describe, expect, it, vi } from 'vitest'
import { inspectMediaUrl, requireSafeStudioMediaUrl, studioRemoteMediaUrlProblem } from './mediaUrlPolicy'

const localPage = { protocol: 'http:', hostname: '127.0.0.1', port: '3100' }

afterEach(() => {
  vi.unstubAllEnvs()
  vi.unstubAllGlobals()
})

describe('inspectMediaUrl local and public boundaries', () => {
  it('keeps relative, blob and safe data media URLs local', () => {
    for (const value of [
      '/profile/upload/a.png',
      './a.mp4',
      '../a.mp3',
      'blob:http://127.0.0.1:3100/abc',
      'data:image/png;base64,AAAA',
      'data:video/mp4;base64,AAAA',
      'data:audio/mpeg;base64,AAAA'
    ]) {
      expect(inspectMediaUrl(value, { location: localPage })).toEqual({ allowed: true, kind: 'local' })
    }
    expect(inspectMediaUrl('data:text/html,<script>alert(1)</script>', { location: localPage }).allowed).toBe(false)
  })

  it('allows public HTTP(S) media in every mode', () => {
    expect(inspectMediaUrl('https://media.example.com/a.mp4', { location: null }))
      .toEqual({ allowed: true, kind: 'public-http' })
    expect(inspectMediaUrl('https://media.example.com/a.mp4', { location: localPage, strict: true }))
      .toEqual({ allowed: true, kind: 'public-http' })
  })

  it('blocks loopback and private addresses without a browser page context', () => {
    for (const value of [
      'http://127.0.0.1:8080/profile/a.mp4',
      'http://localhost:8080/profile/a.mp3',
      'http://[::1]:8080/profile/a.mp4',
      'http://10.0.0.5/a.mp4',
      'http://172.16.0.1/a.mp4',
      'http://192.168.1.20/a.mp4',
      'http://169.254.169.254/latest/meta-data/',
      'http://[fd00::1]/a.mp4',
      'http://[fe80::1]/a.mp4',
      'http://100.64.0.1/a.mp4',
      'http://198.18.0.1/a.mp4',
      'http://0.0.0.0/a.mp4',
      'http://224.0.0.1/a.mp4'
    ]) {
      const decision = inspectMediaUrl(value, { location: null })
      expect(decision.allowed, value).toBe(false)
      if (!decision.allowed) expect(decision.reason).toBe('不允许访问本机或私网媒体地址')
    }
  })

  it('rejects credential URLs, non-HTTP(S) protocols and invalid values', () => {
    expect(inspectMediaUrl('http://user:pass@media.example.com/a.mp4', { location: localPage }).allowed).toBe(false)
    expect(inspectMediaUrl('http://user:pass@127.0.0.1:8080/a.mp4', { location: localPage }).allowed).toBe(false)
    expect(inspectMediaUrl('ftp://127.0.0.1/a.mp4', { location: localPage }).allowed).toBe(false)
    expect(inspectMediaUrl('javascript:alert(1)', { location: localPage }).allowed).toBe(false)
    expect(inspectMediaUrl('not a url', { location: localPage }).allowed).toBe(false)
    expect(inspectMediaUrl('', { location: localPage }).allowed).toBe(false)
  })
})

describe('inspectMediaUrl loopback dev exception', () => {
  it('allows same-protocol loopback targets from a loopback dev page', () => {
    for (const value of [
      'http://127.0.0.1:8080/profile/upload/a.mp4',
      'http://localhost:8080/profile/upload/a.mp3',
      'http://[::1]:8080/profile/upload/a.mp4',
      'http://127.0.0.1:3100/same-origin.mp4'
    ]) {
      expect(inspectMediaUrl(value, { location: localPage }), value)
        .toEqual({ allowed: true, kind: 'loopback-dev' })
    }

    const localhostPage = { protocol: 'http:', hostname: 'localhost', port: '3100' }
    expect(inspectMediaUrl('http://127.0.0.1:8080/a.mp4', { location: localhostPage }).allowed).toBe(true)

    const ipv6Page = { protocol: 'http:', hostname: '[::1]', port: '3100' }
    expect(inspectMediaUrl('http://[::1]:8080/a.mp3', { location: ipv6Page }).allowed).toBe(true)

    const httpsPage = { protocol: 'https:', hostname: 'localhost', port: '3443' }
    expect(inspectMediaUrl('https://[::1]:8443/a.mp4', { location: httpsPage }).allowed).toBe(true)

    expect(inspectMediaUrl('http://localhost.evil.example:8080/a.mp4', { location: localPage }))
      .toEqual({ allowed: true, kind: 'public-http' })
  })

  it('rejects private, link-local, metadata, alias and protocol-mismatch targets on a loopback page', () => {
    for (const value of [
      'http://10.0.0.5:8080/a.mp4',
      'http://172.16.0.1:8080/a.mp4',
      'http://192.168.1.20:8080/a.mp4',
      'http://169.254.169.254:8080/latest/meta-data/',
      'http://[fc00::1]:8080/a.mp4',
      'http://[fd12::1]:8080/a.mp4',
      'http://[fe80::1]:8080/a.mp4',
      'http://127.0.0.2:8080/a.mp4',
      'http://foo.localhost:8080/a.mp4',
      'http://evil.localhost:8080/a.mp4',
      'http://[::ffff:127.0.0.1]:8080/a.mp4',
      'https://127.0.0.1:8080/a.mp4'
    ]) {
      expect(inspectMediaUrl(value, { location: localPage }).allowed, value).toBe(false)
    }

    const httpsPage = { protocol: 'https:', hostname: '127.0.0.1', port: '3443' }
    expect(inspectMediaUrl('http://127.0.0.1:8080/a.mp4', { location: httpsPage }).allowed).toBe(false)
  })

  it('requires an explicit target port unless the target is the same loopback endpoint', () => {
    expect(inspectMediaUrl('http://127.0.0.1/a.mp4', { location: localPage }).allowed).toBe(false)

    const defaultPortPage = { protocol: 'http:', hostname: 'localhost', port: '' }
    expect(inspectMediaUrl('http://localhost/a.mp4', { location: defaultPortPage }).allowed).toBe(true)
    expect(inspectMediaUrl('http://127.0.0.1/a.mp4', { location: defaultPortPage }).allowed).toBe(false)
  })

  it('does not open loopback for non-loopback or non-HTTP(S) page origins', () => {
    for (const location of [
      { protocol: 'https:', hostname: 'app.example.com', port: '' },
      { protocol: 'http:', hostname: '192.168.1.20', port: '3100' },
      { protocol: 'http:', hostname: '127.0.0.2', port: '3100' },
      { protocol: 'http:', hostname: 'localhost.evil.example', port: '3100' },
      { protocol: 'file:', hostname: '', port: '' }
    ]) {
      expect(inspectMediaUrl('http://127.0.0.1:8080/a.mp4', { location }).allowed, JSON.stringify(location)).toBe(false)
    }
  })

  it('stays strict in production builds, strict env mode and explicit strict calls', () => {
    vi.stubEnv('NODE_ENV', 'production')
    expect(inspectMediaUrl('http://127.0.0.1:8080/a.mp4', { location: localPage }).allowed).toBe(false)
    vi.unstubAllEnvs()

    vi.stubEnv('NEXT_PUBLIC_MEDIA_URL_STRICT', '1')
    expect(inspectMediaUrl('http://127.0.0.1:8080/a.mp4', { location: localPage }).allowed).toBe(false)
    vi.unstubAllEnvs()

    vi.stubEnv('NEXT_PUBLIC_MEDIA_URL_STRICT', 'true')
    expect(inspectMediaUrl('http://127.0.0.1:8080/a.mp4', { location: localPage }).allowed).toBe(false)
    vi.unstubAllEnvs()

    vi.stubEnv('NEXT_PUBLIC_MEDIA_URL_STRICT', '0')
    expect(inspectMediaUrl('http://127.0.0.1:8080/a.mp4', { location: localPage }).allowed).toBe(true)
    vi.unstubAllEnvs()

    expect(inspectMediaUrl('http://127.0.0.1:8080/a.mp4', { location: localPage, strict: true }).allowed).toBe(false)
  })

  it('reads window.location for default callers and exposes strict helpers', () => {
    vi.stubEnv('NODE_ENV', 'development')
    vi.stubGlobal('window', { location: localPage })

    expect(inspectMediaUrl('http://127.0.0.1:8080/profile/audio.mp3'))
      .toEqual({ allowed: true, kind: 'loopback-dev' })
    expect(studioRemoteMediaUrlProblem('http://127.0.0.1:8080/profile/audio.mp3')).toBeNull()
    expect(requireSafeStudioMediaUrl('http://127.0.0.1:8080/profile/audio.mp3'))
      .toBe('http://127.0.0.1:8080/profile/audio.mp3')

    vi.stubGlobal('window', { location: { protocol: 'https:', hostname: 'app.example.com', port: '' } })
    expect(inspectMediaUrl('http://127.0.0.1:8080/profile/audio.mp3').allowed).toBe(false)
    expect(studioRemoteMediaUrlProblem('http://127.0.0.1:8080/profile/audio.mp3'))
      .toBe('不允许访问本机或私网媒体地址')
    expect(() => requireSafeStudioMediaUrl('http://127.0.0.1:8080/profile/audio.mp3'))
      .toThrow('不允许访问本机或私网媒体地址')
  })
})
