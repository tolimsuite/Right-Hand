import { canvasCollaborationWebsocketUrl } from './canvasCollaborationSocket'
import type { AssistantTransport } from '@/utils/business/assistant'
import type { ApiEnvelope } from '@/types/business-api'
import { canvasApiAuthHeaders, canvasApiBaseUrl, canvasApiPost, hasCanvasGatewaySession } from './canvasApiClient'
import { userProfileResponse } from '@/utils/business/auth'

let previousAuthorization = ''
let authGeneration = 0

/** Opaque in-memory identity generation; no token is written into cache/storage keys. */
export const canvasAssistantTransport: AssistantTransport = {
  kind: 'CANVAS',
  websocketUrl: canvasCollaborationWebsocketUrl,
  storageNamespace: () => { try { return canvasApiBaseUrl() } catch { return 'unconfigured' } },
  identityKey: () => {
    const mainToken = typeof window === 'undefined' ? '' : localStorage.getItem('token') || ''
    const authorization = hasCanvasGatewaySession(mainToken) ? canvasApiAuthHeaders().Authorization || '' : ''
    if (authorization !== previousAuthorization) { previousAuthorization = authorization; authGeneration += 1 }
    let base = ''
    try { base = canvasApiBaseUrl() } catch { base = 'unconfigured' }
    return 'canvas:' + base + ':' + authGeneration
  },
  post: <T>(path: string, body: unknown): Promise<ApiEnvelope<T>> => path === '/api/user/profile'
    && body != null && typeof body === 'object' && Object.keys(body).length === 0
    ? userProfileResponse() as unknown as Promise<ApiEnvelope<T>>
    : canvasApiPost<T>(path, body, { requestTimeoutMs: 30000 })
}
