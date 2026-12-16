import {translate as translateGlobal} from '@/locales'
import type {CanvasNode, GridCellCoord, GridStoryboard, GridStoryboardCell, NodeKind} from '@/types'
import {uploadImageToOssWithToast} from '@/utils/oss-upload'
import {cropImageGridCells, stitchGridCellUrls} from '@/utils/studio/image-grid'
import {cellKey, countFilledGridCells, createEmptyGridStoryboard} from '@/utils/studio/image-grid-session'
import {placeNodeWithoutOverlap, toNodeRect} from '@/utils/studio/node-placement'
import {nodeDimensions} from '@/utils/studio/node-lod'
import {parseGenerationAspectRatio} from '@/utils/studio/image-node'

export interface GridCellUpload {
    row: number
    col: number
    mediaUrl: string
    resourceId?: string
    mediaAspectRatio: number
    title: string
}

const VIDEO_MEDIA_URL_PATTERN = /\.(?:mp4|webm|mov|m4v|avi|mkv)(?:$|[?#])/i

export function resolveGridStoryboardCellMediaKind(
    cell: Pick<GridStoryboardCell, 'mediaKind' | 'mediaUrl'>
): 'image' | 'video' {
    if (cell.mediaKind === 'video') return 'video'
    return VIDEO_MEDIA_URL_PATTERN.test(cell.mediaUrl?.trim() ?? '') ? 'video' : 'image'
}

export function resolveGridStoryboardNodePosition(source: CanvasNode): {x: number; y: number} {
    const size = nodeDimensions(source)
    const desired = {
        x: source.position.x + size.width + 48,
        y: source.position.y
    }
    const occupied = [toNodeRect(source)]
    return placeNodeWithoutOverlap(desired, {width: 320, height: 280}, occupied)
}

export async function uploadSelectedGridCells(
    sourceUrl: string,
    rows: number,
    columns: number,
    selected: GridCellCoord[],
    fileBaseName: string
): Promise<GridCellUpload[]> {
    const parts = await cropImageGridCells(sourceUrl, {
        rows,
        columns,
        selected,
        fileBaseName
    })
    const uploads: GridCellUpload[] = []
    for (const part of parts) {
        const mediaUrl = await uploadImageToOssWithToast(part.file, () => undefined)
        if (!mediaUrl) continue
        uploads.push({
            row: part.row,
            col: part.col,
            mediaUrl,
            mediaAspectRatio: part.width / part.height,
            title: `${part.row + 1}-${part.col + 1}`
        })
    }
    if (!uploads.length) throw new Error(translateGlobal('components.utils.studio.image-grid-storyboard.27588f15'))
    return uploads
}

export function buildGridStoryboardPayload(input: {
    rows: number
    columns: number
    sourceNode: CanvasNode
    filled: GridCellUpload[]
}): {
    title: string
    subtitle: string
    gridStoryboard: GridStoryboard
} {
    const sourceSize = nodeDimensions(input.sourceNode)
    const gridStoryboard = createEmptyGridStoryboard({
        rows: input.rows,
        columns: input.columns,
        aspectRatio: input.sourceNode.data.generationOptions?.aspectRatio ?? 'original',
        sourceNodeId: input.sourceNode.id,
        filled: input.filled.map((item) => ({
            row: item.row,
            col: item.col,
            mediaUrl: item.mediaUrl,
            resourceId: item.resourceId,
            mediaKind: 'image',
            mediaAspectRatio: item.mediaAspectRatio,
            canvasWidth: Math.max(96, Math.round(sourceSize.width / Math.max(1, input.columns))),
            canvasHeight: Math.max(72, Math.round(sourceSize.height / Math.max(1, input.rows))),
            title: item.title
        }))
    })
    const filledCount = input.filled.length
    return {
        title: translateGlobal('components.utils.studio.image-grid-storyboard.168e231f', {p0: filledCount}),
        subtitle: translateGlobal('components.utils.studio.image-grid-storyboard.23349190', {
            p0: input.rows,
            p1: input.columns,
            p2: input.sourceNode.data.title
        }),
        gridStoryboard
    }
}

export function patchGridStoryboardCell(
    storyboard: GridStoryboard,
    row: number,
    col: number,
    patch: Partial<GridStoryboardCell>
): GridStoryboard {
    return {
        ...storyboard,
        cells: storyboard.cells.map((cell) => (cell.row === row && cell.col === col ? {...cell, ...patch} : cell))
    }
}

export function clearGridStoryboardMedia(storyboard: GridStoryboard): GridStoryboard {
    return {
        ...storyboard,
        cells: storyboard.cells.map((cell) => ({
            ...cell,
            mediaUrl: undefined,
            resourceId: undefined,
            mediaKind: undefined,
            mediaAspectRatio: undefined,
            canvasWidth: undefined,
            canvasHeight: undefined,
            status: 'empty' as const
        }))
    }
}

export function filledGridStoryboardCells(storyboard: GridStoryboard) {
    return storyboard.cells.filter((cell) => Boolean(cell.mediaUrl))
}

export function resolveGridStoryboardReferenceSource(gridNode: CanvasNode, allNodes: CanvasNode[]): CanvasNode {
    const sourceNodeId = gridNode.data.gridStoryboard?.sourceNodeId
    return allNodes.find((node) => node.id === sourceNodeId) ?? gridNode
}

export async function stitchGridStoryboardToFile(storyboard: GridStoryboard, fileBaseName: string): Promise<File> {
    const filled = filledGridStoryboardCells(storyboard).filter(
        (cell) => resolveGridStoryboardCellMediaKind(cell) === 'image'
    )
    if (!filled.length) throw new Error(translateGlobal('components.utils.studio.image-grid.a4b30aa3'))
    return stitchGridCellUrls(
        filled.map((cell) => ({row: cell.row, col: cell.col, mediaUrl: cell.mediaUrl!})),
        storyboard.rows,
        storyboard.columns,
        fileBaseName,
        2048
    )
}

export function spawnGridStoryboardChildNodes(
    node: CanvasNode,
    allNodes: CanvasNode[]
): Array<{
    kind: Extract<NodeKind, 'image' | 'video'>
    position: {x: number; y: number}
    data: Partial<CanvasNode['data']>
}> {
    const storyboard = node.data.gridStoryboard
    if (!storyboard) return []
    const filled = filledGridStoryboardCells(storyboard)
    const gap = 28
    const occupied = allNodes.map((item) => toNodeRect(item))
    const baseY = node.position.y + nodeDimensions(node).height + gap
    return filled.map((cell) => {
        const kind = resolveGridStoryboardCellMediaKind(cell)
        const mediaAspectRatio = resolveGridStoryboardCellAspectRatio(node, cell, allNodes)
        const size = resolveGridStoryboardCellCanvasSize(node, cell, allNodes)
        const title = translateGlobal('components.utils.studio.image-grid-storyboard.feb33cb1', {
            p0: cell.row + 1,
            p1: cell.col + 1
        })
        const desired = {
            x: node.position.x + cell.col * (size.width + gap),
            y: baseY + cell.row * (size.height + gap)
        }
        const position = placeNodeWithoutOverlap(desired, size, occupied)
        occupied.push({x: position.x, y: position.y, width: size.width, height: size.height})
        return {
            kind,
            position,
            data: {
                title,
                subtitle: translateGlobal('components.utils.studio.image-grid-storyboard.6837b449', {
                    p0: node.data.title
                }),
                zoneId: node.data.zoneId,
                status: 'success' as const,
                mediaKind: kind,
                mediaUrl: cell.mediaUrl,
                ...(cell.resourceId
                    ? {
                          canvasResourceIds: [cell.resourceId],
                          canvasPrimaryResourceId: cell.resourceId
                      }
                    : {}),
                mediaAspectRatio,
                ...(kind === 'image' ? {imagePurpose: 'storyboard' as const} : {}),
                prompt: node.data.prompt,
                storyboardId: node.data.storyboardId,
                resultSummary: translateGlobal('components.utils.studio.image-grid-storyboard.97c0a5b7', {
                    p0: storyboard.rows,
                    p1: storyboard.columns,
                    p2: cell.row + 1,
                    p3: cell.col + 1
                })
            }
        }
    })
}

export function resolveGridStoryboardCellAspectRatio(
    gridNode: CanvasNode,
    cell: GridStoryboardCell,
    allNodes: CanvasNode[] = []
): number {
    if (
        typeof cell.mediaAspectRatio === 'number' &&
        Number.isFinite(cell.mediaAspectRatio) &&
        cell.mediaAspectRatio > 0
    ) {
        return cell.mediaAspectRatio
    }
    const storyboard = gridNode.data.gridStoryboard
    const sourceNode = allNodes.find((node) => node.id === storyboard?.sourceNodeId)
    const sourceRatio =
        sourceNode?.data.mediaAspectRatio ??
        gridNode.data.mediaAspectRatio ??
        parseGenerationAspectRatio(sourceNode?.data.generationOptions?.aspectRatio) ??
        parseGenerationAspectRatio(gridNode.data.generationOptions?.aspectRatio) ??
        1
    return storyboard ? (sourceRatio * Math.max(1, storyboard.rows)) / Math.max(1, storyboard.columns) : sourceRatio
}

export function resolveGridStoryboardCellCanvasSize(
    gridNode: CanvasNode,
    cell: GridStoryboardCell,
    allNodes: CanvasNode[] = []
): {width: number; height: number} {
    if (
        typeof cell.canvasWidth === 'number' &&
        typeof cell.canvasHeight === 'number' &&
        Number.isFinite(cell.canvasWidth) &&
        Number.isFinite(cell.canvasHeight) &&
        cell.canvasWidth > 0 &&
        cell.canvasHeight > 0
    ) {
        return {width: Math.round(cell.canvasWidth), height: Math.round(cell.canvasHeight)}
    }
    const storyboard = gridNode.data.gridStoryboard
    if (!storyboard) return nodeDimensions(gridNode)
    const sourceNode = allNodes.find((node) => node.id === storyboard.sourceNodeId)
    if (sourceNode) {
        const sourceSize = nodeDimensions(sourceNode)
        return {
            width: Math.max(96, Math.round(sourceSize.width / Math.max(1, storyboard.columns))),
            height: Math.max(72, Math.round(sourceSize.height / Math.max(1, storyboard.rows)))
        }
    }
    const gridSize = nodeDimensions(gridNode)
    const gap = 4
    const padding = 10
    return {
        width: Math.max(
            96,
            Math.round((gridSize.width - padding * 2 - gap * (storyboard.columns - 1)) / storyboard.columns)
        ),
        height: Math.max(
            72,
            Math.round((gridSize.height - padding * 2 - gap * (storyboard.rows - 1)) / storyboard.rows)
        )
    }
}

export function gridStoryboardFilledCount(storyboard: GridStoryboard | undefined): number {
    if (!storyboard) return 0
    return countFilledGridCells(storyboard)
}

export function sortGridCells(cells: GridCellCoord[]): GridCellCoord[] {
    return [...cells].sort((a, b) => a.row - b.row || a.col - b.col)
}

export function uniqueGridCells(cells: GridCellCoord[]): GridCellCoord[] {
    const map = new Map(cells.map((cell) => [cellKey(cell), cell]))
    return [...map.values()]
}
