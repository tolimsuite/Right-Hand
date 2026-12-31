'use client'

import { useEffect, useRef, useState, type ReactNode } from 'react'
import { resolveMediaPlaybackUrl } from '@/utils/mediaFetch'
import { resolvePromptMediaUrl } from '@/utils/promptMedia'
import { ShimmerImage } from '@/components/common/ShimmerImage'

const POSTER_CACHE_LIMIT = 160
const posterCache = new Map<string, string>()
const VIDEO_URL_PATTERN = /\.(?:mp4|webm|mov|m4v)(?:[?#]|$)/i
const MEDIA_EXTENSION_PATTERN = /\.(?:mp4|webm|mov|m4v|jpe?g|png|webp|gif|bmp|avif)$/i
const AID_ASSET_PATH_PATTERN = /(?:^|\/)profile\/aid\//

/** Derive the shared lightweight preview URL for an already-normalized official dictionary cover. */
export function deriveDictionaryThumbnailUrl(src: string): string {
  const value = String(src || '').trim()
  if (!value) return ''
  const suffixIndex = value.search(/[?#]/)
  const path = suffixIndex >= 0 ? value.slice(0, suffixIndex) : value
  const suffix = suffixIndex >= 0 ? value.slice(suffixIndex) : ''
  if (!AID_ASSET_PATH_PATTERN.test(path)) return ''
  if (!MEDIA_EXTENSION_PATTERN.test(path) || /\.thumb\.jpg$/i.test(path)) return ''
  return `${path.replace(MEDIA_EXTENSION_PATTERN, '.thumb.jpg')}${suffix}`
}

function readCachedPoster(src: string): string {
  if (!src) return ''
  return posterCache.get(src) || ''
}

function cachePoster(src: string, dataUrl: string) {
  if (!src || !dataUrl.startsWith('data:image/')) return
  posterCache.set(src, dataUrl)
  if (posterCache.size > POSTER_CACHE_LIMIT) {
    const oldest = posterCache.keys().next().value
    if (oldest !== undefined) posterCache.delete(oldest)
  }
}

function PreviewMedia({ src, label, errorFallback, wrapperClass, imgClass, videoClass, minShimmerMs, loadTimeoutMs }: {
  src: string
  label: string
  errorFallback: ReactNode
  wrapperClass: string
  imgClass: string
  videoClass: string
  minShimmerMs: number
  loadTimeoutMs: number
}) {
  const isVideo = VIDEO_URL_PATTERN.test(src)
  const thumbnailSrc = deriveDictionaryThumbnailUrl(src)
  const [failed, setFailed] = useState(false)
  const [retryCount, setRetryCount] = useState(0)
  const [thumbnailFailed, setThumbnailFailed] = useState(false)
  const [capturedPoster, setCapturedPoster] = useState(() => readCachedPoster(src))
  const videoRef = useRef<HTMLVideoElement | null>(null)
  const retryTimerRef = useRef<number | null>(null)
  const activeThumbnail = thumbnailSrc && !thumbnailFailed ? thumbnailSrc : ''

  useEffect(() => () => {
    if (retryTimerRef.current != null) {
      window.clearTimeout(retryTimerRef.current)
      retryTimerRef.current = null
    }
  }, [])

  useEffect(() => {
    if (!isVideo || !thumbnailSrc) return
    let cancelled = false
    const probe = new Image()
    probe.onerror = () => {
      if (!cancelled) setThumbnailFailed(true)
    }
    probe.src = thumbnailSrc
    return () => {
      cancelled = true
      probe.onerror = null
    }
  }, [isVideo, thumbnailSrc])

  function handleMediaError() {
    // Recover from a transient network/cache race once before showing the permanent error slot.
    if (retryCount < 1) {
      if (retryTimerRef.current != null) window.clearTimeout(retryTimerRef.current)
      retryTimerRef.current = window.setTimeout(() => {
        retryTimerRef.current = null
        setRetryCount(value => value + 1)
      }, 350)
      return
    }
    setFailed(true)
  }

  function handleImageError() {
    if (activeThumbnail) {
      // Thumbnail 404/failure is silent: fall back to the original image, keeping retry semantics.
      setThumbnailFailed(true)
      return
    }
    handleMediaError()
  }

  function capturePoster() {
    const video = videoRef.current
    if (!video || video.readyState < 2 || !video.videoWidth || !video.videoHeight) return
    try {
      const scale = Math.min(1, 360 / Math.max(video.videoWidth, video.videoHeight))
      const canvas = document.createElement('canvas')
      canvas.width = Math.max(1, Math.round(video.videoWidth * scale))
      canvas.height = Math.max(1, Math.round(video.videoHeight * scale))
      const context = canvas.getContext('2d')
      if (!context) return
      context.drawImage(video, 0, 0, canvas.width, canvas.height)
      const dataUrl = canvas.toDataURL('image/jpeg', 0.72)
      cachePoster(src, dataUrl)
      setCapturedPoster(previous => (previous === dataUrl ? previous : dataUrl))
    } catch {
      // A tainted canvas must never break the preview.
    }
  }

  if (failed) return errorFallback
  if (isVideo) {
    const poster = activeThumbnail || capturedPoster || undefined
    return <video
      key={`${src}:${retryCount}`}
      ref={videoRef}
      src={src}
      poster={poster}
      aria-label={label}
      className={videoClass || undefined}
      muted
      playsInline
      loop
      preload={poster ? 'none' : 'metadata'}
      onLoadedMetadata={(event) => {
        const video = event.currentTarget
        if (Number.isFinite(video.duration) && video.duration > 0) video.currentTime = Math.min(0.05, video.duration / 2)
      }}
      onLoadedData={capturePoster}
      onSeeked={capturePoster}
      onPointerEnter={(event) => { void event.currentTarget.play().catch(() => {}) }}
      onPointerLeave={(event) => event.currentTarget.pause()}
      onError={handleMediaError}
    />
  }
  const displaySrc = activeThumbnail || src
  return <ShimmerImage key={`${displaySrc}:${retryCount}`} src={displaySrc} alt={label} objectFit="contain"
    wrapperClass={wrapperClass || undefined} imgClass={imgClass || undefined}
    revealDirection="fade" revealMs={180} minShimmerMs={minShimmerMs} loadTimeoutMs={loadTimeoutMs}
    onError={handleImageError} errorSlot={retryCount >= 1 ? errorFallback : null} />
}

/** 预览资源只在大厅展示，不进入画布或消息，不参与业务数据。 */
export function StudioDictionaryPreview({
  url,
  label,
  fallback,
  errorFallback = fallback,
  wrapperClass = '',
  imgClass = '',
  videoClass = '',
  minShimmerMs = 0,
  loadTimeoutMs = 20000
}: {
  url: string
  label: string
  fallback: ReactNode
  errorFallback?: ReactNode
  wrapperClass?: string
  imgClass?: string
  videoClass?: string
  minShimmerMs?: number
  loadTimeoutMs?: number
}) {
  const source = resolveMediaPlaybackUrl(url)
  const localPreview = source.startsWith('/profile/') || source.startsWith('/aid/storyboard/')
    ? resolvePromptMediaUrl(source)
    : ''
  const src = localPreview || source
  if (!url) return fallback
  if (!src) return errorFallback
  return <PreviewMedia key={src} src={src} label={label} errorFallback={errorFallback}
    wrapperClass={wrapperClass} imgClass={imgClass} videoClass={videoClass}
    minShimmerMs={minShimmerMs} loadTimeoutMs={loadTimeoutMs} />
}
