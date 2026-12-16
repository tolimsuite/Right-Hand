import {translate as translateGlobal} from '@/locales'

export interface CanvasImageEditOutputSettings {
    prompt: string
    expectedImageCount: number
    size?: string
}

export function buildCanvasImageEditOutputSettings(input: {
    operation: 'REDRAW' | 'ERASE' | 'EXPAND'
    prompt?: string
    quality?: string
    count?: number
    target?: {targetWidth: number; targetHeight: number} | null
    finenessLabel?: string
    protectedCanvas?: boolean
}): CanvasImageEditOutputSettings {
    const expectedImageCount = Number.isInteger(input.count) && Number(input.count) > 0 ? Number(input.count) : 1
    const quality = String(input.quality || '').trim()

    if (input.operation === 'EXPAND') {
        const target = input.target
            ? `${input.target.targetWidth}x${input.target.targetHeight}`
            : translateGlobal('components.utils.studio.canvas.image.edit.settings.9299737d')
        return {
            prompt: translateGlobal('components.utils.studio.canvas.image.edit.settings.6b1fb18e', {
                p0: (quality || target) ?? '',
                p1:
                    (input.finenessLabel ||
                        translateGlobal('components.utils.studio.canvas.image.edit.settings.c8eeaaf9')) ??
                    ''
            }),
            expectedImageCount
        }
    }

    return {
        prompt: input.operation === 'REDRAW' ? String(input.prompt || '').trim() : '',
        expectedImageCount,
        ...(input.protectedCanvas !== true && quality ? {size: quality} : {})
    }
}
