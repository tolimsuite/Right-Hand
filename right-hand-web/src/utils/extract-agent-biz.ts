import {translate as translateGlobal} from '@/locales'
import type {AgentInfoVO, AgentListGroupVO, AssetExtractType, ProjectGenConfigVO} from '@/types/business-api'
import type {AgentOption} from '@/types/model-agent-options'
import {agentList} from '@/utils/business-api'

export {
    emptyExtractModelCodes,
    resolvePreferredModelId,
    resolvePreferredModelIdFromAgentCodes,
    resolveSelectedModelOption
} from './extract-agent-model-selection'

export type ExtractModelCodes = Record<AssetExtractType, string>

export const EXTRACT_MODEL_FUNC_CODE: Record<AssetExtractType, string> = {
    scene: 'main_scene_extract',
    character: 'main_character_extract',
    prop: 'main_prop_extract'
}

export const EXTRACT_PARALLEL_AGENT_BIZ_CATEGORY: Record<AssetExtractType, string> = {
    scene: 'main_scene_extract',
    character: 'main_character_extract',
    prop: 'main_prop_extract'
}

export const FORM_GENERATE_AGENT_BIZ_CATEGORY: Record<AssetExtractType, string> = {
    character: 'main_character_form',
    scene: 'main_scene_form',
    prop: 'main_prop_form'
}

export const FORM_IMAGE_AGENT_BIZ_CATEGORY: Record<AssetExtractType, string> = {
    scene: 'main_scene_image',
    character: 'main_character_image',
    prop: 'main_prop_image'
}

export const CHARACTER_CARD_IMAGE_AGENT_BIZ_CATEGORY = 'main_character_card_image'

export const STORYBOARD_SCRIPT_AGENT_BIZ_CATEGORY = 'main_storyboard_script'

export const STORYBOARD_SCRIPT_MODEL_FUNC_CODE = STORYBOARD_SCRIPT_AGENT_BIZ_CATEGORY

export const STORYBOARD_SCRIPT_AGENTS_PLOT = [
    'studio_storyboard_script_extractor',
    'studio_storyboard_script_extractor_simple'
] as const

export const STORYBOARD_SCRIPT_AGENTS_MONOLOGUE = [
    'studio_storyboard_script_commentary',
    'studio_storyboard_script_commentary_simple'
] as const

export type StoryboardScriptApiScriptType = 'plot' | 'monologue'

export function resolveStoryboardScriptApiScriptType(
    scriptType?: string | null
): StoryboardScriptApiScriptType {
    if (scriptType === 'monologue' || scriptType === 'live-commentary') return 'monologue'
    return 'plot'
}

export function storyboardScriptAgentCodesForScriptType(
    scriptType: StoryboardScriptApiScriptType
): readonly string[] {
    return scriptType === 'monologue'
        ? STORYBOARD_SCRIPT_AGENTS_MONOLOGUE
        : STORYBOARD_SCRIPT_AGENTS_PLOT
}

export function filterStoryboardScriptAgentsByScriptType(
    options: AgentOption[],
    scriptType: StoryboardScriptApiScriptType
): AgentOption[] {
    const allowed = new Set(storyboardScriptAgentCodesForScriptType(scriptType))
    const filtered = options.filter((a) => allowed.has(String(a.id || '').trim()))
    return filtered.length ? filtered : options
}

export const STORYBOARD_STYLIST_MODEL_FUNC_CODE = 'main_storyboard_stylist'

export const STORYBOARD_IMAGE_PROMPT_AGENT_BIZ_CATEGORY = STORYBOARD_STYLIST_MODEL_FUNC_CODE

export const STORYBOARD_VIDEO_PROMPT_AGENT_BIZ_CATEGORY = 'main_storyboard_video_prompt'
export const STORYBOARD_VIDEO_PROMPT_IMAGE_AGENT_BIZ_CATEGORY = 'main_storyboard_video_prompt_image'
export const STORYBOARD_VIDEO_PROMPT_GRID_AGENT_BIZ_CATEGORY = 'main_storyboard_video_prompt_grid'
export const STORYBOARD_VIDEO_IMAGE_AGENT_BIZ_CATEGORY = 'main_storyboard_video_image'
export const STORYBOARD_VIDEO_AGENT_BIZ_CATEGORY = 'main_storyboard_video'
export const STORYBOARD_VIDEO_GRID_AGENT_BIZ_CATEGORY = 'main_storyboard_video_grid'

export const STORYBOARD_IMAGE_AGENT_BIZ_CATEGORY = 'main_storyboard_image'

export const IMAGE_MULTI_VIEW_AGENT_BIZ_CATEGORY = 'image_multi_view'
export const IMAGE_MULTI_GRID_AGENT_BIZ_CATEGORY = 'image_multi_grid'

export const IMAGE_MULTI_VIEW_AGENT_CODE = 'studio_multi_camera'
export const IMAGE_MULTI_GRID_AGENT_CODE = 'studio_multi_camera_grid'

export const STORYBOARD_VIDEO_PROMPT_AGENT_CODE = 'studio_visual_director'
export const STORYBOARD_VIDEO_PROMPT_IMAGE_AGENT_CODE = 'studio_visual_director_image'
export const STORYBOARD_VIDEO_PROMPT_GRID_AGENT_CODE = 'studio_visual_director_grid'

export type StoryboardVideoPromptSubmitEndpoint =
    | 'video_prompt'
    | 'video_prompt_image'
    | 'video_prompt_grid'

export function resolveStoryboardVideoPromptSubmitAgentCode(
    endpoint: StoryboardVideoPromptSubmitEndpoint,
    storedAgentId?: string | null
): string {
    const stored = String(storedAgentId ?? '').trim()
    if (!stored) return ''

    if (endpoint === 'video_prompt_image') {
        return stored === STORYBOARD_VIDEO_PROMPT_IMAGE_AGENT_CODE ? stored : ''
    }

    if (endpoint === 'video_prompt_grid') {
        return stored === STORYBOARD_VIDEO_PROMPT_GRID_AGENT_CODE ? stored : ''
    }

    if (
        stored === STORYBOARD_VIDEO_PROMPT_IMAGE_AGENT_CODE ||
        stored === STORYBOARD_VIDEO_PROMPT_GRID_AGENT_CODE
    ) {
        return ''
    }
    return stored
}

export const EXTRACT_PARALLEL_AGENT_BIZ_TYPE = EXTRACT_PARALLEL_AGENT_BIZ_CATEGORY

export const FORM_GENERATE_AGENT_BIZ_TYPE = FORM_GENERATE_AGENT_BIZ_CATEGORY

export const FORM_IMAGE_AGENT_BIZ_TYPE = FORM_IMAGE_AGENT_BIZ_CATEGORY

export function agentInfoToOption(row: AgentInfoVO): AgentOption {
    const code = String(row.agentCode || '').trim()
    const bizCategoryCode = String(row.bizCategoryCode || '').trim()
    const intro = String(row.introduction || row.subTitle || '').trim()
    const defaultModelCode = String(row.modelCode || '').trim()
    const thumbnail = String(row.iconUrl || row.agentIconUrl || '').trim()
    return {
        id: code,
        name: String(row.name || code || translateGlobal('components.supporting.utils.extract.agent.biz.032acbc2')),
        desc: intro,
        thumbnail,
        ...(bizCategoryCode ? {bizCategoryCode} : {}),
        ...(defaultModelCode ? {defaultModelCode} : {})
    }
}

export function resolveParallelExtractAgentCode(
    _extractType: AssetExtractType,
    selected?: Pick<AgentOption, 'id'> | null
): string {
    return String(selected?.id || '').trim()
}

export const resolveParallelExtractBizCategoryCode = resolveParallelExtractAgentCode

export function agentsInGroup(groups: AgentListGroupVO[], bizCategoryCode: string): AgentInfoVO[] {
    const code = bizCategoryCode.trim()
    const hit = groups.find((g) => String(g.bizCategoryCode ?? '').trim() === code)
    return hit?.agents ?? []
}

export function agentOptionsFromGroup(
    groups: AgentListGroupVO[],
    bizCategoryCode: string
): AgentOption[] {
    return agentsInGroup(groups, bizCategoryCode)
        .map((r) => agentInfoToOption(r))
        .filter((a) => a.id)
}

export function agentOptionsFromGenConfigVo(
    vo: Pick<ProjectGenConfigVO, 'agentOptions' | 'agentCode' | 'agentIconUrl'>
): AgentOption[] {
    const sceneIcon = String(vo.agentIconUrl || '').trim()
    const sceneAgentCode = String(vo.agentCode || '').trim()
    return (vo.agentOptions ?? [])
        .map((r) => {
            const opt = agentInfoToOption(r)
            if (!opt.thumbnail && sceneIcon && opt.id === sceneAgentCode) {
                opt.thumbnail = sceneIcon
            }
            return opt
        })
        .filter((a) => a.id)
}

export function pickFirstAgentOption(options: AgentOption[]): AgentOption | null {
    return options[0] ?? null
}

export function resolveAgentModelCodeInGroup(
    groups: AgentListGroupVO[],
    bizCategoryCode: string,
    agentCode?: string | null
): string {
    const agents = agentsInGroup(groups, bizCategoryCode)
    const code = String(agentCode ?? '').trim()
    if (code) {
        const hit = agents.find((a) => String(a.agentCode || '').trim() === code)
        if (hit) return String(hit.modelCode || '').trim()
    }
    return String(agents[0]?.modelCode || '').trim()
}

export function resolveAgentDefaultModelCode(
    groups: AgentListGroupVO[],
    bizCategoryCode: string
): string {
    const agents = agentsInGroup(groups, bizCategoryCode)
    return String(agents[0]?.modelCode || '').trim()
}

const agentDefaultModelCache = new Map<string, Promise<string>>()

function agentDefaultModelCacheKey(bizCategoryCode: string, agentCode?: string | null): string {
    return `${bizCategoryCode}::${String(agentCode ?? '').trim()}`
}

function scopedAgentDefaultModelCacheKey(payload: {
    bizCategoryCode: string
    agentCode?: string | null
    projectId?: number
    episodeId?: number
}): string {
    const scopeKey = `${payload.projectId ?? ''}:${payload.episodeId ?? ''}`
    return `${agentDefaultModelCacheKey(payload.bizCategoryCode, payload.agentCode)}|${scopeKey}`
}

export function cacheAgentDefaultModelCodes(
    groups: AgentListGroupVO[],
    payloads: Array<{
        bizCategoryCode: string
        agentCode?: string | null
        projectId?: number
        episodeId?: number
    }>
): Record<string, string> {
    const out: Record<string, string> = {}
    for (const payload of payloads) {
        const bizCategoryCode = String(payload.bizCategoryCode || '').trim()
        if (!bizCategoryCode) continue
        const cacheKey = scopedAgentDefaultModelCacheKey(payload)
        const code = resolveAgentModelCodeInGroup(groups, bizCategoryCode, payload.agentCode)
        out[cacheKey] = code
        agentDefaultModelCache.set(cacheKey, Promise.resolve(code))
    }
    return out
}

export function getAgentDefaultModelCacheKey(
    bizCategoryCode: string,
    agentCode?: string | null,
    scope?: { projectId?: number; episodeId?: number }
): string {
    return scopedAgentDefaultModelCacheKey({
        bizCategoryCode,
        agentCode,
        projectId: scope?.projectId,
        episodeId: scope?.episodeId
    })
}

export type AgentListScope = { projectId?: number; episodeId?: number }

export async function fetchAgentDefaultModelCode(payload: {
    bizCategoryCode: string
    agentCode?: string | null
    projectId?: number
    episodeId?: number
}): Promise<string> {
    const bizCategoryCode = String(payload.bizCategoryCode || '').trim()
    if (!bizCategoryCode) return ''

    const agentCode = String(payload.agentCode ?? '').trim()
    const cacheKey = scopedAgentDefaultModelCacheKey({
        bizCategoryCode,
        agentCode,
        projectId: payload.projectId,
        episodeId: payload.episodeId
    })
    const cached = agentDefaultModelCache.get(cacheKey)
    if (cached) return cached

    const pending = (async () => {
        try {
            const groups = await agentList({
                bizCategoryCodes: [bizCategoryCode],
                ...(payload.projectId != null && Number(payload.projectId) > 0
                    ? {
                        projectId: Number(payload.projectId),
                        ...(payload.episodeId != null ? {episodeId: Number(payload.episodeId)} : {})
                    }
                    : {})
            })
            return resolveAgentModelCodeInGroup(groups, bizCategoryCode, agentCode)
        } catch {
            return ''
        }
    })()

    agentDefaultModelCache.set(cacheKey, pending)
    return pending
}

export async function fetchAgentDefaultModelCodes(
    payloads: Array<{
        bizCategoryCode: string
        agentCode?: string | null
        projectId?: number
        episodeId?: number
    }>
): Promise<Record<string, string>> {
    const uncached: typeof payloads = []
    const result: Record<string, string> = {}

    for (const payload of payloads) {
        const bizCategoryCode = String(payload.bizCategoryCode || '').trim()
        if (!bizCategoryCode) continue
        const cacheKey = scopedAgentDefaultModelCacheKey(payload)
        const cached = agentDefaultModelCache.get(cacheKey)
        if (cached) {
            result[cacheKey] = await cached
        } else {
            uncached.push(payload)
        }
    }

    if (!uncached.length) return result

    const bizCategoryCodes = [
        ...new Set(uncached.map((p) => String(p.bizCategoryCode || '').trim()).filter(Boolean))
    ]
    const scope = uncached.find((p) => p.projectId != null && Number(p.projectId) > 0)
    try {
        const groups = await agentList({
            bizCategoryCodes,
            ...(scope
                ? {
                    projectId: Number(scope.projectId),
                    ...(scope.episodeId != null ? {episodeId: Number(scope.episodeId)} : {})
                }
                : {})
        })
        Object.assign(result, cacheAgentDefaultModelCodes(groups, uncached))
    } catch {
        for (const payload of uncached) {
            const cacheKey = scopedAgentDefaultModelCacheKey(payload)
            result[cacheKey] = ''
            agentDefaultModelCache.set(cacheKey, Promise.resolve(''))
        }
    }
    return result
}

export function clearAgentDefaultModelCache() {
    agentDefaultModelCache.clear()
}

export async function fetchStoryboardImageAgentDefaultModelCode(agentCode?: string | null): Promise<string> {
    return fetchAgentDefaultModelCode({
        bizCategoryCode: STORYBOARD_IMAGE_AGENT_BIZ_CATEGORY,
        agentCode
    })
}

export function clearStoryboardImageAgentDefaultModelCache() {
    clearAgentDefaultModelCache()
}

export async function resolveFormImageModelCodeForTab(
    tab: AssetExtractType,
    rawCode: string | undefined,
    listByFunc: (funcCode: string) => Promise<Array<{ id?: number | string; modelCode?: string | null }>>
): Promise<string | undefined> {
    const code = String(rawCode || '').trim()
    if (!code) return undefined

    const funcCodes = [FORM_IMAGE_AGENT_BIZ_CATEGORY[tab], EXTRACT_MODEL_FUNC_CODE[tab]]
    for (const funcCode of funcCodes) {
        const trimmed = String(funcCode || '').trim()
        if (!trimmed) continue
        try {
            const list = await listByFunc(trimmed)
            const hit = list.find(
                (row) =>
                    String(row.modelCode || '').trim() === code || String(row.id ?? '').trim() === code
            )
            if (hit?.modelCode) return String(hit.modelCode).trim()
        } catch {
        }
    }
    return undefined
}
