import { afterEach, describe, expect, it, vi } from 'vitest'
import { readAssistantDurable, writeAssistantDurable, clearAssistantActorRecovery, removeAssistantDurable } from './assistant/assistantDurableStorage'
import { createCanvasRetryLedger } from './canvas/canvasRetryLedger'
import { canvasPublicationDraft } from './canvas/canvasPublicationDraft'
import { hasSignedStudioDisclaimer } from './studio/studioDisclaimer'
import { clearStudioFreeThemePreference, readStudioFreeThemePreference, STUDIO_FREE_THEME_BOOTSTRAP_SCRIPT, writeStudioFreeThemePreference } from './studio/studioFreeTheme'

function memoryStorage(seed: Record<string, string> = {}) {
  const values = new Map(Object.entries(seed))
  return {
    values,
    get length() { return values.size },
    key: (index: number) => [...values.keys()][index] ?? null,
    getItem: (key: string) => values.get(key) ?? null,
    setItem: (key: string, value: string) => { values.set(key, value) },
    removeItem: (key: string) => { values.delete(key) }
  }
}

afterEach(() => vi.unstubAllGlobals())

describe('storage migration consumers', () => {
  it('reads legacy studio theme, writes only the new key, and clears both keys', () => {
    const storage = memoryStorage({ 'aid-studio-free-theme:v1': 'opal' })
    expect(readStudioFreeThemePreference(storage)).toBe('opal')
    expect(storage.values.get('right-hand-studio-free-theme:v1')).toBe('opal')
    writeStudioFreeThemePreference(storage, 'soft-mist')
    expect(storage.values.get('right-hand-studio-free-theme:v1')).toBe('soft-mist')
    expect(storage.values.get('aid-studio-free-theme:v1')).toBe('opal')
    clearStudioFreeThemePreference(storage)
    expect(storage.values.has('right-hand-studio-free-theme:v1')).toBe(false)
    expect(storage.values.has('aid-studio-free-theme:v1')).toBe(false)
    expect(STUDIO_FREE_THEME_BOOTSTRAP_SCRIPT).toContain('right-hand-home-theme')
    expect(STUDIO_FREE_THEME_BOOTSTRAP_SCRIPT).toContain('aid-home-theme')
  })

  it('migrates the retry ledger on read and clears old plus new session keys', () => {
    const legacy = JSON.stringify({ fingerprint: 'same-script', operationId: 'legacy-operation' })
    const storage = memoryStorage({ 'aid:canvas:retry:project-1': legacy })
    const ledger = createCanvasRetryLedger(storage)
    expect(ledger.getOrCreate('project-1', 'same-script', () => 'unused')).toBe('legacy-operation')
    expect(storage.values.get('right-hand:canvas:retry:project-1')).toBe(legacy)
    expect(ledger.getOrCreate('project-1', 'changed-script', () => 'new-operation')).toBe('new-operation')
    expect(storage.values.get('right-hand:canvas:retry:project-1')).toContain('new-operation')
    expect(storage.values.get('aid:canvas:retry:project-1')).toContain('legacy-operation')
    ledger.reset('project-1')
    expect(storage.values.has('right-hand:canvas:retry:project-1')).toBe(false)
    expect(storage.values.has('aid:canvas:retry:project-1')).toBe(false)
  })

  it('reads legacy assistant recovery, writes new, and clears both during actor cleanup', () => {
    const prefix = 'right-hand:assistant:durable:v2:canvas:default:actor:'
    const legacyPrefix = 'aid:assistant:durable:v2:canvas:default:actor:'
    const storage = memoryStorage({
      [legacyPrefix + 'scope:session']: JSON.stringify({ version: 2, value: { step: 'old' } }),
      [legacyPrefix + 'scope:transcript']: JSON.stringify({ version: 2, value: { lines: 1 } }),
      'unrelated:key': 'kept'
    })
    vi.stubGlobal('localStorage', storage)
    expect(readAssistantDurable(prefix + 'scope:session')).toEqual({ step: 'old' })
    expect(storage.values.get(prefix + 'scope:session')).toContain('old')
    writeAssistantDurable(prefix + 'scope:session', { step: 'new' })
    expect(storage.values.get(legacyPrefix + 'scope:session')).toContain('old')
    expect(readAssistantDurable(prefix + 'scope:session')).toEqual({ step: 'new' })
    clearAssistantActorRecovery(prefix)
    expect([...storage.values.keys()]).toEqual(['unrelated:key'])
    storage.setItem(legacyPrefix + 'scope:session', 'legacy')
    storage.setItem(prefix + 'scope:session', 'new')
    removeAssistantDurable(prefix + 'scope:session')
    expect(storage.values.has(prefix + 'scope:session')).toBe(false)
    expect(storage.values.has(legacyPrefix + 'scope:session')).toBe(false)
  })

  it('migrates publication drafts on read and clears both copies', () => {
    const storage = memoryStorage({ 'aid:canvas:publication-draft:owner-1:project-1': JSON.stringify({ projectName: 'draft', description: 'kept', publicCanvas: false, allowCopy: false, video: null, cover: null }) })
    vi.stubGlobal('localStorage', storage)
    expect(canvasPublicationDraft.read('owner-1', 'project-1')?.description).toBe('kept')
    expect(storage.values.get('right-hand:canvas:publication-draft:owner-1:project-1')).toContain('kept')
    canvasPublicationDraft.clear('owner-1', 'project-1')
    expect(storage.values.has('right-hand:canvas:publication-draft:owner-1:project-1')).toBe(false)
    expect(storage.values.has('aid:canvas:publication-draft:owner-1:project-1')).toBe(false)
  })

  it('falls back to old disclaimer acceptance while new keys win afterward', () => {
    const storage = memoryStorage({ 'aid-studio-asset-library-disclaimer:42': 'accepted' })
    expect(hasSignedStudioDisclaimer(storage, '42')).toBe(true)
    expect(storage.values.get('right-hand-studio-asset-library-disclaimer:42')).toBe('accepted')
  })
})
