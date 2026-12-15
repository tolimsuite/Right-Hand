import type {GlobalSettingData} from '@/types/creation'
import {AI_MODEL_FUNC_CODE} from '@/utils/ai-model-func-codes'
import {
    STORYBOARD_VIDEO_AGENT_BIZ_CATEGORY,
    STORYBOARD_VIDEO_GRID_AGENT_BIZ_CATEGORY,
    STORYBOARD_VIDEO_IMAGE_AGENT_BIZ_CATEGORY,
    STORYBOARD_VIDEO_PROMPT_AGENT_BIZ_CATEGORY,
    STORYBOARD_VIDEO_PROMPT_GRID_AGENT_BIZ_CATEGORY,
    STORYBOARD_VIDEO_PROMPT_IMAGE_AGENT_BIZ_CATEGORY
} from '@/utils/extract-agent-biz'
import {uniqueTrimmedCodes} from '@/utils/model-list-by-func-batch'

export type StoryboardVideoModalTabKey = 'imageToVideo' | 'multiParam' | 'gridVideo' | 'startEndFrame'

export type CreationModeValue = GlobalSettingData['creationMode']
export type ScriptTypeValue = GlobalSettingData['scriptType']

export const PRO_MODE_NO_STORYBOARD_IMAGE_TIP_KEY =
    'components.supporting.utils.creation.mode.ui.rules.pro_no_storyboard_image_tip'

const CREATION_MODES_SKIP_STORYBOARD_IMAGE = new Set<CreationModeValue>(['pro', 'multi'])

const CREATION_MODES_DISABLED_FOR_MONOLOGUE = new Set<CreationModeValue>([
    'pro',
    'multi',
    'auto_grid'
])

export function normalizeCreationMode(creationMode?: string | null): CreationModeValue {
    const mode = String(creationMode || 'i2v').trim()
    if (mode === 'multi' || mode === 'pro' || mode === 'auto_grid' || mode === 'i2v') {
        return mode
    }
    return 'i2v'
}

export function isProCreationMode(creationMode?: string | null): boolean {
    return normalizeCreationMode(creationMode) === 'pro'
}

export function skipsStoryboardImageGeneration(creationMode?: string | null): boolean {
    return CREATION_MODES_SKIP_STORYBOARD_IMAGE.has(normalizeCreationMode(creationMode))
}

export interface StoryboardDesignProgressCounts {
    completed: number
    total: number
}

export function resolveStoryboardDesignProgressCounts(
    creationMode: string | null | undefined,
    storyboardCount: number,
    actualCompletedCount: number
): StoryboardDesignProgressCounts {
    const total = Math.max(0, Math.trunc(Number(storyboardCount) || 0))
    if (skipsStoryboardImageGeneration(creationMode)) {
        return {completed: total, total}
    }
    const completed = Math.min(total, Math.max(0, Math.trunc(Number(actualCompletedCount) || 0)))
    return {completed, total}
}

export function isMonologueScriptType(scriptType?: string | null): boolean {
    const t = String(scriptType || '').trim()
    return t === 'monologue' || t === 'live-commentary'
}

export function isCreationModeDisabledForScriptType(
    creationMode?: string | null,
    scriptType?: string | null
): boolean {
    if (!isMonologueScriptType(scriptType)) return false
    return CREATION_MODES_DISABLED_FOR_MONOLOGUE.has(normalizeCreationMode(creationMode))
}

export function resolveCreationModeForScriptType(
    creationMode?: string | null,
    scriptType?: string | null
): CreationModeValue {
    const mode = normalizeCreationMode(creationMode)
    if (isCreationModeDisabledForScriptType(mode, scriptType)) return 'i2v'
    return mode
}

export function resolvePrimaryStoryboardVideoTab(
    creationMode?: string | null
): Exclude<StoryboardVideoModalTabKey, 'startEndFrame'> {
    const mode = normalizeCreationMode(creationMode)
    if (mode === 'multi' || mode === 'pro') return 'multiParam'
    if (mode === 'auto_grid') return 'gridVideo'
    return 'imageToVideo'
}

export function showStoryboardImageToVideoTab(creationMode?: string | null): boolean {
    return normalizeCreationMode(creationMode) === 'i2v'
}

export function shouldPassStoryboardVideoDuration(creationMode?: string | null): boolean {
    return showStoryboardImageToVideoTab(creationMode)
}

export function showStoryboardMultiParamVideoTab(creationMode?: string | null): boolean {
    const mode = normalizeCreationMode(creationMode)
    return mode === 'multi' || mode === 'pro'
}

export function showStoryboardGridVideoTab(creationMode?: string | null): boolean {
    return normalizeCreationMode(creationMode) === 'auto_grid'
}

export function isScriptTypeLockedToPlot(creationMode?: string | null): boolean {
    const mode = normalizeCreationMode(creationMode)
    return mode === 'pro' || mode === 'auto_grid'
}

export function isStoryboardVideoTabVisible(
    tab: StoryboardVideoModalTabKey,
    creationMode?: string | null
): boolean {
    if (tab === 'startEndFrame') return true
    if (tab === 'imageToVideo') return showStoryboardImageToVideoTab(creationMode)
    if (tab === 'multiParam') return showStoryboardMultiParamVideoTab(creationMode)
    return showStoryboardGridVideoTab(creationMode)
}

export function resolveBatchStoryboardVideoModelFuncCodes(creationMode?: string | null): string[] {
    const mode = normalizeCreationMode(creationMode)
    const tab = resolvePrimaryStoryboardVideoTab(creationMode)
    if (tab === 'multiParam') {
        if (mode === 'pro') {
            return uniqueTrimmedCodes([
                AI_MODEL_FUNC_CODE.STORYBOARD_VIDEO_MULTI_PRO,
                AI_MODEL_FUNC_CODE.STORYBOARD_VIDEO
            ])
        }
        return [AI_MODEL_FUNC_CODE.STORYBOARD_VIDEO]
    }
    if (tab === 'gridVideo') return [AI_MODEL_FUNC_CODE.STORYBOARD_VIDEO_GRID]
    return [AI_MODEL_FUNC_CODE.STORYBOARD_VIDEO_IMAGE]
}

export function resolveStoryboardVideoModelFuncCodes(creationMode?: string | null): string[] {
    const codes: string[] = []
    if (showStoryboardImageToVideoTab(creationMode)) {
        codes.push(AI_MODEL_FUNC_CODE.STORYBOARD_VIDEO_IMAGE)
    }
    if (showStoryboardMultiParamVideoTab(creationMode)) {
        if (normalizeCreationMode(creationMode) === 'pro') {
            codes.push(
                AI_MODEL_FUNC_CODE.STORYBOARD_VIDEO_MULTI_PRO,
                AI_MODEL_FUNC_CODE.STORYBOARD_VIDEO
            )
        } else {
            codes.push(AI_MODEL_FUNC_CODE.STORYBOARD_VIDEO)
        }
    }
    if (showStoryboardGridVideoTab(creationMode)) {
        codes.push(AI_MODEL_FUNC_CODE.STORYBOARD_VIDEO_GRID)
    }
    codes.push(AI_MODEL_FUNC_CODE.STORYBOARD_VIDEO_EDGE)
    return uniqueTrimmedCodes(codes)
}

export function resolveStoryboardVideoAgentBizCategories(creationMode?: string | null): string[] {
    const codes: string[] = []
    if (showStoryboardImageToVideoTab(creationMode)) {
        codes.push(
            STORYBOARD_VIDEO_IMAGE_AGENT_BIZ_CATEGORY,
            STORYBOARD_VIDEO_PROMPT_IMAGE_AGENT_BIZ_CATEGORY
        )
    }
    if (showStoryboardMultiParamVideoTab(creationMode)) {
        codes.push(STORYBOARD_VIDEO_AGENT_BIZ_CATEGORY, STORYBOARD_VIDEO_PROMPT_AGENT_BIZ_CATEGORY)
    }
    if (showStoryboardGridVideoTab(creationMode)) {
        codes.push(
            STORYBOARD_VIDEO_GRID_AGENT_BIZ_CATEGORY,
            STORYBOARD_VIDEO_PROMPT_GRID_AGENT_BIZ_CATEGORY
        )
    }
    return uniqueTrimmedCodes(codes)
}

export function resolveBatchStoryboardVideoAgentBizCategories(
    creationMode?: string | null
): string[] {
    const tab = resolvePrimaryStoryboardVideoTab(creationMode)
    if (tab === 'multiParam') {
        return uniqueTrimmedCodes([
            STORYBOARD_VIDEO_AGENT_BIZ_CATEGORY,
            STORYBOARD_VIDEO_PROMPT_AGENT_BIZ_CATEGORY
        ])
    }
    if (tab === 'gridVideo') {
        return uniqueTrimmedCodes([
            STORYBOARD_VIDEO_GRID_AGENT_BIZ_CATEGORY,
            STORYBOARD_VIDEO_PROMPT_GRID_AGENT_BIZ_CATEGORY
        ])
    }
    return uniqueTrimmedCodes([
        STORYBOARD_VIDEO_IMAGE_AGENT_BIZ_CATEGORY,
        STORYBOARD_VIDEO_PROMPT_IMAGE_AGENT_BIZ_CATEGORY
    ])
}
