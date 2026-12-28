export type MigratedStorage = Pick<Storage, 'getItem' | 'setItem'>

export function rightHandStorageKey(legacyKey: string): string {
  if (legacyKey.startsWith('aid:')) return `right-hand:${legacyKey.slice(4)}`
  if (legacyKey.startsWith('aid.')) return `right-hand.${legacyKey.slice(4)}`
  if (legacyKey.startsWith('aid-')) return `right-hand-${legacyKey.slice(4)}`
  return legacyKey
}

export function legacyAidStorageKey(rightHandKey: string): string | null {
  if (rightHandKey.startsWith('right-hand:')) return `aid:${rightHandKey.slice(11)}`
  if (rightHandKey.startsWith('right-hand.')) return `aid.${rightHandKey.slice(11)}`
  if (rightHandKey.startsWith('right-hand-')) return `aid-${rightHandKey.slice(11)}`
  return null
}

/** New keys win; when only the legacy AID value exists, copy it forward and keep the old value. */
export function readMigratedStorage(storage: MigratedStorage | null | undefined, rightHandKey: string): string | null {
  if (!storage) return null
  try {
    const current = storage.getItem(rightHandKey)
    if (current !== null) return current
  } catch {
    return null
  }
  const legacyKey = legacyAidStorageKey(rightHandKey)
  if (!legacyKey) return null
  let legacy: string | null
  try {
    legacy = storage.getItem(legacyKey)
  } catch {
    return null
  }
  if (legacy === null) return null
  try {
    storage.setItem(rightHandKey, legacy)
  } catch {
    /* The legacy value remains usable even when storage is full or read-only. */
  }
  return legacy
}

export function removeMigratedStorage(storage: Pick<Storage, 'removeItem'> | null | undefined, rightHandKey: string): void {
  if (!storage) return
  try {
    storage.removeItem(rightHandKey)
  } catch {}
  const legacyKey = legacyAidStorageKey(rightHandKey)
  if (!legacyKey) return
  try {
    storage.removeItem(legacyKey)
  } catch {}
}
