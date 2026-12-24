/** Browser-decoded media ratios for layout only. Never used as a model generation parameter. */
const studioMediaAspectRatioCache = new Map<string, number>()
const STUDIO_MEDIA_RATIO_CACHE_LIMIT = 400

export function rememberStudioMediaAspectRatio(mediaUrl: string, width: number, height: number): number | null {
  const key = mediaUrl.trim()
  if (!key || !Number.isFinite(width) || !Number.isFinite(height) || width <= 0 || height <= 0) return null
  const ratio = width / height
  if (!Number.isFinite(ratio) || ratio <= 0) return null
  if (!studioMediaAspectRatioCache.has(key) && studioMediaAspectRatioCache.size >= STUDIO_MEDIA_RATIO_CACHE_LIMIT) {
    const oldest = studioMediaAspectRatioCache.keys().next().value
    if (typeof oldest === 'string') studioMediaAspectRatioCache.delete(oldest)
  }
  studioMediaAspectRatioCache.set(key, ratio)
  return ratio
}

export function studioDecodedMediaAspectRatio(mediaUrl?: string | null): number | null {
  const key = typeof mediaUrl === 'string' ? mediaUrl.trim() : ''
  if (!key) return null
  const ratio = studioMediaAspectRatioCache.get(key)
  return typeof ratio === 'number' && Number.isFinite(ratio) && ratio > 0 ? ratio : null
}
