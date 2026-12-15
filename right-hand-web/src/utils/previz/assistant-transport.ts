import {translate as translateGlobal} from '@/locales'
import {type AssistantTransport, mainAssistantTransport} from '@/utils/business/assistant';
import {resolveClientApiUrl} from '@/utils/api';

type PrevizRealtimeEnvironment = {
    nodeEnv?: string;
    pageHref?: string;
    proxyTarget?: string;
    wsProxyEnabled?: string;
    wsProxyPort?: string | number;
};

export function previzAssistantWebsocketUrl(path: string, env: PrevizRealtimeEnvironment = {}) {
    if (!/^\/ws\/previz\/assistant\?ticket=[A-Za-z0-9_%.-]+$/.test(path)) throw new Error(translateGlobal('components.supporting.utils.previz.assistant.transport.be61d7a5'));
    const nodeEnv = env.nodeEnv ?? process.env.NODE_ENV;
    const href = env.pageHref ?? window.location.href;
    const enabled = env.wsProxyEnabled ?? process.env.STUDIO_DEV_WS_PROXY;
    let url: URL;
    if (nodeEnv === 'development' && enabled !== '0' && enabled !== 'false') {
        const rawPort = env.wsProxyPort ?? process.env.STUDIO_DEV_WS_PROXY_PORT ?? '3015';
        const port = Number(rawPort);
        if (!Number.isInteger(port) || port < 1 || port > 65535) throw new Error(translateGlobal('components.supporting.utils.previz.assistant.transport.909d0402'));
        url = new URL(path, href);
        url.port = String(port);
    } else if (nodeEnv === 'development') {
        const target = env.proxyTarget ?? process.env.STUDIO_DEV_PROXY_TARGET;
        if (!target) throw new Error(translateGlobal('components.supporting.utils.previz.assistant.transport.f8d46c92'));
        url = new URL(target);
        const route = new URL(path, href);
        url.pathname = url.pathname.replace(/\/+$/, '') + route.pathname;
        url.search = route.search;
        url.hash = '';
    } else {
        url = new URL(resolveClientApiUrl(path), href);
    }
    if (!['http:', 'https:'].includes(url.protocol) || url.username || url.password) throw new Error(translateGlobal('components.supporting.utils.previz.assistant.transport.ef7c766a'));
    url.protocol = url.protocol === 'https:' ? 'wss:' : 'ws:';
    return url.toString();
}

export const previzAssistantTransport: AssistantTransport = {
    ...mainAssistantTransport,
    websocketPath: '/ws/previz/assistant',
    websocketUrl: previzAssistantWebsocketUrl,
};
