import type { V10ThemeId } from '@/utils/v10-theme-preference'
import type { StudioFreeTheme } from './studio-free-theme'

export function canvasThemeFromSite(theme: V10ThemeId): StudioFreeTheme {
  return theme === 'paper' ? 'opal' : 'soft-mist'
}

export function siteThemeFromCanvas(theme: StudioFreeTheme): V10ThemeId {
  return theme === 'opal' ? 'paper' : 'graphite'
}
