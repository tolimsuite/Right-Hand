import type {GridCellCoord, GridStoryboard, GridStoryboardCell} from '@/types'
import {createId} from '@/utils/studio/graph'

export function cellKey(cell: GridCellCoord): string {
    return `${cell.row}:${cell.col}`
}

export function parseCellKey(key: string): GridCellCoord | null {
    const match = key.match(/^(\d+):(\d+)$/)
    if (!match) return null
    return {row: Number(match[1]), col: Number(match[2])}
}

export function cellsEqual(a: GridCellCoord, b: GridCellCoord): boolean {
    return a.row === b.row && a.col === b.col
}

export function toggleCellSelection(
    selected: GridCellCoord[],
    cell: GridCellCoord,
    additive: boolean
): GridCellCoord[] {
    const exists = selected.some((item) => cellsEqual(item, cell))
    if (additive) {
        if (exists) return selected.filter((item) => !cellsEqual(item, cell))
        return [...selected, cell]
    }
    if (exists && selected.length === 1) return []
    return [cell]
}

export function cellsInRect(
    start: GridCellCoord,
    end: GridCellCoord,
    rows: number,
    columns: number
): GridCellCoord[] {
    const r0 = Math.max(0, Math.min(start.row, end.row, rows - 1))
    const r1 = Math.min(rows - 1, Math.max(start.row, end.row, 0))
    const c0 = Math.max(0, Math.min(start.col, end.col, columns - 1))
    const c1 = Math.min(columns - 1, Math.max(start.col, end.col, 0))
    const next: GridCellCoord[] = []
    for (let row = r0; row <= r1; row += 1) {
        for (let col = c0; col <= c1; col += 1) {
            next.push({row, col})
        }
    }
    return next
}

export function mergeCellSelection(
    base: GridCellCoord[],
    rectCells: GridCellCoord[],
    additive: boolean
): GridCellCoord[] {
    if (!additive) return rectCells
    const map = new Map(base.map((item) => [cellKey(item), item]))
    for (const cell of rectCells) map.set(cellKey(cell), cell)
    return [...map.values()]
}

export function pointerToGridCell(
    localX: number,
    localY: number,
    width: number,
    height: number,
    rows: number,
    columns: number
): GridCellCoord | null {
    if (width < 1 || height < 1 || rows < 1 || columns < 1) return null
    const col = Math.min(columns - 1, Math.max(0, Math.floor((localX / width) * columns)))
    const row = Math.min(rows - 1, Math.max(0, Math.floor((localY / height) * rows)))
    return {row, col}
}

export function createEmptyGridStoryboard(options: {
    rows: number
    columns: number
    aspectRatio?: string
    sourceNodeId?: string
    filled?: Array<{
        row: number
        col: number
        mediaUrl: string
        resourceId?: string
        mediaKind?: GridStoryboardCell['mediaKind']
        mediaAspectRatio?: number
        canvasWidth?: number
        canvasHeight?: number
        title?: string
    }>
}): GridStoryboard {
    const rows = Math.max(1, options.rows)
    const columns = Math.max(1, options.columns)
    const filledMap = new Map(
        (options.filled ?? []).map((item) => [cellKey(item), item])
    )
    const cells: GridStoryboardCell[] = []
    for (let row = 0; row < rows; row += 1) {
        for (let col = 0; col < columns; col += 1) {
            const hit = filledMap.get(cellKey({row, col}))
            cells.push({
                id: createId('grid-cell'),
                row,
                col,
                mediaUrl: hit?.mediaUrl,
                resourceId: hit?.resourceId,
                mediaKind: hit?.mediaKind,
                mediaAspectRatio: hit?.mediaAspectRatio,
                canvasWidth: hit?.canvasWidth,
                canvasHeight: hit?.canvasHeight,
                title: hit?.title ?? `${row + 1}-${col + 1}`,
                status: hit?.mediaUrl ? 'success' : 'empty'
            })
        }
    }
    return {
        rows,
        columns,
        aspectRatio: options.aspectRatio ?? 'original',
        showSerial: false,
        cells,
        sourceNodeId: options.sourceNodeId
    }
}

export function countFilledGridCells(storyboard: GridStoryboard): number {
    return storyboard.cells.filter((cell) => Boolean(cell.mediaUrl)).length
}

export function resizeGridStoryboard(
    current: GridStoryboard,
    rows: number,
    columns: number
): GridStoryboard {
    const prev = new Map(current.cells.map((cell) => [cellKey(cell), cell]))
    const cells: GridStoryboardCell[] = []
    for (let row = 0; row < rows; row += 1) {
        for (let col = 0; col < columns; col += 1) {
            const hit = prev.get(cellKey({row, col}))
            cells.push({
                id: hit?.id ?? createId('grid-cell'),
                row,
                col,
                mediaUrl: hit?.mediaUrl,
                resourceId: hit?.resourceId,
                mediaKind: hit?.mediaKind,
                mediaAspectRatio: hit?.mediaAspectRatio,
                canvasWidth: hit?.canvasWidth,
                canvasHeight: hit?.canvasHeight,
                title: hit?.title ?? `${row + 1}-${col + 1}`,
                status: hit?.mediaUrl ? (hit.status ?? 'success') : 'empty'
            })
        }
    }
    return {...current, rows, columns, cells}
}

export {GRID_MAX_EDGE, GRID_MAX_PARTS} from '@/utils/studio/image-grid'

export const GRID_PRESETS = [
    {key: '2x2', rows: 2, columns: 2, label: '2x2'},
    {key: '3x3', rows: 3, columns: 3, label: '3x3'},
    {key: '4x4', rows: 4, columns: 4, label: '4x4'},
    {key: '5x5', rows: 5, columns: 5, label: '5x5'}
] as const
