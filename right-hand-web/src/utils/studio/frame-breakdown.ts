import {translate as translateGlobal} from '@/locales'
import type {CanvasNode, FrameBreakdownDimension} from '@/types'

export const FRAME_BREAKDOWN_DIMENSIONS: ReadonlyArray<{
    id: FrameBreakdownDimension
    label: string
    description: string
}> = [
    {
        id: 'storyboard',
        get label() {
            return translateGlobal('components.utils.studio.frame-breakdown.47cee22c')
        },
        get description() {
            return translateGlobal('components.utils.studio.frame-breakdown.c7a32dab')
        }
    },
    {
        id: 'motion',
        get label() {
            return translateGlobal('components.utils.studio.frame-breakdown.3dbf6eaa')
        },
        get description() {
            return translateGlobal('components.utils.studio.frame-breakdown.ce4698e9')
        }
    },
    {
        id: 'music',
        get label() {
            return translateGlobal('components.utils.studio.frame-breakdown.7b9e8ccc')
        },
        get description() {
            return translateGlobal('components.utils.studio.frame-breakdown.d9d30231')
        }
    }
]

export const DEFAULT_FRAME_BREAKDOWN_DIMENSIONS = FRAME_BREAKDOWN_DIMENSIONS.map((item) => item.id)

const VALID_DIMENSIONS = new Set<FrameBreakdownDimension>(DEFAULT_FRAME_BREAKDOWN_DIMENSIONS)

export function normalizeFrameBreakdownDimensions(value: unknown): FrameBreakdownDimension[] {
    if (!Array.isArray(value)) return [...DEFAULT_FRAME_BREAKDOWN_DIMENSIONS]
    const normalized = [
        ...new Set(
            value.filter((item): item is FrameBreakdownDimension =>
                VALID_DIMENSIONS.has(item as FrameBreakdownDimension)
            )
        )
    ]
    return normalized.length ? normalized : [...DEFAULT_FRAME_BREAKDOWN_DIMENSIONS]
}

export function toggleFrameBreakdownDimension(
    current: unknown,
    dimension: FrameBreakdownDimension
): FrameBreakdownDimension[] {
    const normalized = normalizeFrameBreakdownDimensions(current)
    if (!normalized.includes(dimension)) return [...normalized, dimension]
    if (normalized.length === 1) return normalized
    return normalized.filter((item) => item !== dimension)
}

export function isFrameBreakdownVideoCandidate(
    targetNodeId: string,
    candidate: Pick<CanvasNode, 'id' | 'data'>
): boolean {
    if (candidate.id === targetNodeId || candidate.data.kind === 'frame_breakdown') return false
    const isVideo = candidate.data.kind === 'video' || candidate.data.mediaKind === 'video'
    return isVideo && Boolean(candidate.data.mediaUrl?.trim())
}
