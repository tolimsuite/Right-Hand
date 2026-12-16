import {translate as translateGlobal} from '@/locales'

export const ASSISTANT_DURABLE_PREFIX = 'right_hand:assistant:durable:v2:'
const MAX_BYTES = 1_000_000

function rejectSecrets(value: unknown): void {
    if (!value || typeof value !== 'object') return
    for (const [key, item] of Object.entries(value)) {
        if (
            /^(authorization|password|accessToken|refreshToken|apiKey|aesKey|privateKey|canvasToken|mainToken|token)$/i.test(
                key
            )
        ) {
            throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.durable.storage.caed4972'))
        }
        rejectSecrets(item)
    }
}

export function readAssistantDurable<T>(key: string): T | null {
    const raw = localStorage.getItem(key)
    if (!raw) return null
    if (raw.length > MAX_BYTES)
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.durable.storage.deab7cc0'))
    try {
        const envelope = JSON.parse(raw) as {version?: number; value?: T}
        if (envelope.version !== 2 || !envelope.value || typeof envelope.value !== 'object') throw new Error()
        rejectSecrets(envelope.value)
        return envelope.value
    } catch {
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.durable.storage.ffb318ce'))
    }
}

export function writeAssistantDurable(key: string, value: unknown): void {
    rejectSecrets(value)
    const raw = JSON.stringify({version: 2, value})
    if (raw.length > MAX_BYTES)
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.durable.storage.99381493'))
    try {
        localStorage.setItem(key, raw)
        if (localStorage.getItem(key) !== raw) throw new Error()
    } catch {
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.durable.storage.37aadfd1'))
    }
}

export function removeAssistantDurable(key: string): void {
    localStorage.removeItem(key)
}

export function clearAssistantActorRecovery(prefix: string): void {
    for (const key of Object.keys(localStorage)) if (key.startsWith(prefix)) localStorage.removeItem(key)
}
