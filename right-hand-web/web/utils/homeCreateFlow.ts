import {
  CREATE_SERIES_EPISODE_LIST_PATH,
  CREATE_SERIES_SCRIPT_UPLOAD_PATH,
  creationStepToRoutePath
} from './createFlowRoutes'

export type HomeCreateProjectType = 'movie' | 'series'
export type HomeCreatePrefetchTarget = HomeCreateProjectType | 'all'
export type HomeCreateComposerInputKind = 'request' | 'single-script' | 'series-script'

export const HOME_CREATE_DEFAULT_TITLE = '未命名作品'

export function normalizeHomeCreateTitle(value: string): string {
  return value.trim() || HOME_CREATE_DEFAULT_TITLE
}

export function buildHomeCreateProjectQuery(projectId: number | string): string {
  const pid = encodeURIComponent(String(projectId))
  return `projectId=${pid}&id=${pid}`
}

/** 新建弹窗确认后的目标路由；电影保留 `/create` 重定向到剧本创作，剧集直接进入脚本上传页。 */
export function resolveHomeCreateEntryPath(
  projectType: HomeCreateProjectType,
  projectId: number | string
): string {
  const query = buildHomeCreateProjectQuery(projectId)
  if (projectType === 'series') return `${CREATE_SERIES_SCRIPT_UPLOAD_PATH}?${query}`
  return `/create?${query}&stepInitAdvance=1`
}

/** 首页创作输入框直接创建项目后的目标路由。 */
export function resolveHomeComposerEntryPath(
  inputKind: HomeCreateComposerInputKind,
  projectId: number | string
): string {
  const query = buildHomeCreateProjectQuery(projectId)
  if (inputKind === 'series-script') return `${CREATE_SERIES_SCRIPT_UPLOAD_PATH}?${query}`
  return `${creationStepToRoutePath('story-script')}?${query}&stepInitAdvance=1`
}

export function resolveHomeCreateEpisodeListPath(
  projectId: number | string,
  firstEpisodeId: number | string
): string {
  const episodeId = encodeURIComponent(String(firstEpisodeId))
  return `${CREATE_SERIES_EPISODE_LIST_PATH}?${buildHomeCreateProjectQuery(projectId)}&episodeId=${episodeId}`
}

/** 电影/剧集项目保存在「我的作品」，并非首页「最近画布」；慢导航时把用户送到正确列表。 */
export function resolveHomeCreateWorksPath(projectType: HomeCreateProjectType): string {
  return projectType === 'series' ? '/works?tab=series' : '/works?tab=film'
}

export function resolveHomeCreatePrefetchPaths(
  target: HomeCreatePrefetchTarget = 'all'
): string[] {
  const movie = ['/create', creationStepToRoutePath('story-script')]
  const series = [CREATE_SERIES_SCRIPT_UPLOAD_PATH, CREATE_SERIES_EPISODE_LIST_PATH]
  if (target === 'movie') return movie
  if (target === 'series') return series
  return [...movie, ...series]
}

export function prefetchHomeCreateFlowRoutes(
  router: { prefetch: (href: string) => void },
  target: HomeCreatePrefetchTarget = 'all'
): void {
  for (const href of resolveHomeCreatePrefetchPaths(target)) {
    router.prefetch(href)
  }
}
