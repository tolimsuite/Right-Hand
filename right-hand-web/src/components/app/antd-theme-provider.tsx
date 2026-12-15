'use client'

import { APP_ANTD_THEME } from '@/config/antd-theme'
import { App, ConfigProvider } from 'antd'
import { LoadingOutlined } from '@ant-design/icons'
import { type ReactNode, useLayoutEffect, useSyncExternalStore } from 'react'
import { usePathname } from 'next/navigation'
import { V10_ANTD_THEME, V10_LIGHT_ANTD_THEME, isV10AntdTheme } from '@/config/v10-theme'
import { resolveV10Surface, supportsV10Theme } from '@/utils/v10-surface'
import { getV10Theme, useV10Theme } from '@/utils/v10-theme-preference'
import { registerAntdPageTheme } from '@/utils/antd-page-theme'
import { getAntdPageTheme, getServerAntdPageTheme, subscribeAntdPageTheme } from '@/utils/antd-page-theme'
import { getPortalRoot } from '~/utils/portal-root'

export const APP_ANTD_STATIC_HOLDER_CLASS = 'app-antd-static-holder'

const V10_SPIN_CONFIG = { indicator: <LoadingOutlined spin className="flow-generation-spinner" /> }

export function resolvePopupContainer(triggerNode?: HTMLElement): HTMLElement {
  if (!triggerNode) return document.body
  return getPortalRoot() ?? triggerNode?.parentElement ?? document.body
}

export function renderAntdStaticHolder(children: ReactNode) {
  return <AntdStaticHolder>{children}</AntdStaticHolder>
}

function AntdStaticHolder({ children }: { children: ReactNode }) {
  const pageTheme = useSyncExternalStore(subscribeAntdPageTheme, getAntdPageTheme, getServerAntdPageTheme)
  return (
    <ConfigProvider
      theme={pageTheme ?? APP_ANTD_THEME}
      spin={isV10AntdTheme(pageTheme) ? V10_SPIN_CONFIG : undefined}
      wave={{ disabled: true }}
      getPopupContainer={resolvePopupContainer}
    >
      <App component={false}>
        <div className={APP_ANTD_STATIC_HOLDER_CLASS}>{children}</div>
      </App>
    </ConfigProvider>
  )
}

let staticThemeInstalled = false

export function installAntdStaticTheme(): void {
  if (staticThemeInstalled) return
  staticThemeInstalled = true
  ConfigProvider.config({
    theme: APP_ANTD_THEME,
    holderRender: renderAntdStaticHolder
  })
}

export function AntdThemeProvider({ children }: { children: ReactNode }) {
  const pathname = usePathname() ?? '/'
  const preference = useV10Theme()
  const surface = resolveV10Surface(pathname, preference)
  const enabled = supportsV10Theme(pathname)
  const pageTheme = enabled && preference === 'paper' ? V10_LIGHT_ANTD_THEME
    : enabled && surface !== 'original' ? V10_ANTD_THEME : APP_ANTD_THEME
  useLayoutEffect(() => {
    document.documentElement.dataset.uiSurface = surface
    if (!enabled) {
      delete document.documentElement.dataset.v10Theme
      return
    }
    document.documentElement.dataset.v10Theme = getV10Theme()
    return registerAntdPageTheme(pageTheme)
  }, [surface, enabled, pageTheme])
  return (
    <ConfigProvider
      theme={pageTheme}
      spin={isV10AntdTheme(pageTheme) ? V10_SPIN_CONFIG : undefined}
      wave={{ disabled: true }}
      getPopupContainer={resolvePopupContainer}
    >
      <App component={false}>{children}</App>
    </ConfigProvider>
  )
}
