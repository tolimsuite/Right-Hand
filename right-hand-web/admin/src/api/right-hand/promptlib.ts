import { request } from '@/utils/request'

// 查询提示词素材库(官方预设与用户自定义)列表
export function listPromptlib(query) {
  return request({
    url: '/promptlib/list',
    method: 'get',
    params: query
  })
}

// 查询提示词素材库(官方预设与用户自定义)详细
export function getPromptlib(id) {
  return request({
    url: '/promptlib/' + id,
    method: 'get'
  })
}

// 新增提示词素材库(官方预设与用户自定义)
export function addPromptlib(data) {
  return request({
    url: '/promptlib',
    method: 'post',
    data: data
  })
}

// 修改提示词素材库(官方预设与用户自定义)
export function updatePromptlib(data) {
  return request({
    url: '/promptlib',
    method: 'put',
    data: data
  })
}

// 删除提示词素材库(官方预设与用户自定义)
export function delPromptlib(id) {
  return request({
    url: '/promptlib/' + id,
    method: 'delete'
  })
}

// 从上游官方初始化 SQL 幂等导入官方提示词预设
export function importOfficialPromptPresets() {
  return request({
    url: '/promptlib/official/import',
    method: 'post'
  })
}
