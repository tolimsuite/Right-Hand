import { describe, expect, it } from 'vitest'
import { legacyAidStorageKey, readMigratedStorage, removeMigratedStorage, rightHandStorageKey } from './rightHandStorageMigration'

function memoryStorage(seed: Record<string, string> = {}) {
  const values = new Map(Object.entries(seed))
  return {
    values,
    getItem: (key: string) => values.get(key) ?? null,
    setItem: (key: string, value: string) => { values.set(key, value) },
    removeItem: (key: string) => { values.delete(key) }
  }
}

describe('RightHand storage migration', () => {
  it('maps both legacy prefix forms and reverses them for compatibility reads', () => {
    expect(rightHandStorageKey('aid:assistant:durable:v2:')).toBe('right-hand:assistant:durable:v2:')
    expect(rightHandStorageKey('aid-studio-mock:v1:')).toBe('right-hand-studio-mock:v1:')
    expect(rightHandStorageKey('plain-key')).toBe('plain-key')
    expect(legacyAidStorageKey('right-hand:assistant:durable:v2:')).toBe('aid:assistant:durable:v2:')
    expect(legacyAidStorageKey('right-hand.script.extractBaseline.v1')).toBe('aid.script.extractBaseline.v1')
    expect(legacyAidStorageKey('right-hand-home-theme')).toBe('aid-home-theme')
    expect(rightHandStorageKey('aid.script.extractBaseline.v1')).toBe('right-hand.script.extractBaseline.v1')
  })

  it('prefers the new key without overwriting it from the old value', () => {
    const storage = memoryStorage({ 'aid-home-theme': 'paper', 'right-hand-home-theme': 'graphite' })
    expect(readMigratedStorage(storage, 'right-hand-home-theme')).toBe('graphite')
    expect(storage.values.get('aid-home-theme')).toBe('paper')
  })

  it('falls back to the old value and copies it forward without deleting the old key', () => {
    const storage = memoryStorage({ 'aid:canvas:retry:scope': 'operation-1' })
    expect(readMigratedStorage(storage, 'right-hand:canvas:retry:scope')).toBe('operation-1')
    expect(storage.values.get('right-hand:canvas:retry:scope')).toBe('operation-1')
    expect(storage.values.get('aid:canvas:retry:scope')).toBe('operation-1')
  })

  it('returns null when neither key exists or storage access fails', () => {
    const storage = memoryStorage()
    expect(readMigratedStorage(storage, 'right-hand-home-theme')).toBeNull()
    expect(readMigratedStorage({ getItem: () => { throw new Error('blocked') }, setItem: () => {}, removeItem: () => {} }, 'right-hand-home-theme')).toBeNull()
    expect(readMigratedStorage(undefined, 'right-hand-home-theme')).toBeNull()
  })

  it('removes both the new key and its legacy alias on logout or terminal cleanup', () => {
    const storage = memoryStorage({ 'aid:canvas:retry:scope': 'old', 'right-hand:canvas:retry:scope': 'new', unrelated: 'kept' })
    removeMigratedStorage(storage, 'right-hand:canvas:retry:scope')
    expect(storage.values.has('aid:canvas:retry:scope')).toBe(false)
    expect(storage.values.has('right-hand:canvas:retry:scope')).toBe(false)
    expect(storage.values.get('unrelated')).toBe('kept')
  })
})
