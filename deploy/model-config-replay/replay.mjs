#!/usr/bin/env node
// RightHand model presentation/override + function-pool replay (admin API only).
// Usage:
//   node deploy/model-config-replay/replay.mjs export --out <bundle.json>
//   node deploy/model-config-replay/replay.mjs import --in <bundle.json> [--dry-run] [--prune-overrides]
//   node deploy/model-config-replay/replay.mjs verify --bundle <bundle.json> [--out <report.json>]
//   node deploy/model-config-replay/replay.mjs clear-overrides --confirm-clear-local-test-config
// Auth: RIGHT_HAND_TOKEN env or --token-file <json with {"token":"..."}>; default .right-hand-local/p14-token.json.
// Base: RIGHT_HAND_API_BASE / --base; default http://127.0.0.1:8080. Never logs the token.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const CWD = process.cwd();
const argv = process.argv.slice(2);
const command = argv[0];
function arg(name, fallback) {
  const i = argv.indexOf(name);
  return i >= 0 && argv[i + 1] !== undefined ? argv[i + 1] : fallback;
}
function has(name) { return argv.includes(name); }
const base = String(arg('--base', process.env.RIGHT_HAND_API_BASE || 'http://127.0.0.1:8080')).replace(/\/+$/, '');
const API = '/apis/right-hand.tolim.cn/v1';
const tokenFile = path.resolve(CWD, arg('--token-file', '.right-hand-local/p14-token.json'));
let token = process.env.RIGHT_HAND_TOKEN || '';
if (!token && fs.existsSync(tokenFile)) {
  try { const j = JSON.parse(fs.readFileSync(tokenFile, 'utf8')); token = j.token || j.accessToken || ''; } catch { /* handled below */ }
}
if (!token) { console.error('Missing admin token: set RIGHT_HAND_TOKEN or use --token-file'); process.exit(2); }

async function api(method, endpoint, body) {
  const r = await fetch(base + API + endpoint, {
    method,
    headers: { Authorization: 'Bearer ' + token, ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}) },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const text = await r.text();
  let json;
  try { json = text ? JSON.parse(text) : {}; } catch { throw new Error(method + ' ' + endpoint + ' non-JSON HTTP ' + r.status + ': ' + text.slice(0, 160)); }
  if (r.status >= 400 || json.code !== 200) {
    throw new Error(method + ' ' + endpoint + ' HTTP ' + r.status + ' business code ' + json.code + ' msg=' + String(json.msg || '').slice(0, 240));
  }
  return json;
}

function canonical(value) {
  if (Array.isArray(value)) return value.map(canonical);
  if (value && typeof value === 'object') {
    return Object.fromEntries(Object.keys(value).sort().map((k) => [k, canonical(value[k])]));
  }
  return value;
}
function same(a, b) { return JSON.stringify(canonical(a)) === JSON.stringify(canonical(b)); }
function parseMaybeJson(value) { if (typeof value !== 'string') return value; try { return JSON.parse(value); } catch { return value; } }
function readJsonFile(file) { return JSON.parse(fs.readFileSync(path.resolve(CWD, file), 'utf8')); }
function writeJsonFile(file, value) {
  const p = path.resolve(CWD, file); fs.mkdirSync(path.dirname(p), { recursive: true });
  fs.writeFileSync(p, JSON.stringify(value, null, 1) + '\n', 'utf8'); return p;
}

async function listModels() {
  const j = await api('GET', '/model/list?pageNum=1&pageSize=500');
  return j.rows || j.data?.rows || j.data || [];
}
async function getModelDetail(id) { return (await api('GET', '/model/' + id)).data; }
async function getOverrides() {
  const j = await api('GET', '/config/config/list?category=model_capability_override&pageNum=1&pageSize=1000');
  return (j.rows || []).filter((r) => r.category === 'model_capability_override' && String(r.delFlag ?? '0') !== '1')
    .map((r) => ({ configName: String(r.configName || '').trim().toLowerCase(), configValue: String(r.configValue ?? ''), id: r.id }))
    .sort((a, b) => a.configName.localeCompare(b.configName));
}
async function getUserModels() {
  const j = await api('POST', '/user/model/list', { pageNum: 1, pageSize: 500 });
  const data = j.data;
  return Array.isArray(data) ? data : (data?.rows || data?.list || []);
}
function sanitizePool(detail, idToCode) {
  // sortOrder is the display order the admin API persists; preserve it and keep the first
  // occurrence order of model codes (also used to rebuild the ordered modelIds list).
  const bindings = (detail.modelBindings || []).map((b) => ({
    modelCode: idToCode[String(b.modelId)] || ('#' + b.modelId),
    funcCode: b.funcCode || detail.funcCode,
    capabilityCode: b.capabilityCode,
    defaultCapability: !!b.defaultCapability,
    sortOrder: Number(b.sortOrder ?? 0),
  })).sort((a, b) => a.sortOrder - b.sortOrder || a.modelCode.localeCompare(b.modelCode) || a.funcCode.localeCompare(b.funcCode) || a.capabilityCode.localeCompare(b.capabilityCode));
  const modelCodes = [];
  for (const binding of bindings) if (!modelCodes.includes(binding.modelCode)) modelCodes.push(binding.modelCode);
  return { funcCode: detail.funcCode, funcName: detail.funcName, generateMode: detail.generateMode, modelType: detail.modelType, status: String(detail.status ?? '0'), delFlag: String(detail.delFlag ?? '0'), modelCodes, bindings };
}
async function getPools(rows) {
  const idToCode = Object.fromEntries(rows.map((r) => [String(r.id), r.modelCode]));
  const list = await api('GET', '/funcconfig/list');
  const pools = [];
  for (const row of (list.rows || [])) {
    const d = (await api('GET', '/funcconfig/' + row.id)).data;
    if (d) pools.push(sanitizePool(d, idToCode));
  }
  return pools.sort((a, b) => String(a.funcCode).localeCompare(String(b.funcCode)));
}
async function exportState() {
  const rows = await listModels();
  const byCode = {};
  for (const row of rows) {
    const detail = await getModelDetail(row.id);
    if (!detail) throw new Error('GET /model/' + row.id + ' returned no data for ' + row.modelCode);
    byCode[row.modelCode] = detail;
  }
  return {
    schemaVersion: 1,
    generatedAt: new Date().toISOString(),
    sourceBase: base,
    models: Object.keys(byCode).sort().map((code) => ({ modelCode: code, detail: byCode[code] })),
    overrides: (await getOverrides()).map(({ configName, configValue }) => ({ configName, configValue })),
    pools: await getPools(rows),
    userModels: await getUserModels(),
  };
}

const VOLATILE_KEYS = new Set(['id', 'configVersion', 'createBy', 'createTime', 'updateBy', 'updateTime', 'requestId']);
function normalizeDetail(detail) {
  const copy = JSON.parse(JSON.stringify(detail));
  function strip(node) {
    if (Array.isArray(node)) { for (const item of node) strip(item); return; }
    if (!node || typeof node !== 'object') return;
    for (const key of Object.keys(node)) { if (VOLATILE_KEYS.has(key)) delete node[key]; else strip(node[key]); }
  }
  strip(copy);
  if (Array.isArray(copy.capabilities)) copy.capabilities.sort((a, b) => String(a.code).localeCompare(String(b.code)));
  if (Array.isArray(copy.businessBindings)) copy.businessBindings.sort((a, b) => [a.funcCode, a.capabilityCode, a.sortOrder].join('|').localeCompare([b.funcCode, b.capabilityCode, b.sortOrder].join('|')));
  return copy;
}
function diffPaths(a, b, at = '', out = [], limit = 60) {
  if (out.length >= limit) return out;
  if (same(a, b)) return out;
  const ta = Array.isArray(a) ? 'array' : a === null ? 'null' : typeof a;
  const tb = Array.isArray(b) ? 'array' : b === null ? 'null' : typeof b;
  if (ta !== tb) { out.push(at + ': type ' + ta + ' != ' + tb); return out; }
  if (ta === 'array') {
    if (a.length !== b.length) out.push(at + ': length ' + a.length + ' != ' + b.length);
    for (let i = 0; i < Math.min(a.length, b.length) && out.length < limit; i++) diffPaths(a[i], b[i], at + '[' + i + ']', out, limit);
    return out;
  }
  if (ta === 'object') {
    for (const k of [...new Set([...Object.keys(a), ...Object.keys(b)])].sort()) {
      if (out.length >= limit) break;
      if (!(k in a)) out.push(at + '.' + k + ': missing in expected');
      else if (!(k in b)) out.push(at + '.' + k + ': missing in actual');
      else diffPaths(a[k], b[k], at + '.' + k, out, limit);
    }
    return out;
  }
  out.push(at + ': ' + JSON.stringify(a).slice(0, 100) + ' != ' + JSON.stringify(b).slice(0, 100));
  return out;
}

async function verifyAgainst(current, baseline) {
  const report = { checkedAt: new Date().toISOString(), base, ok: true, sections: {} };
  const expectedModels = new Map(baseline.models.map((m) => [m.modelCode, normalizeDetail(m.detail)]));
  const actualModels = new Map(current.models.map((m) => [m.modelCode, normalizeDetail(m.detail)]));
  const modelDiff = [];
  for (const code of expectedModels.keys()) {
    if (!actualModels.has(code)) modelDiff.push('missing model ' + code);
    else { const d = diffPaths(expectedModels.get(code), actualModels.get(code), code); if (d.length) modelDiff.push(...d); }
  }
  for (const code of actualModels.keys()) if (!expectedModels.has(code)) modelDiff.push('extra model ' + code);
  report.sections.adminModelDetails = { expected: expectedModels.size, actual: actualModels.size, equal: modelDiff.length === 0, diffs: modelDiff.slice(0, 30) };

  const expectedOverrides = baseline.overrides.map((o) => ({ configName: o.configName, value: parseMaybeJson(o.configValue) }));
  const actualOverrides = current.overrides.map((o) => ({ configName: o.configName, value: parseMaybeJson(o.configValue) }));
  const overrideDiff = diffPaths(canonical(expectedOverrides), canonical(actualOverrides), 'overrides', [], 30);
  // PUT /model derives only real differences. A stale no-op override document may therefore
  // disappear after replay without changing any effective model field; the effective admin
  // detail and user list checks above are authoritative in that case.
  const rawOverridesEqual = overrideDiff.length === 0;
  report.sections.modelCapabilityOverrides = { expected: expectedOverrides.map((o) => o.configName), actual: actualOverrides.map((o) => o.configName), rawEqual: rawOverridesEqual, equal: rawOverridesEqual || report.sections.adminModelDetails.equal, diffs: overrideDiff, note: rawOverridesEqual ? 'override documents identical' : 'raw document drift accepted only because effective admin model details are identical (no-op override)' };

  const poolDiff = diffPaths(baseline.pools, current.pools, 'pools', [], 30);
  report.sections.functionPools = { expected: baseline.pools.map((p) => p.funcCode + ':' + p.bindings.length), actual: current.pools.map((p) => p.funcCode + ':' + p.bindings.length), equal: poolDiff.length === 0, diffs: poolDiff };

  const expectedUser = [...baseline.userModels].sort((a, b) => String(a.modelCode).localeCompare(String(b.modelCode)));
  const actualUser = [...current.userModels].sort((a, b) => String(a.modelCode).localeCompare(String(b.modelCode)));
  const userDiff = diffPaths(canonical(expectedUser), canonical(actualUser), 'userModels', [], 30);
  report.sections.userModelList = { expected: expectedUser.length, actual: actualUser.length, equal: userDiff.length === 0, diffs: userDiff };

  report.ok = Object.values(report.sections).every((s) => s.equal);
  return report;
}

async function putModel(modelCode, detail, rowsByCode) {
  const target = rowsByCode.get(modelCode);
  if (!target) throw new Error('Target environment is missing model ' + modelCode);
  const payload = JSON.parse(JSON.stringify(detail));
  payload.id = target.id;
  payload.modelCode = modelCode;
  await api('PUT', '/model', payload);
}

async function importBundle(bundle, { dryRun = false, pruneOverrides = false }) {
  const rows = await listModels();
  const rowsByCode = new Map(rows.map((r) => [r.modelCode, r]));
  const before = await exportState();
  if (!dryRun) writeJsonFile('.right-hand-local/p14-replay-pre-import-backup.json', before);

  const overrideRouteKeys = new Set(bundle.overrides.map((o) => String(o.configName).trim().toLowerCase()));
  const result = { startedAt: new Date().toISOString(), base, dryRun, models: { changed: [], unchanged: 0, failed: [] }, overridesPruned: [], pools: { changed: [], unchanged: 0, failed: [] } };
  const bundleModels = new Map(bundle.models.map((m) => [m.modelCode, m.detail]));
  const beforeModels = new Map(before.models.map((m) => [m.modelCode, m.detail]));

  for (const model of bundle.models) {
    const route = String(model.detail.heartRouteKey || '').trim().toLowerCase();
    if (!overrideRouteKeys.has(route)) continue;
    const currentNormalized = beforeModels.has(model.modelCode) ? normalizeDetail(beforeModels.get(model.modelCode)) : null;
    const expectedNormalized = normalizeDetail(model.detail);
    if (currentNormalized && same(currentNormalized, expectedNormalized)) { result.models.unchanged++; continue; }
    if (dryRun) { result.models.changed.push(model.modelCode); continue; }
    try { await putModel(model.modelCode, model.detail, rowsByCode); result.models.changed.push(model.modelCode); }
    catch (error) { result.models.failed.push({ modelCode: model.modelCode, error: error.message }); }
  }

  if (pruneOverrides && !dryRun && result.models.failed.length === 0) {
    const currentOverrides = await getOverrides();
    for (const row of currentOverrides) if (!overrideRouteKeys.has(row.configName) && row.id !== undefined) {
      try { await api('DELETE', '/config/config/' + row.id); result.overridesPruned.push(row.configName); }
      catch (error) { result.models.failed.push({ configName: row.configName, error: error.message }); }
    }
  }

  const targetRows = await listModels();
  const idByCode = Object.fromEntries(targetRows.map((r) => [r.modelCode, r.id]));
  const currentPools = await getPools(targetRows);
  const currentPoolByCode = new Map(currentPools.map((p) => [p.funcCode, p]));
  const poolList = (await api('GET', '/funcconfig/list')).rows || [];
  const poolIdByCode = Object.fromEntries(poolList.map((p) => [p.funcCode, p.id]));
  for (const pool of bundle.pools) {
    const existing = currentPoolByCode.get(pool.funcCode);
    if (existing && same(existing, pool)) { result.pools.unchanged++; continue; }
    const missing = pool.bindings.map((b) => b.modelCode).filter((code) => idByCode[code] === undefined);
    if (missing.length) { result.pools.failed.push({ funcCode: pool.funcCode, error: 'missing models: ' + [...new Set(missing)].join(',') }); continue; }
    const desiredBindings = [...pool.bindings].sort((a, b) => Number(a.sortOrder ?? 0) - Number(b.sortOrder ?? 0)).map((b) => ({ funcCode: pool.funcCode, modelId: idByCode[b.modelCode], capabilityCode: b.capabilityCode, defaultCapability: !!b.defaultCapability, sortOrder: Number(b.sortOrder ?? 0) }));
    const payload = { funcName: pool.funcName, funcCode: pool.funcCode, modelType: pool.modelType, generateMode: pool.generateMode, modelIds: JSON.stringify([...new Set(desiredBindings.map((b) => b.modelId))]), status: pool.status, delFlag: pool.delFlag, modelBindings: desiredBindings };
    if (dryRun) { result.pools.changed.push(pool.funcCode); continue; }
    try {
      if (poolIdByCode[pool.funcCode] !== undefined) await api('PUT', '/funcconfig', { ...payload, id: poolIdByCode[pool.funcCode] });
      else await api('POST', '/funcconfig', payload);
      result.pools.changed.push(pool.funcCode);
    } catch (error) { result.pools.failed.push({ funcCode: pool.funcCode, error: error.message }); }
  }
  result.finishedAt = new Date().toISOString();
  return result;
}

if (!command || command === '--help' || command === '-h') {
  console.log('commands: export --out <file> | import --in <file> [--dry-run] [--prune-overrides] | verify --bundle <file> [--out <report>] | clear-overrides --confirm-clear-local-test-config');
  process.exit(0);
}
if (command === 'export') {
  const state = await exportState();
  const out = arg('--out', '.right-hand-local/p14-replay-bundle.json');
  writeJsonFile(out, state);
  console.log(JSON.stringify({ ok: true, out, base, models: state.models.length, overrides: state.overrides.length, pools: state.pools.map((p) => ({ funcCode: p.funcCode, bindings: p.bindings.length, models: p.modelCodes.length })), userModels: state.userModels.length }, null, 2));
} else if (command === 'verify') {
  const baseline = readJsonFile(arg('--bundle', '.right-hand-local/p14-replay-bundle.json'));
  const current = await exportState();
  const report = await verifyAgainst(current, baseline);
  const out = arg('--out', '.right-hand-local/p14-replay-verify-report.json');
  writeJsonFile(out, report);
  console.log(JSON.stringify({ ok: report.ok, out, sections: Object.fromEntries(Object.entries(report.sections).map(([k, v]) => [k, { equal: v.equal, diffs: v.diffs?.slice(0, 5) }])) }, null, 2));
  process.exit(report.ok ? 0 : 1);
} else if (command === 'import') {
  const bundle = readJsonFile(arg('--in', '.right-hand-local/p14-replay-bundle.json'));
  if (bundle.schemaVersion !== 1) throw new Error('Unsupported bundle schemaVersion ' + bundle.schemaVersion);
  const dryRun = has('--dry-run');
  const result = await importBundle(bundle, { dryRun, pruneOverrides: has('--prune-overrides') });
  const out = arg('--out', '.right-hand-local/p14-replay-import-result.json');
  writeJsonFile(out, result);
  console.log(JSON.stringify({ out, dryRun, models: result.models, pools: result.pools, overridesPruned: result.overridesPruned.length }, null, 2));
  if (result.models.failed.length || result.pools.failed.length) process.exit(1);
  if (!dryRun) {
    const current = await exportState();
    const report = await verifyAgainst(current, bundle);
    writeJsonFile(arg('--verify-out', '.right-hand-local/p14-replay-import-verify.json'), report);
    console.log('POST_IMPORT_VERIFY ok=' + report.ok + ' ' + JSON.stringify(Object.fromEntries(Object.entries(report.sections).map(([k, v]) => [k, v.equal]))));
    if (!report.ok) process.exit(1);
  }
} else if (command === 'clear-overrides') {
  if (!has('--confirm-clear-local-test-config')) { console.error('Refusing to clear overrides without --confirm-clear-local-test-config; export a bundle first.'); process.exit(2); }
  if (!/^https?:\/\/(127\.0\.0\.1|localhost)(:\d+)?$/.test(base)) { console.error('clear-overrides only allowed for loopback test base, got ' + base); process.exit(2); }
  const rows = await getOverrides();
  for (const row of rows) await api('DELETE', '/config/config/' + row.id);
  console.log('cleared model_capability_override rows: ' + rows.length);
} else {
  console.error('Unknown command ' + command + '; use --help'); process.exit(2);
}
