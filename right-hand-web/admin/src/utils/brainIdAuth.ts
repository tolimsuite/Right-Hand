import { getBrainIdLogoutUrl } from '@/api/login';
import {
  ADMIN_LOGGED_OUT_STORAGE_KEY,
  buildAdminLoginReturnTo,
  buildAdminLogoutReturnTo,
  buildAdminSsoCookies,
  buildHandoffCookieClearDirectives,
  normalizeAdminBasePath,
  resolveAdminCurrentPath,
  resolveAdminTargetPath,
  SSO_ADMIN_ORIGIN_KEY,
  SSO_ADMIN_PATH_KEY,
  SSO_TARGET_KEY,
  toAdminRoutePath,
  type AdminSsoHandoffCookies
} from './brainIdAuthCore';

const RIGHT_HAND_API_PREFIX = '/apis/right-hand.tolim.cn/v1';
let adminLogoutRedirectPending = false;

function clearLegacyHandoffCookies() {
  for (const directive of buildHandoffCookieClearDirectives()) {
    document.cookie = directive;
  }
}

function writeHandoffCookies(cookies: AdminSsoHandoffCookies) {
  document.cookie = `${SSO_TARGET_KEY}=${cookies.target}; path=/; SameSite=Lax`;
  document.cookie = `${SSO_ADMIN_ORIGIN_KEY}=${cookies.origin}; path=/; SameSite=Lax`;
  document.cookie = `${SSO_ADMIN_PATH_KEY}=${cookies.path}; path=/; SameSite=Lax`;
}

function currentAdminBase() {
  return normalizeAdminBasePath(import.meta.env.BASE_URL);
}

export function markAdminLoggedOut() {
  try {
    window.sessionStorage.setItem(ADMIN_LOGGED_OUT_STORAGE_KEY, '1');
  } catch {
    /* storage-disabled browsers still show logged-out state from the URL flag */
  }
}

export function clearAdminLoggedOut() {
  try {
    window.sessionStorage.removeItem(ADMIN_LOGGED_OUT_STORAGE_KEY);
  } catch {
    /* ignore storage error */
  }
}

export function isAdminLoggedOut(): boolean {
  try {
    return window.sessionStorage.getItem(ADMIN_LOGGED_OUT_STORAGE_KEY) === '1';
  } catch {
    return false;
  }
}

export function resolveAdminPostLoginPath(redirect = '/'): string {
  return resolveAdminTargetPath(currentAdminBase(), redirect);
}

export function startAdminBrainIdLogin(redirect = '/') {
  if (adminLogoutRedirectPending) return;
  clearAdminLoggedOut();
  const base = currentAdminBase();
  const adminOrigin = window.location.origin;
  writeHandoffCookies(buildAdminSsoCookies(adminOrigin, base, redirect));
  const officialLoginUrl = String(import.meta.env.VITE_BRAINID_LOGIN_URL || '').trim();
  if (officialLoginUrl) {
    window.location.assign(officialLoginUrl);
    return;
  }
  const route = toAdminRoutePath(base, redirect);
  const returnTo = buildAdminLoginReturnTo(adminOrigin, base, route);
  const apiBase = String(import.meta.env.VITE_APP_BASE_API || '/dev-api').replace(/\/$/, '');
  window.location.assign(`${apiBase}${RIGHT_HAND_API_PREFIX}/auth/brainid/login?returnTo=${encodeURIComponent(returnTo)}`);
}

/** 在清理 Admin-Token 前获取带 id_token_hint 的 BrainID 登出地址。 */
export async function resolveAdminBrainIdLogoutUrl(): Promise<string | null> {
  const base = currentAdminBase();
  const adminOrigin = window.location.origin;
  const returnTo = buildAdminLogoutReturnTo(adminOrigin, base);
  try {
    return await getBrainIdLogoutUrl(returnTo);
  } catch {
    return null;
  }
}

/** 清交接 Cookie、标记已退出并跳转 BrainID end-session；没有可用地址时返回 false。 */
export function startAdminBrainIdLogout(logoutUrl: string | null | undefined): boolean {
  if (typeof document !== 'undefined') clearLegacyHandoffCookies();
  markAdminLoggedOut();
  const url = String(logoutUrl || '').trim();
  if (!/^https?:\/\//i.test(url)) return false;
  adminLogoutRedirectPending = true;
  window.location.assign(url);
  return true;
}

export function consumeAdminSsoToken(): string | null {
  const url = new URL(window.location.href);
  const token = String(url.searchParams.get('token') || '').trim();
  if (!token) return null;
  url.searchParams.delete('token');
  window.history.replaceState(window.history.state, '', `${url.pathname}${url.search}${url.hash}`);
  clearLegacyHandoffCookies();
  clearAdminLoggedOut();
  return token;
}
