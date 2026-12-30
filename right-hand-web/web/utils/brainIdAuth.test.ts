import { afterEach, describe, expect, it, vi } from 'vitest'

const mockedAuthBrainIdLogoutUrl = vi.hoisted(() => vi.fn())
vi.mock('~/utils/business/auth', () => ({
  authBrainIdLogoutUrl: mockedAuthBrainIdLogoutUrl
}))

import {
  buildBrainIdLogoutReturnTo,
  forwardBrainIdTokenToAdmin,
  resolveBrainIdLogoutUrl,
  startBrainIdLogin,
  startBrainIdLogout
} from './brainIdAuth'

function createCookieJar(initial: Record<string, string>) {
  const values = new Map(Object.entries(initial))
  return {
    read() {
      return [...values.entries()].map(([name, value]) => `${name}=${value}`).join('; ')
    },
    write(raw: string) {
      const [pair, ...attributes] = raw.split(';').map((part) => part.trim())
      const separator = pair.indexOf('=')
      if (separator < 0) return
      const name = pair.slice(0, separator)
      const value = pair.slice(separator + 1)
      if (attributes.some((attribute) => attribute.toLowerCase() === 'max-age=0')) {
        values.delete(name)
      } else {
        values.set(name, value)
      }
    },
    get(name: string) {
      return values.get(name)
    },
    has(name: string) {
      return values.has(name)
    }
  }
}

function stubBrowser(initialCookies: Record<string, string> = {}) {
  const cookies = createCookieJar(initialCookies)
  const assigned: string[] = []
  const sessionValues = new Map<string, string>()
  const location = {
    protocol: 'http:',
    host: '127.0.0.1:18088',
    origin: 'http://127.0.0.1:18088',
    pathname: '/create/studio',
    search: '?studioMode=free',
    hash: '',
    href: 'http://127.0.0.1:18088/create/studio?studioMode=free',
    assign: (url: string) => assigned.push(url)
  }
  const sessionStorage = {
    getItem: (key: string) => sessionValues.get(key) ?? null,
    setItem: (key: string, value: string) => sessionValues.set(key, value),
    removeItem: (key: string) => sessionValues.delete(key)
  }
  vi.stubGlobal('document', {
    get cookie() {
      return cookies.read()
    },
    set cookie(raw: string) {
      cookies.write(raw)
    }
  })
  vi.stubGlobal('sessionStorage', sessionStorage)
  vi.stubGlobal('window', {
    location,
    history: { state: null, replaceState: vi.fn() },
    sessionStorage
  })
  return { cookies, assigned, sessionValues }
}

describe('BrainID auth and logout URLs', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.clearAllMocks()
    delete process.env.NEXT_PUBLIC_BRAINID_LOGIN_URL
  })

  it('builds the registered web logged-out return URL', () => {
    expect(buildBrainIdLogoutReturnTo('http://127.0.0.1:18088')).toBe(
      'http://127.0.0.1:18088/login?loggedOut=1'
    )
    expect(buildBrainIdLogoutReturnTo('http://127.0.0.1:18088/')).toBe(
      'http://127.0.0.1:18088/login?loggedOut=1'
    )
  })

  it('resolves the BrainID end-session URL from the authenticated backend endpoint', async () => {
    stubBrowser({ 'RightHand-Sso-Target': 'web' })
    const logoutUrl = 'http://127.0.0.1:2090/connect/logout?id_token_hint=redacted&client_id=right-hand-local-client&post_logout_redirect_uri=http%3A%2F%2F127.0.0.1%3A18088%2Flogin%3FloggedOut%3D1'
    mockedAuthBrainIdLogoutUrl.mockResolvedValue(logoutUrl)

    await expect(resolveBrainIdLogoutUrl()).resolves.toBe(logoutUrl)
    expect(mockedAuthBrainIdLogoutUrl).toHaveBeenCalledWith(
      'http://127.0.0.1:18088/login?loggedOut=1'
    )
  })

  it('returns null when the backend cannot produce a logout URL', async () => {
    stubBrowser()
    mockedAuthBrainIdLogoutUrl.mockRejectedValue(new Error('backend unavailable'))
    await expect(resolveBrainIdLogoutUrl()).resolves.toBeNull()
    mockedAuthBrainIdLogoutUrl.mockResolvedValue('javascript:alert(1)')
    await expect(resolveBrainIdLogoutUrl()).resolves.toBeNull()
  })

  it('keeps manual BrainID login working through the login entrance', () => {
    const { assigned, sessionValues } = stubBrowser()
    sessionValues.set('right-hand:logged-out', '1')

    startBrainIdLogin('/works')

    expect(assigned).toEqual(['http://127.0.0.1:18088/apis/right-hand.tolim.cn/v1/auth/brainid/login'])
    expect(sessionValues.get('right-hand:sso-return-to')).toBe('/works')
    expect(sessionValues.has('right-hand:logged-out')).toBe(false)
  })

  it('does not navigate when no logout URL is available', () => {
    const { assigned } = stubBrowser()
    expect(startBrainIdLogout(null)).toBe(false)
    expect(startBrainIdLogout('')).toBe(false)
    expect(startBrainIdLogout('/auth/brainid/login')).toBe(false)
    expect(assigned).toEqual([])
  })

  it('navigates to the BrainID end-session endpoint instead of the login entrance and clears handoff cookies', () => {
    const { cookies, assigned } = stubBrowser({
      'RightHand-Sso-Target': 'admin',
      'RightHand-Sso-Admin-Origin': 'http%3A%2F%2F127.0.0.1%3A18088',
      'RightHand-Sso-Admin-Path': '%2Fadmin%2F'
    })
    const logoutUrl = 'http://127.0.0.1:2090/connect/logout?id_token_hint=redacted&client_id=right-hand-local-client&post_logout_redirect_uri=http%3A%2F%2F127.0.0.1%3A18088%2Flogin%3FloggedOut%3D1'

    expect(startBrainIdLogout(logoutUrl)).toBe(true)
    expect(assigned).toEqual([logoutUrl])
    expect(assigned[0]).not.toContain('/auth/brainid/login')
    expect(cookies.has('RightHand-Sso-Target')).toBe(false)
    expect(cookies.has('RightHand-Sso-Admin-Origin')).toBe(false)
    expect(cookies.has('RightHand-Sso-Admin-Path')).toBe(false)
  })
})

describe('forwardBrainIdTokenToAdmin', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('writes Admin-Token, clears handoff cookies, and redirects to the admin target path', async () => {
    const cookies = createCookieJar({
      'RightHand-Sso-Target': 'admin',
      'RightHand-Sso-Admin-Origin': encodeURIComponent('http://127.0.0.1:18088'),
      'RightHand-Sso-Admin-Path': encodeURIComponent('/admin/system/user?page=1')
    })
    const replaced: string[] = []
    vi.stubGlobal('document', {
      get cookie() {
        return cookies.read()
      },
      set cookie(raw: string) {
        cookies.write(raw)
      }
    })
    vi.stubGlobal('window', {
      location: {
        replace: (url: string) => replaced.push(url)
      }
    })
    expect(forwardBrainIdTokenToAdmin('jwt.payload.signature')).toBe(true)
    expect(cookies.get('Admin-Token')).toBe(encodeURIComponent('jwt.payload.signature'))
    expect(cookies.has('RightHand-Sso-Target')).toBe(false)
    expect(cookies.has('RightHand-Sso-Admin-Origin')).toBe(false)
    expect(cookies.has('RightHand-Sso-Admin-Path')).toBe(false)
    expect(replaced).toEqual(['http://127.0.0.1:18088/admin/system/user?page=1'])
  })

  it('does not forward a web login when the handoff target is absent', async () => {
    const cookies = createCookieJar({})
    const replaced: string[] = []
    vi.stubGlobal('document', {
      get cookie() {
        return cookies.read()
      },
      set cookie(raw: string) {
        cookies.write(raw)
      }
    })
    vi.stubGlobal('window', {
      location: {
        replace: (url: string) => replaced.push(url)
      }
    })
    expect(forwardBrainIdTokenToAdmin('jwt.payload.signature')).toBe(false)
    expect(cookies.has('Admin-Token')).toBe(false)
    expect(replaced).toEqual([])
  })

  it('rejects unsafe admin target paths by falling back to the admin origin root', async () => {
    const cookies = createCookieJar({
      'RightHand-Sso-Target': 'admin',
      'RightHand-Sso-Admin-Origin': encodeURIComponent('http://127.0.0.1:18088'),
      'RightHand-Sso-Admin-Path': encodeURIComponent('//evil.example/steal')
    })
    const replaced: string[] = []
    vi.stubGlobal('document', {
      get cookie() {
        return cookies.read()
      },
      set cookie(raw: string) {
        cookies.write(raw)
      }
    })
    vi.stubGlobal('window', {
      location: {
        replace: (url: string) => replaced.push(url)
      }
    })
    expect(forwardBrainIdTokenToAdmin('jwt.payload.signature')).toBe(true)
    expect(cookies.has('RightHand-Sso-Admin-Path')).toBe(false)
    expect(replaced).toEqual(['http://127.0.0.1:18088/'])
  })
})
