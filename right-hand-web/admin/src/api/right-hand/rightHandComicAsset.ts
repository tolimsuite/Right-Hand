import { request } from '@/utils/request'

export interface AidComicAssetDetail {
  id: number
  categoryCodes?: string[]
  categories?: Array<{ code: string; label: string }>
  isRecommended?: boolean
  sortOrder?: number
  [key: string]: unknown
}

export interface StyleCategoryOption {
  code: string
  label: string
}

// 查询项目提取资产列表
export function listAidcomicasset(query) {
  return request({
    url: '/comicasset/list',
    method: 'get',
    params: query
  })
}

// 查询项目提取资产详细
export function getAidcomicasset(id: number | string) {
  return request<AidComicAssetDetail>({
    url: '/comicasset/' + id,
    method: 'get'
  })
}

// 新增项目提取资产
export function addAidcomicasset(data) {
  return request({
    url: '/comicasset',
    method: 'post',
    data: data
  })
}

// 修改项目提取资产
export function updateAidcomicasset(data) {
  return request({
    url: '/comicasset',
    method: 'put',
    data: data
  })
}

// 删除项目提取资产
export function delAidcomicasset(id) {
  return request({
    url: '/comicasset/' + id,
    method: 'delete'
  })
}

// 查询官方风格分类选项
export function listStyleCategories() {
  return request<StyleCategoryOption[]>({
    url: '/comicasset/style/categories',
    method: 'get'
  })
}

export interface OfficialComicAssetImportResult {
  sourceTotal: number
  inserted: number
  updated: number
  unchanged: number
  styleCount: number
  categoryRelations: number
  categoryRelationsInserted: number
}

// 导入 RightHand 官方漫画素材与内置风格分类（重复执行不产生重复数据）
export function importOfficialComicAssets() {
  return request<OfficialComicAssetImportResult>({
    url: '/comicasset/official/import',
    method: 'post'
  })
}
