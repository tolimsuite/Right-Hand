'use client'

import { useEffect, useState } from 'react'
import { createPortal } from 'react-dom'
import { useAuthPublicConfig } from '~/composables/use-auth-public-config'
import { getPortalRoot } from '~/utils/portal-root'
import { AppLoadingIndicator } from './app-loading-indicator'
import './page-loading-overlay.css'

export function PageLoadingOverlay({
  label = '页面加载中…',
  detail
}: {
  label?: string
  detail?: string
}) {
  const { siteName } = useAuthPublicConfig()
  const [mounted, setMounted] = useState(false)

  useEffect(() => {
    setMounted(true)
  }, [])

  if (!mounted) return null

  const portalRoot = getPortalRoot()
  if (!portalRoot) return null

  return createPortal(<RouteLoadingScreen label={label} detail={detail} brand={siteName} />, portalRoot)
}

export function RouteLoadingScreen({
  label,
  brand,
  detail
}: {
  label: string
  brand?: string
  detail?: string
}) {
  const accessibleLabel = detail ? `${label}，${detail}` : label
  return (
    <div
      className="route-overlay app-loading-screen"
      role="status"
      aria-live="polite"
      aria-label={accessibleLabel}
    >
      <AppLoadingIndicator label={label} brand={brand || 'Right-Hand'} detail={detail} />
    </div>
  )
}
