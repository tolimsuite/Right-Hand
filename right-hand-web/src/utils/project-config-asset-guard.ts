import type {CanvasNode as StudioCanvasNode} from '@/types'
import {userAssetRpsList} from '@/utils/business-api'

export const PROJECT_CONFIG_ASSETS_LOCKED_HINT_KEY =
    'components.supporting.utils.project.config.asset.guard.locked_hint'

export const PROJECT_CONFIG_ASSETS_STYLE_LOCK_HINT_KEY =
    'components.supporting.utils.project.config.asset.guard.style_locked_hint'

export type ProjectConfigLockReason = 'storyboard' | 'assets'

export function hasLocalSceneCharacterPropAssets(
    sceneCharacter?: { scenes?: unknown[]; characters?: unknown[]; props?: unknown[] } | null
): boolean {
    if (!sceneCharacter) return false
    return (
        (sceneCharacter.scenes?.length ?? 0) > 0
        || (sceneCharacter.characters?.length ?? 0) > 0
        || (sceneCharacter.props?.length ?? 0) > 0
    )
}

export function hasStudioFlowSceneCharacterPropNodes(
    nodes: Array<Pick<StudioCanvasNode, 'data'> | { data?: StudioCanvasNode['data'] }>
): boolean {
    return nodes.some((node) => {
        const binding = node.data?.flowBinding
        if (!binding || binding.role === 'step') return false
        if (binding.entityType === 'rps_asset') return true
        return binding.step === 'scene-character' && binding.role === 'item'
    })
}

function rpsListHasRows(result: { total?: number; rows?: unknown[] } | null | undefined): boolean {
    return Number(result?.total) > 0 || (Array.isArray(result?.rows) && result.rows.length > 0)
}

export async function hasRemoteSceneCharacterPropAssets(
    projectId: number,
    episodeId: number
): Promise<boolean> {
    if (!projectId) return false
    try {
        const [scenes, characters, props] = await Promise.all([
            userAssetRpsList({projectId, episodeId, assetType: 'scene'}),
            userAssetRpsList({projectId, episodeId, assetType: 'character'}),
            userAssetRpsList({projectId, episodeId, assetType: 'prop'})
        ])
        return rpsListHasRows(scenes) || rpsListHasRows(characters) || rpsListHasRows(props)
    } catch {
        return false
    }
}

export function hasImmediateProjectConfigAssetLock(options?: {
    styleLocked?: boolean
    sceneCharacter?: { scenes?: unknown[]; characters?: unknown[]; props?: unknown[] } | null
    nodes?: Array<Pick<StudioCanvasNode, 'data'> | { data?: StudioCanvasNode['data'] }>
}): boolean {
    if (options?.styleLocked) return true
    if (hasLocalSceneCharacterPropAssets(options?.sceneCharacter)) return true
    if (options?.nodes && hasStudioFlowSceneCharacterPropNodes(options.nodes)) return true
    return false
}

export async function hasProjectSceneCharacterPropAssets(
    projectId: number,
    episodeId: number,
    options?: {
        styleLocked?: boolean
        sceneCharacter?: { scenes?: unknown[]; characters?: unknown[]; props?: unknown[] } | null
        nodes?: Array<Pick<StudioCanvasNode, 'data'> | { data?: StudioCanvasNode['data'] }>
    }
): Promise<boolean> {
    if (hasImmediateProjectConfigAssetLock(options)) return true
    return hasRemoteSceneCharacterPropAssets(projectId, episodeId)
}
