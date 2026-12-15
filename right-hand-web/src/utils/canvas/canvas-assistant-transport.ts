import {canvasCollaborationWebsocketUrl} from './canvas-collaboration-socket'
import type {AssistantTransport} from '@/utils/business/assistant'
import {canvasApiAuthHeaders, canvasApiBaseUrl, canvasApiPost, hasCanvasGatewaySession} from './canvas-api-client'
import {AUTH_TOKEN_STORAGE_KEY} from '@/stores/canvas/storage-keys'

let previousAuthorization = ''
let authGeneration = 0

export const canvasAssistantTransport: AssistantTransport = {
    kind: 'CANVAS',
    websocketUrl: canvasCollaborationWebsocketUrl,
    storageNamespace: () => {
        try {
            return canvasApiBaseUrl()
        } catch {
            return 'unconfigured'
        }
    },
    identityKey: () => {
        const mainToken = typeof window === 'undefined' ? '' : localStorage.getItem(AUTH_TOKEN_STORAGE_KEY) || ''
        const authorization = hasCanvasGatewaySession(mainToken) ? canvasApiAuthHeaders().Authorization || '' : ''
        if (authorization !== previousAuthorization) {
            previousAuthorization = authorization;
            authGeneration += 1
        }
        let base = ''
        try {
            base = canvasApiBaseUrl()
        } catch {
            base = 'unconfigured'
        }
        return 'canvas:' + base + ':' + authGeneration
    },
    post: (path, body) => canvasApiPost(path, body, {requestTimeoutMs: 30000})
}
