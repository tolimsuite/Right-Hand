import { resolveClientApiUrl } from '~/utils/api'
import { clearRightHandLoggedOut } from '~/utils/loggedOutState'

const RETURN_TO_KEY = 'right-hand:sso-return-to'
/** While navigating to the BrainID logout page, never let the route guard start a fresh login. */
let brainIdLogoutRedirectPending = false

function sanitizeReturnTo(value: string | null | undefined): string | null {
  const target = String(value || '').trim()
  if (!target.startsWith('/') || target.startsWith('//')) return null
  return target
}

/** 跳转到后端 BrainID OIDC 登录入口；只保存站内回跳路径。 */
export function startBrainIdLogin(returnTo?: string) {
  if (typeof window === 'undefined') return
  if (brainIdLogoutRedirectPending) return
  clearRightHandLoggedOut()
  const fallback = `${window.location.pathname}${window.location.search}${window.location.hash}`
  const target = sanitizeReturnTo(returnTo) || sanitizeReturnTo(fallback) || '/'
  try {
    window.sessionStorage.setItem(RETURN_TO_KEY, target)
  } catch {
    /* 登录跳转本身不因存储不可用而取消 */
  }
  // When a BrainID auth SPA is available, start there so an unauthenticated browser sees the
  // real sign-in page instead of calling the OIDC authorize endpoint directly. The local
  // return bridge uses this hint to resume the RightHand OIDC flow for the user-facing app.
  const officialLoginUrl = String(process.env.NEXT_PUBLIC_BRAINID_LOGIN_URL || '').trim()
  if (officialLoginUrl) {
    document.cookie = 'RightHand-Sso-Target=web; path=/; SameSite=Lax'
    window.location.assign(officialLoginUrl)
    return
  }
  window.location.assign(resolveClientApiUrl('/auth/brainid/login'))
}

function defaultLogoutReturnTo(): string {
  if (typeof window === 'undefined') return '/create/studio?studioMode=free'
  const current = `${window.location.pathname}${window.location.search}${window.location.hash}`
  const safe = sanitizeReturnTo(current)
  if (safe && safe.startsWith('/create/')) return safe
  if (safe && safe !== '/' && !safe.startsWith('/login') && !safe.startsWith('/mobile')) return safe
  return '/create/studio?studioMode=free'
}

/** 退出后回到 RightHand 的 BrainID OIDC 登录入口：SSO 会话有效时回到画布，无会话时显示 BrainID 登录后回到画布。 */
export function resolveBrainIdLogoutUrl(returnTo?: string): string {
  const target = sanitizeReturnTo(returnTo) || defaultLogoutReturnTo()
  return resolveClientApiUrl(`/auth/brainid/login?returnTo=${encodeURIComponent(target)}`)
}

/** 退出后直接走 RightHand OIDC 登录入口（不再跳裸 sso /login 导致进入 UC 账户页）。 */
export function startBrainIdLogout(): boolean {
  if (typeof window === 'undefined') return false
  const logoutUrl = resolveBrainIdLogoutUrl()
  if (!logoutUrl) return false
  brainIdLogoutRedirectPending = true
  document.cookie = 'RightHand-Sso-Target=web; path=/; SameSite=Lax'
  window.location.assign(logoutUrl)
  return true
}

/** 消费后端回调附加的 ?token=，并从地址栏移除，避免 token 留在历史记录中。 */
export function consumeBrainIdCallbackToken(): { token: string; returnTo: string | null } | null {
  if (typeof window === 'undefined') return null
  const current = new URL(window.location.href)
  const token = String(current.searchParams.get('token') || '').trim()
  if (!token) return null
  clearRightHandLoggedOut()
  current.searchParams.delete('token')
  window.history.replaceState(window.history.state, '', `${current.pathname}${current.search}${current.hash}`)
  let returnTo: string | null = null
  try {
    returnTo = sanitizeReturnTo(window.sessionStorage.getItem(RETURN_TO_KEY))
    window.sessionStorage.removeItem(RETURN_TO_KEY)
  } catch {
    /* ignore */
  }
  return { token, returnTo }
}

function readCookie(name: string): string {
  if (typeof document === 'undefined') return ''
  const prefix = `${name}=`
  const entry = document.cookie.split('; ').find((item) => item.startsWith(prefix))
  return entry ? entry.slice(prefix.length) : ''
}

function clearCookie(name: string) {
  document.cookie = `${name}=; Max-Age=0; path=/; SameSite=Lax`
}

/** 若 admin 发起登录，则把同一 BrainID 令牌写入同主机共享的 Admin-Token Cookie，并回到 admin。 */
export function forwardBrainIdTokenToAdmin(token: string): boolean {
  if (typeof window === 'undefined' || readCookie('RightHand-Sso-Target') !== 'admin') return false
  const originValue = readCookie('RightHand-Sso-Admin-Origin')
  const origin = originValue ? decodeURIComponent(originValue) : (process.env.NEXT_PUBLIC_ADMIN_ORIGIN || '')
  if (!origin) {
    clearCookie('RightHand-Sso-Target')
    clearCookie('RightHand-Sso-Admin-Origin')
    clearCookie('RightHand-Sso-Admin-Path')
    return false
  }
  let targetPath = '/'
  try { targetPath = decodeURIComponent(readCookie('RightHand-Sso-Admin-Path')) || '/' } catch { targetPath = '/' }
  if (!targetPath.startsWith('/') || targetPath.startsWith('//')) targetPath = '/'
  document.cookie = `Admin-Token=${encodeURIComponent(token)}; path=/; SameSite=Lax`
  clearCookie('RightHand-Sso-Target')
  clearCookie('RightHand-Sso-Admin-Origin')
  clearCookie('RightHand-Sso-Admin-Path')
  window.location.replace(new URL(targetPath, origin).toString())
  return true
}
