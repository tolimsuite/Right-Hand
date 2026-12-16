import {translate as translateGlobal} from '@/locales'
import type {
    CanvasNode,
    FlowEdge,
    SmartEditAudioClip,
    SmartEditClipRange,
    SmartEditPlaybook,
    SmartEditState,
    SmartEditTimeline,
    SmartEditVideoClip
} from '@/types'

export const SMART_EDIT_PLAYBOOKS: ReadonlyArray<{id: SmartEditPlaybook; label: string}> = [
    {
        id: 'mix',
        get label() {
            return translateGlobal('components.utils.studio.smart.edit.f28da750')
        }
    },
    {
        id: 'talk',
        get label() {
            return translateGlobal('components.utils.studio.smart.edit.a98770eb')
        }
    },
    {
        id: 'explain',
        get label() {
            return translateGlobal('components.utils.studio.smart.edit.6586fa44')
        }
    }
]
export const SMART_EDIT_OVERLAY_RECT = {x: 0.62, y: 0.08, w: 0.32, h: 0.32}
export const SMART_EDIT_SOURCE_LIMIT = 24

export function emptySmartEditTimeline(): SmartEditTimeline {
    return {durationSeconds: 0.1, videoClips: [], overlayClips: [], audioClips: [], subtitles: [], texts: []}
}

export function defaultSmartEditState(): SmartEditState {
    return {
        playbook: 'mix',
        chrome: 'docked',
        timelineZoom: 1,
        snapping: true,
        hiddenTracks: [],
        dismissedSourceIds: [],
        timeline: emptySmartEditTimeline()
    }
}

export function isSmartEditSourceCandidate(targetNodeId: string, candidate: Pick<CanvasNode, 'id' | 'data'>): boolean {
    return (
        candidate.id !== targetNodeId &&
        ['video', 'voice', 'image'].includes(candidate.data.kind) &&
        Boolean(candidate.data.mediaUrl?.trim())
    )
}

export function smartEditConnectedIds(
    target: Pick<CanvasNode, 'id' | 'data'> | undefined,
    nodeId: string,
    edges: FlowEdge[]
): string[] {
    return [
        ...new Set([
            ...edges
                .filter((edge) => edge.target === nodeId && edge.data?.kind === 'reference')
                .map((edge) => edge.source),
            ...(target?.data.composerRefs || []).flatMap((ref) => (ref.nodeId ? [ref.nodeId] : []))
        ])
    ]
}

export function smartEditSources(nodeId: string, nodes: CanvasNode[], edges: FlowEdge[]): CanvasNode[] {
    const byId = new Map(nodes.map((node) => [node.id, node]))
    return smartEditConnectedIds(byId.get(nodeId), nodeId, edges).flatMap((id) => {
        const node = byId.get(id)
        return node && isSmartEditSourceCandidate(nodeId, node) ? [node] : []
    })
}

export function clipEndSeconds(
    clip:
        | {timelineStartSeconds: number; range: SmartEditClipRange}
        | {
              timelineStartSeconds: number
              durationSeconds: number
          }
): number {
    return (
        clip.timelineStartSeconds +
        ('range' in clip ? clip.range.endSeconds - clip.range.startSeconds : clip.durationSeconds)
    )
}

export function sequenceMainVideo(clips: SmartEditVideoClip[]): SmartEditVideoClip[] {
    let cursor = 0
    let changed = false
    const next = clips.map((clip) => {
        const start = cursor
        cursor += clip.range.endSeconds - clip.range.startSeconds
        if (clip.timelineStartSeconds !== start) {
            changed = true
            return {...clip, timelineStartSeconds: start}
        }
        return clip
    })
    return changed ? next : clips
}

export function packMainVideoOnLoad(timeline: SmartEditTimeline): SmartEditTimeline {
    const sorted = [...timeline.videoClips].sort(
        (a, b) => a.timelineStartSeconds - b.timelineStartSeconds || a.id.localeCompare(b.id)
    )
    const sameOrder = sorted.every((clip, index) => clip === timeline.videoClips[index])
    const videoClips = sequenceMainVideo(sameOrder ? timeline.videoClips : sorted)
    if (videoClips === timeline.videoClips) return timeline
    return {...timeline, videoClips, durationSeconds: timelineDurationSeconds({...timeline, videoClips})}
}

export function smartEditMediaClips(timeline: SmartEditTimeline): SmartEditAudioClip[] {
    return [...timeline.videoClips, ...timeline.overlayClips, ...timeline.audioClips]
}

export function smartEditDistinctSourceCount(timeline: SmartEditTimeline): number {
    return new Set(smartEditMediaClips(timeline).map((clip) => clip.sourceResourceId || clip.sourceNodeId)).size
}

export function timelineDurationSeconds(timeline: SmartEditTimeline): number {
    return Math.max(
        0.1,
        ...smartEditMediaClips(timeline).map(clipEndSeconds),
        ...[...timeline.subtitles, ...timeline.texts].map((cue) => cue.timelineStartSeconds + cue.durationSeconds)
    )
}

export function smartEditExportFingerprint(
    edit: Pick<SmartEditState, 'timeline' | 'hiddenTracks'>,
    aspectRatio?: string
): string {
    return JSON.stringify({timeline: edit.timeline, hiddenTracks: edit.hiddenTracks, aspect: aspectRatio})
}

export function setSmartEditPlaybook(state: SmartEditState, playbook: SmartEditPlaybook): SmartEditState {
    return state.playbook === playbook ? state : {...state, playbook}
}
