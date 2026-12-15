'use client'

import { lazy } from 'react'

const importEditSceneImageModal = () => import('~/components/steps/edit-scene-image-modal')

let preloadPromise: Promise<unknown> | null = null

export function preloadEditSceneImageModal(): Promise<unknown> {
  if (!preloadPromise) {
    preloadPromise = importEditSceneImageModal().catch(() => {
      preloadPromise = null
    })
  }
  return preloadPromise ?? Promise.resolve()
}

export const EditSceneImageModalLazy = lazy(() =>
  importEditSceneImageModal().then((m) => ({ default: m.EditSceneImageModal }))
)

export function preloadEditSceneImageModalWhenIdle(): () => void {
  if (typeof window === 'undefined') return () => {}
  const w = window as Window & {
    requestIdleCallback?: (cb: () => void, opts?: { timeout?: number }) => number
    cancelIdleCallback?: (id: number) => void
  }
  if (typeof w.requestIdleCallback === 'function') {
    const id = w.requestIdleCallback(() => void preloadEditSceneImageModal(), { timeout: 3000 })
    return () => w.cancelIdleCallback?.(id)
  }
  const timer = setTimeout(() => void preloadEditSceneImageModal(), 1500)
  return () => clearTimeout(timer)
}
