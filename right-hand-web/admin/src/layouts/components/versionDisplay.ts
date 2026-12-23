/** 管理端版本展示的统一判定，独立于 React 组件以便用 Node 测试。 */
export type VersionDisplayState = 'update' | 'current' | 'error' | 'unavailable';

export interface VersionStatusLike {
  currentVersion?: string;
  latestVersion?: string;
  latestChannel?: string;
  hasUpdate?: boolean;
  checkError?: string;
  manifestUrl?: string;
}

export function resolveVersionDisplayState(status: VersionStatusLike): VersionDisplayState {
  if (status.hasUpdate && status.latestVersion) return 'update';
  if (!status.latestVersion) {
    return status.checkError && status.manifestUrl ? 'error' : 'unavailable';
  }
  if (status.checkError) return 'error';
  return 'current';
}

export function versionStatusLabel(state: VersionDisplayState): string {
  switch (state) {
    case 'update':
      return '发现新版本';
    case 'error':
      return '检查异常';
    case 'unavailable':
      return '暂无可用版本信息';
    default:
      return '已是最新版';
  }
}

export function versionStatusDescription(state: VersionDisplayState, status: VersionStatusLike): string {
  switch (state) {
    case 'update':
      return `新版本 v${status.latestVersion || '-'} 已发布，可前往升级中心查看更新说明。`;
    case 'error':
      return `暂时无法获取 RightHand 版本信息${status.checkError ? `（${status.checkError}）` : ''}，暂无可用版本信息。`;
    case 'unavailable':
      return status.checkError
        ? `${status.checkError}，暂无可用版本信息。`
        : '未配置 RightHand 更新源，暂无可用版本信息。';
    default:
      return '当前版本运行正常，无需进行升级操作。';
  }
}

export function versionChannelLabel(status: VersionStatusLike): string {
  const isBeta = status.latestChannel === 'beta' || /-(beta|rc)/i.test(status.currentVersion || '');
  return isBeta ? 'Beta 测试版' : 'Stable 正式版';
}

export function versionLatestText(status: VersionStatusLike): string {
  return status.latestVersion ? `v${status.latestVersion}` : '未配置';
}
