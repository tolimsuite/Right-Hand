import { request } from '@/utils/request'

export interface AidProjectDetail {
  id: number
  [key: string]: unknown
}

// 查询漫剧项目主列表
export function listAidproject(query) {
  return request({
    url: '/project/list',
    method: 'get',
    params: query
  })
}

// 查询漫剧项目主详细
export function getAidproject(id: number | string) {
  return request<AidProjectDetail>({
    url: '/project/' + id,
    method: 'get'
  })
}

// 新增漫剧项目主
export function addAidproject(data) {
  return request({
    url: '/project',
    method: 'post',
    data: data
  })
}

// 修改漫剧项目主
export function updateAidproject(data) {
  return request({
    url: '/project',
    method: 'put',
    data: data
  })
}

// 删除漫剧项目主
export function delAidproject(id) {
  return request({
    url: '/project/' + id,
    method: 'delete'
  })
}
