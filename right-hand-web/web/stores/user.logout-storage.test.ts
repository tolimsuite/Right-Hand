import { afterEach, describe, expect, it, vi } from 'vitest'

function memoryStorage(seed: Record<string, string> = {}) {
  const values = new Map(Object.entries(seed))
  return { values, getItem: (key: string) => values.get(key) ?? null, setItem: (key: string, value: string) => { values.set(key, value) }, removeItem: (key: string) => { values.delete(key) } }
}

afterEach(() => vi.unstubAllGlobals())

describe('logout cleanup', () => {
  it('removes both legacy and new canvas gateway credentials on logout', async () => {
    const storage = memoryStorage({
      'aid-canvas-gateway-auth': 'legacy-credential',
      'right-hand-canvas-gateway-auth': 'current-credential',
      'auth:login-channel:v1': 'password',
      'token': 'token-value',
      'user-info': '{}'
    })
    vi.stubGlobal('window', { location: { protocol: 'http:', host: 'localhost' } })
    vi.stubGlobal('localStorage', storage)
    const { useUserStore } = await import('~/stores/user')
    useUserStore.setState({ token: 'token-value', user: { id: 1 } as never })
    useUserStore.getState().logout()
    expect(storage.values.has('aid-canvas-gateway-auth')).toBe(false)
    expect(storage.values.has('right-hand-canvas-gateway-auth')).toBe(false)
    expect(storage.values.has('token')).toBe(false)
    expect(storage.values.has('user-info')).toBe(false)
  })
})
