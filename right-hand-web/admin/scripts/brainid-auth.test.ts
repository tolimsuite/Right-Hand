import assert from 'node:assert/strict';
import {
  ADMIN_LOGGED_OUT_STORAGE_KEY,
  buildAdminLoginReturnTo,
  buildAdminLogoutReturnTo,
  buildAdminSsoCookies,
  buildHandoffCookieClearDirectives,
  normalizeAdminBasePath,
  resolveAdminCurrentPath,
  resolveAdminLoginIntent,
  resolveAdminTargetPath,
  sanitizeAdminRoute,
  toAdminRoutePath
} from '../src/utils/brainIdAuthCore.ts';

assert.equal(normalizeAdminBasePath('/'), '/');
assert.equal(normalizeAdminBasePath('/admin/'), '/admin/');
assert.equal(normalizeAdminBasePath('/admin'), '/admin/');
assert.equal(normalizeAdminBasePath('admin/'), '/admin/');
assert.equal(normalizeAdminBasePath('https://example.test/admin/'), '/admin/');

assert.equal(sanitizeAdminRoute('/system/user?page=1'), '/system/user?page=1');
assert.equal(sanitizeAdminRoute('//evil.test/path'), '/');
assert.equal(sanitizeAdminRoute('https://evil.test/path'), '/');
assert.equal(sanitizeAdminRoute(''), '/');

assert.equal(toAdminRoutePath('/admin/', '/'), '/');
assert.equal(toAdminRoutePath('/admin/', '/system/user?page=1'), '/system/user?page=1');
assert.equal(toAdminRoutePath('/admin/', '/admin/system/user?page=1'), '/system/user?page=1');
assert.equal(toAdminRoutePath('/', '/system/user'), '/system/user');

assert.equal(resolveAdminTargetPath('/admin/', '/'), '/admin/');
assert.equal(resolveAdminTargetPath('/admin/', '/system/user?page=1'), '/admin/system/user?page=1');
assert.equal(resolveAdminTargetPath('/admin/', '/admin/system/user?page=1'), '/admin/system/user?page=1');
assert.equal(resolveAdminTargetPath('/admin/', '//evil.test/path'), '/admin/');
assert.equal(resolveAdminTargetPath('/', '/'), '/');
assert.equal(resolveAdminTargetPath('/', '/system/user'), '/system/user');
assert.equal(resolveAdminTargetPath('/', '//evil.test/path'), '/');

const subpathCookies = buildAdminSsoCookies('http://127.0.0.1:18088', '/admin/', '/system/user?page=1');
assert.equal(subpathCookies.target, 'admin');
assert.equal(subpathCookies.origin, encodeURIComponent('http://127.0.0.1:18088'));
assert.equal(subpathCookies.path, encodeURIComponent('/admin/system/user?page=1'));

const rootCookies = buildAdminSsoCookies('http://127.0.0.1:5173', '/', '/system/user');
assert.equal(rootCookies.origin, encodeURIComponent('http://127.0.0.1:5173'));
assert.equal(rootCookies.path, encodeURIComponent('/system/user'));

assert.equal(
  buildAdminLoginReturnTo('http://127.0.0.1:18088', '/admin/', '/system/user'),
  'http://127.0.0.1:18088/login?redirect=%2F'
);
assert.equal(
  buildAdminLoginReturnTo('http://127.0.0.1:5173', '/', '/system/user'),
  'http://127.0.0.1:5173/login?redirect=%2Fsystem%2Fuser'
);

assert.equal(resolveAdminCurrentPath('/admin/', '/admin/index'), '/admin/index');
assert.equal(resolveAdminCurrentPath('/admin/', '/admin/system/user', '?page=1'), '/admin/system/user?page=1');
assert.equal(resolveAdminCurrentPath('/admin/', '/admin/'), '/admin/');
assert.equal(resolveAdminCurrentPath('/admin/', '/admin/login'), '/admin/');
assert.equal(resolveAdminCurrentPath('/admin/', '/'), '/admin/');
assert.equal(resolveAdminCurrentPath('/', '/system/user', '?page=1'), '/system/user?page=1');
assert.equal(resolveAdminCurrentPath('/', '/login'), '/');
assert.equal(resolveAdminCurrentPath('/', '/'), '/');

assert.equal(
  buildAdminLogoutReturnTo('http://127.0.0.1:18088', '/admin/'),
  'http://127.0.0.1:18088/admin/login?loggedOut=1'
);
assert.equal(
  buildAdminLogoutReturnTo('http://127.0.0.1:18088/', '/admin'),
  'http://127.0.0.1:18088/admin/login?loggedOut=1'
);
assert.equal(
  buildAdminLogoutReturnTo('http://127.0.0.1:5173', '/'),
  'http://127.0.0.1:5173/login?loggedOut=1'
);
assert.equal(
  buildAdminLogoutReturnTo('http://127.0.0.1:18088', '/admin/').includes('/auth/brainid/login'),
  false
);

const clearDirectives = buildHandoffCookieClearDirectives();
assert.equal(clearDirectives.length, 3);
assert.deepEqual(clearDirectives, [
  'RightHand-Sso-Target=; path=/; SameSite=Lax; Max-Age=0',
  'RightHand-Sso-Admin-Origin=; path=/; SameSite=Lax; Max-Age=0',
  'RightHand-Sso-Admin-Path=; path=/; SameSite=Lax; Max-Age=0'
]);

assert.equal(ADMIN_LOGGED_OUT_STORAGE_KEY, 'right-hand-admin:logged-out');
assert.equal(resolveAdminLoginIntent({ loggedOut: true, hasCallbackToken: false }), 'logged-out');
assert.equal(resolveAdminLoginIntent({ loggedOut: true, hasCallbackToken: true }), 'logged-out');
assert.equal(resolveAdminLoginIntent({ loggedOut: false, hasCallbackToken: true }), 'callback');
assert.equal(resolveAdminLoginIntent({ loggedOut: false, hasCallbackToken: false }), 'auto-login');

console.log('brainid auth tests passed');
