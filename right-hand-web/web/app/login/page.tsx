'use client'

import { Suspense, useEffect } from 'react'
import { useRouter, useSearchParams } from 'next/navigation'
import { Button, Result } from 'antd'
import { useUserStore } from '@/stores/user'
import { sanitizeLoginRedirect } from '~/utils/authRequiredPath'
import { startBrainIdLogin } from '~/utils/brainIdAuth'

// 未登录入口转到统一 BrainID 登录；明确退出后展示登出态，避免 SSO 自动重登。
export default function LoginRedirectPage() {
  return (
    <Suspense fallback={null}>
      <LoginRedirectInner />
    </Suspense>
  )
}

function LoginRedirectInner() {
  const router = useRouter()
  const searchParams = useSearchParams()
  const loggedOut = searchParams.get('loggedOut') === '1'

  useEffect(() => {
    useUserStore.getState().hydrateFromStorage()
    if (loggedOut) {
      useUserStore.getState().logout()
      return
    }
    const token = useUserStore.getState().token || localStorage.getItem('token') || ''
    const redirect = sanitizeLoginRedirect(searchParams.get('redirect'))
    if (token) {
      router.replace(redirect)
      return
    }
    startBrainIdLogin(redirect)
  }, [loggedOut, router, searchParams])

  if (!loggedOut) return null
  return (
    <div style={{ minHeight: '100vh', display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
      <Result
        status="success"
        title="已退出登录"
        subTitle="你已安全退出右手 AI。重新登录后将通过 BrainID 统一身份进入。"
        extra={<Button type="primary" onClick={() => startBrainIdLogin('/')}>重新登录</Button>}
      />
    </div>
  )
}
