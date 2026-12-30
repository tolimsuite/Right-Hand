import { describe, expect, it } from 'vitest'
import {
  normalizeRelativeWebsocketPath,
  normalizeRightHandApiPath,
  parseNotificationWebsocketPath,
  parseWebsocketTicketPath
} from './rightHandRealtimePath'

const PREFIX = '/apis/right-hand.tolim.cn/v1'

describe('rightHandRealtimePath normalization', () => {
  it('strips one or repeated API prefixes while preserving the query string', () => {
    expect(normalizeRightHandApiPath(`${PREFIX}/ws/canvas?ticket=abc`)).toBe('/ws/canvas?ticket=abc')
    expect(normalizeRightHandApiPath('/ws/canvas?ticket=abc')).toBe('/ws/canvas?ticket=abc')
    expect(normalizeRightHandApiPath(`${PREFIX}${PREFIX}/ws/canvas?ticket=abc`)).toBe('/ws/canvas?ticket=abc')
    expect(normalizeRightHandApiPath('/api/user/profile?x=1')).toBe('/user/profile?x=1')
    expect(normalizeRelativeWebsocketPath(`${PREFIX}/ws/canvas?ticket=abc`)).toBe(`${PREFIX}/ws/canvas?ticket=abc`)
  })

  it('rejects absolute, protocol-relative and traversal paths', () => {
    for (const value of [
      'wss://evil.example/ws/canvas?ticket=abc',
      'https://evil.example/ws/canvas',
      '//evil.example/ws/canvas',
      'javascript:alert(1)',
      '/ws/../admin',
      '/ws/canvas#fragment',
      ''
    ]) {
      expect(normalizeRightHandApiPath(value)).toBeNull()
    }
  })
})

describe('parseWebsocketTicketPath', () => {
  it('accepts assistant ticket paths with or without the API prefix', () => {
    for (const path of [
      `${PREFIX}/ws/canvas/assistant?ticket=tok.1`,
      '/ws/canvas/assistant?ticket=tok.1'
    ]) {
      expect(parseWebsocketTicketPath(path, '/ws/canvas/assistant')).toEqual({
        normalizedPath: '/ws/canvas/assistant?ticket=tok.1',
        relativePath: path,
        ticket: 'tok.1'
      })
    }
  })

  it('rejects wrong endpoints, extra query parameters and malformed ticket values', () => {
    expect(parseWebsocketTicketPath(`${PREFIX}/ws/canvas?ticket=tok.1`, '/ws/canvas/assistant')).toBeNull()
    expect(parseWebsocketTicketPath(`${PREFIX}/ws/canvas/assistant?ticket=tok.1&x=2`, '/ws/canvas/assistant')).toBeNull()
    expect(parseWebsocketTicketPath(`${PREFIX}/ws/canvas/assistant?ticket=tok%ZZ`, '/ws/canvas/assistant')).toBeNull()
    expect(parseWebsocketTicketPath('https://evil.example/ws/canvas/assistant?ticket=tok.1', '/ws/canvas/assistant')).toBeNull()
  })
})

describe('parseNotificationWebsocketPath', () => {
  it('accepts notification paths with or without the API prefix', () => {
    expect(parseNotificationWebsocketPath(`${PREFIX}/ws/notification`)).toEqual({
      normalizedPath: '/ws/notification',
      relativePath: `${PREFIX}/ws/notification`
    })
    expect(parseNotificationWebsocketPath('/ws/notification')).toEqual({
      normalizedPath: '/ws/notification',
      relativePath: '/ws/notification'
    })
  })

  it('rejects unrelated or unsafe notification paths', () => {
    expect(parseNotificationWebsocketPath(`${PREFIX}/ws/canvas`)).toBeNull()
    expect(parseNotificationWebsocketPath(`${PREFIX}/ws/notification?x=1`)).toBeNull()
    expect(parseNotificationWebsocketPath('wss://evil.example/ws/notification')).toBeNull()
  })
})
