import { request } from '@/utils/request'

// 查询剧集信息列表
export function listRightHandComicEpisode(query) {
  return request({
    url: '/comicepisode/list',
    method: 'get',
    params: query
  })
}

// 查询剧集信息详细
export function getRightHandComicEpisode(id) {
  return request({
    url: '/comicepisode/' + id,
    method: 'get'
  })
}

// 新增剧集信息
export function addRightHandComicEpisode(data) {
  return request({
    url: '/comicepisode',
    method: 'post',
    data: data
  })
}

// 修改剧集信息
export function updateRightHandComicEpisode(data) {
  return request({
    url: '/comicepisode',
    method: 'put',
    data: data
  })
}

// 删除剧集信息
export function delRightHandComicEpisode(id) {
  return request({
    url: '/comicepisode/' + id,
    method: 'delete'
  })
}
