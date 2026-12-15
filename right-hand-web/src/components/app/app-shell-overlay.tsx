'use client'

import { useCallback, useEffect, useRef, useState } from 'react'
import { usePathname } from 'next/navigation'
import { ViewportCompactScaleToggle } from '@/components/common/viewport-compact-scale-toggle'
import { useAuthPublicConfig } from '~/composables/use-auth-public-config'
import { useEnterCreateFlowOverlay } from '~/composables/use-enter-create-flow-overlay'
import { usePublicSiteHead } from '~/composables/use-public-site-head'
import { endCreateFlowNavTransition, isCreateFlowNavPath } from '~/utils/create-flow-nav-serialize'
import { AppLoadingIndicator } from '~/components/common/app-loading-indicator'

import { RouteLoadingScreen } from '~/components/common/page-loading-overlay'

import './app-shell-overlay.css'


const MIN_LOADING_MS = 320
const MIN_ROUTE_OVERLAY_MS = 420
const MAX_ROUTE_OVERLAY_MS = 20000

function isHomeShellPath(fullPath: string): boolean {
  const path = (fullPath.split('?')[0].split('#')[0] || '/').replace(/\/$/, '') || '/'
  if (path === '/') return true
  if (path === '/works' || path.startsWith('/works/')) return true
  if (path === '/assets' || path.startsWith('/assets/')) return true
  return false
}

function isCreateFlowPath(fullPath: string): boolean {
  return isCreateFlowNavPath(fullPath)
}

function useRouteReadySignal(onReady: () => void) {
  const pathname = usePathname()
  const onReadyRef = useRef(onReady)
  onReadyRef.current = onReady

  useEffect(() => {
    let secondRaf = 0
    const firstRaf = requestAnimationFrame(() => {
      secondRaf = requestAnimationFrame(() => {
        onReadyRef.current()
      })
    })
    return () => {
      cancelAnimationFrame(firstRaf)
      if (secondRaf) cancelAnimationFrame(secondRaf)
    }
  }, [pathname])
}

export function AppShellOverlay() {
  usePublicSiteHead()

  const pathname = usePathname()
  const { siteName } = useAuthPublicConfig()
  const brandDisplayName = siteName || 'Right-Hand'
  const brandShortName = siteName || 'Right-Hand'
  const { enterCreateFlowOverlayPending, endEnterCreateFlowOverlay } = useEnterCreateFlowOverlay()

  const [showGlobalLoading, setShowGlobalLoading] = useState(
    () => !isCreateFlowNavPath(pathname)
  )
  const [routeOverlayVisible, setRouteOverlayVisible] = useState(false)
  const routeOverlayAwaitingPageRef = useRef(false)
  const routeOverlayVisibleRef = useRef(false)

  const pathnameRef = useRef(pathname)
  pathnameRef.current = pathname
  const pendingRef = useRef(enterCreateFlowOverlayPending)
  pendingRef.current = enterCreateFlowOverlayPending

  const loadingTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const navTokenRef = useRef(0)
  const routeOverlayTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const routeOverlayFailSafeTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const routeOverlayStartAtRef = useRef(0)
  const routeOverlayHideTokenRef = useRef(0)

  const setRouteOverlayVisibleWithRef = useCallback((visible: boolean) => {
    routeOverlayVisibleRef.current = visible
    setRouteOverlayVisible(visible)
  }, [])

  const clearLoadingTimer = useCallback(() => {
    if (!loadingTimerRef.current) return
    clearTimeout(loadingTimerRef.current)
    loadingTimerRef.current = null
  }, [])

  const clearRouteOverlayTimer = useCallback(() => {
    if (!routeOverlayTimerRef.current) return
    clearTimeout(routeOverlayTimerRef.current)
    routeOverlayTimerRef.current = null
  }, [])

  const clearRouteOverlayFailSafeTimer = useCallback(() => {
    if (!routeOverlayFailSafeTimerRef.current) return
    clearTimeout(routeOverlayFailSafeTimerRef.current)
    routeOverlayFailSafeTimerRef.current = null
  }, [])

  const enterLoading = useCallback(() => {
    if (isCreateFlowNavPath(pathnameRef.current)) {
      setShowGlobalLoading(false)
      return
    }
    setShowGlobalLoading(true)
  }, [])

  const leaveLoadingWithDelay = useCallback(() => {
    if (isCreateFlowNavPath(pathnameRef.current)) {
      setShowGlobalLoading(false)
      return
    }
    const token = ++navTokenRef.current
    clearLoadingTimer()
    loadingTimerRef.current = setTimeout(() => {
      if (token !== navTokenRef.current) return
      setShowGlobalLoading(false)
    }, MIN_LOADING_MS)
  }, [clearLoadingTimer])

  const hideRouteOverlayWhenReady = useCallback(() => {
    if (!routeOverlayVisibleRef.current && !routeOverlayAwaitingPageRef.current) {
      endEnterCreateFlowOverlay()
      return
    }
    const token = ++routeOverlayHideTokenRef.current
    const elapsed = Date.now() - routeOverlayStartAtRef.current
    const wait = Math.max(0, MIN_ROUTE_OVERLAY_MS - elapsed)
    clearRouteOverlayTimer()
    routeOverlayTimerRef.current = setTimeout(() => {
      if (token !== routeOverlayHideTokenRef.current) return
      routeOverlayAwaitingPageRef.current = false
      setRouteOverlayVisibleWithRef(false)
      endEnterCreateFlowOverlay()
      clearRouteOverlayFailSafeTimer()
    }, wait)
  }, [
    clearRouteOverlayTimer,
    clearRouteOverlayFailSafeTimer,
    endEnterCreateFlowOverlay,
    setRouteOverlayVisibleWithRef
  ])

  const armRouteOverlayFailSafe = useCallback(() => {
    clearRouteOverlayFailSafeTimer()
    routeOverlayFailSafeTimerRef.current = setTimeout(() => {
      hideRouteOverlayWhenReady()
    }, MAX_ROUTE_OVERLAY_MS)
  }, [clearRouteOverlayFailSafeTimer, hideRouteOverlayWhenReady])

  const showRouteOverlay = useCallback(() => {
    clearRouteOverlayTimer()
    routeOverlayHideTokenRef.current += 1
    routeOverlayStartAtRef.current = Date.now()
    routeOverlayAwaitingPageRef.current = true
    setRouteOverlayVisibleWithRef(true)
    armRouteOverlayFailSafe()
  }, [clearRouteOverlayTimer, setRouteOverlayVisibleWithRef, armRouteOverlayFailSafe])

  const tryHideRouteOverlayAfterPageReady = useCallback(() => {
    if (!routeOverlayAwaitingPageRef.current) return
    if (pendingRef.current && isHomeShellPath(pathnameRef.current)) return
    hideRouteOverlayWhenReady()
  }, [hideRouteOverlayWhenReady])

  useEffect(() => {
    leaveLoadingWithDelay()
    return () => {
      clearLoadingTimer()
      clearRouteOverlayTimer()
      clearRouteOverlayFailSafeTimer()
    }
  }, [leaveLoadingWithDelay, clearLoadingTimer, clearRouteOverlayTimer, clearRouteOverlayFailSafeTimer])

  const prevPathRef = useRef<string | null>(null)
  useEffect(() => {
    const oldPath = prevPathRef.current
    prevPathRef.current = pathname
    if (!oldPath || pathname === oldPath) return

    const fromHome = isHomeShellPath(oldPath)
    const toHome = isHomeShellPath(pathname)
    const fromCreate = isCreateFlowPath(oldPath)
    const toCreate = isCreateFlowPath(pathname)

    const isCrossShell = (fromHome && toCreate) || (fromCreate && toHome)
    if (isCrossShell) {
      showRouteOverlay()
    }

    if (isHomeShellPath(pathname) && isHomeShellPath(oldPath)) {
      return
    }
    enterLoading()
    leaveLoadingWithDelay()
  }, [pathname, showRouteOverlay, enterLoading, leaveLoadingWithDelay])

  useRouteReadySignal(() => {
    if (isCreateFlowNavPath(pathnameRef.current)) {
      endCreateFlowNavTransition()
    }
    tryHideRouteOverlayAfterPageReady()
  })

  useEffect(() => {
    if (enterCreateFlowOverlayPending) {
      showRouteOverlay()
      return
    }
    if (!routeOverlayVisibleRef.current && !routeOverlayAwaitingPageRef.current) return
    clearRouteOverlayTimer()
    clearRouteOverlayFailSafeTimer()
    routeOverlayHideTokenRef.current += 1
    routeOverlayAwaitingPageRef.current = false
    setRouteOverlayVisibleWithRef(false)
  }, [
    enterCreateFlowOverlayPending,
    showRouteOverlay,
    clearRouteOverlayTimer,
    clearRouteOverlayFailSafeTimer,
    setRouteOverlayVisibleWithRef
  ])

  return (
    <>
      {showGlobalLoading && (
        <div
          className="global-page-loading app-loading-screen"
          role="status"
          aria-live="polite"
          aria-label="页面加载中"
        >
          <AppLoadingIndicator
            label="正在打开创作空间"
            detail="准备当前页面"
            brand={brandDisplayName}
          />
        </div>
      )}

      <ViewportCompactScaleToggle />

      undefined

      {routeOverlayVisible && (
        <RouteLoadingScreen label="正在进入创作流程…" brand={brandShortName} />
      )}
    </>
  )
}
