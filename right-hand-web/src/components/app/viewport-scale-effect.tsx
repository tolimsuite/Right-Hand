'use client'

import { usePathname } from 'next/navigation'
import { useEffect } from 'react'
import {
VIEWPORT_COMPACT_MEDIA,
VIEWPORT_COMPACT_SCALE_CHANGED_EVENT,
VIEWPORT_DESIGN_CLAMP_MEDIA,
applyViewportCompactScale,
readViewportCompactScalePreference
} from '~/utils/viewport-compact-scale'

const raw = process.env.NEXT_PUBLIC_VIEWPORT_COMPACT_SCALE
const configEnabled = raw === '1' || raw === 'true'

function applyViewportZoom() {
  applyViewportCompactScale(configEnabled && readViewportCompactScalePreference())
}

export function ViewportScaleEffect() {
  const pathname = usePathname()

  useEffect(() => {
    let resizeRaf = 0
    let lastDpr = window.devicePixelRatio || 1

    function onResize() {
      cancelAnimationFrame(resizeRaf)
      resizeRaf = requestAnimationFrame(() => {
        const dpr = window.devicePixelRatio || 1
        if (Math.abs(dpr - lastDpr) > 0.01) {
          lastDpr = dpr
        }
        applyViewportZoom()
      })
    }

    applyViewportZoom()

    const mediaQueries = [
      window.matchMedia(VIEWPORT_COMPACT_MEDIA),
      window.matchMedia(VIEWPORT_DESIGN_CLAMP_MEDIA)
    ]
    if (typeof window.matchMedia === 'function') {
      mediaQueries.push(
        window.matchMedia(`(resolution: ${Math.round((window.devicePixelRatio || 1) * 96)}dpi)`)
      )
    }

    for (const mq of mediaQueries) {
      if (typeof mq.addEventListener === 'function') {
        mq.addEventListener('change', applyViewportZoom)
      } else {
        ;(mq as unknown as { addListener: (fn: () => void) => void }).addListener(applyViewportZoom)
      }
    }

    window.addEventListener('resize', onResize)
    window.addEventListener(VIEWPORT_COMPACT_SCALE_CHANGED_EVENT, applyViewportZoom)
    window.addEventListener('orientationchange', onResize)
    window.visualViewport?.addEventListener('resize', onResize)
    window.addEventListener('focus', onResize)

    return () => {
      cancelAnimationFrame(resizeRaf)
      for (const mq of mediaQueries) {
        if (typeof mq.removeEventListener === 'function') {
          mq.removeEventListener('change', applyViewportZoom)
        } else {
          ;(mq as unknown as { removeListener: (fn: () => void) => void }).removeListener(
            applyViewportZoom
          )
        }
      }
      window.removeEventListener('resize', onResize)
      window.removeEventListener(VIEWPORT_COMPACT_SCALE_CHANGED_EVENT, applyViewportZoom)
      window.removeEventListener('orientationchange', onResize)
      window.visualViewport?.removeEventListener('resize', onResize)
      window.removeEventListener('focus', onResize)
    }
  }, [])

  useEffect(() => {
    const t = window.setTimeout(applyViewportZoom, 0)
    return () => window.clearTimeout(t)
  }, [pathname])

  return null
}
