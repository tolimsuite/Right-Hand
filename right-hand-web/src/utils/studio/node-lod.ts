import type {CanvasNode, NodeData, NodeKind} from '@/types'
import {parseGenerationAspectRatio} from '@/utils/studio/image-node'
import {isScriptContentNode, resolveScriptNodeText} from '@/utils/studio/script-node'

export type NodeLod = 'ghost' | 'compact' | 'full'

const AUDIO_NODE_DIMENSIONS = {width: 300, height: 112} as const
const EMPTY_VISUAL_NODE_DIMENSIONS = {width: 480, height: 270} as const
const EMPTY_DOCUMENT_NODE_DIMENSIONS = {width: 320, height: 228} as const

export function nodeLod(zoom: number): NodeLod {
    if (zoom < 0.4) return 'ghost'
    if (zoom < 0.75) return 'compact'
    return 'full'
}

export function shouldUseCanvasLod(nodeCount: number, zoom: number): boolean {
    if (nodeCount >= 1200) return zoom < 0.62
    if (nodeCount >= 600) return zoom < 0.48
    return nodeCount >= 240 && zoom < 0.32
}

export const NODE_DEFAULT_DIMENSIONS: Record<
    NodeKind,
    {
        width: number
        height: number
    }
> = {
    image: EMPTY_VISUAL_NODE_DIMENSIONS,
    video: EMPTY_VISUAL_NODE_DIMENSIONS,
    frame_breakdown: {width: 304, height: 382},
    smart_edit: {width: 304, height: 382},
    text: EMPTY_DOCUMENT_NODE_DIMENSIONS,
    storyboard_script: EMPTY_DOCUMENT_NODE_DIMENSIONS,
    director: {width: 272, height: 168},
    style_library: {width: 280, height: 196},
    official_asset: {width: 280, height: 196},
    voice: AUDIO_NODE_DIMENSIONS,
    note: {width: 232, height: 152}
}

const MEDIA_LAYOUT_AREA = 129_600
const MEDIA_MIN_WIDTH = 280
const MEDIA_MAX_WIDTH = 640
const MEDIA_MIN_HEIGHT = 200
const MEDIA_MAX_HEIGHT = 640
const MEDIA_RATIO_CACHE_LIMIT = 400
export const GRID_STORYBOARD_MIN_HEIGHT = 220
export const GRID_STORYBOARD_MAX_HEIGHT = 1_600
const mediaAspectRatioCache = new Map<string, number>()

export function rememberMediaAspectRatio(mediaUrl: string, width: number, height: number): number | null {
    const key = mediaUrl.trim()
    if (!key || !Number.isFinite(width) || !Number.isFinite(height) || width <= 0 || height <= 0) return null
    const ratio = width / height
    if (!Number.isFinite(ratio) || ratio <= 0) return null
    if (!mediaAspectRatioCache.has(key) && mediaAspectRatioCache.size >= MEDIA_RATIO_CACHE_LIMIT) {
        const oldest = mediaAspectRatioCache.keys().next().value
        if (typeof oldest === 'string') mediaAspectRatioCache.delete(oldest)
    }
    mediaAspectRatioCache.set(key, ratio)
    return ratio
}

export function isEmptyAspectNode(data: NodeData): boolean {
    if (data.flowBinding || data.mediaUrl || data.canvasTransient) return false
    if (data.kind === 'image') {
        return (!data.imagePurpose || data.imagePurpose === 'generic') && !data.gridStoryboardOrigin
    }
    return (
        data.kind === 'text' &&
        !data.documentContent?.trim() &&
        (data.status !== 'success' || !resolveScriptNodeText(data))
    )
}

export function nodeDimensions(
    node: Pick<CanvasNode, 'data'>,
    intrinsicMediaAspectRatio?: number | null
): {
    width: number
    height: number
} {
    const base = NODE_DEFAULT_DIMENSIONS[node.data.kind]
    if (node.data.kind === 'frame_breakdown' || node.data.kind === 'smart_edit') return base
    const originWidth = node.data.gridStoryboardOrigin?.canvasWidth
    const originHeight = node.data.gridStoryboardOrigin?.canvasHeight
    if (
        (node.data.kind === 'image' || node.data.kind === 'video') &&
        typeof originWidth === 'number' &&
        typeof originHeight === 'number' &&
        Number.isFinite(originWidth) &&
        Number.isFinite(originHeight) &&
        originWidth > 0 &&
        originHeight > 0
    ) {
        return {width: Math.round(originWidth), height: Math.round(originHeight)}
    }
    if (node.data.imagePurpose === 'grid_storyboard' && node.data.gridStoryboard) {
        const gridSize = gridStoryboardDimensions(node.data.gridStoryboard.rows, node.data.gridStoryboard.columns)
        const width =
            typeof node.data.displayWidth === 'number' && Number.isFinite(node.data.displayWidth)
                ? Math.max(280, Math.min(960, Math.round(node.data.displayWidth)))
                : gridSize.width
        const height =
            typeof node.data.displayHeight === 'number' && Number.isFinite(node.data.displayHeight)
                ? Math.max(
                      GRID_STORYBOARD_MIN_HEIGHT,
                      Math.min(GRID_STORYBOARD_MAX_HEIGHT, Math.round(node.data.displayHeight))
                  )
                : gridSize.height
        return {width, height}
    }
    if (
        node.data.kind === 'voice' &&
        !node.data.flowBinding &&
        (node.data.mediaUrl || node.data.audioEdit || node.data.mediaDerivation)
    ) {
        return node.data.mediaUrl ? base : {...base, height: node.data.audioEdit ? 240 : 136}
    }
    if (node.data.kind === 'text' || isScriptContentNode(node.data)) {
        if (
            node.data.kind === 'text' &&
            (node.data.textEditingEnabled || isEmptyAspectNode(node.data)) &&
            typeof node.data.displayWidth === 'number' &&
            typeof node.data.displayHeight === 'number' &&
            Number.isFinite(node.data.displayWidth) &&
            Number.isFinite(node.data.displayHeight)
        ) {
            return {
                width: Math.max(240, Math.min(960, Math.round(node.data.displayWidth))),
                height: Math.max(220, Math.min(900, Math.round(node.data.displayHeight)))
            }
        }
        if (node.data.kind === 'text' && node.data.textEditingEnabled) return {width: 300, height: 380}
        const hasScript = Boolean(resolveScriptNodeText(node.data))
        if (hasScript) return {width: 300, height: 380}
        return EMPTY_DOCUMENT_NODE_DIMENSIONS
    }
    if (!node.data.mediaUrl) {
        if (isEmptyAspectNode(node.data)) {
            const ratio = parseGenerationAspectRatio(node.data.generationOptions?.aspectRatio)
            if (ratio) return mediaNodeDimensions(ratio)
        }
        if (node.data.kind === 'image' || node.data.kind === 'video') return EMPTY_VISUAL_NODE_DIMENSIONS
        return base
    }
    const cachedRatio = mediaAspectRatioCache.get(node.data.mediaUrl.trim())
    const persistedRatio =
        typeof node.data.mediaAspectRatio === 'number' && node.data.mediaAspectRatio > 0
            ? node.data.mediaAspectRatio
            : null
    const optionRatio = parseGenerationAspectRatio(node.data.generationOptions?.aspectRatio)
    const mediaRatio = intrinsicMediaAspectRatio ?? cachedRatio ?? persistedRatio ?? optionRatio
    if (
        (node.data.kind === 'image' ||
            node.data.kind === 'video' ||
            node.data.mediaKind === 'image' ||
            node.data.mediaKind === 'video') &&
        mediaRatio
    ) {
        return mediaNodeDimensions(mediaRatio)
    }
    if (node.data.kind === 'image') {
        return mediaNodeDimensions(1)
    }
    const mediaHeight = node.data.mediaKind === 'video' ? 232 : node.data.mediaKind === 'audio' ? 320 : 224
    return {width: base.width, height: Math.max(base.height, mediaHeight)}
}

export function mediaNodeDimensions(mediaAspectRatio: number): {width: number; height: number} {
    const minimumSafeRatio = MEDIA_MIN_WIDTH / MEDIA_MAX_HEIGHT
    const maximumSafeRatio = MEDIA_MAX_WIDTH / MEDIA_MIN_HEIGHT
    const ratio = Math.min(maximumSafeRatio, Math.max(minimumSafeRatio, mediaAspectRatio))
    let width = Math.sqrt(MEDIA_LAYOUT_AREA * ratio)
    let height = width / ratio
    const enlarge = Math.max(1, MEDIA_MIN_WIDTH / width, MEDIA_MIN_HEIGHT / height)
    width *= enlarge
    height *= enlarge
    const shrink = Math.min(1, MEDIA_MAX_WIDTH / width, MEDIA_MAX_HEIGHT / height)
    return {
        width: Math.round(width * shrink),
        height: Math.round(height * shrink)
    }
}

function gridStoryboardDimensions(rows: number, columns: number): {width: number; height: number} {
    const safeRows = Math.max(1, rows)
    const safeCols = Math.max(1, columns)
    const cell = 96
    const gap = 4
    const pad = 16
    const width = Math.min(MEDIA_MAX_WIDTH, Math.max(280, safeCols * cell + (safeCols - 1) * gap + pad * 2))
    const height = Math.min(MEDIA_MAX_HEIGHT + 40, Math.max(220, safeRows * cell + (safeRows - 1) * gap + pad * 2 + 28))
    return {width: Math.round(width), height: Math.round(height)}
}
