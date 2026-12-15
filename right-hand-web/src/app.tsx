import type { ReactNode } from 'react'
import { AppThemeProvider } from '@/styles/theme-provider'
import './styles/application-styles'
import './styles/global-styles'

export function rootContainer(container: ReactNode) {
  return <AppThemeProvider>{container}</AppThemeProvider>
}
