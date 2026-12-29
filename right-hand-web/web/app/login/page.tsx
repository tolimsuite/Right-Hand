'use client'

import { Suspense, useEffect } from 'react'
import { useRouter, useSearchParams } from 'next/navigation'
import { useUserStore } from '@/stores/user'
import { sanitizeLoginRedirect } from '~/utils/authRequiredPath'
import { startBrainIdLogin, startBrainIdLogout } from '~/utils/brainIdAuth'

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
      startBrainIdLogout()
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

  return null
}
