import type { MaterialNodeKind } from './node-kind'
import type { CanvasResource } from '@/types/canvas-api'
import { canvasResourceDisplayUrl } from '@/utils/canvas/canvas-publication-files'
import { isMergedAssetOfficial } from '@/utils/merged-asset-source'
import type { MergedAssetVO } from '@/types/business-api'
import type { ComposerRef, NodeData } from '@/types'
import { buildStyleLibraryCardId } from '@/hooks/use-prompt-dictionary'
import { styleSelectionToNodeData, type StyleSelection } from '@/utils/studio/style-library-node'

export const MATERIAL_OFFICIAL_FALLBACK = [
  { code: 'reference_character', name: '角色' },
  { code: 'reference_scene', name: '场景' },
  { code: 'reference_prop', name: '道具' },
  { code: 'pose', name: '姿势' },
  { code: 'expression', name: '表情' },
  { code: 'effect', name: '特效' }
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

export function materialOfficialTypes(types: Array<{ code: string; name: string }>) {
  const usable = types.filter((item) => item.code && item.code !== 'style')
  return usable.length ? usable : [...MATERIAL_OFFICIAL_FALLBACK]
}

export function officialAssetToNodeData(asset: Pick<MergedAssetVO, 'assetName' | 'imageUrl'>): Partial<NodeData> | null {
  const mediaUrl = String(asset.imageUrl || '').trim()
  if (!mediaUrl) return null
  const title = asset.assetName || '官方素材'
  return {
    title,
    status: 'success',
    mediaKind: 'image',
    mediaUrl,
    composerHidden: true,
    resultSummary: `官方素材：${title}`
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
  resolveReference: (ref: ComposerRef, options: { isCurrent: () => boolean }) => Promise<CanvasResource>,
  isCurrent: () => boolean
): Promise<Partial<NodeData>> {
  const resource = await resolveReference(pick.ref, { isCurrent })
  const resourceId = String(resource.resourceId || '')
  if (!/^\d+$/.test(resourceId) || resourceId === '0' || !resource.resourceUrl || resource.mediaType !== 'IMAGE') {
    throw new Error('素材图片暂时无法使用，请重新选择')
  }
  const mediaUrl = canvasResourceDisplayUrl(resource)
  return {
    ...pick.data,
    mediaUrl,
    ...(pick.nodeKind === 'style_library' ? {
      generationOptions: { ...pick.data.generationOptions, stylePreviewUrl: mediaUrl }
    } : {}),
    canvasResourceIds: [resourceId],
    canvasPrimaryResourceId: resourceId,
    canvasTransient: false,
    errorMessage: undefined
  }
}
