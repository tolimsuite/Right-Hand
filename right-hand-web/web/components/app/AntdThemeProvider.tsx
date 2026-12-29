'use client'

import { RIGHT_HAND_ANTD_THEME } from '@/config/antdTheme'
import { App, ConfigProvider } from 'antd'
import { LoadingOutlined } from '@ant-design/icons'
import { type ReactNode, useLayoutEffect, useSyncExternalStore } from 'react'
import { usePathname } from 'next/navigation'
import { V10_ANTD_THEME, V10_LIGHT_ANTD_THEME, isV10AntdTheme } from '@/config/v10Theme'
import { resolveV10Surface, supportsV10Theme } from '@/utils/v10Surface'
import { getV10Theme, useV10Theme } from '@/utils/v10ThemePreference'
import { registerAntdPageTheme } from '@/utils/antdPageTheme'
import { getAntdPageTheme, getServerAntdPageTheme, subscribeAntdPageTheme } from '@/utils/antdPageTheme'
import { getRightHandPortalRoot } from '~/utils/portalRoot'

export const RIGHT_HAND_ANTD_STATIC_HOLDER_CLASS = 'right-hand-antd-static-holder'

const V10_SPIN_CONFIG = { indicator: <LoadingOutlined spin className="flow-generation-spinner" /> }

/** 锚定浮层复用 Portal；无锚点的全局消息必须脱离业务 Portal 的 stacking context。 */
export function resolveRightHandPopupContainer(triggerNode?: HTMLElement): HTMLElement {
  if (!triggerNode) return document.body
  return getRightHandPortalRoot() ?? triggerNode?.parentElement ?? document.body
}

/** Static Modal/message/notification APIs render outside the React provider tree. */
export function renderRightHandAntdStaticHolder(children: ReactNode) {
  return <RightHandAntdStaticHolder>{children}</RightHandAntdStaticHolder>
}

function RightHandAntdStaticHolder({ children }: { children: ReactNode }) {
  const pageTheme = useSyncExternalStore(subscribeAntdPageTheme, getAntdPageTheme, getServerAntdPageTheme)
  return (
    <ConfigProvider
      theme={pageTheme ?? RIGHT_HAND_ANTD_THEME}
      spin={isV10AntdTheme(pageTheme) ? V10_SPIN_CONFIG : undefined}
      wave={{ disabled: true }}
      getPopupContainer={resolveRightHandPopupContainer}
    >
      <App component={false}>
        <div className={RIGHT_HAND_ANTD_STATIC_HOLDER_CLASS}>{children}</div>
      </App>
    </ConfigProvider>
  )
}

let staticThemeInstalled = false

/** Idempotent for React Strict Mode and Fast Refresh. */
export function installRightHandAntdStaticTheme(): void {
  if (staticThemeInstalled) return
  staticThemeInstalled = true
  ConfigProvider.config({
    theme: RIGHT_HAND_ANTD_THEME,
    holderRender: renderRightHandAntdStaticHolder
  })
}

export function AntdThemeProvider({ children }: { children: ReactNode }) {
  const pathname = usePathname() ?? '/'
  const preference = useV10Theme()
  const surface = resolveV10Surface(pathname, preference)
  const enabled = supportsV10Theme(pathname)
  const pageTheme = enabled && preference === 'paper' ? V10_LIGHT_ANTD_THEME
    : enabled && surface !== 'original' ? V10_ANTD_THEME : RIGHT_HAND_ANTD_THEME
  useLayoutEffect(() => {
    document.documentElement.dataset.rightHandUi = surface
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
      getPopupContainer={resolveRightHandPopupContainer}
    >
      <App component={false}>{children}</App>
    </ConfigProvider>
  )
}
