'use client'

import { useEffect, useState } from 'react'
import { createPortal } from 'react-dom'
import { useAuthPublicConfig } from '~/composables/useAuthPublicConfig'
import { getRightHandPortalRoot } from '~/utils/portalRoot'
import { AppLoadingIndicator } from './AppLoadingIndicator'
import './page-loading-overlay.css'

/** 复用跨流程导航的视觉，避免页面 transform 限制全屏遮罩。 */
export function PageLoadingOverlay({
  label = '页面加载中…',
  description,
  actionLabel,
  onAction
}: PageLoadingOverlayProps) {
  const { siteName } = useAuthPublicConfig()
  const [mounted, setMounted] = useState(false)

  useEffect(() => {
    setMounted(true)
  }, [])

  if (!mounted) return null

  const portalRoot = getRightHandPortalRoot()
  if (!portalRoot) return null

  return createPortal(
    <RouteLoadingScreen
      label={label}
      brand={siteName}
      description={description}
      actionLabel={actionLabel}
      onAction={onAction}
    />,
    portalRoot
  )
}

export type PageLoadingOverlayProps = Omit<RouteLoadingScreenProps, 'label'> & {
  label?: string
}

export interface RouteLoadingScreenProps {
  label: string
  brand?: string
  description?: string
  actionLabel?: string
  onAction?: () => void
}

/** 新版分支的所有路由共用同一加载视觉，不按来源或目标路径切回旧版。 */
export function RouteLoadingScreen({
  label,
  brand,
  description,
  actionLabel,
  onAction
}: RouteLoadingScreenProps) {
  return (
    <div className="route-overlay right-hand-loading-screen" role="status" aria-live="polite" aria-label={label}>
      <div className="route-overlay__panel">
        <AppLoadingIndicator label={label} brand={brand || '右手 AI'} />
        {description ? <p className="route-overlay__note">{description}</p> : null}
        {actionLabel && onAction ? (
          <div className="route-overlay__action">
            <button type="button" className="route-overlay__button" onClick={onAction}>
              {actionLabel}
            </button>
          </div>
        ) : null}
      </div>
    </div>
  )
}
