import type {LayerSplitRect, VideoClipRange} from './'

export type VideoSubjectMode = 'remove' | 'modify' | 'replace' | 'matting'
export type VideoSubjectTool = 'point' | 'rectangle' | 'brush' | 'eraser'

export interface SubjectPoint {
    x: number;
    y: number
}

export interface SubjectStroke {
    tool: 'brush' | 'eraser'
    size: number
    points: SubjectPoint[]
}

export interface SubjectSelection {
    tool: 'point' | 'rectangle' | 'brush'
    point?: SubjectPoint
    rect: LayerSplitRect
    strokes: SubjectStroke[]
}

export interface SubjectCandidate {
    id: string
    label: string
    rect: LayerSplitRect
    thumbnailUrl: string
    maskUrl?: string
}

export interface VideoSubjectMark {
    id: string
    frameSeconds: number
    selection: SubjectSelection
    candidates: SubjectCandidate[]
    candidateId: string
    instruction: string
    replacementUrl?: string
    replacementNodeId?: string
    replacementResourceId?: string
    confirmed: boolean
}

export interface VideoSubjectEdit {
    mode: VideoSubjectMode
    sourceNodeId: string
    sourceVideoUrl: string
    sourceTitle: string
    sourceRecordId?: number
    range: VideoClipRange
    marks: VideoSubjectMark[]
}

export interface VideoSubjectDetectRequest {
    sourceVideoUrl: string
    sourceNodeId: string
    frameSeconds: number
    selection: SubjectSelection
    projectId?: number
    episodeId?: number
}

export interface VideoSubjectDetectData {
    taskId?: number
    candidates?: SubjectCandidate[]
}
