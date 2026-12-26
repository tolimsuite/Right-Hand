const STORAGE_KEY = 'right-hand:logged-out'

export function markRightHandLoggedOut(): void {
  try {
    sessionStorage.setItem(STORAGE_KEY, '1')
  } catch {
    // A storage-disabled browser must still be able to log out locally.
  }
}

export function clearRightHandLoggedOut(): void {
  try {
    sessionStorage.removeItem(STORAGE_KEY)
  } catch {
    // A storage-disabled browser must still be able to log in.
  }
}

export function isRightHandLoggedOut(): boolean {
  try {
    return sessionStorage.getItem(STORAGE_KEY) === '1'
  } catch {
    return false
  }
}
