'use client'

import { Suspense, useEffect } from 'react'
import { useRouter, useSearchParams } from 'next/navigation'
import { useUserStore } from '@/stores/user'
import { sanitizeLoginRedirect } from '~/utils/authRequiredPath'
import { startBrainIdLogin } from '~/utils/brainIdAuth'
import { markRightHandLoggedOut } from '~/utils/loggedOutState'
import { resolveLoginPageIntent } from '~/utils/loginFlow'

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
  const redirect = sanitizeLoginRedirect(searchParams.get('redirect'))

  useEffect(() => {
    const hasCallbackToken = searchParams.has('token')
    const token = hasCallbackToken ? '' : (useUserStore.getState().token || localStorage.getItem('token') || '')
    const intent = resolveLoginPageIntent({ loggedOut, hasToken: Boolean(token), hasCallbackToken })
    if (intent === 'logged-out') {
      useUserStore.getState().logout()
      markRightHandLoggedOut()
      return
    }
    useUserStore.getState().hydrateFromStorage()
    if (intent === 'await-callback') return
    if (intent === 'restore-token') {
      router.replace(redirect)
      return
    }
    startBrainIdLogin(redirect)
  }, [loggedOut, redirect, router, searchParams])

  if (loggedOut) {
    return (
      <main
        style={{
          minHeight: '100vh',
          display: 'grid',
          placeItems: 'center',
          padding: 24,
          background: 'linear-gradient(135deg, #f5f7fb 0%, #eef4ff 100%)'
        }}
      >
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
            您已安全退出右手 AI，BrainID 会话也已清除。
          </p>
          <button
            type="button"
            onClick={() => startBrainIdLogin(redirect)}
            style={{
              width: '100%',
              height: 44,
              border: 'none',
              borderRadius: 10,
              background: 'linear-gradient(135deg, #2563eb 0%, #6366f1 100%)',
              color: '#fff',
              fontSize: 15,
              fontWeight: 600,
              cursor: 'pointer'
            }}
          >
            使用 BrainID 重新登录
          </button>
        </section>
      </main>
    )
  }

  return (
    <main style={{ minHeight: '100vh', display: 'grid', placeItems: 'center', color: '#64748b' }}>
      正在前往 BrainID 登录…
    </main>
  )
}
