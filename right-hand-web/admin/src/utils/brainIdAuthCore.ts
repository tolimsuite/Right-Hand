export const SSO_TARGET_KEY = 'RightHand-Sso-Target';
export const SSO_ADMIN_ORIGIN_KEY = 'RightHand-Sso-Admin-Origin';
export const SSO_ADMIN_PATH_KEY = 'RightHand-Sso-Admin-Path';
export const ADMIN_LOGGED_OUT_STORAGE_KEY = 'right-hand-admin:logged-out';

export type AdminLoginIntent = 'logged-out' | 'callback' | 'auto-login';

export function resolveAdminLoginIntent(input: {
  loggedOut: boolean;
  hasCallbackToken: boolean;
}): AdminLoginIntent {
  if (input.loggedOut) return 'logged-out';
  if (input.hasCallbackToken) return 'callback';
  return 'auto-login';
}

export function buildHandoffCookieClearDirectives(): string[] {
  return [SSO_TARGET_KEY, SSO_ADMIN_ORIGIN_KEY, SSO_ADMIN_PATH_KEY].map(
    (name) => `${name}=; path=/; SameSite=Lax; Max-Age=0`
  );
}

export function buildAdminLogoutReturnTo(
  adminOrigin: string,
  base: string | null | undefined
): string {
  const origin = String(adminOrigin || '').replace(/\/+$/, '');
  return `${origin}${normalizeAdminBasePath(base)}login?loggedOut=1`;
}

export interface AdminSsoHandoffCookies {
  target: string;
  origin: string;
  path: string;
}

export function normalizeAdminBasePath(base?: string | null): string {
  const raw = String(base ?? '').trim();
  if (!raw || raw === '/') return '/';
  let path = raw.replace(/^[a-z][a-z0-9+.-]*:\/\/[^/]*/i, '');
  if (!path.startsWith('/')) path = `/${path}`;
  path = path.replace(/\/+/g, '/');
  if (!path.endsWith('/')) path = `${path}/`;
  return path === '//' ? '/' : path;
}

export function sanitizeAdminRoute(redirect?: string | null): string {
  const raw = String(redirect ?? '').trim();
  if (!raw.startsWith('/') || raw.startsWith('//')) return '/';
  if (raw.includes('\\') || /[\r\n\t]/.test(raw)) return '/';
  return raw;
}

function splitPathSuffix(value: string): { pathname: string; suffix: string } {
  const queryIndex = value.indexOf('?');
  const hashIndex = value.indexOf('#');
  let cut = -1;
  if (queryIndex >= 0) cut = queryIndex;
  if (hashIndex >= 0 && (cut < 0 || hashIndex < cut)) cut = hashIndex;
  if (cut < 0) return { pathname: value || '/', suffix: '' };
  return { pathname: value.slice(0, cut) || '/', suffix: value.slice(cut) };
}

export function toAdminRoutePath(base: string | null | undefined, value: string): string {
  const basePath = normalizeAdminBasePath(base);
  const safe = sanitizeAdminRoute(value);
  const split = splitPathSuffix(safe);
  let pathname = split.pathname.replace(/\/+/g, '/');
  if (basePath !== '/') {
    const baseWithoutTrailingSlash = basePath.slice(0, -1);
    if (pathname === baseWithoutTrailingSlash || pathname === `${baseWithoutTrailingSlash}/`) {
      pathname = '/';
    } else if (pathname.startsWith(`${baseWithoutTrailingSlash}/`)) {
      pathname = pathname.slice(baseWithoutTrailingSlash.length);
    }
  }
  if (!pathname.startsWith('/') || pathname.startsWith('//')) pathname = '/';
  return `${pathname}${split.suffix}`;
}

export function resolveAdminTargetPath(base: string | null | undefined, redirect?: string | null): string {
  const basePath = normalizeAdminBasePath(base);
  const route = toAdminRoutePath(basePath, sanitizeAdminRoute(redirect));
  if (basePath === '/') return sanitizeAdminRoute(route);
  const split = splitPathSuffix(route);
  const baseWithoutTrailingSlash = basePath.slice(0, -1);
  const fullPath = split.pathname === '/' ? basePath : `${baseWithoutTrailingSlash}${split.pathname}`;
  return `${fullPath}${split.suffix}`;
}

export function buildAdminSsoCookies(
  adminOrigin: string,
  base: string | null | undefined,
  redirect?: string | null
): AdminSsoHandoffCookies {
  return {
    target: 'admin',
    origin: encodeURIComponent(adminOrigin),
    path: encodeURIComponent(resolveAdminTargetPath(base, redirect))
  };
}

export function buildAdminLoginReturnTo(
  adminOrigin: string,
  base: string | null | undefined,
  redirect?: string | null
): string {
  const basePath = normalizeAdminBasePath(base);
  const route = basePath === '/' ? sanitizeAdminRoute(redirect) : '/';
  return `${adminOrigin}/login?redirect=${encodeURIComponent(route)}`;
}

export function resolveAdminCurrentPath(
  base: string | null | undefined,
  pathname: string,
  search = '',
  hash = ''
): string {
  const basePath = normalizeAdminBasePath(base);
  const route = toAdminRoutePath(basePath, `${pathname || '/'}${search}${hash}`);
  const routePathname = splitPathSuffix(route).pathname;
  if (routePathname === '/' || routePathname === '/login') {
    return resolveAdminTargetPath(basePath, '/');
  }
  return resolveAdminTargetPath(basePath, route);
}
