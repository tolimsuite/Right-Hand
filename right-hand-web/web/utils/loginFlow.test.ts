import { describe, expect, it } from 'vitest'
import { resolveLoginPageIntent } from './loginFlow'

describe('resolveLoginPageIntent', () => {
  it('keeps the logged-out page in logged-out state even without a local token', () => {
    expect(resolveLoginPageIntent({ loggedOut: true, hasToken: false, hasCallbackToken: false })).toBe('logged-out')
  })

  it('never auto-starts OIDC login on the logged-out page even if a stale token remains', () => {
    expect(resolveLoginPageIntent({ loggedOut: true, hasToken: true, hasCallbackToken: false })).toBe('logged-out')
  })

  it('waits for AppBootstrap to consume a callback token', () => {
    expect(resolveLoginPageIntent({ loggedOut: false, hasToken: false, hasCallbackToken: true })).toBe('await-callback')
  })

  it('restores an existing session and starts OIDC only for a normal unauthenticated login visit', () => {
    expect(resolveLoginPageIntent({ loggedOut: false, hasToken: true, hasCallbackToken: false })).toBe('restore-token')
    expect(resolveLoginPageIntent({ loggedOut: false, hasToken: false, hasCallbackToken: false })).toBe('start-login')
  })
})
