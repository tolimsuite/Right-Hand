import { describe, expect, it, vi } from 'vitest'
import { performFullLogout, type FullLogoutOptions } from './logoutFlow'

function createOptions(overrides: Partial<FullLogoutOptions> = {}) {
  const calls: string[] = []
  const options: FullLogoutOptions = {
    authLogout: vi.fn(async () => { calls.push('authLogout') }),
    markLoggedOut: vi.fn(() => { calls.push('markLoggedOut') }),
    clearLocalSession: vi.fn(() => { calls.push('clearLocalSession') }),
    startBrainIdLogout: vi.fn(() => { calls.push('startBrainIdLogout'); return false }),
    goLoggedOut: vi.fn(() => { calls.push('goLoggedOut') }),
    ...overrides
  }
  return { calls, options }
}

describe('performFullLogout', () => {
  it('clears the server token, local session, and leaves through BrainID logout', async () => {
    const { calls, options } = createOptions()
    vi.mocked(options.startBrainIdLogout).mockImplementation(() => {
      calls.push('startBrainIdLogout')
      return true
    })

    await performFullLogout(options)

    expect(calls).toEqual(['authLogout', 'markLoggedOut', 'clearLocalSession', 'startBrainIdLogout'])
    expect(options.goLoggedOut).not.toHaveBeenCalled()
  })

  it('still clears the local session and leaves when server logout fails', async () => {
    const { calls, options } = createOptions({
      authLogout: vi.fn(async () => { throw new Error('token expired') })
    })

    await performFullLogout(options)

    expect(calls).toEqual(['markLoggedOut', 'clearLocalSession', 'startBrainIdLogout', 'goLoggedOut'])
  })

  it('falls back to the logged-out route when no BrainID logout URL is configured', async () => {
    const { calls, options } = createOptions()

    await performFullLogout(options)

    expect(calls).toEqual(['authLogout', 'markLoggedOut', 'clearLocalSession', 'startBrainIdLogout', 'goLoggedOut'])
  })
})
