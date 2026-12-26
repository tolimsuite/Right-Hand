import { request } from '@/utils/request'
import { getToken } from '@/utils/auth'

// 查询型 POST 同样按业务键合并，强制刷新也不绕过正在进行的请求。
const operationFlights = new Map<string, Promise<any>>()
const operationResults = new Map<string, { at: number; value: any }>()
function providerOperationQuery(id: number, kind: 'balance' | 'tasks', values: Record<string, any>, force = false) {
  const entries = Object.entries(values).filter(([, value]) => value !== undefined).sort(([a], [b]) => a.localeCompare(b))
  const key = JSON.stringify([getToken(), id, kind, entries])
  const running = operationFlights.get(key)
  if (running) return running
  const cached = operationResults.get(key)
  if (!force && cached && Date.now() - cached.at < 1500) return Promise.resolve(cached.value)
  const query = Object.fromEntries(entries)
  const run = request({
    url: `/aid/aidprovider/${id}/operations/${kind}`,
    method: kind === 'balance' ? 'get' : 'post',
    ...(kind === 'balance' ? { params: query } : { data: query, headers: { repeatSubmit: false } })
  }).then((value) => {
    for (const [oldKey, item] of operationResults) if (Date.now() - item.at >= 1500) operationResults.delete(oldKey)
    if (operationResults.size >= 100) operationResults.clear()
    operationResults.set(key, { at: Date.now(), value })
    return value
  }).finally(() => operationFlights.delete(key))
  operationFlights.set(key, run)
  return run
}

// ==================== 服务商接口 ====================

export function listProvider(query) {
  return request({ url: '/aid/aidprovider/list', method: 'get', params: query })
}

export function getProvider(id) {
  return request({ url: '/aid/aidprovider/' + id, method: 'get' })
}

export function addProvider(data) {
  return request({ url: '/aid/aidprovider', method: 'post', data })
}

export function updateProvider(data) {
  return request({ url: '/aid/aidprovider', method: 'put', data })
}

/** 只切换服务商启停状态，避免触发完整配置编辑校验。 */
export function updateProviderStatus(data: { id: number; status: '0' | '1' }) {
  return request({ url: '/aid/aidprovider/status', method: 'put', data })
}

export function delProvider(id) {
  return request({ url: '/aid/aidprovider/' + id, method: 'delete' })
}

/** 服务端动态声明供应商支持的后台扩展能力。 */
export function getProviderOperationCapabilities(id: number) {
  return request({ url: `/aid/aidprovider/${id}/operations/capabilities`, method: 'get' })
}

export function getProviderBalance(id: number, params?: Record<string, any>, force = false) {
  return providerOperationQuery(id, 'balance', params || {}, force)
}

export function listProviderUpstreamTasks(id: number, data?: Record<string, any>, force = false) {
  return providerOperationQuery(id, 'tasks', data || {}, force)
}

// ==================== TokenDance 账户接口 ====================

export interface TokenDanceAuthorizationView {
  authorizationRef: string;
  providerId: number;
  mode: 'CALLBACK' | 'HEADLESS';
  status: 'PENDING' | 'EXCHANGING' | 'SUCCEEDED' | 'FAILED' | 'EXPIRED';
  authorizationUrl?: string;
  credentialVersion?: number;
  failureReason?: string;
  expiresAt?: string;
  exchangedAt?: string;
}

export interface TokenDanceCredentialView {
  providerId: number;
  bound: boolean;
  credentialVersion?: number;
  credentialHint?: string;
  authorizedBy?: string;
  authorizedAt?: string;
}

export interface TokenDanceBalanceView {
  providerId: number;
  credentialVersion: number;
  balance: number;
  totalCredits: number;
  creditsUsed: number;
  unit: string;
  sourceUnit: string;
  queriedAt: string;
}

export interface TokenDancePaymentView {
  id: number;
  providerId: number;
  credentialVersion: number;
  amount: number;
  status: string;
  paymentUrl?: string;
  alipayUrl?: string;
  expiredAt?: string;
  paidAt?: string;
  lastQueryTime?: string;
  balanceRefreshStatus?: string;
  failureReason?: string;
}

export function getTokenDanceCredential(providerId: number) {
  return request<TokenDanceCredentialView>({
    url: `/aid/tokendance/providers/${providerId}/credential`, method: 'get'
  })
}

export function startTokenDanceAuthorization(providerId: number, data: { mode: 'CALLBACK' | 'HEADLESS'; keyName?: string; callbackUrl?: string }) {
  return request<TokenDanceAuthorizationView>({
    url: `/aid/tokendance/providers/${providerId}/oauth/authorizations`, method: 'post', data
  })
}

export function completeTokenDanceAuthorization(providerId: number, data: { authorizationRef: string; code: string }) {
  return request<TokenDanceAuthorizationView>({
    url: `/aid/tokendance/providers/${providerId}/oauth/authorizations/complete`, method: 'post', data
  })
}

export function getTokenDanceAuthorization(providerId: number, authorizationRef: string) {
  return request<TokenDanceAuthorizationView>({
    url: `/aid/tokendance/providers/${providerId}/oauth/authorizations/${authorizationRef}`, method: 'get'
  })
}

export function revokeTokenDanceCredential(providerId: number) {
  return request({ url: `/aid/tokendance/providers/${providerId}/credential/revoke`, method: 'post' })
}

export function getTokenDanceBalance(providerId: number, force = false) {
  return request<TokenDanceBalanceView>({
    url: `/aid/tokendance/providers/${providerId}/balance`, method: 'get', params: { force }
  })
}

export function createTokenDancePayment(providerId: number, data: { amount: number; userConfirmed: true; requestId: string }) {
  return request<TokenDancePaymentView>({
    url: `/aid/tokendance/providers/${providerId}/payments`, method: 'post', data
  })
}

export function getTokenDancePaymentStatus(providerId: number, paymentId: number) {
  return request<TokenDancePaymentView>({
    url: `/aid/tokendance/providers/${providerId}/payments/${paymentId}/status`, method: 'post'
  })
}


// ==================== 模型接口 ====================


/** 模型管理页摘要，仅包含导航、列表与过滤所需字段。 */
export interface ManagementModelQuery {
  modelType?: string | null;
  generateMode?: string | null;
  inputRequirement?: string | null;
  poolId?: number | 'unbound' | null;
  keyword: string;
}

export interface ManagementPoolListing {
  pools: Array<{ id: number; funcName: string; status: string }>;
  modelPools: Record<string, number[]>;
}

export function listManagementProviders() {
  return request<Array<import('@/views/right-hand/aimanage/types').Provider & { modelCount: number }>>({
    url: '/aid/aidprovider/management-summary', method: 'get', errorFeedback: 'caller'
  });
}

export function listManagementModels(providerId: number, page: number, query: ManagementModelQuery) {
  return request<{ rows: import('@/views/right-hand/aimanage/types').Model[]; total: number }>({
    url: '/aid/aidmodel/management-page', method: 'get', errorFeedback: 'caller',
    params: { ...query, providerId, page, pageSize: 20 }
  });
}

export function listManagementPools(modelIds: number[]) {
  return request<ManagementPoolListing>({
    url: '/aid/aidmodel/management-pools', method: 'get', errorFeedback: 'caller',
    params: modelIds.length ? { modelIds: modelIds.join(',') } : undefined
  });
}

export function listModel(query) {
  return request({ url: '/aid/aidmodel/list', method: 'get', params: query })
}

/** Heart/TokenHub 模型目录：只读，实际调用由 HEART 模式按 heartRouteKey 转发。 */
export interface HeartRouteView {
  routeKey: string;
  provider?: string;
  vendor?: string | null;
  harnessProduct?: string | null;
  modelName?: string;
  displayName?: string | null;
  status?: string;
  priority?: number | null;
  region?: string | null;
  modality?: string | null;
  task?: string | null;
  availability?: string | null;
  relayReady?: boolean;
  /** 后端 JsonNode 字段经管理端代理后的形态不稳定，导入时不要依赖此字段。 */
  capabilityDefinitions?: unknown;
  [key: string]: any;
}

export interface HeartRouteCatalog {
  version?: string;
  source?: string;
  degraded?: boolean;
  degradationReason?: string | null;
  routingEnabled?: boolean;
  strategy?: string;
  count?: number;
  models: HeartRouteView[];
}

export function listHeartRoutes() {
  return request<HeartRouteCatalog>({ url: '/aid/aidmodel/heart-routes', method: 'get', errorFeedback: 'caller' })
}

export interface HeartRegistrySyncCounts {
  added: number
  changed: number
  removed: number
  unbound: number
  removedBindings: number
}

export interface HeartRegistryRouteRef {
  routeKey: string
  displayName?: string | null
  harnessProduct?: string | null
  status?: string | null
}

export interface HeartRegistryChangedRoute {
  routeKey: string
  modelIds: number[]
  modelNames: string[]
  currentDigest: string
}

export interface HeartRegistryRemovedBinding {
  modelId: number
  modelCode: string
  modelName: string
  heartRouteKey: string
}

export interface HeartRegistrySyncDiffs {
  added: HeartRegistryRouteRef[]
  changed: HeartRegistryChangedRoute[]
  removed: HeartRegistryRouteRef[]
}

export interface HeartRegistrySyncStatus {
  heartVersion: string
  heartUpdatedAt?: string | null
  heartSource?: string | null
  heartDegraded?: boolean
  lastSyncedVersion?: string | null
  lastSyncedAt?: string | null
  status: 'SYNCED' | 'DIFF' | 'NEVER_SYNCED'
  versionMatches: boolean
  heartRevision?: number | null
  lastSyncedRevision?: number | null
  revisionMatches?: boolean
  heartRouteCount: number
  boundRouteCount: number
  boundModelCount: number
  baselineRouteCount: number
  counts: HeartRegistrySyncCounts
  diffs: HeartRegistrySyncDiffs
  removedBindings: HeartRegistryRemovedBinding[]
  computedAt?: string
}

/** 只读：Heart registry 版本对比与最近一次同步基线的新增/变更/缺失。 */
export function getHeartRegistrySync() {
  return request<HeartRegistrySyncStatus>({ url: '/aid/aidmodel/heart-registry-sync', method: 'get', errorFeedback: 'caller' })
}

/** 仅记录 Heart registry 版本与路由摘要基线，不修改任何 RightHand 模型或业务字段。 */
export function confirmHeartRegistrySync() {
  return request<HeartRegistrySyncStatus>({ url: '/aid/aidmodel/heart-registry-sync/confirm', method: 'post' })
}

export interface ProviderUpstreamModelCandidate {
  id: string;
  ownedBy?: string;
}

export interface ProviderUpstreamModelList {
  providerId?: number;
  providerName?: string;
  providerCode?: string;
  endpoint: string;
  count: number;
  models: ProviderUpstreamModelCandidate[];
}

/** Reads an OpenAI-compatible upstream model list with the provider's saved credentials (read-only). */
export function discoverUpstreamModels(providerId: number) {
  return request<ProviderUpstreamModelList>({
    url: `/aid/aidprovider/${providerId}/upstream-models`, method: 'get', errorFeedback: 'caller', timeout: 30000
  });
}

export interface ModelPoolBindingPool {
  id: number;
  funcName: string;
  funcCode: string;
  modelType: string;
  generateMode?: string | null;
  status: string;
  configurationValid: boolean;
  staleModelCount: number;
  modelCount?: number;
  modelIds: number[];
}

export interface ModelPoolCapability {
  code: string;
  label: string;
  generateMode: string;
  enabled: boolean;
  defaultCapability: boolean;
}

export interface ModelPoolBindingModel {
  id: number;
  modelCode: string;
  modelName: string;
  modelType: string;
  generateMode?: string | null;
  status: string;
  poolIds: number[];
  capabilities: ModelPoolCapability[];
}

export interface ModelPoolCapabilitySelection {
  modelId: number;
  poolId: number;
  capabilityCodes: string[];
  defaultCapabilityCode: string;
}

export interface ModelPoolBindingSnapshot {
  pools: ModelPoolBindingPool[];
  models: ModelPoolBindingModel[];
}

export interface ModelPoolBindingChangeResult {
  requestedModelCount: number;
  requestedPoolCount: number;
  changedPoolCount: number;
  changedRelationCount: number;
  unchangedRelationCount: number;
  snapshot: ModelPoolBindingSnapshot;
}

const poolBindingRequests = new Map<string, Promise<any>>();

function normalizeRequestIds(ids: number[]) {
  return Array.from(new Set(ids.filter((id) => Number.isInteger(id) && id > 0))).sort((a, b) => a - b);
}

function mergePoolBindingRequest<T>(key: string, task: () => Promise<T>): Promise<T> {
  const current = poolBindingRequests.get(key);
  if (current) return current as Promise<T>;
  const pending = task();
  poolBindingRequests.set(key, pending);
  void pending.finally(() => {
    if (poolBindingRequests.get(key) === pending) poolBindingRequests.delete(key);
  }).catch(() => undefined);
  return pending;
}

/** 查询模型与模型池关系；相同查询进行中时复用同一请求。 */
export function getModelPoolBindings(modelIds: number[] = []) {
  const normalized = normalizeRequestIds(modelIds);
  const key = `query:${normalized.join(',') || 'all'}`;
  return mergePoolBindingRequest(key, () => request<ModelPoolBindingSnapshot>({
    url: '/aid/aidmodel/pool-bindings/query', method: 'post', data: { modelIds: normalized, summary: normalized.length > 0 }
  }));
}

function changeModelPoolBindings(
  operation: 'bind' | 'unbind',
  modelIds: number[],
  poolIds: number[],
  capabilitySelections: ModelPoolCapabilitySelection[] = [],
  poolReplacementCodes: Record<number, string> = {}
) {
  const normalizedModels = normalizeRequestIds(modelIds);
  const normalizedPools = normalizeRequestIds(poolIds);
  const normalizedSelections = [...capabilitySelections]
    .map((selection) => ({
      ...selection,
      capabilityCodes: [...new Set(selection.capabilityCodes)].sort()
    }))
    .sort((a, b) => a.poolId - b.poolId || a.modelId - b.modelId);
  const replacements = Object.fromEntries(Object.entries(poolReplacementCodes).sort(([a], [b]) => Number(a) - Number(b)));
  const key = `${operation}:${normalizedModels.join(',')}:${normalizedPools.join(',')}:${JSON.stringify(normalizedSelections)}:${JSON.stringify(replacements)}`;
  return mergePoolBindingRequest(key, () => request<ModelPoolBindingChangeResult>({
    url: `/aid/aidmodel/pool-bindings/${operation}`,
    method: 'post',
    data: { modelIds: normalizedModels, poolIds: normalizedPools, capabilitySelections: normalizedSelections, poolReplacementCodes: replacements }
  }));
}

/** 批量绑定模型池；重复关系由服务端幂等保留。 */
export function bindModelsToPools(
  modelIds: number[],
  poolIds: number[],
  capabilitySelections: ModelPoolCapabilitySelection[] = []
) {
  return changeModelPoolBindings('bind', modelIds, poolIds, capabilitySelections);
}

/** 批量移出模型池；重复关系由服务端幂等忽略。 */
export function unbindModelsFromPools(modelIds: number[], poolIds: number[], poolReplacementCodes: Record<number, string> = {}) {
  return changeModelPoolBindings('unbind', modelIds, poolIds, [], poolReplacementCodes);
}

export function getModel(id) {
  return request({ url: '/aid/aidmodel/' + id, method: 'get' })
}

export function addModel(data) {
  const newApiGeneration = data?.protocol === 'newapi-image'
    || (data?.protocol === 'openai-compatible-text' && String(data?.modelCode || '').startsWith('newapi_'))
  return request({ url: '/aid/aidmodel', method: 'post', data, ...(newApiGeneration ? { timeout: 360000 } : {}) })
}

export function updateModel(data, suppressConflictToast = false) {
  return request({ url: '/aid/aidmodel', method: 'put', data, suppressConflictToast })
}

export type ModelSkuCoverageStatus =
  | 'NOT_APPLICABLE'
  | 'COMPLETE'
  | 'GAPS'
  | 'CONFLICTS'
  | 'REVIEW_REQUIRED'

export interface ModelSkuCoverageReport {
  status: ModelSkuCoverageStatus;
  checkedCombinations: number;
  missingCombinations: Record<string, unknown>[];
  conflicts: string[];
  warnings: string[];
}

/** 只读检查模型草稿的有限SKU覆盖，不创建任务、价格或计费记录。 */
export function checkModelSkuCoverage(data: Record<string, unknown>) {
  return request<ModelSkuCoverageReport>({ url: '/aid/aidmodel/sku-coverage', method: 'post', data })
}

export function delModel(id) {
  return request({ url: '/aid/aidmodel/' + id, method: 'delete' })
}

/** 查看当前仍会阻止模型或能力删除的有效绑定，不执行解绑。 */
export function listModelReferences(data: { modelIds: number[]; capabilityCode?: string;
  page: number; pageSize: number }) {
  return request<{ totalReferences: number; references: import('@/utils/apiErrorDetails').ApiReference[] }>({
    url: '/aid/aidmodel/references', method: 'post', data
  });
}

/**
 * v2.59+：后台 12 模型管理页面专用 —— 按 funcCode 查可用模型池
 * 走后台 GET /aid/aidmodel/listByFunc，不经过 C 端加密链路
 */
export function listModelByFunc(funcCode: string) {
  return request({
    url: '/aid/aidmodel/listByFunc',
    method: 'get',
    params: { funcCode }
  })
}

// ==================== 真实模型总览接口 ====================

/** 真实模型总览行（同一真实模型下的单个展示模型） */
export interface RealModelItem {
  id: number;
  configVersion?: number;
  modelCode: string;
  modelName: string;
  realModelCode?: string;
  modelType: string;
  generateMode?: string;
  providerId?: number;
  providerName?: string;
  status: string;
  priority?: number;
}

/** 真实模型总览分组（按真实上游模型名聚合） */
export interface RealModelGroup {
  realModelCode: string;
  modelType: string;
  activeCount: number;
  totalCount: number;
  models: RealModelItem[];
}

/** 真实模型总览：按真实上游模型名聚合，支持关键字搜索 */
export function realModelOverview(keyword?: string) {
  return request<RealModelGroup[]>({
    url: '/aid/aidmodel/realModelOverview',
    method: 'get',
    params: keyword ? { keyword } : {}
  })
}

// ==================== 计费试算接口 ====================

export function billingPreview(data) {
  return request({ url: '/aid/billing/preview', method: 'post', data })
}
