export type FullLogoutOptions = {
  authLogout: () => Promise<void>
  markLoggedOut: () => void
  clearLocalSession: () => void
  startBrainIdLogout: () => boolean
  goLoggedOut: () => void
}

// Shared by every web shell so server token, local state, and BrainID logout stay in order.
export async function performFullLogout(options: FullLogoutOptions): Promise<void> {
  try {
    await options.authLogout()
  } catch {
    // A stale server token must never block clearing the local session and leaving BrainID.
  }
  options.markLoggedOut()
  options.clearLocalSession()
  if (options.startBrainIdLogout()) return
  options.goLoggedOut()
}
