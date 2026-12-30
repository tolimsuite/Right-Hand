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
    method: 'post',
    errorFeedback: 'caller',
    suppressAuthExpiredModal: true
  });
}

/** 在当前登录令牌仍有效时获取 BrainID end-session 地址。 */
export async function getBrainIdLogoutUrl(returnTo: string): Promise<string | null> {
  const res = await request<{ logoutUrl?: string | null }>({
    url: '/auth/brainid/logout-url',
    method: 'post',
    data: { returnTo },
    timeout: 5000,
    errorFeedback: 'caller',
    suppressAuthExpiredModal: true
  });
  const url = String(res?.data?.logoutUrl || '').trim();
  return /^https?:\/\//i.test(url) ? url : null;
}
