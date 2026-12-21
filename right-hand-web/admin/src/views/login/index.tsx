import { useEffect, useState } from 'react';
import { Spin } from 'antd';
import { useSearchParams } from 'react-router-dom';
import { setToken } from '@/utils/auth';
import { consumeAdminSsoToken, startAdminBrainIdLogin } from '@/utils/brainIdAuth';
import './index.less';

let loginRedirectStarted = false;

/** 管理端不提供自有登录页：未登录直接进入统一 BrainID 登录；回调携带 token 时完成登录态落盘。 */
export default function LoginPage() {
  const [params] = useSearchParams();
  const requestedRedirect = params.get('redirect') || '/';
  const redirect = requestedRedirect.startsWith('/') && !requestedRedirect.startsWith('//') ? requestedRedirect : '/';

  useEffect(() => {
    const token = consumeAdminSsoToken();
    if (token) {
      loginRedirectStarted = true;
      setToken(token);
      window.location.replace(redirect);
      return;
    }
    if (loginRedirectStarted) return;
    loginRedirectStarted = true;
    startAdminBrainIdLogin(redirect);
  }, [redirect, params]);

  return (
    <div className="login-page" style={{ display: 'grid', placeItems: 'center', gap: 16 }}>
      <Spin size="large" />
      <p role="status">正在跳转到 BrainID 统一身份认证…</p>
    </div>
  );
}
