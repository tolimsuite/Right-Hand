import {isStudioDefaultPrompt} from './catalog'
import type {NodeData} from '@/types'
import {isStoryboardImageNode} from '@/utils/studio/image-node'

export function resolveScriptNodeText(data: NodeData): string {
    if (typeof data.documentContent === 'string') return data.documentContent.trim()
    const fromPrompt = isStudioDefaultPrompt(data) ? '' : data.prompt
    const body = (fromPrompt || data.resultSummary || '').trim()
    if (body || data.kind === 'storyboard_script') return body
    return String(data.subtitle || '').trim()
}

export function isScriptContentNode(data: NodeData): boolean {
    if (isStoryboardImageNode(data)) return false
    if (data.kind === 'storyboard_script') {
        if (data.flowBinding?.role === 'step') return false
        return Boolean(resolveScriptNodeText(data))
    }
    if (data.kind !== 'text') return false
    if (!resolveScriptNodeText(data)) return false
    if (data.flowBinding?.entityType === 'rps_asset') return false
    if (data.flowBinding) {
        return data.flowBinding.entityType === 'story_script' || data.flowBinding.step === 'story-script'
    }
    return true
}

export function resolveScriptScopeFromBinding(binding?: {
    projectId?: number
    episodeId?: number | null
}): { projectId: number | null; episodeId: number | null } {
    if (binding?.projectId) {
        return {projectId: binding.projectId, episodeId: binding.episodeId ?? 0}
    }
    return {projectId: null, episodeId: null}
}

export function resolveScriptNodeScope(data: NodeData): {
    projectId: number | null
    episodeId: number | null
} {
    return resolveScriptScopeFromBinding(data.flowBinding)
}
