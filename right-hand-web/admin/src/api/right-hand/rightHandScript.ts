import { request } from '@/utils/request'

// 查询剧本原文与简化版列表
export function listRightHandScript(query) {
  return request({
    url: '/script/list',
    method: 'get',
    params: query
  })
}

// 查询剧本原文与简化版详细
export function getRightHandScript(id) {
  return request({
    url: '/script/' + id,
    method: 'get'
  })
}

// 新增剧本原文与简化版
export function addRightHandScript(data) {
  return request({
    url: '/script',
    method: 'post',
    data: data
  })
}

// 修改剧本原文与简化版
export function updateRightHandScript(data) {
  return request({
    url: '/script',
    method: 'put',
    data: data
  })
}

// 删除剧本原文与简化版
export function delRightHandScript(id) {
  return request({
    url: '/script/' + id,
    method: 'delete'
  })
}
