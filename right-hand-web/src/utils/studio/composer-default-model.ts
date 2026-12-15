import type {UserModelListItem} from '@/types/business-api'
import type {NodeData} from '@/types'
import {resolveBatchStoryboardVideoAgentBizCategories} from '@/utils/creation-mode-ui-rules'
import {fetchAgentDefaultModelCode} from '@/utils/extract-agent-biz'
import {
    FORM_IMAGE_SCENE_CODE_BY_TYPE,
    resolveProjectGenModelCode,
    STORYBOARD_GEN_CONFIG_SCENE_CODES
} from '@/utils/project-gen-config'
import {includesLocalizedText} from '@/utils/localized-text-match'
import {isFlowStoryboardStillNode} from '@/utils/studio/flow-storyboard-media'

export function resolveComposerGenSceneCode(
    data: Pick<NodeData, 'kind' | 'mediaKind' | 'imagePurpose' | 'flowBinding'>,
    creationMode?: string | null
): string {
    const binding = data.flowBinding
    if (isFlowStoryboardStillNode(data)) {
        return STORYBOARD_GEN_CONFIG_SCENE_CODES.image
    }
    if (
        binding?.step === 'storyboard-video'
        || (data.kind === 'video' && binding?.entityType === 'storyboard')
    ) {
        return resolveBatchStoryboardVideoAgentBizCategories(creationMode)[0] || ''
    }
    const assetType = binding?.assetType
    if (assetType === 'character' || assetType === 'scene' || assetType === 'prop') {
        return FORM_IMAGE_SCENE_CODE_BY_TYPE[assetType] || ''
    }
    if (data.kind === 'video' || data.mediaKind === 'video') {
        return resolveBatchStoryboardVideoAgentBizCategories(creationMode)[0] || ''
    }
    if (data.kind === 'image' || data.mediaKind === 'image') {
        return STORYBOARD_GEN_CONFIG_SCENE_CODES.image
    }
    if (
        data.kind === 'text'
        || data.kind === 'storyboard_script'
        || data.kind === 'note'
        || data.mediaKind === 'text'
    ) {
        return STORYBOARD_GEN_CONFIG_SCENE_CODES.script
    }
    return ''
}

export function pickComposerDefaultModel(
    options: UserModelListItem[],
    preferredCodes: Array<string | null | undefined> = []
): UserModelListItem | undefined {
    if (!options.length) return undefined
    for (const raw of preferredCodes) {
        const code = String(raw || '').trim()
        if (!code) continue
        const hit = options.find((item) => String(item.modelCode || '').trim() === code)
        if (hit) return hit
    }
    return options.reduce((best, item) => {
        const priority = Number(item.priority ?? 0)
        const bestPriority = Number(best.priority ?? 0)
        if (priority !== bestPriority) return priority > bestPriority ? item : best
        if (Boolean(item.isFree) !== Boolean(best.isFree)) return item.isFree ? item : best
        const price = item.costCredits ?? Number.POSITIVE_INFINITY
        const bestPrice = best.costCredits ?? Number.POSITIVE_INFINITY
        return price < bestPrice ? item : best
    })
}

export function isComposerModelInOptions(
    options: UserModelListItem[],
    value?: string | null
): boolean {
    const code = String(value || '').trim()
    if (!code || !options.length) return false
    return options.some((item) => String(item.modelCode || '').trim() === code)
}

export function shouldResolvePreferredModelFromProject(options: {
    canvasMode?: string | null
    projectId?: number | null
    sceneCode?: string | null
}): boolean {
    if (options.canvasMode === 'free') return false
    const sceneCode = String(options.sceneCode || '').trim()
    const projectId = Number(options.projectId)
    return Boolean(sceneCode && Number.isFinite(projectId) && projectId > 0)
}

function isMissingProjectConfigError(error: unknown): boolean {
    const record = error !== null && typeof error === 'object'
        ? error as { msg?: unknown; message?: unknown }
        : null
    const msg = String(record?.msg ?? record?.message ?? '').trim()
    return includesLocalizedText(msg, 'components.shared.0263f800') || includesLocalizedText(msg, 'components.shared.c72d665c') || includesLocalizedText(msg, 'components.shared.341ea0df')
}

export async function resolvePreferredModelCode(options: {
    projectId?: number | null
    episodeId?: number | null
    sceneCode?: string | null
}): Promise<string> {
    const sceneCode = String(options.sceneCode || '').trim()
    const projectId = Number(options.projectId)
    if (!sceneCode || !Number.isFinite(projectId) || projectId <= 0) return ''

    try {
        const fromConfig = await resolveProjectGenModelCode(projectId, sceneCode)
        if (fromConfig) return fromConfig
    } catch (error) {
        if (isMissingProjectConfigError(error)) return ''
    }

    const episodeId = Number(options.episodeId)
    try {
        return await fetchAgentDefaultModelCode({
            bizCategoryCode: sceneCode,
            projectId,
            ...(Number.isFinite(episodeId) && episodeId >= 0 ? {episodeId} : {})
        })
    } catch {
        return ''
    }
}

export function resolveComposerModelFromNode(
    options: UserModelListItem[],
    node: { data: Pick<NodeData, 'model'> },
    preferredCodes: Array<string | null | undefined> = []
): UserModelListItem | undefined {
    const current = String(node.data.model || '').trim()
    if (current && isComposerModelInOptions(options, current)) {
        return options.find((item) => String(item.modelCode || '').trim() === current)
    }
    return pickComposerDefaultModel(options, preferredCodes)
}
