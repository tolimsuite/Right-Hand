import {translate as translateGlobal} from '@/locales'
import type {AssetCenterCategoryTreeVO} from '@/types/business-api'

function isCategoryTreeNode(node: AssetCenterCategoryTreeVO): boolean {
    const code = String(node.categoryCode ?? '').trim()
    return code.length > 0
}

export function findAssetCenterProject(
    tree: AssetCenterCategoryTreeVO[],
    projectId: number
): AssetCenterCategoryTreeVO | undefined {
    const pid = Number(projectId)
    if (!Number.isFinite(pid)) return undefined
    return tree.find((p) => Number(p.projectId) === pid)
}

export function findAssetCenterEpisode(
    projectNode: AssetCenterCategoryTreeVO | undefined,
    episodeId: number
): AssetCenterCategoryTreeVO | undefined {
    const eid = Number(episodeId)
    return projectNode?.children?.find((ep) => Number(ep.episodeId ?? 0) === eid)
}

export function episodeDisplayLabel(ep: AssetCenterCategoryTreeVO): string {
    return (
        ep.episodeTitle ||
        (ep.episodeNo != null ? translateGlobal('components.supporting.utils.import.asset.modal.tree.64a2df8f', {p0: (ep.episodeNo) ?? ''}) : translateGlobal('components.supporting.utils.import.asset.modal.tree.904ce545'))
    )
}

export function getEpisodeCategories(
    episodeNode: AssetCenterCategoryTreeVO | undefined
): AssetCenterCategoryTreeVO[] {
    return (episodeNode?.children ?? []).filter(isCategoryTreeNode)
}

export function resolveNodeAssetCount(node: AssetCenterCategoryTreeVO): number | null {
    if (typeof node.assetCount === 'number') return node.assetCount
    const cats = getEpisodeCategories(node)
    if (!cats.length) return null
    let sum = 0
    let has = false
    for (const c of cats) {
        if (typeof c.assetCount === 'number') {
            sum += c.assetCount
            has = true
        }
    }
    return has ? sum : null
}

export function resolveCurrentEpisodeNode(
    tree: AssetCenterCategoryTreeVO[],
    projectId: number,
    episodeId: number
): AssetCenterCategoryTreeVO | undefined {
    const project = findAssetCenterProject(tree, projectId)
    const children = project?.children ?? []
    if (!children.length) return undefined

    if (children.some(isCategoryTreeNode)) {
        return {
            ...project!,
            episodeId: Number.isFinite(episodeId) ? episodeId : 0,
            children: children.filter(isCategoryTreeNode)
        }
    }

    let hit = findAssetCenterEpisode(project, episodeId)
    if (hit) return hit
    if (episodeId === 0 || episodeId == null) {
        hit =
            project!.children!.find((c) => Number(c.episodeId ?? 0) === 0) ??
            project!.children![0]
    }
    if (!hit && project!.children!.length === 1) {
        hit = project!.children![0]
    }
    return hit
}
