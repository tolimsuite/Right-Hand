'use client'

import { Suspense, useEffect } from 'react'
import { useRouter, useSearchParams } from 'next/navigation'
import { useUserStore } from '@/stores/user'
import { sanitizeLoginRedirect } from '~/utils/authRequiredPath'
import { startBrainIdLogin } from '~/utils/brainIdAuth'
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
    const token =
      hasCallbackToken || loggedOut
        ? ''
        : useUserStore.getState().token || localStorage.getItem('token') || ''
    const intent = resolveLoginPageIntent({ loggedOut, hasToken: Boolean(token), hasCallbackToken })
    if (intent === 'await-callback') return
    if (intent === 'restore-token') {
      useUserStore.getState().hydrateFromStorage()
      router.replace(redirect)
      return
    }
    if (loggedOut) {
      useUserStore.getState().logout()
    }
    useUserStore.getState().hydrateFromStorage()
    startBrainIdLogin(redirect)
  }, [loggedOut, redirect, router, searchParams])

  return (
    <main style={{ minHeight: '100vh', display: 'grid', placeItems: 'center', color: '#64748b' }}>
      正在前往 BrainID 登录…
    </main>
  )
}
