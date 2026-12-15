'use client'

import {translate as translateGlobal} from '@/locales'
import {fetchMediaBlob} from '@/utils/media-fetch'
import type {GridCellCoord} from '@/types'

export interface ImageGridOptions {
    rows: number
    columns: number
    fileBaseName: string
}

export const GRID_MAX_EDGE = 5
export const GRID_MAX_PARTS = 25

const MAX_SOURCE_DIMENSION = 16_384
const MAX_SOURCE_PIXELS = 64_000_000

interface GridImageSource {
    drawable: CanvasImageSource
    width: number
    height: number
    dispose: () => void
}

export interface GridCellFile {
    row: number
    col: number
    width: number
    height: number
    file: File
}

export async function splitImageGrid(
    sourceUrl: string,
    options: ImageGridOptions
): Promise<File[]> {
    const parts = await cropImageGridCells(sourceUrl, {
        rows: options.rows,
        columns: options.columns,
        fileBaseName: options.fileBaseName
    })
    return parts.map((item) => item.file)
}

export async function cropImageGridCells(
    sourceUrl: string,
    options: ImageGridOptions & { selected?: GridCellCoord[] }
): Promise<GridCellFile[]> {
    const rows = Math.max(1, Math.floor(options.rows))
    const columns = Math.max(1, Math.floor(options.columns))
    if (rows * columns > GRID_MAX_PARTS) {
        throw new Error(translateGlobal('components.utils.studio.image-grid.e157bfd2', {p0: GRID_MAX_PARTS}))
    }
    const selected = options.selected?.length
        ? options.selected
        : Array.from({length: rows * columns}, (_, index) => ({
            row: Math.floor(index / columns),
            col: index % columns
        }))
    if (selected.length > GRID_MAX_PARTS) {
        throw new Error(translateGlobal('components.utils.studio.image-grid.e157bfd2', {p0: GRID_MAX_PARTS}))
    }

    const blob = await fetchMediaBlob(sourceUrl)
    if (!blob) throw new Error(translateGlobal('components.utils.studio.image-grid.94cf9d28'))

    const source = await decodeGridImage(blob)
    try {
        validateGridImageSize(source.width, source.height)
        const files: GridCellFile[] = []
        for (const cell of selected) {
            const row = Math.max(0, Math.min(rows - 1, Math.floor(cell.row)))
            const col = Math.max(0, Math.min(columns - 1, Math.floor(cell.col)))
            const sourceTop = Math.round((row * source.height) / rows)
            const sourceBottom = Math.round(((row + 1) * source.height) / rows)
            const sourceLeft = Math.round((col * source.width) / columns)
            const sourceRight = Math.round(((col + 1) * source.width) / columns)
            const width = Math.max(1, sourceRight - sourceLeft)
            const height = Math.max(1, sourceBottom - sourceTop)
            const canvas = document.createElement('canvas')
            canvas.width = width
            canvas.height = height
            const context = canvas.getContext('2d', {alpha: false})
            if (!context) throw new Error(translateGlobal('components.utils.studio.image-grid.cb2e66cc'))
            context.drawImage(source.drawable, sourceLeft, sourceTop, width, height, 0, 0, width, height)
            const part = await canvasToBlob(canvas)
            files.push({
                row,
                col,
                width,
                height,
                file: new File(
                    [part],
                    `${safeFileBase(options.fileBaseName)}-${row + 1}-${col + 1}.png`,
                    {type: 'image/png'}
                )
            })
        }
        return files
    } finally {
        source.dispose()
    }
}

export async function stitchGridCellUrls(
    cells: Array<{ row: number; col: number; mediaUrl: string }>,
    rows: number,
    columns: number,
    fileBaseName: string,
    targetMaxEdge = 2048
): Promise<File> {
    if (!cells.length) throw new Error(translateGlobal('components.utils.studio.image-grid.a4b30aa3'))
    const decoded = await Promise.all(cells.map(async (cell) => {
        const blob = await fetchMediaBlob(cell.mediaUrl)
        if (!blob) throw new Error(translateGlobal('components.utils.studio.image-grid.e2b267b5'))
        const source = await decodeGridImage(blob)
        return {...cell, source}
    }))
    try {
        const cellW = Math.max(...decoded.map((item) => item.source.width))
        const cellH = Math.max(...decoded.map((item) => item.source.height))
        let outW = cellW * columns
        let outH = cellH * rows
        const scale = Math.min(1, targetMaxEdge / Math.max(outW, outH))
        outW = Math.max(1, Math.round(outW * scale))
        outH = Math.max(1, Math.round(outH * scale))
        const slotW = Math.max(1, Math.round(outW / columns))
        const slotH = Math.max(1, Math.round(outH / rows))
        const canvas = document.createElement('canvas')
        canvas.width = outW
        canvas.height = outH
        const ctx = canvas.getContext('2d')
        if (!ctx) throw new Error(translateGlobal('components.utils.studio.image-grid.444ccc31'))
        ctx.fillStyle = '#111318'
        ctx.fillRect(0, 0, outW, outH)
        for (const item of decoded) {
            ctx.drawImage(
                item.source.drawable,
                item.col * slotW,
                item.row * slotH,
                slotW,
                slotH
            )
        }
        const blob = await canvasToBlob(canvas)
        return new File([blob], `${safeFileBase(fileBaseName)}-stitch.png`, {type: 'image/png'})
    } finally {
        for (const item of decoded) item.source.dispose()
    }
}

async function decodeGridImage(blob: Blob): Promise<GridImageSource> {
    if (typeof window !== 'undefined' && typeof window.createImageBitmap === 'function') {
        try {
            const bitmap = await window.createImageBitmap(blob)
            return {
                drawable: bitmap,
                width: bitmap.width,
                height: bitmap.height,
                dispose: () => bitmap.close()
            }
        } catch {
        }
    }
    if (typeof document === 'undefined' || typeof URL === 'undefined') {
        throw new Error(translateGlobal('components.utils.studio.image-grid.7d67c5b7'))
    }
    const objectUrl = URL.createObjectURL(blob)
    const image = document.createElement('img')
    try {
        await new Promise<void>((resolve, reject) => {
            image.onload = () => resolve()
            image.onerror = () => reject(new Error(translateGlobal('components.utils.studio.image-grid.e29f4940')))
            image.src = objectUrl
        })
        return {
            drawable: image,
            width: image.naturalWidth,
            height: image.naturalHeight,
            dispose: () => URL.revokeObjectURL(objectUrl)
        }
    } catch {
        URL.revokeObjectURL(objectUrl)
        throw new Error(translateGlobal('components.utils.studio.image-grid.9b1731db'))
    }
}

function validateGridImageSize(width: number, height: number): void {
    if (!Number.isFinite(width) || !Number.isFinite(height) || width < 1 || height < 1) {
        throw new Error(translateGlobal('components.utils.studio.image-grid.6d3a029b'))
    }
    if (width > MAX_SOURCE_DIMENSION || height > MAX_SOURCE_DIMENSION || width * height > MAX_SOURCE_PIXELS) {
        throw new Error(translateGlobal('components.utils.studio.image-grid.e5b6caa1', {
            p0: MAX_SOURCE_DIMENSION,
            p1: MAX_SOURCE_PIXELS / 1_000_000
        }))
    }
}

function canvasToBlob(canvas: HTMLCanvasElement): Promise<Blob> {
    return new Promise((resolve, reject) => {
        canvas.toBlob((blob) => {
            if (blob?.size) resolve(blob)
            else reject(new Error(translateGlobal('components.utils.studio.image-grid.c4a0f1e9')))
        }, 'image/png')
    })
}

function safeFileBase(value: string): string {
    return (value.trim() || translateGlobal('components.utils.studio.image-grid.aab63da3')).replace(/[<>:"/\\|?*\u0000-\u001f]/g, '_')
}
