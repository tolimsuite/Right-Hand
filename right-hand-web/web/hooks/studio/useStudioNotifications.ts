'use client'

import { createContext, createElement, useContext, useEffect, useMemo, useSyncExternalStore, type ReactNode } from 'react'
import { StudioNotificationModal } from '@/components/studio/shell/StudioNotificationModal'
import { studioNotificationApi } from '@/utils/business/notification'
import { StudioNotificationClient } from '@/utils/studio/studioNotificationClient'
import { useCanvasGatewayIdentity } from './useCanvasGatewayIdentity'
import { canvasQuoteIdentity } from '@/utils/canvas/canvasQuote'
import { canvasCollaborationWebsocketUrl } from '@/utils/canvas/canvasCollaborationSocket'
import { parseNotificationWebsocketPath } from '@/utils/rightHandRealtimePath'
import { useUserStore } from '@/stores/user'

const NotificationContext = createContext<{ client: StudioNotificationClient; connected: boolean } | null>(null)

export function StudioNotificationProvider({ children }: { children: ReactNode }) {
  const { identity, connected } = useCanvasGatewayIdentity()
  // Backend/admin users are not C-end accounts: the notification API intentionally rejects them.
  const isAdmin = useUserStore((state) => state.user?.role === 'admin')
  const userRoleLoaded = useUserStore((state) => Boolean(state.user?.role))
  const client = useMemo(() => new StudioNotificationClient(studioNotificationApi,
    () => connected && canvasQuoteIdentity() === identity, ticket => {
      const path = parseNotificationWebsocketPath(ticket.websocketPath)
      if (!path) throw new Error('通知通道地址无效')
      return new WebSocket(canvasCollaborationWebsocketUrl(path.relativePath), ticket.protocols)
    }), [identity, connected])
  useEffect(() => {
    // Strict Mode's probe cannot consume a one-use ticket or duplicate bootstrap reads.
    if (!userRoleLoaded || isAdmin) { client.stop(); return }
    const timer = setTimeout(() => { if (connected && !isAdmin) client.start() }, 0)
    const visible = () => { if (connected && !isAdmin && document.visibilityState === 'visible') client.retry() }
    document.addEventListener('visibilitychange', visible)
    return () => { clearTimeout(timer); client.stop(); document.removeEventListener('visibilitychange', visible) }
  }, [client, connected, isAdmin, userRoleLoaded])
  const value = useMemo(() => ({ client, connected: connected && !isAdmin && userRoleLoaded }), [client, connected, isAdmin, userRoleLoaded])
  return createElement(NotificationContext.Provider, { value }, children, createElement(NotificationHost, { client }))
}

function NotificationHost({ client }: { client: StudioNotificationClient }) {
  const state = useSyncExternalStore(client.subscribe, client.getSnapshot, client.getSnapshot)
  return createElement(StudioNotificationModal, { client, state })
}

export function useStudioNotifications() {
  const context = useContext(NotificationContext)
  if (!context) throw new Error('StudioNotificationProvider is missing')
  return context
}

export function useUnreadStudioNotifications() {
  const { client } = useStudioNotifications()
  return useSyncExternalStore(client.subscribe, () => client.getSnapshot().unreadCount, () => 0)
}
