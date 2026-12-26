'use client'

import { useUserStore } from '@/stores/user'
import { usePathname, useRouter } from 'next/navigation'
import { useEffect } from 'react'
import { startBrainIdLogin } from '@/utils/brainIdAuth'
import { isRightHandLoggedOut } from '@/utils/loggedOutState'
import {
  MOBILE_ONLY_PATH,
  isMobileClientEnvironment,
  shouldForceMobileOnlyPath,
  shouldLeaveMobileOnlyPath
} from '@/utils/mobileOnlyNavigation'
import { isPublicProjectPreviewQuery } from '@/utils/publicProjectPreviewNavigation'

function isPublicProjectPreviewLocation(path: string, search: string): boolean {
  if (path !== '/create' && !path.startsWith('/create/')) return false
  return isPublicProjectPreviewQuery(new URLSearchParams(search))
}

/**
 * 客户端路由守卫：
 * - 移动端强制 /mobile，桌面访问 /mobile 回首页（与 proxy.ts / 原 Nuxt 00.mobile-only 一致）
 * - 未登录统一交给 BrainID OIDC；不再把用户送回本项目首页或自有登录页。
 *   公开项目预览链接仍允许只读访问，回调地址带 token 时等待 AppBootstrap 消费。
 *
 * 说明：静态导出环境下 proxy 不生效，移动端拦截必须以本守卫为准。
 */
export function RouteGuard({ children }: { children: React.ReactNode }) {
  const pathname = usePathname()
  const router = useRouter()
  const token = useUserStore((s) => s.token)

  useEffect(() => {
    const mobile = isMobileClientEnvironment()
    if (mobile && shouldForceMobileOnlyPath(pathname)) {
      router.replace(MOBILE_ONLY_PATH)
      return
    }
    if (shouldLeaveMobileOnlyPath(pathname, mobile)) {
      router.replace('/')
      return
    }

    const search = window.location.search
    if (new URLSearchParams(search).has('token')) return
    if (pathname === '/login' || isPublicProjectPreviewLocation(pathname, search)) {
      return
    }

    const store = useUserStore.getState()
    if (!store.token) {
      store.hydrateFromStorage()
    }
    const nextToken = useUserStore.getState().token || localStorage.getItem('token') || ''
    if (!nextToken) {
      if (isRightHandLoggedOut()) {
        router.replace('/login?loggedOut=1')
        return
      }
      startBrainIdLogin(`${pathname}${search}${window.location.hash}`)
    }
  }, [pathname, router, token])

  return <>{children}</>
}
