export type LoginPageIntent = 'await-callback' | 'restore-token' | 'start-login'

export function resolveLoginPageIntent(input: {
  loggedOut: boolean
  hasToken: boolean
  hasCallbackToken: boolean
}): LoginPageIntent {
  if (input.hasCallbackToken) return 'await-callback'
  if (input.loggedOut) return 'start-login'
  if (input.hasToken) return 'restore-token'
  return 'start-login'
}
