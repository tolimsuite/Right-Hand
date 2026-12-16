import {translate as translateGlobal} from '@/locales'
import type {MediaKind as StudioMediaKind, NodeKind as StudioNodeKind} from '@/types'

export const LOCAL_STUDIO_PROMPT_STORAGE_KEY = 'right_hand:local_studio_prompt:v1'
export const LOCAL_STUDIO_PROMPT_MAX_AGE_MS = 30 * 60 * 1000
const MAX_PROMPT_LENGTH = 100_000

interface StoredLocalStudioPrompt {
    version: 1
    prompt: string
    createdAt: number
}

export function writeLocalStudioPrompt(storage: Storage, prompt: string, now = Date.now()): void {
    const trimmed = prompt.trim()
    if (!trimmed) throw new Error(translateGlobal('components.utils.studio.local-prompt.9a86f91e'))
    if (trimmed.length > MAX_PROMPT_LENGTH)
        throw new Error(translateGlobal('components.utils.studio.local-prompt.29b12083'))
    const stored: StoredLocalStudioPrompt = {version: 1, prompt: trimmed, createdAt: now}
    storage.setItem(LOCAL_STUDIO_PROMPT_STORAGE_KEY, JSON.stringify(stored))
}

export function consumeLocalStudioPrompt(storage: Storage, now = Date.now()): string | null {
    try {
        const raw = storage.getItem(LOCAL_STUDIO_PROMPT_STORAGE_KEY)
        if (!raw) return null
        storage.removeItem(LOCAL_STUDIO_PROMPT_STORAGE_KEY)
        const parsed = JSON.parse(raw) as Partial<StoredLocalStudioPrompt> | null
        if (!parsed || parsed.version !== 1 || typeof parsed.prompt !== 'string') return null
        if (typeof parsed.createdAt !== 'number' || !Number.isFinite(parsed.createdAt)) return null
        const age = now - parsed.createdAt
        if (age < 0 || age > LOCAL_STUDIO_PROMPT_MAX_AGE_MS) return null
        const prompt = parsed.prompt.trim()
        if (!prompt || prompt.length > MAX_PROMPT_LENGTH) return null
        return prompt
    } catch {
        return null
    }
}

export function studioNodeTitle(prompt: string): string {
    const line = prompt.trim().split(/\r?\n/, 1)[0]?.trim() ?? ''
    if (!line) throw new Error(translateGlobal('components.utils.studio.local-prompt.9a86f91e'))
    const characters = Array.from(line)
    return characters.length > 24 ? `${characters.slice(0, 24).join('')}…` : line
}

export interface LocalStudioPromptNode {
    kind: StudioNodeKind
    options: {
        title: string
        prompt: string
        mediaKind: StudioMediaKind
        documentContent: string
    }
}

export function localStudioPromptNode(prompt: string): LocalStudioPromptNode {
    const trimmed = prompt.trim()
    const title = studioNodeTitle(trimmed)
    return {
        kind: 'text',
        options: {title, prompt: trimmed, mediaKind: 'text', documentContent: trimmed}
    }
}
