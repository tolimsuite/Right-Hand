import { useEffect, useState } from 'react';
import { Button, Spin } from 'antd';
import { useSearchParams } from 'react-router-dom';
import { setToken } from '@/utils/auth';
import {
  consumeAdminSsoToken,
  isAdminLoggedOut,
  resolveAdminPostLoginPath,
  startAdminBrainIdLogin
} from '@/utils/brainIdAuth';
import './index.less';

let loginRedirectStarted = false;

/** 管理端不提供自有登录页：正常访问直接进入统一 BrainID 登录；退出后的 loggedOut 页面需用户手动点击再登录。 */
export default function LoginPage() {
  const [params] = useSearchParams();
  const requestedRedirect = params.get('redirect') || '/';
  const redirect = requestedRedirect.startsWith('/') && !requestedRedirect.startsWith('//') ? requestedRedirect : '/';
  const [loggedOut, setLoggedOut] = useState(
    () => params.get('loggedOut') === '1' || isAdminLoggedOut()
  );

  useEffect(() => {
    const token = consumeAdminSsoToken();
    if (token) {
      loginRedirectStarted = true;
      setToken(token);
      window.location.replace(resolveAdminPostLoginPath(redirect));
      return;
    }
    if (params.get('loggedOut') === '1' || isAdminLoggedOut()) {
      setLoggedOut(true);
      return;
    }
    setLoggedOut(false);
    if (loginRedirectStarted) return;
    loginRedirectStarted = true;
    startAdminBrainIdLogin(redirect);
  }, [params, redirect]);

  if (loggedOut) {
    return (
      <div className="login-page" style={{ display: 'grid', placeItems: 'center', padding: 24 }}>
        <section
          style={{
            width: '100%',
            maxWidth: 420,
            padding: '36px 32px',
            borderRadius: 18,
            background: '#fff',
            boxShadow: '0 20px 60px rgba(15, 23, 42, 0.12)',
            textAlign: 'center'
          }}
        >
          <h1 style={{ margin: 0, fontSize: 24, color: '#0f172a' }}>已退出登录</h1>
          <p style={{ margin: '12px 0 24px', color: '#64748b', lineHeight: 1.7 }}>
            您已安全退出管理后台，BrainID 会话也已清除。
          </p>
          <Button type="primary" size="large" block onClick={() => startAdminBrainIdLogin(redirect)}>
            使用 BrainID 重新登录
          </Button>
        </section>
      </div>
    );
  }

  return (
    <div className="login-page" style={{ display: 'grid', placeItems: 'center', gap: 16 }}>
      <Spin size="large" />
      <p role="status">正在跳转到 BrainID 统一身份认证…</p>
    </div>
  );
}
