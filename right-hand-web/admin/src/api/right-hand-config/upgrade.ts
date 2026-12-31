import { request } from '@/utils/request';

/** 官方API地址同步状态 */
export interface OfficialApiStatus {
  remoteBaseUrl?: string;
  localBaseUrl?: string;
  /** 官方API官网地址（注册开通、获取Key入口，来自更新清单） */
  websiteUrl?: string;
  /** 远端地址与本地不一致时为 true */
  changed: boolean;
}

/** 系统版本与升级状态（管理端仅保留官方网关、文档链接等共用读取） */
export interface UpgradeStatus {
  officialApi?: OfficialApiStatus;
}

/** 官方统一网关设置 */
export interface OfficialGatewaySetting {
  enabled: boolean;
  baseUrl?: string;
  apiKeyMasked?: string;
  hasApiKey: boolean;
  /** 例外模型ID列表（例外模型仍走自有厂商网关） */
  excludedModelIds?: number[];
  /** 例外厂商ID列表（例外厂商下全部模型仍走自有厂商网关） */
  excludedProviderIds?: number[];
}

/** 官方统一网关保存参数 */
export interface OfficialGatewaySaveParams {
  enabled: boolean;
  baseUrl?: string;
  /** 留空表示不修改密钥 */
  apiKey?: string;
  /** 例外模型ID列表（不传表示不修改，空数组表示清空） */
  excludedModelIds?: number[];
  /** 例外厂商ID列表（不传表示不修改，空数组表示清空） */
  excludedProviderIds?: number[];
}

/** 官方教程文档地址集合（随更新清单静默刷新，后端从缓存返回） */
export interface DocLinks {
  /** 使用教程/文档地址 */
  docsUrl?: string;
  /** 提示词开发教程地址 */
  promptDocsUrl?: string;
  /** 地址最近一次刷新时间 */
  refreshedAt?: string;
}

/** 查询官方教程文档地址（后端读缓存，不回源更新清单） */
export function getDocLinks() {
  return request<DocLinks>({
    url: '/config/upgrade/doc-links',
    method: 'get'
  });
}

/** 查询系统版本与升级状态（走后端缓存） */
export function getUpgradeStatus() {
  return request<UpgradeStatus>({
    url: '/config/upgrade/status',
    method: 'get'
  });
}

/** 查询官方统一网关设置 */
export function getOfficialGateway() {
  return request<OfficialGatewaySetting>({
    url: '/config/upgrade/official-gateway',
    method: 'get'
  });
}

/** 保存官方统一网关设置 */
export function saveOfficialGateway(data: OfficialGatewaySaveParams) {
  return request<void>({
    url: '/config/upgrade/official-gateway',
    method: 'post',
    data
  });
}

/** 手动获取更新清单中的官方API地址（只比对，不写入） */
export function fetchOfficialApi() {
  return request<OfficialApiStatus>({
    url: '/config/upgrade/official-api/fetch',
    method: 'post'
  });
}

/** 将更新清单中的官方API地址应用到本地配置 */
export function applyOfficialApi() {
  return request<OfficialApiStatus>({
    url: '/config/upgrade/official-api/apply',
    method: 'post'
  });
}
