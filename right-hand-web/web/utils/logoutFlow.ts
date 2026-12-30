export type FullLogoutOptions = {
  resolveLogoutUrl: () => Promise<string | null>
  authLogout: () => Promise<void>
  markLoggedOut: () => void
  clearLocalSession: () => void
  startBrainIdLogout: (logoutUrl: string) => boolean
  goLoggedOut: () => void
}

// Shared by every web shell so BrainID end-session is resolved while the token is still valid,
// then server token, local state, and the browser redirect are handled in order.
export async function performFullLogout(options: FullLogoutOptions): Promise<void> {
  let logoutUrl: string | null = null
  try {
    logoutUrl = await options.resolveLogoutUrl()
  } catch {
    // Falling back to the local logged-out page is safer than blocking logout on the URL lookup.
  }
  try {
    await options.authLogout()
  } catch {
    // A stale server token must never block clearing the local session and leaving BrainID.
  }
  options.markLoggedOut()
  options.clearLocalSession()
  if (logoutUrl && options.startBrainIdLogout(logoutUrl)) return
  options.goLoggedOut()
}
