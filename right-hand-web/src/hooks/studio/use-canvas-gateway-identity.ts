'use client'

import {useSyncExternalStore} from 'react'
import {useUserStore} from '@/stores/canvas/user'
import {CANVAS_AUTH_CHANGED_EVENT} from '@/utils/canvas/canvas-api-client'
import {canvasQuoteConnected, canvasQuoteIdentity, invalidateStaleCanvasQuotes} from '@/utils/canvas/canvas-quote'

function subscribe(listener: () => void) {
    const changed = () => {
        invalidateStaleCanvasQuotes();
        listener()
    }
    const stop = useUserStore.subscribe(changed)
    window.addEventListener(CANVAS_AUTH_CHANGED_EVENT, changed)
    window.addEventListener('storage', changed)
    return () => {
        stop();
        window.removeEventListener(CANVAS_AUTH_CHANGED_EVENT, changed);
        window.removeEventListener('storage', changed)
    }
}

export function useCanvasGatewayIdentity() {
    const identity = useSyncExternalStore(subscribe, canvasQuoteIdentity, () => 'canvas:server')
    const connected = useSyncExternalStore(subscribe, canvasQuoteConnected, () => false)
    return {identity, connected}
}
