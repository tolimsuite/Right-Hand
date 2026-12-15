import {translate as translateGlobal} from '@/locales'
import type {CanvasNode, NodeData} from '@/types'

export const DEPTH_CAPTURE_ENABLED = process.env.NEXT_PUBLIC_STUDIO_DEPTH_CAPTURE_ENABLED === 'true'
export const DEPTH_DEMO = {
    before: process.env.NEXT_PUBLIC_STUDIO_DEPTH_DEMO_BEFORE_URL || '',
    after: process.env.NEXT_PUBLIC_STUDIO_DEPTH_DEMO_AFTER_URL || ''
}

const acknowledged = new Set<string>()
const preferenceKey = (userId: string | number | undefined) =>
    `right_hand:canvas:depth_capture:intro:v1:${userId ?? 'anonymous'}`

export function hasSeenDepthIntro(userId: string | number | undefined): boolean {
    const key = preferenceKey(userId)
    if (acknowledged.has(key)) return true
    try {
        return typeof window !== 'undefined' && window.localStorage.getItem(key) === '1'
    } catch {
        return false
    }
}

export function acknowledgeDepthIntro(userId: string | number | undefined): void {
    const key = preferenceKey(userId)
    acknowledged.add(key)
    try {
        window.localStorage.setItem(key, '1')
    } catch {
    }
}

export function createDepthNodeData(source: CanvasNode): Partial<NodeData> {
    const recordId = Number(source.data.recordId ?? source.data.genRecordId)
    return {
        title: translateGlobal('components.utils.studio.video.depth.c3317601', {p0: (source.data.title) ?? ''}),
        subtitle: translateGlobal('components.utils.studio.video.depth.9ff1ba15', {p0: (source.data.title) ?? ''}),
        zoneId: source.data.zoneId,
        storyboardId: source.data.storyboardId,
        status: 'empty',
        mediaKind: 'video',
        videoPurpose: 'depth_capture',
        composerHidden: false,
        videoToolOptions: {
            sourceNodeId: source.id,
            sourceVideoUrl: source.data.mediaUrl,
            ...(Number.isFinite(recordId) && recordId > 0 ? {sourceRecordId: recordId} : {}),
            depthResolution: '480'
        },
        resultSummary: translateGlobal('components.utils.studio.video.depth.fde3e48a')
    }
}

export function resolveDepthSource(target: CanvasNode, nodes: CanvasNode[]): CanvasNode | undefined {
    const options = target.data.videoToolOptions
    const source = nodes.find((item) => item.id === options?.sourceNodeId && item.data.kind === 'video')
    if (!source) return undefined
    return {
        ...source,
        data: {
            ...source.data,
            storyboardId: target.data.storyboardId,
            mediaUrl: options?.sourceVideoUrl || source.data.mediaUrl,
            recordId: options?.sourceRecordId,
            genRecordId: undefined
        }
    }
}
