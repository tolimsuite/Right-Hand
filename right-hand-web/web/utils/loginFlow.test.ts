import { describe, expect, it } from 'vitest'
import { resolveLoginPageIntent } from './loginFlow'

describe('resolveLoginPageIntent', () => {
  it('auto-starts BrainID login after logout instead of showing a logged-out page', () => {
    expect(resolveLoginPageIntent({ loggedOut: true, hasToken: false, hasCallbackToken: false })).toBe('start-login')
  })

  it('ignores a stale local token after logout and starts a fresh login', () => {
    expect(resolveLoginPageIntent({ loggedOut: true, hasToken: true, hasCallbackToken: false })).toBe('start-login')
  })

  it('waits for AppBootstrap to consume a callback token', () => {
    expect(resolveLoginPageIntent({ loggedOut: false, hasToken: false, hasCallbackToken: true })).toBe('await-callback')
    expect(resolveLoginPageIntent({ loggedOut: true, hasToken: false, hasCallbackToken: true })).toBe('await-callback')
  })

  it('restores an existing session and starts OIDC only for a normal unauthenticated login visit', () => {
    expect(resolveLoginPageIntent({ loggedOut: false, hasToken: true, hasCallbackToken: false })).toBe('restore-token')
    expect(resolveLoginPageIntent({ loggedOut: false, hasToken: false, hasCallbackToken: false })).toBe('start-login')
  })
})
