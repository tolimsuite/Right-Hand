import {translate as translateGlobal} from '@/locales'
import {resolveCanvasApiUrl} from '@/utils/canvas/canvas-api-client'

export interface CanvasCollaborationSocketEnv {
    nodeEnv?: string
    proxyTarget?: string
    canvasApiBase?: string
    pageHref?: string
    wsProxyPort?: string | number
    wsProxyEnabled?: string
}

export const CANVAS_COLLABORATION_MAX_RECONNECT_ATTEMPTS = 4

export function canvasCollaborationReconnectDelay(attempt: number): number {
    const safeAttempt = Math.max(0, Math.min(Math.floor(attempt), 4))
    return Math.min(30_000, 2_000 * (2 ** safeAttempt))
}

export function canvasCollaborationShouldAutoReconnect(hadConnected: boolean, attempt: number): boolean {
    return hadConnected && attempt < CANVAS_COLLABORATION_MAX_RECONNECT_ATTEMPTS
}

export function canvasAgentCollaborationResumeDelay(attempt: number): number {
    const safeAttempt = Math.max(0, Math.floor(attempt))
    if (safeAttempt === 0) return 0
    return canvasCollaborationReconnectDelay(safeAttempt - 1)
}

function developmentWsProxyPort(env: CanvasCollaborationSocketEnv, nodeEnv: string | undefined): number | null {
    if (nodeEnv !== 'development') return null
    const enabled = env.wsProxyEnabled ?? process.env.STUDIO_DEV_WS_PROXY
    if (enabled === '0' || enabled === 'false') return null
    const raw = env.wsProxyPort ?? process.env.STUDIO_DEV_WS_PROXY_PORT
    if (raw == null || raw === '') return null
    const port = Number(raw)
    if (!Number.isInteger(port) || port <= 0 || port > 65535) return null
    return port
}

export function canvasCollaborationWebsocketUrl(
    websocketPath: string,
    env: CanvasCollaborationSocketEnv = {}
): string {
    const raw = String(websocketPath || '').trim()
    if (!raw) throw new Error(translateGlobal('components.supporting.utils.canvas.canvas.collaboration.socket.fe7e4c89'))
    if (/^wss?:\/\//i.test(raw)) return raw
    if (/^https?:\/\//i.test(raw)) {
        const absolute = new URL(raw)
        absolute.protocol = absolute.protocol === 'https:' ? 'wss:' : 'ws:'
        return absolute.toString()
    }
    const path = raw.startsWith('/') ? raw : `/${raw}`
    const nodeEnv = env.nodeEnv ?? process.env.NODE_ENV
    const proxyTarget = env.proxyTarget ?? process.env.STUDIO_DEV_PROXY_TARGET
    const href = env.pageHref ?? (typeof window === 'undefined' ? 'http://localhost' : window.location.href)
    const wsProxyPort = developmentWsProxyPort(env, nodeEnv)
    if (wsProxyPort != null) {
        const target = new URL(path, href)
        target.port = String(wsProxyPort)
        target.protocol = target.protocol === 'https:' ? 'wss:' : 'ws:'
        return target.toString()
    }
    const canvasApi = env.canvasApiBase ?? process.env.NEXT_PUBLIC_CANVAS_API_BASE_URL?.trim()
    const direct = nodeEnv === 'development' ? canvasApi || proxyTarget : undefined
    const target = direct
        ? new URL(`${direct.replace(/\/$/, '')}${path}`, href)
        : new URL(nodeEnv === 'development' ? `/url${path}` : resolveCanvasApiUrl(path), href)
    target.protocol = target.protocol === 'https:' ? 'wss:' : 'ws:'
    return target.toString()
}
