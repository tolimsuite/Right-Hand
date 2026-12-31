import { useEffect } from 'react';
import { Spin } from 'antd';
import { useSearchParams } from 'react-router-dom';
import { removeToken, setToken } from '@/utils/auth';
import {
  consumeAdminSsoToken,
  resolveAdminPostLoginPath,
  startAdminBrainIdLogin
} from '@/utils/brainIdAuth';
import './index.less';

let loginRedirectStarted = false;

/** 管理端不提供自有登录页：正常访问与退出后都直接进入统一 BrainID 登录页。 */
export default function LoginPage() {
  const [params] = useSearchParams();
  const requestedRedirect = params.get('redirect') || '/';
  const redirect = requestedRedirect.startsWith('/') && !requestedRedirect.startsWith('//') ? requestedRedirect : '/';
  const loggedOut = params.get('loggedOut') === '1';

  useEffect(() => {
    const token = consumeAdminSsoToken();
    if (token) {
      loginRedirectStarted = true;
      setToken(token);
      window.location.replace(resolveAdminPostLoginPath(redirect));
      return;
    }
    if (loginRedirectStarted) return;
    loginRedirectStarted = true;
    if (loggedOut) removeToken();
    startAdminBrainIdLogin(redirect);
  }, [loggedOut, params, redirect]);

  return (
    <div className="login-page" style={{ display: 'grid', placeItems: 'center', gap: 16 }}>
      <Spin size="large" />
      <p role="status">正在跳转到 BrainID 统一身份认证…</p>
    </div>
  );
}
