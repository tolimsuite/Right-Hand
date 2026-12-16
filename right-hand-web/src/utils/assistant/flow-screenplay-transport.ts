import {translate as translateGlobal} from '@/locales'
import {resolveClientApiUrl} from '@/utils/api'
import {type AssistantTransport, mainAssistantTransport} from '@/utils/business/assistant'

const socketPath = '/ws/canvas/assistant'

export const flowScreenplayTransport: AssistantTransport = {
    ...mainAssistantTransport,
    websocketPath: socketPath,
    websocketUrl(path) {
        if (!/^\/ws\/canvas\/assistant\?ticket=[A-Za-z0-9_%.-]+$/.test(path)) {
            throw new Error(translateGlobal('components.supporting.utils.assistant.flow.screenplay.transport.860cb64b'))
        }
        const page = new URL(window.location.href)
        const development = process.env.NODE_ENV === 'development'
        const useDevBridge = development && !['0', 'false'].includes(process.env.STUDIO_DEV_WS_PROXY ?? '')
        const backend = development ? process.env.STUDIO_DEV_PROXY_TARGET : undefined
        if (development && !useDevBridge && !backend)
            throw new Error(translateGlobal('components.supporting.utils.assistant.flow.screenplay.transport.7b1fc3ca'))
        const url = useDevBridge
            ? new URL(path, page)
            : backend
              ? new URL(path, backend)
              : new URL(resolveClientApiUrl(path), page)
        if (useDevBridge) url.port = process.env.STUDIO_DEV_WS_PROXY_PORT || '3015'
        if (!['http:', 'https:'].includes(url.protocol) || url.username || url.password) {
            throw new Error(translateGlobal('components.supporting.utils.assistant.flow.screenplay.transport.1a0a2b3d'))
        }
        url.protocol = url.protocol === 'https:' ? 'wss:' : 'ws:'
        return url.toString()
    }
}
