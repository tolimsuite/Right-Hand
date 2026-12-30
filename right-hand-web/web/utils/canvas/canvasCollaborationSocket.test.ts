import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { canvasCollaborationWebsocketUrl } from './canvasCollaborationSocket'
import { resolveCanvasApiUrl } from './canvasApiClient'

const PREFIX = '/apis/right-hand.tolim.cn/v1'
const savedEnv: Record<string, string | undefined> = {}

beforeEach(() => {
  for (const key of ['NODE_ENV', 'NEXT_PUBLIC_CANVAS_API_BASE_URL', 'AID_DEV_WS_PROXY', 'AID_DEV_WS_PROXY_PORT', 'AID_DEV_PROXY_TARGET']) {
    savedEnv[key] = process.env[key]
  }
  delete process.env.NEXT_PUBLIC_CANVAS_API_BASE_URL
  delete process.env.AID_DEV_WS_PROXY_PORT
  vi.stubGlobal('window', {
    location: {
      protocol: 'http:',
      host: '127.0.0.1:18088',
      origin: 'http://127.0.0.1:18088',
      href: 'http://127.0.0.1:18088/create/studio?projectId=423',
      pathname: '/create/studio',
      search: '?projectId=423',
      hash: ''
    }
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  for (const [key, value] of Object.entries(savedEnv)) {
    if (value === undefined) delete process.env[key]
    else process.env[key] = value
  }
})

describe('canvasCollaborationWebsocketUrl', () => {
  it('builds one production API prefix for prefixed and unprefixed ticket paths', () => {
    for (const path of [
      `${PREFIX}/ws/canvas?ticket=tok.1`,
      '/ws/canvas?ticket=tok.1',
      `${PREFIX}${PREFIX}/ws/canvas?ticket=tok.1`
    ]) {
      expect(canvasCollaborationWebsocketUrl(path, {
        nodeEnv: 'production',
        pageHref: 'http://127.0.0.1:18088/create/studio?projectId=423'
      })).toBe(`ws://127.0.0.1:18088${PREFIX}/ws/canvas?ticket=tok.1`)
    }
  })

  it('preserves the existing development /url proxy path behavior', () => {
    expect(canvasCollaborationWebsocketUrl(`${PREFIX}/ws/canvas?ticket=tok.1`, {
      nodeEnv: 'development',
      pageHref: 'http://localhost:3100/create/studio'
    })).toBe(`ws://localhost:3100/url${PREFIX}/ws/canvas?ticket=tok.1`)
    expect(canvasCollaborationWebsocketUrl('/ws/canvas?ticket=tok.1', {
      nodeEnv: 'development',
      pageHref: 'http://localhost:3100/create/studio'
    })).toBe('ws://localhost:3100/url/ws/canvas?ticket=tok.1')
  })

  it('supports the canonical director signaling path without duplicating the API prefix', () => {
    expect(canvasCollaborationWebsocketUrl(`${PREFIX}/user/studio/director/virtual-camera/ws`, {
      nodeEnv: 'production',
      pageHref: 'http://127.0.0.1:18088/create/studio'
    })).toBe(`ws://127.0.0.1:18088${PREFIX}/user/studio/director/virtual-camera/ws`)
  })

  it('rejects arbitrary URLs and unrelated paths', () => {
    for (const path of [
      'wss://evil.example/ws/canvas?ticket=tok.1',
      'https://evil.example/ws/canvas',
      '//evil.example/ws/canvas',
      'javascript:alert(1)',
      '/admin',
      '/ws/../admin'
    ]) {
      expect(() => canvasCollaborationWebsocketUrl(path, { nodeEnv: 'production' })).toThrow('协作通道地址无效')
    }
  })
})

describe('resolveCanvasApiUrl', () => {
  it('produces a single API prefix for prefixed, unprefixed and legacy /api paths', () => {
    expect(resolveCanvasApiUrl(`${PREFIX}/ws/canvas?ticket=tok.1`)).toBe(`http://127.0.0.1:18088${PREFIX}/ws/canvas?ticket=tok.1`)
    expect(resolveCanvasApiUrl('/ws/canvas?ticket=tok.1')).toBe(`http://127.0.0.1:18088${PREFIX}/ws/canvas?ticket=tok.1`)
    expect(resolveCanvasApiUrl(`${PREFIX}${PREFIX}/ws/canvas?ticket=tok.1`)).toBe(`http://127.0.0.1:18088${PREFIX}/ws/canvas?ticket=tok.1`)
    expect(resolveCanvasApiUrl('/api/user/profile')).toBe(`http://127.0.0.1:18088${PREFIX}/user/profile`)
  })

  it('rejects absolute URL injection', () => {
    expect(() => resolveCanvasApiUrl('https://evil.example/steal')).toThrow('无效的接口路径')
  })
})
