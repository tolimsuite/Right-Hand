// Maps stored prompt cover paths to browser-loadable profile URLs.
export function resolvePromptMediaUrl(storedUrl: string): string {
  const value = String(storedUrl || '').trim()
  if (!value) return ''
  const profilePath = value.startsWith('/profile/')
    ? value
    : value.startsWith('/aid/storyboard/')
      ? `/profile${value}`
      : ''
  if (!profilePath) return value
  return process.env.NODE_ENV === 'development' ? `/url${profilePath}` : profilePath
}
