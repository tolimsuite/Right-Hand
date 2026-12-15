'use client'

import { bootstrapAuthPublicConfig } from '@/hooks/use-auth-public-config'
import { useUserStore } from '@/stores/user'
import { installAntdStaticTheme } from './antd-theme-provider'
import { message } from 'antd'
import { useEffect } from 'react'
import { installAppConfirmModalPatch } from '~/utils/app-confirm'

export function AppBootstrap() {
  useEffect(() => {
    installAntdStaticTheme()
    message.config({ top: 24, duration: 3, maxCount: 1 })
    installAppConfirmModalPatch()

    void bootstrapAuthPublicConfig()

    const userStore = useUserStore.getState()
    userStore.hydrateFromStorage()
    const token = useUserStore.getState().token
    if (token) {
      localStorage.setItem('token', token)
      void useUserStore.getState().fetchProfile()
    }

    const syncAuthFromStorage = (event: StorageEvent) => {
      if (event.key !== null && event.key !== 'token' && event.key !== 'user-info') return
      useUserStore.getState().hydrateFromStorage()
    }
    window.addEventListener('storage', syncAuthFromStorage)
    return () => window.removeEventListener('storage', syncAuthFromStorage)
  }, [])

  return null
}
