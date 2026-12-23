#!/usr/bin/env node
// Official comic / prompt-library cover deployment manifest + verification.
// Usage:
//   node deploy/assets/asset-manifest.mjs build  --profile <profileDir> --out <manifest.json>
//   node deploy/assets/asset-manifest.mjs verify --manifest <manifest.json> --profile <profileDir> [--http-api http://127.0.0.1:8080 --http-web http://127.0.0.1:3100/url]
// Auth (build only): RIGHT_HAND_TOKEN env or --token-file JSON {"token":"..."}; default .right-hand-local/p14-token.json.
// The manifest contains only public asset paths/hashes/content-types, never credentials.
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { fileURLToPath } from 'node:url';

const CWD = process.cwd();
const argv = process.argv.slice(2);
const command = argv[0];
function arg(name, fallback) { const i = argv.indexOf(name); return i >= 0 && argv[i + 1] !== undefined ? argv[i + 1] : fallback; }
function has(name) { return argv.includes(name); }
const base = String(arg('--base', process.env.RIGHT_HAND_API_BASE || 'http://127.0.0.1:8080')).replace(/\/+$/, '');
const API = '/apis/right-hand.tolim.cn/v1';
let token = process.env.RIGHT_HAND_TOKEN || '';
if (!token) { const tf = path.resolve(CWD, arg('--token-file', '.right-hand-local/p14-token.json')); if (fs.existsSync(tf)) { try { token = JSON.parse(fs.readFileSync(tf, 'utf8')).token || ''; } catch { /* handled */ } } }
if (!token) { console.error('Missing admin token: set RIGHT_HAND_TOKEN or --token-file'); process.exit(2); }

const MIME = { '.jpg': 'image/jpeg', '.jpeg': 'image/jpeg', '.png': 'image/png', '.webp': 'image/webp', '.gif': 'image/gif', '.mp4': 'video/mp4', '.webm': 'video/webm' };
function extOf(p) { return path.extname(p).toLowerCase(); }
function sha256File(abs) { return crypto.createHash('sha256').update(fs.readFileSync(abs)).digest('hex'); }
async function api(pathQuery) {
  const r = await fetch(base + API + pathQuery, { headers: { Authorization: 'Bearer ' + token } });
  const j = await r.json().catch(() => ({}));
  if (r.status >= 400 || j.code !== 200) throw new Error('GET ' + pathQuery + ' HTTP ' + r.status + ' code ' + j.code + ' ' + String(j.msg || '').slice(0, 160));
  return j;
}
function decodeProfileUrl(rawUrl) {
  if (!rawUrl.startsWith('/profile/')) return null;
  let rel = rawUrl.slice('/profile/'.length).split('?')[0].split('#')[0];
  try { rel = rel.split('/').map((s) => decodeURIComponent(s)).join('/'); } catch { /* keep raw */ }
  return rel.replace(/\\/g, '/').replace(/^\/+/, '');
}
function resolveAsset(profileDir, officialRelativePath) {
  const direct = path.join(profileDir, ...officialRelativePath.split('/'));
  if (fs.existsSync(direct) && fs.statSync(direct).isFile()) return { absolute: direct, storedRelativePath: officialRelativePath, usedWindowsAlias: false };
  const aliasRelativePath = officialRelativePath.split('/').map((s) => s.replace(/:/g, '：')).join('/');
  if (aliasRelativePath !== officialRelativePath) {
    const alias = path.join(profileDir, ...aliasRelativePath.split('/'));
    if (fs.existsSync(alias) && fs.statSync(alias).isFile()) {
      if (process.platform !== 'win32') throw new Error('Only Windows fullwidth alias exists for official colon filename: ' + officialRelativePath + ' (Linux must ship the official original filename)');
      return { absolute: alias, storedRelativePath: aliasRelativePath, usedWindowsAlias: true, windowsAliasPath: aliasRelativePath };
    }
  }
  return null;
}
function walk(dir, out = []) { for (const entry of fs.readdirSync(dir, { withFileTypes: true })) { const p = path.join(dir, entry.name); if (entry.isDirectory()) walk(p, out); else out.push(p); } return out; }
function canonicalUrl(url) { return String(url || '').trim(); }

async function build() {
  const profileDir = path.resolve(CWD, arg('--profile', process.env.RIGHT_HAND_PROFILE || '.right-hand-local/right-hand-upload'));
  if (!fs.existsSync(profileDir)) throw new Error('Profile directory missing: ' + profileDir);
  const comic = await api('/comicasset/list?pageNum=1&pageSize=1000');
  const prompt = await api('/promptlib/list?pageNum=1&pageSize=1000');
  const comicRows = comic.rows || [];
  const promptRows = prompt.rows || [];
  const entries = new Map();
  const skippedNonProfile = [];
  for (const row of comicRows) {
    const url = canonicalUrl(row.imageUrl);
    if (!url.startsWith('/profile/')) { if (url) skippedNonProfile.push({ source: 'comicasset', id: row.id, url }); continue; }
    const rel = decodeProfileUrl(url);
    if (!entries.has(url)) entries.set(url, { url, sources: [], assetIds: [], officialRelativePath: rel, game: null });
    const e = entries.get(url); e.sources.push('comicasset'); e.assetIds.push(row.id);
  }
  for (const row of promptRows) {
    const url = canonicalUrl(row.coverUrl);
    if (!url.startsWith('/profile/')) continue;
    const rel = decodeProfileUrl(url);
    if (!entries.has(url)) entries.set(url, { url, sources: [], assetIds: [], officialRelativePath: rel });
    const e = entries.get(url); e.sources.push('promptlib'); e.assetIds.push(row.id);
  }
  const manifestEntries = [];
  const errors = [];
  const mappedFiles = new Set();
  for (const e of [...entries.values()].sort((a, b) => a.url.localeCompare(b.url))) {
    const resolution = resolveAsset(profileDir, e.officialRelativePath);
    if (!resolution) { errors.push({ url: e.url, error: 'file missing for officialRelativePath ' + e.officialRelativePath }); continue; }
    const ext = extOf(resolution.absolute);
    const contentType = MIME[ext];
    if (!contentType) { errors.push({ url: e.url, error: 'unsupported extension ' + ext }); continue; }
    const stat = fs.statSync(resolution.absolute);
    const sha256 = sha256File(resolution.absolute);
    mappedFiles.add(path.relative(profileDir, resolution.absolute).replace(/\\/g, '/'));
    manifestEntries.push({
      url: e.url,
      officialRelativePath: e.officialRelativePath,
      storedRelativePath: resolution.storedRelativePath,
      ...(resolution.windowsAliasPath ? { windowsAliasPath: resolution.windowsAliasPath } : {}),
      size: stat.size,
      sha256,
      contentType,
      sources: [...new Set(e.sources)].sort(),
      assetIds: e.assetIds,
    });
  }
  const allFiles = walk(profileDir).map((p) => path.relative(profileDir, p).replace(/\\/g, '/'));
  const orphanFiles = allFiles.filter((f) => !mappedFiles.has(f));
  const summary = {
    builtAt: new Date().toISOString(),
    profileDir,
    adminRows: { comicasset: comicRows.length, promptlib: promptRows.length },
    uniqueCoverUrls: entries.size,
    mappedEntries: manifestEntries.length,
    totalBytes: manifestEntries.reduce((n, e) => n + e.size, 0),
    byContentType: manifestEntries.reduce((acc, e) => { acc[e.contentType] = (acc[e.contentType] || 0) + 1; return acc; }, {}),
    windowsAliasEntries: manifestEntries.filter((e) => e.windowsAliasPath).map((e) => ({ officialRelativePath: e.officialRelativePath, windowsAliasPath: e.windowsAliasPath })),
    skippedNonProfile,
    orphanFiles,
    errors,
  };
  if (summary.skippedNonProfile.length || summary.orphanFiles.length || summary.errors.length) {
    console.error(JSON.stringify({ ok: false, summary }, null, 2)); process.exit(1);
  }
  const manifest = { schemaVersion: 1, generatedAt: summary.builtAt, summary, entries: manifestEntries };
  const out = path.resolve(CWD, arg('--out', '.right-hand-local/p14-assets-manifest.json'));
  fs.mkdirSync(path.dirname(out), { recursive: true }); fs.writeFileSync(out, JSON.stringify(manifest, null, 1) + '\n', 'utf8');
  console.log(JSON.stringify({ ok: true, out, ...summary, windowsAliasEntries: summary.windowsAliasEntries.length }, null, 2));
}

async function verify() {
  const manifest = JSON.parse(fs.readFileSync(path.resolve(CWD, arg('--manifest', '.right-hand-local/p14-assets-manifest.json')), 'utf8'));
  const profileDir = path.resolve(CWD, arg('--profile', process.env.RIGHT_HAND_PROFILE || manifest.summary.profileDir));
  const apiBase = String(arg('--http-api', base)).replace(/\/+$/, '');
  const webBase = String(arg('--http-web', 'http://127.0.0.1:3100/url')).replace(/\/+$/, '');
  const skipHttp = has('--skip-http');
  const failures = [];
  let hashOk = 0;
  for (const e of manifest.entries) {
    const resolution = resolveAsset(profileDir, e.officialRelativePath);
    if (!resolution) { failures.push({ url: e.url, stage: 'disk', error: 'missing' }); continue; }
    const actualHash = sha256File(resolution.absolute);
    if (actualHash !== e.sha256) { failures.push({ url: e.url, stage: 'disk', error: 'sha256 mismatch' }); continue; }
    if (resolution.storedRelativePath !== e.storedRelativePath) { failures.push({ url: e.url, stage: 'disk', error: 'alias path mismatch' }); continue; }
    hashOk++;
  }
  let apiOk = 0, webOk = 0;
  if (!skipHttp) {
    const work = [...manifest.entries]; let idx = 0;
    async function worker() {
      while (idx < work.length) {
        const e = work[idx++];
        for (const [stage, target] of [[ 'api', apiBase + e.url ], [ 'web', webBase.replace(/\/$/, '') + e.url ]]) {
          try {
            const r = await fetch(target);
            const ct = String(r.headers.get('content-type') || '').split(';')[0].trim().toLowerCase();
            const buf = Buffer.from(await r.arrayBuffer());
            const hash = crypto.createHash('sha256').update(buf).digest('hex');
            const ok = r.status === 200 && ct === e.contentType && buf.length === e.size && hash === e.sha256;
            if (!ok) failures.push({ url: e.url, stage, http: r.status, contentType: ct, expectedType: e.contentType, bytes: buf.length, expectedSize: e.size, hashMatch: hash === e.sha256 });
            else if (stage === 'api') apiOk++; else webOk++;
          } catch (error) { failures.push({ url: e.url, stage, error: String(error) }); }
        }
      }
    }
    await Promise.all(Array.from({ length: 8 }, () => worker()));
  }
  const report = { checkedAt: new Date().toISOString(), manifestEntries: manifest.entries.length, diskHashOk: hashOk, apiOk, webOk, failures, ok: failures.length === 0 && hashOk === manifest.entries.length && (skipHttp || (apiOk === manifest.entries.length && webOk === manifest.entries.length)) };
  const out = path.resolve(CWD, arg('--out', '.right-hand-local/p14-assets-verify.json'));
  fs.writeFileSync(out, JSON.stringify(report, null, 1) + '\n', 'utf8');
  console.log(JSON.stringify({ out, ok: report.ok, manifestEntries: report.manifestEntries, diskHashOk: report.diskHashOk, apiOk: report.apiOk, webOk: report.webOk, failureCount: failures.length, sampleFailures: failures.slice(0, 10) }, null, 2));
  process.exit(report.ok ? 0 : 1);
}

if (!command || command === '--help' || command === '-h') { console.log('commands: build --profile <dir> --out <manifest.json> | verify --manifest <manifest.json> --profile <dir> [--skip-http]'); process.exit(0); }
if (command === 'build') await build(); else if (command === 'verify') await verify(); else { console.error('Unknown command ' + command); process.exit(2); }
