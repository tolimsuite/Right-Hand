'use client'

import { Suspense, useEffect } from 'react'
import { useRouter, useSearchParams } from 'next/navigation'
import { useUserStore } from '@/stores/user'
import { sanitizeLoginRedirect } from '~/utils/authRequiredPath'
import { startBrainIdLogin } from '~/utils/brainIdAuth'

/**
 * 未登录入口不再渲染自有登录页，直接转到统一 BrainID 登录。
 */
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

  useEffect(() => {
    useUserStore.getState().hydrateFromStorage()
    const token = useUserStore.getState().token || localStorage.getItem('token') || ''
    const redirect = sanitizeLoginRedirect(searchParams.get('redirect'))
    if (token) {
      router.replace(redirect)
      return
    }
    startBrainIdLogin(redirect)
  }, [router, searchParams])

  return null
}
