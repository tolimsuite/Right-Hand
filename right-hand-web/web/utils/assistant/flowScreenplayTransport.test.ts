import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flowScreenplayTransport } from './flowScreenplayTransport'
import { previzAssistantWebsocketUrl } from '@/utils/previz/assistantTransport'

const PREFIX = '/apis/right-hand.tolim.cn/v1'
const savedEnv: Record<string, string | undefined> = {}

beforeEach(() => {
  for (const key of ['NODE_ENV', 'AID_DEV_WS_PROXY', 'AID_DEV_WS_PROXY_PORT', 'AID_DEV_PROXY_TARGET']) {
    savedEnv[key] = process.env[key]
  }
  vi.stubGlobal('window', {
    location: {
      protocol: 'http:',
      host: '127.0.0.1:18088',
      origin: 'http://127.0.0.1:18088',
      href: 'http://127.0.0.1:18088/create/story-script'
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

describe('flowScreenplayTransport.websocketUrl', () => {
  it('accepts prefixed and unprefixed assistant ticket paths in production with a single API prefix', () => {
    process.env.NODE_ENV = 'production'
    for (const path of [
      `${PREFIX}/ws/canvas/assistant?ticket=tok.1`,
      '/ws/canvas/assistant?ticket=tok.1'
    ]) {
      expect(flowScreenplayTransport.websocketUrl?.(path)).toBe(
        `ws://127.0.0.1:18088${PREFIX}/ws/canvas/assistant?ticket=tok.1`
      )
    }
  })

  it('keeps the development bridge port while preserving the supplied canonical path', () => {
    process.env.NODE_ENV = 'development'
    process.env.AID_DEV_WS_PROXY = '1'
    process.env.AID_DEV_WS_PROXY_PORT = '3015'
    expect(flowScreenplayTransport.websocketUrl?.(`${PREFIX}/ws/canvas/assistant?ticket=tok.1`)).toBe(
      `ws://127.0.0.1:3015${PREFIX}/ws/canvas/assistant?ticket=tok.1`
    )
  })

  it('rejects wrong endpoints and arbitrary URLs', () => {
    process.env.NODE_ENV = 'production'
    for (const path of [
      `${PREFIX}/ws/canvas?ticket=tok.1`,
      'https://evil.example/ws/canvas/assistant?ticket=tok.1',
      '//evil.example/ws/canvas/assistant?ticket=tok.1',
      `${PREFIX}/ws/canvas/assistant?ticket=tok.1&extra=1`
    ]) {
      expect(() => flowScreenplayTransport.websocketUrl?.(path)).toThrow('剧本实时连接入口无效')
    }
  })
})

describe('previzAssistantWebsocketUrl', () => {
  it('accepts prefixed and unprefixed previz ticket paths in production with one API prefix', () => {
    for (const path of [
      `${PREFIX}/ws/previz/assistant?ticket=tok.1`,
      '/ws/previz/assistant?ticket=tok.1'
    ]) {
      expect(previzAssistantWebsocketUrl(path, {
        nodeEnv: 'production',
        pageHref: 'http://127.0.0.1:18088/studio/virtual-camera'
      })).toBe(`ws://127.0.0.1:18088${PREFIX}/ws/previz/assistant?ticket=tok.1`)
    }
    expect(() => previzAssistantWebsocketUrl('https://evil.example/ws/previz/assistant?ticket=tok.1', {
      nodeEnv: 'production',
      pageHref: 'http://127.0.0.1:18088/'
    })).toThrow('三维实时连接入口无效')
  })
})
