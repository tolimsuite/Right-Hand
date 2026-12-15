import type {AssetExtractType} from '@/types/business-api';

export type ExtractModelCodes = Record<AssetExtractType, string>

export type ModelOptionMatchable = {
    id: string
    serverModelId?: number
    legacyModelCodes?: string[]
    legacyModelIds?: number[]
}

export function modelOptionMatchesCode(option: ModelOptionMatchable, code: string): boolean {
    const normalized = String(code || '').trim()
    if (!normalized) return false
    const id = String(option.id || '').trim()
    if (!id) return false
    if (id === normalized) return true
    if (id.toLowerCase() === normalized.toLowerCase()) return true
    const sid = option.serverModelId
    if (sid != null && String(sid) === normalized) return true
    return false
}

function findModelOption<T extends ModelOptionMatchable>(options: T[], code: string): T | undefined {
    const current = options.filter((option) => modelOptionMatchesCode(option, code))
    if (current.length) return current.length === 1 ? current[0] : undefined
    const previous = options.filter((option) => option.legacyModelCodes?.includes(code)
        || option.legacyModelIds?.some((id) => String(id) === code))
    return previous.length === 1 ? previous[0] : undefined
}

export function findModelOptionIdByCode<T extends ModelOptionMatchable>(
    options: T[],
    code: string | null | undefined
): string {
    const normalized = String(code || '').trim()
    if (!normalized) return ''
    const hit = findModelOption(options, normalized)
    return hit ? String(hit.id || '').trim() : ''
}

export function resolvePreferredModelIdFromAgentCodes<T extends ModelOptionMatchable>(
    options: T[],
    opts: { savedId?: string; agentDefaultCodes?: Array<string | null | undefined> }
): string {
    const savedHit = findModelOptionIdByCode(options, opts.savedId)
    if (savedHit) return savedHit
    for (const raw of opts.agentDefaultCodes ?? []) {
        const hit = findModelOptionIdByCode(options, raw)
        if (hit) return hit
    }
    return ''
}

export function resolvePreferredModelId<T extends { id: string }>(
    options: T[],
    opts: { agentDefaultCode?: string; savedId?: string }
): string {
    return resolvePreferredModelIdFromAgentCodes(options, {
        savedId: opts.savedId,
        agentDefaultCodes: opts.agentDefaultCode ? [opts.agentDefaultCode] : []
    })
}

export const EMPTY_MODEL_PLACEHOLDER = {
    id: '',
    name: '',
    iconBg: '#60A5FA',
    desc: '',
    prices: [] as Array<{ resolution: string; cost: number }>
}

export function resolveSelectedModelOption<T extends ModelOptionMatchable & { name: string }>(
    options: T[],
    modelId: string | undefined | null,
    placeholder: T = EMPTY_MODEL_PLACEHOLDER as unknown as T
): T {
    const id = String(modelId || '').trim()
    if (!id) return placeholder
    return findModelOption(options, id) ?? placeholder
}

export function emptyExtractModelCodes(): ExtractModelCodes {
    return {scene: '', character: '', prop: ''}
}

export function buildParallelModelCodesPayload(
    types: AssetExtractType[],
    modelCodes: ExtractModelCodes
): Partial<Record<AssetExtractType, string>> | undefined {
    const map: Partial<Record<AssetExtractType, string>> = {}
    for (const t of types) {
        const code = String(modelCodes[t] || '').trim()
        if (code) map[t] = code
    }
    return Object.keys(map).length ? map : undefined
}

export function resolveParallelSubmitModelCode(
    types: AssetExtractType[],
    modelCodes: ExtractModelCodes
): string | undefined {
    for (const t of types) {
        const code = String(modelCodes[t] || '').trim()
        if (code) return code
    }
    return undefined
}
