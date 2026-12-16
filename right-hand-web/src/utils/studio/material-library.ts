import type {MaterialNodeKind} from './node-kind'
import type {CanvasResource} from '@/types/canvas-api'
import {canvasResourceDisplayUrl} from '@/utils/canvas/canvas-publication-files'
import {isMergedAssetOfficial} from '@/utils/merged-asset-source'
import type {MergedAssetVO} from '@/types/business-api'
import type {ComposerRef, NodeData} from '@/types'
import {buildStyleLibraryCardId} from '@/hooks/use-prompt-dictionary'
import {type StyleSelection, styleSelectionToNodeData} from '@/utils/studio/style-library-node'
import {translate as translateGlobal} from '@/locales'

export const MATERIAL_OFFICIAL_FALLBACK = [
    {
        code: 'reference_character',
        get name() {
            return translateGlobal('components.utils.studio.material-library.f07d3c17')
        }
    },
    {
        code: 'reference_scene',
        get name() {
            return translateGlobal('components.utils.studio.material-library.9b3f6f21')
        }
    },
    {
        code: 'reference_prop',
        get name() {
            return translateGlobal('components.utils.studio.material-library.fc405cb4')
        }
    },
    {
        code: 'pose',
        get name() {
            return translateGlobal('components.utils.studio.material-library.c60656d5')
        }
    },
    {
        code: 'expression',
        get name() {
            return translateGlobal('components.utils.studio.material-library.b3612673')
        }
    },
    {
        code: 'effect',
        get name() {
            return translateGlobal('components.utils.studio.material-library.f924b7b9')
        }
    }
] as const

export function materialAssetKey(asset: Pick<MergedAssetVO, 'id' | 'sourceFlag' | 'assetType'>): string {
    return `${buildStyleLibraryCardId(asset.sourceFlag, asset.id)}:${asset.assetType || ''}`
}

export function mergeMaterialCatalog(current: MergedAssetVO[], incoming: MergedAssetVO[]): MergedAssetVO[] {
    const seen = new Set<string>()
    const merged: MergedAssetVO[] = []
    for (const asset of [...current, ...incoming]) {
        const key = materialAssetKey(asset)
        if (seen.has(key)) continue
        seen.add(key)
        merged.push(asset)
    }
    return merged
}

export function materialOfficialTypes(types: Array<{code: string; name: string}>) {
    const usable = types.filter((item) => item.code && item.code !== 'style')
    return usable.length ? usable : [...MATERIAL_OFFICIAL_FALLBACK]
}

export function officialAssetToNodeData(
    asset: Pick<MergedAssetVO, 'assetName' | 'imageUrl'>
): Partial<NodeData> | null {
    const mediaUrl = String(asset.imageUrl || '').trim()
    if (!mediaUrl) return null
    const title = asset.assetName || translateGlobal('components.utils.studio.material-library.dd1b191c')
    return {
        title,
        status: 'success',
        mediaKind: 'image',
        mediaUrl,
        composerHidden: true,
        resultSummary: translateGlobal('components.utils.studio.material-library.ab16c09f', {p0: title})
    }
}

export function styleCardToNodeData(style: StyleSelection): Partial<NodeData> | null {
    if (!style.thumbnail) return null
    return styleSelectionToNodeData(style)
}

export type CatalogMaterialPick = {
    kind: 'node'
    nodeKind: MaterialNodeKind
    data: Partial<NodeData>
    ref: ComposerRef
}

export function catalogMaterialReference(asset: MergedAssetVO, data: Partial<NodeData>): ComposerRef {
    return {
        id: materialAssetKey(asset),
        kind: isMergedAssetOfficial(asset.sourceFlag) ? 'library' : 'asset',
        assetId: String(asset.id),
        title: data.title ?? asset.assetName,
        mediaKind: 'image',
        previewUrl: data.mediaUrl
    }
}

export async function resolveCatalogMaterial(
    pick: CatalogMaterialPick,
    resolveReference: (ref: ComposerRef, options: {isCurrent: () => boolean}) => Promise<CanvasResource>,
    isCurrent: () => boolean
): Promise<Partial<NodeData>> {
    const resource = await resolveReference(pick.ref, {isCurrent})
    const resourceId = String(resource.resourceId || '')
    if (!/^\d+$/.test(resourceId) || resourceId === '0' || !resource.resourceUrl || resource.mediaType !== 'IMAGE') {
        throw new Error(translateGlobal('components.utils.studio.material-library.966c5967'))
    }
    const mediaUrl = canvasResourceDisplayUrl(resource)
    return {
        ...pick.data,
        mediaUrl,
        ...(pick.nodeKind === 'style_library'
            ? {
                  generationOptions: {...pick.data.generationOptions, stylePreviewUrl: mediaUrl}
              }
            : {}),
        canvasResourceIds: [resourceId],
        canvasPrimaryResourceId: resourceId,
        canvasTransient: false,
        errorMessage: undefined
    }
}
