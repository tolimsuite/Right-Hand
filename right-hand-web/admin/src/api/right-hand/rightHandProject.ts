import { request } from '@/utils/request'

export interface RightHandProjectDetail {
  id: number
  [key: string]: unknown
}

// 查询漫剧项目主列表
export function listRightHandProject(query) {
  return request({
    url: '/project/list',
    method: 'get',
    params: query
  })
}

// 查询漫剧项目主详细
export function getRightHandProject(id: number | string) {
  return request<RightHandProjectDetail>({
    url: '/project/' + id,
    method: 'get'
  })
}

// 新增漫剧项目主
export function addRightHandProject(data) {
  return request({
    url: '/project',
    method: 'post',
    data: data
  })
}

// 修改漫剧项目主
export function updateRightHandProject(data) {
  return request({
    url: '/project',
    method: 'put',
    data: data
  })
}

// 删除漫剧项目主
export function delRightHandProject(id) {
  return request({
    url: '/project/' + id,
    method: 'delete'
  })
}
