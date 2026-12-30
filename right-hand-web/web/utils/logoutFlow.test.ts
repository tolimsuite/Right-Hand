import { describe, expect, it, vi } from 'vitest'
import { performFullLogout, type FullLogoutOptions } from './logoutFlow'

const LOGOUT_URL = 'http://127.0.0.1:2090/connect/logout?id_token_hint=redacted&client_id=right-hand-local-client'

function createOptions(overrides: Partial<FullLogoutOptions> = {}) {
  const calls: string[] = []
  const options: FullLogoutOptions = {
    resolveLogoutUrl: vi.fn(async () => { calls.push('resolveLogoutUrl'); return LOGOUT_URL }),
    authLogout: vi.fn(async () => { calls.push('authLogout') }),
    markLoggedOut: vi.fn(() => { calls.push('markLoggedOut') }),
    clearLocalSession: vi.fn(() => { calls.push('clearLocalSession') }),
    startBrainIdLogout: vi.fn((url: string) => { calls.push(`startBrainIdLogout:${url}`); return true }),
    goLoggedOut: vi.fn(() => { calls.push('goLoggedOut') }),
    ...overrides
  }
  return { calls, options }
}

describe('performFullLogout', () => {
  it('resolves the BrainID logout URL before clearing session and leaves through the end-session endpoint', async () => {
    const { calls, options } = createOptions()

    await performFullLogout(options)

    expect(calls).toEqual([
      'resolveLogoutUrl',
      'authLogout',
      'markLoggedOut',
      'clearLocalSession',
      `startBrainIdLogout:${LOGOUT_URL}`
    ])
    expect(options.startBrainIdLogout).toHaveBeenCalledWith(LOGOUT_URL)
    expect(options.goLoggedOut).not.toHaveBeenCalled()
  })

  it('still clears the local session and leaves through BrainID when server logout fails', async () => {
    const { calls, options } = createOptions({
      authLogout: vi.fn(async () => { calls.push('authLogout'); throw new Error('token expired') })
    })

    await performFullLogout(options)

    expect(calls).toEqual([
      'resolveLogoutUrl',
      'authLogout',
      'markLoggedOut',
      'clearLocalSession',
      `startBrainIdLogout:${LOGOUT_URL}`
    ])
  })

  it('falls back to the local logged-out page without starting a new login when URL lookup fails', async () => {
    const { calls, options } = createOptions({
      resolveLogoutUrl: vi.fn(async () => { calls.push('resolveLogoutUrl'); throw new Error('backend unavailable') })
    })

    await performFullLogout(options)

    expect(calls).toEqual([
      'resolveLogoutUrl',
      'authLogout',
      'markLoggedOut',
      'clearLocalSession',
      'goLoggedOut'
    ])
  })

  it('falls back to the logged-out route when no BrainID logout URL is returned', async () => {
    const { calls, options } = createOptions({
      resolveLogoutUrl: vi.fn(async () => { calls.push('resolveLogoutUrl'); return null })
    })

    await performFullLogout(options)

    expect(calls).toEqual([
      'resolveLogoutUrl',
      'authLogout',
      'markLoggedOut',
      'clearLocalSession',
      'goLoggedOut'
    ])
  })
})
