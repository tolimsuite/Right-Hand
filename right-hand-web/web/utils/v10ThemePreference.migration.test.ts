import { afterEach, describe, expect, it, vi } from 'vitest'

function memoryStorage(seed: Record<string, string> = {}) {
  const values = new Map(Object.entries(seed))
  return {
    values,
    getItem: (key: string) => values.get(key) ?? null,
    setItem: (key: string, value: string) => { values.set(key, value) },
    removeItem: (key: string) => { values.delete(key) }
  }
}

afterEach(() => vi.unstubAllGlobals())

describe('theme preference migration', () => {
  it('falls back to the legacy theme and writes later changes to the RightHand key only', async () => {
    vi.resetModules()
    const storage = memoryStorage({ 'aid-home-theme': 'paper' })
    vi.stubGlobal('window', { localStorage: storage, addEventListener: vi.fn(), removeEventListener: vi.fn() })
    vi.stubGlobal('document', { documentElement: { hasAttribute: () => false, dataset: {} } })
    const theme = await import('./v10ThemePreference')
    expect(theme.getV10Theme()).toBe('paper')
    expect(storage.values.get('right-hand-home-theme')).toBe('paper')
    theme.setV10Theme('graphite')
    expect(storage.values.get('right-hand-home-theme')).toBe('graphite')
    expect(storage.values.get('aid-home-theme')).toBe('paper')
  })
})
