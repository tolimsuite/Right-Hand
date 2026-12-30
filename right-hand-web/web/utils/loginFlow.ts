export type LoginPageIntent = 'logged-out' | 'await-callback' | 'restore-token' | 'start-login'

export function resolveLoginPageIntent(input: {
  loggedOut: boolean
  hasToken: boolean
  hasCallbackToken: boolean
}): LoginPageIntent {
  if (input.loggedOut) return 'logged-out'
  if (input.hasCallbackToken) return 'await-callback'
  if (input.hasToken) return 'restore-token'
  return 'start-login'
}
