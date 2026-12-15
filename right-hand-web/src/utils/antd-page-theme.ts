import type { ThemeConfig } from 'antd'

let active: { theme: ThemeConfig } | null = null
const listeners = new Set<() => void>()
const emit = () => listeners.forEach((listener) => listener())

export const getAntdPageTheme = () => active?.theme
export const getServerAntdPageTheme = () => undefined
export function subscribeAntdPageTheme(listener: () => void) {
  listeners.add(listener)
  return () => { listeners.delete(listener) }
}

export function registerAntdPageTheme(theme: ThemeConfig) {
  const entry = { theme }
  active = entry
  emit()
  return () => {
    if (active !== entry) return
    active = null
    emit()
  }
}
