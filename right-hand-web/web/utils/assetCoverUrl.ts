export function resolveAssetCoverUrl(storedUrl?: string | null): string {
  const value = String(storedUrl || '').trim()
  if (!value) return ''
  const profilePath = value.startsWith('/profile/')
    ? value
    : value.startsWith('/aid/')
      ? `/profile${value}`
      : ''
  if (!profilePath) return value
  return process.env.NODE_ENV === 'development' ? `/url${profilePath}` : profilePath
}
