import { readMigratedStorage } from '@/utils/rightHandStorageMigration'

const STORAGE_PREFIX = 'right-hand-studio-asset-library-disclaimer:'

export function studioDisclaimerStorageKey(userId: string | undefined): string {
  return `${STORAGE_PREFIX}${userId || 'anonymous'}`
}

export function hasSignedStudioDisclaimer(
  storage: Pick<Storage, 'getItem' | 'setItem'>,
  userId?: string
): boolean {
  return readMigratedStorage(storage, studioDisclaimerStorageKey(userId)) === 'accepted'
}

export function signStudioDisclaimer(
  storage: Pick<Storage, 'setItem'>,
  userId?: string
): void {
  storage.setItem(studioDisclaimerStorageKey(userId), 'accepted')
}
