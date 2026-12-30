export const RIGHT_HAND_API_PREFIX = '/apis/right-hand.tolim.cn/v1'

/**
 * Normalize a RightHand API-relative path to one canonical path without the API prefix,
 * preserving its query string. Returns null for absolute/protocol-relative/unsafe input.
 */
export function normalizeRightHandApiPath(rawPath: string): string | null {
  const raw = String(rawPath ?? '').trim()
  if (!raw || raw.startsWith('//') || raw.includes('\\') || raw.includes('#') || /[\r\n\t]/.test(raw)) {
    return null
  }
  if (/^[a-z][a-z0-9+.-]*:/i.test(raw)) return null
  const path = raw.startsWith('/') ? raw : `/${raw}`
  const queryIndex = path.indexOf('?')
  let pathname = queryIndex >= 0 ? path.slice(0, queryIndex) : path
  const query = queryIndex >= 0 ? path.slice(queryIndex) : ''
  let changed = true
  while (changed) {
    changed = false
    if (pathname === RIGHT_HAND_API_PREFIX) {
      pathname = '/'
      changed = true
    } else if (pathname.startsWith(`${RIGHT_HAND_API_PREFIX}/`)) {
      pathname = pathname.slice(RIGHT_HAND_API_PREFIX.length)
      changed = true
    } else if (pathname === '/api') {
      pathname = '/'
      changed = true
    } else if (pathname.startsWith('/api/')) {
      pathname = pathname.slice(4)
      changed = true
    }
  }
  if (!pathname.startsWith('/') || pathname.startsWith('//')) return null
  if (pathname.split('/').some((segment) => segment === '.' || segment === '..')) return null
  return `${pathname}${query}`
}

/** Safe relative path preserving whether a caller supplied the API prefix (used by dev `/url` proxying). */
export function normalizeRelativeWebsocketPath(rawPath: string): string | null {
  const raw = String(rawPath ?? '').trim()
  if (!raw || raw.startsWith('//') || raw.includes('\\') || raw.includes('#') || /[\r\n\t]/.test(raw)) {
    return null
  }
  if (/^[a-z][a-z0-9+.-]*:/i.test(raw)) return null
  const path = raw.startsWith('/') ? raw : `/${raw}`
  return path.startsWith('//') ? null : path
}

export interface ParsedWebsocketTicketPath {
  normalizedPath: string
  relativePath: string
  ticket: string
}

/** Strictly validates `<expectedPath>?ticket=<token>` with or without the RightHand API prefix. */
export function parseWebsocketTicketPath(rawPath: string, expectedPath: string): ParsedWebsocketTicketPath | null {
  const normalizedPath = normalizeRightHandApiPath(rawPath)
  const relativePath = normalizeRelativeWebsocketPath(rawPath)
  const expected = normalizeRightHandApiPath(expectedPath)
  if (!normalizedPath || !relativePath || !expected) return null
  const queryPrefix = `${expected}?ticket=`
  if (!normalizedPath.startsWith(queryPrefix)) return null
  const encodedTicket = normalizedPath.slice(queryPrefix.length)
  if (!/^[A-Za-z0-9_%.-]+$/.test(encodedTicket)) return null
  try {
    return { normalizedPath, relativePath, ticket: decodeURIComponent(encodedTicket) }
  } catch {
    return null
  }
}

export function parseNotificationWebsocketPath(rawPath: string): { normalizedPath: string; relativePath: string } | null {
  const normalizedPath = normalizeRightHandApiPath(rawPath)
  const relativePath = normalizeRelativeWebsocketPath(rawPath)
  if (normalizedPath !== '/ws/notification' || !relativePath) return null
  return { normalizedPath, relativePath }
}
