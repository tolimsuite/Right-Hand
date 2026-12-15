'use client'

import type { ReactNode } from 'react'
import { StudioFreeThemeSwitch } from '@/components/studio/theme/studio-free-theme-switch'
import './canvas-access-page.css'

export const INVITE_TOKEN_KEY = 'right_hand_canvas_invite_token'
export const SHARE_TOKEN_KEY = 'right_hand_canvas_share_token'

export function readFragmentToken(storageKey: string): string {
  const fragment = new URLSearchParams(window.location.hash.replace(/^#/, ''))
  const fromHash = String(fragment.get('token') || '').trim()
  if (fromHash) sessionStorage.setItem(storageKey, fromHash)
  if (window.location.hash) window.history.replaceState(null, '', `${window.location.pathname}${window.location.search}`)
  return fromHash || String(sessionStorage.getItem(storageKey) || '').trim()
}

export function errorText(error: unknown, fallback: string) {
  const detail = error as { msg?: string; message?: string }
  return detail?.msg || detail?.message || fallback
}

export function CanvasAccessShell({ children }: { children: ReactNode }) {
  return (
    <main className="canvas-access-page">
      <div className="canvas-access-page__brand">AI·D <span>STUDIO</span></div>
      <StudioFreeThemeSwitch className="canvas-access-page__theme" />
      {children}
    </main>
  )
}
