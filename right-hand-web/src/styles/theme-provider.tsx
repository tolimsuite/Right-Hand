'use client'

import { App } from 'antd'
import type { ReactNode } from 'react'
import { rightHandBrand, StyleProvider, ThemeProvider } from './antd-style'
import { GlobalStyleHost } from './global-style-registry'

export function AppThemeProvider({ children }: { children: ReactNode }) {
  return (
    <StyleProvider>
      <ThemeProvider
        defaultThemeMode="auto"
        theme={{
          token: {
            colorPrimary: rightHandBrand.rightHandBrandBlue,
            colorInfo: rightHandBrand.rightHandBrandBlue,
            colorLink: rightHandBrand.rightHandBrandBlue
          }
        }}
      >
        <GlobalStyleHost />
        <App>{children}</App>
      </ThemeProvider>
    </StyleProvider>
  )
}
