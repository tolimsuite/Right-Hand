import { describe, expect, it, vi } from 'vitest'
import {
  buildHomeCreateProjectQuery,
  normalizeHomeCreateTitle,
  prefetchHomeCreateFlowRoutes,
  resolveHomeComposerEntryPath,
  resolveHomeCreateEntryPath,
  resolveHomeCreateEpisodeListPath,
  resolveHomeCreatePrefetchPaths,
  resolveHomeCreateWorksPath
} from './homeCreateFlow'

describe('首页新建项目流程路由', () => {
  it('规范化项目名称并保留默认标题', () => {
    expect(normalizeHomeCreateTitle('  我的电影  ')).toBe('我的电影')
    expect(normalizeHomeCreateTitle('   ')).toBe('未命名作品')
  })

  it('新项目查询参数同时携带 projectId 与 id', () => {
    expect(buildHomeCreateProjectQuery(42)).toBe('projectId=42&id=42')
  })

  it('电影保留 /create 重定向链，剧集直接进入脚本上传页', () => {
    expect(resolveHomeCreateEntryPath('movie', 42)).toBe(
      '/create?projectId=42&id=42&stepInitAdvance=1'
    )
    expect(resolveHomeCreateEntryPath('series', 42)).toBe(
      '/create/series-script-upload?projectId=42&id=42'
    )
  })

  it('创作输入框路径按输入类型进入剧本创作、脚本上传或分集列表', () => {
    expect(resolveHomeComposerEntryPath('request', 42)).toBe(
      '/create/story-script?projectId=42&id=42&stepInitAdvance=1'
    )
    expect(resolveHomeComposerEntryPath('single-script', 42)).toBe(
      '/create/story-script?projectId=42&id=42&stepInitAdvance=1'
    )
    expect(resolveHomeComposerEntryPath('series-script', 42)).toBe(
      '/create/series-script-upload?projectId=42&id=42'
    )
    expect(resolveHomeCreateEpisodeListPath(42, 88)).toBe(
      '/create/series-episode-list?projectId=42&id=42&episodeId=88'
    )
  })

  it('电影与剧集项目分别回到「我的作品」对应 tab', () => {
    expect(resolveHomeCreateWorksPath('movie')).toBe('/works?tab=film')
    expect(resolveHomeCreateWorksPath('series')).toBe('/works?tab=series')
  })

  it('按目标类型列出需要预热的创作路由', () => {
    expect(resolveHomeCreatePrefetchPaths('movie')).toEqual([
      '/create',
      '/create/story-script'
    ])
    expect(resolveHomeCreatePrefetchPaths('series')).toEqual([
      '/create/series-script-upload',
      '/create/series-episode-list'
    ])
    expect(resolveHomeCreatePrefetchPaths('all')).toEqual([
      '/create',
      '/create/story-script',
      '/create/series-script-upload',
      '/create/series-episode-list'
    ])
  })

  it('打开弹窗时预热路由且不重复调用同一路径', () => {
    const prefetch = vi.fn()
    prefetchHomeCreateFlowRoutes({ prefetch }, 'movie')
    prefetchHomeCreateFlowRoutes({ prefetch }, 'series')
    expect(prefetch.mock.calls.map(([href]) => href)).toEqual([
      '/create',
      '/create/story-script',
      '/create/series-script-upload',
      '/create/series-episode-list'
    ])
  })
})
