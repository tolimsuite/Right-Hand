import {translate as translateGlobal} from '@/locales'
import type {AssistantTransport} from '@/utils/business/assistant'
import {coordinateAssistantRequest} from './assistant-request-coordinator'

const actorIdentityCacheMillis = 30_000

export async function readAssistantActorIdentity(
    transport: AssistantTransport,
    identity = transport.identityKey(),
    force = false
): Promise<string> {
    const kind = transport.kind
    const namespace = transport.storageNamespace?.() || kind
    const requireCurrentIdentity = () => {
        if (
            identity !== transport.identityKey() ||
            kind !== transport.kind ||
            namespace !== (transport.storageNamespace?.() || transport.kind)
        )
            throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.actor.identity.7dae4ba6'))
    }
    requireCurrentIdentity()
    const actorId = await coordinateAssistantRequest<string>({
        key: JSON.stringify([kind, namespace, identity, 'actor-identity']),
        body: {},
        cacheMs: actorIdentityCacheMillis,
        force,
        execute: async () => {
            requireCurrentIdentity()
            const result = await transport.post<{userId: unknown}>('/api/user/profile', {})
            requireCurrentIdentity()
            if ((result.code !== 0 && result.code !== 200) || result.data == null) throw result
            const id = result.data.userId
            if (typeof id !== 'string' && !(typeof id === 'number' && Number.isSafeInteger(id)))
                throw new Error(
                    translateGlobal('components.supporting.utils.assistant.assistant.actor.identity.5c94b54a')
                )
            if (!/^[1-9]\d*$/.test(String(id)))
                throw new Error(
                    translateGlobal('components.supporting.utils.assistant.assistant.actor.identity.5c94b54a')
                )
            return String(id)
        }
    })
    requireCurrentIdentity()
    return actorId
}
