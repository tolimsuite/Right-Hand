import type { StudioCanvasNode, StudioMediaKind, StudioNodeKind } from '@/types/studio'
import { apiErrorMessage } from '@/utils/apiError'

/** 一次性图片工具结果与分镜组容器不能作为普通图片再次整组生成。 */
const NON_BATCH_IMAGE_PURPOSES = new Set<NonNullable<StudioCanvasNode['data']['imagePurpose']>>([
  'grid_storyboard',
  'hd',
  'outpaint',
  'crop',
  'matting',
  'erase',
  'repaint',
  'layer_separation',
  'layer_extract'
])

function text(value: unknown): string {
  return value == null ? '' : String(value).trim()
}

function hasImageReference(node: StudioCanvasNode): boolean {
  return (node.data.composerRefs ?? []).some((ref) => ref.mediaKind === 'image')
}

function hasGenerationInput(node: StudioCanvasNode): boolean {
  return Boolean(
    text(node.data.prompt)
    || text(node.data.storyboardCompositionId)
    || text(node.data.mediaUrl)
    || hasImageReference(node)
  )
}

/** 图片节点：排除流程实体、分镜组和一次性图片工具结果；有 prompt / 构图 / 媒体 / 图片参考即可尝试整组执行。 */
export function isStudioNodeBatchExecutable(node: StudioCanvasNode): boolean {
  if (node.data.kind !== 'image') return false
  if (node.data.flowBinding) return false
  if (node.data.imagePurpose && NON_BATCH_IMAGE_PURPOSES.has(node.data.imagePurpose)) return false
  return hasGenerationInput(node)
}

export interface StudioGroupExecutionAvailability {
  executableNodes: StudioCanvasNode[]
  reason: string
}

/** 区分空节点、非图片节点、流程实体/分镜组等不可生成情况，避免把条件不满足误报为“功能未实现”。 */
export function describeStudioGroupExecution(
  nodes: StudioCanvasNode[],
  childIds: string[]
): StudioGroupExecutionAvailability {
  const byId = new Map(nodes.map((node) => [node.id, node]))
  const children = [...new Set(childIds)].flatMap((id) => {
    const node = byId.get(id)
    return node ? [node] : []
  })
  const images = children.filter((node) => node.data.kind === 'image')
  const executableNodes = images.filter(isStudioNodeBatchExecutable)
  if (executableNodes.length) return { executableNodes, reason: '' }
  if (!children.length) return { executableNodes: [], reason: '分组内没有可执行节点' }
  if (!images.length) return { executableNodes: [], reason: '整组执行仅支持图片节点，当前分组没有图片节点' }
  if (images.every((node) => Boolean(node.data.flowBinding))) {
    return { executableNodes: [], reason: '分组内图片节点为流程实体，暂不支持整组执行' }
  }
  if (images.every((node) => Boolean(node.data.imagePurpose && NON_BATCH_IMAGE_PURPOSES.has(node.data.imagePurpose)))) {
    return { executableNodes: [], reason: '分组内图片节点为分镜组或工具结果，暂不支持整组执行' }
  }
  if (images.some((node) => !hasGenerationInput(node))) {
    return { executableNodes: [], reason: '分组内图片节点缺少提示词、参考图或图片素材' }
  }
  return { executableNodes: [], reason: '分组内没有可生成的图片节点' }
}

export function listGroupExecutableNodeIds(
  nodes: StudioCanvasNode[],
  childIds: string[]
): string[] {
  const byId = new Map(nodes.map((node) => [node.id, node]))
  return [...new Set(childIds)].filter((id) => {
    const node = byId.get(id)
    return node ? isStudioNodeBatchExecutable(node) : false
  })
}

export interface StudioGroupDownloadableMedia {
  url: string
  title: string
  kind: StudioNodeKind
  mediaKind?: StudioMediaKind
}

export function listGroupDownloadableMedia(
  nodes: StudioCanvasNode[],
  childIds: string[]
): StudioGroupDownloadableMedia[] {
  const byId = new Map(nodes.map((node) => [node.id, node]))
  const items: StudioGroupDownloadableMedia[] = []
  for (const id of new Set(childIds)) {
    const node = byId.get(id)
    const url = text(node?.data.mediaUrl)
    if (!node || !url) continue
    items.push({
      url,
      title: node.data.title || id,
      kind: node.data.kind,
      mediaKind: node.data.mediaKind
    })
  }
  return items
}

export interface StudioGroupAssetTarget {
  nodeId: string
  title: string
  resourceId: string
  kind: 'image' | 'video'
  mediaKind?: StudioMediaKind
}

export interface StudioGroupAssetSkip {
  nodeId: string
  title: string
  reason: string
}

function canvasResourceId(node: StudioCanvasNode): string {
  const primary = text(node.data.canvasPrimaryResourceId)
  if (/^\d+$/.test(primary) && primary !== '0') return primary
  for (const value of node.data.canvasResourceIds ?? []) {
    const id = text(value)
    if (/^\d+$/.test(id) && id !== '0') return id
  }
  return ''
}

/**
 * 真实画布项目里节点媒体由工作区资源登记；保存到资产库需要走服务端资源转存，
 * 因此只有已登记图片/视频资源且带媒体的节点可以保存。
 */
export function listGroupAssetTransferTargets(
  nodes: StudioCanvasNode[],
  childIds: string[]
): { targets: StudioGroupAssetTarget[]; skipped: StudioGroupAssetSkip[] } {
  const byId = new Map(nodes.map((node) => [node.id, node]))
  const targets: StudioGroupAssetTarget[] = []
  const skipped: StudioGroupAssetSkip[] = []
  for (const id of new Set(childIds)) {
    const node = byId.get(id)
    if (!node) continue
    const title = text(node.data.title) || id
    if (node.data.flowBinding) {
      skipped.push({ nodeId: id, title, reason: '流程实体节点不支持保存到资产库' })
      continue
    }
    if (node.data.kind !== 'image' && node.data.kind !== 'video') {
      skipped.push({ nodeId: id, title, reason: '仅支持将图片或视频素材保存到资产库' })
      continue
    }
    if (!text(node.data.mediaUrl)) {
      skipped.push({ nodeId: id, title, reason: '节点还没有可保存的媒体' })
      continue
    }
    const resourceId = canvasResourceId(node)
    if (!resourceId) {
      skipped.push({ nodeId: id, title, reason: '节点尚未登记为画布素材，无法保存到资产库' })
      continue
    }
    targets.push({
      nodeId: id,
      title,
      resourceId,
      kind: node.data.kind,
      mediaKind: node.data.mediaKind
    })
  }
  return { targets, skipped }
}

export interface StudioGroupAssetSaveFailure {
  nodeId: string
  title: string
  reason: string
}

export interface StudioGroupAssetSaveResult {
  saved: number
  failed: StudioGroupAssetSaveFailure[]
  skipped: StudioGroupAssetSkip[]
  local: boolean
  aborted: boolean
}

/** 画布项目走服务端资源转存；无运行时（旧本地工作区）继续写工作区 savedAssets。 */
export async function saveStudioGroupNodesToAssets(input: {
  scopeKey?: string
  getScopeKey?: () => string
  nodes: StudioCanvasNode[]
  childIds: string[]
  runtime: { transferResource: (resourceId: string, assetName: string) => Promise<void> } | null
  saveLocal?: (ids: string[]) => number
}): Promise<StudioGroupAssetSaveResult> {
  const isCurrent = () => !input.scopeKey || !input.getScopeKey || input.getScopeKey() === input.scopeKey
  if (!input.runtime) {
    if (!isCurrent()) {
      return { saved: 0, failed: [], skipped: [], local: true, aborted: true }
    }
    const saved = input.saveLocal ? input.saveLocal([...new Set(input.childIds)]) : 0
    return { saved, failed: [], skipped: [], local: true, aborted: false }
  }

  const { targets, skipped } = listGroupAssetTransferTargets(input.nodes, input.childIds)
  const failed: StudioGroupAssetSaveFailure[] = []
  let saved = 0
  let aborted = false
  for (const target of targets) {
    if (!isCurrent()) {
      aborted = true
      break
    }
    try {
      await input.runtime.transferResource(target.resourceId, target.title)
      saved += 1
    } catch (error: unknown) {
      if (!isCurrent()) {
        aborted = true
        break
      }
      failed.push({
        nodeId: target.nodeId,
        title: target.title,
        reason: apiErrorMessage(error, '保存到资产库失败')
      })
    }
  }
  return { saved, failed, skipped, local: false, aborted }
}
