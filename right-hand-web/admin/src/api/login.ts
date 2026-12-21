import { request } from '@/utils/request';

/** BrainID 登录后的当前账号信息。 */
export function getInfo() {
  return request<any>({
    url: '/getInfo',
    method: 'get'
  });
}

/** 撤销当前 BrainID 会话令牌；旧 `/logout` 接口已不存在。 */
export function logout() {
  return request({
    url: '/auth/logout',
    method: 'post'
  });
}
