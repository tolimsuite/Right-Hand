'use client'

import {useTranslation} from '@/locales'
import {createContext, createElement, type ReactNode, useContext, useEffect, useMemo, useSyncExternalStore} from 'react'
import {StudioNotificationModal} from '@/components/studio/shell/studio-notification-modal'
import {studioNotificationApi} from '@/utils/business/notification'
import {StudioNotificationClient} from '@/utils/studio/notification-client'
import {useCanvasGatewayIdentity} from './use-canvas-gateway-identity'
import {canvasQuoteIdentity} from '@/utils/canvas/canvas-quote'
import {canvasCollaborationWebsocketUrl} from '@/utils/canvas/canvas-collaboration-socket'

const NotificationContext = createContext<{client: StudioNotificationClient; connected: boolean} | null>(null)

export function StudioNotificationProvider({children}: {children: ReactNode}) {
    const translate = useTranslation()
    const {identity, connected} = useCanvasGatewayIdentity()
    const client = useMemo(
        () =>
            new StudioNotificationClient(
                studioNotificationApi,
                () => connected && canvasQuoteIdentity() === identity,
                (ticket) => {
                    if (ticket.websocketPath !== '/ws/notification')
                        throw new Error(translate('components.supporting.hooks.studio.use.notifications.522667a2'))
                    return new WebSocket(canvasCollaborationWebsocketUrl(ticket.websocketPath), ticket.protocols)
                }
            ),
        [identity, connected, translate]
    )
    useEffect(() => {
        const timer = setTimeout(() => {
            if (connected) client.start()
        }, 0)
        const visible = () => {
            if (connected && document.visibilityState === 'visible') client.retry()
        }
        document.addEventListener('visibilitychange', visible)
        return () => {
            clearTimeout(timer)
            client.stop()
            document.removeEventListener('visibilitychange', visible)
        }
    }, [client, connected])
    const value = useMemo(() => ({client, connected}), [client, connected])
    return createElement(NotificationContext.Provider, {value}, children, createElement(NotificationHost, {client}))
}

function NotificationHost({client}: {client: StudioNotificationClient}) {
    const state = useSyncExternalStore(client.subscribe, client.getSnapshot, client.getSnapshot)
    return createElement(StudioNotificationModal, {client, state})
}

export function useStudioNotifications() {
    const context = useContext(NotificationContext)
    if (!context) throw new Error('StudioNotificationProvider is missing')
    return context
}

export function useUnreadStudioNotifications() {
    const {client} = useStudioNotifications()
    return useSyncExternalStore(
        client.subscribe,
        () => client.getSnapshot().unreadCount,
        () => 0
    )
}
