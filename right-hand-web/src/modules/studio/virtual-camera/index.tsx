import { VirtualCameraGuestRoute } from './virtual-camera-guest-route'
import { Suspense } from 'react'
import type { Viewport } from 'next'
import './virtual-camera-guest.css'

export const viewport: Viewport = { width: 'device-width', initialScale: 1, viewportFit: 'cover' }

export default function VirtualCameraPage() {
  return <Suspense fallback={<div role="status">正在加载远程机位…</div>}><VirtualCameraGuestRoute /></Suspense>
}
