const RIGHT_HAND_API_PREFIX = '/apis/right-hand.tolim.cn/v1'
const TARGET_KEY = 'RightHand-Sso-Target'
const ORIGIN_KEY = 'RightHand-Sso-Admin-Origin'
const PATH_KEY = 'RightHand-Sso-Admin-Path'
let adminLogoutRedirectPending = false;

function clearLegacyHandoffCookies() {
  for (const name of [TARGET_KEY, ORIGIN_KEY, PATH_KEY]) {
    document.cookie = `${name}=; path=/; SameSite=Lax; Max-Age=0`;
  }
}

/** 直接让后端 BrainID 回调到管理端自己的 /login，不再借道 web 落地页。 */
export function startAdminBrainIdLogin(redirect = '/') {
  if (adminLogoutRedirectPending) return;
  const target = redirect.startsWith('/') && !redirect.startsWith('//') ? redirect : '/';
  clearLegacyHandoffCookies();
  // When BrainID's official login SPA is deployed locally, sign in there first.
  const officialLoginUrl = String(import.meta.env.VITE_BRAINID_LOGIN_URL || '').trim();
  if (officialLoginUrl) {
    window.location.assign(officialLoginUrl);
    return;
  }
  const returnTo = `${window.location.origin}/login?redirect=${encodeURIComponent(target)}`;
  const base = String(import.meta.env.VITE_APP_BASE_API || '/dev-api').replace(/\/$/, '');
  window.location.assign(`${base}${RIGHT_HAND_API_PREFIX}/auth/brainid/login?returnTo=${encodeURIComponent(returnTo)}`);
}

/** Local deployments may provide a BrainID logout page that also clears the SSO session. */
export function startAdminBrainIdLogout(): boolean {
  const officialLogoutUrl = String(import.meta.env.VITE_BRAINID_LOGOUT_URL || '').trim();
  if (!officialLogoutUrl) return false;
  adminLogoutRedirectPending = true;
  document.cookie = `${TARGET_KEY}=admin; path=/; SameSite=Lax`;
  window.location.assign(officialLogoutUrl);
  return true;
}

/** 后端 BrainID 回调把令牌附在 ?token= 时消费并清掉地址栏参数。 */
export function consumeAdminSsoToken(): string | null {
  const url = new URL(window.location.href);
  const token = String(url.searchParams.get('token') || '').trim();
  if (!token) return null;
  url.searchParams.delete('token');
  window.history.replaceState(window.history.state, '', `${url.pathname}${url.search}${url.hash}`);
  clearLegacyHandoffCookies();
  return token;
}
