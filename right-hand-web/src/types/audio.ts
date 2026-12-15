export type AudioOperation = 'TRIM' | 'SPEED' | 'CUSTOM_SPLIT'

export interface AudioEdit {
    operation: AudioOperation
    sourceNodeId: string
    sourceAudioUrl: string
    sourceTitle: string
    sourceRecordId?: number
    durationSeconds: number
    startSeconds: number
    endSeconds: number
    speed: number
    instruction: string
}

export interface AudioOperationRequest {
    nodeId: string
    targetNodeId: string
    operation: AudioOperation
    sourceAudioUrl: string
    sourceRecordId?: number
    projectId?: number
    episodeId?: number
    parameters: {
        clipRange?: { startSeconds: number; endSeconds: number }
        speed?: number
        preservePitch?: boolean
        instruction?: string
    }
}

export interface AudioOutput {
    audioUrl: string;
    durationSeconds?: number;
    recordId?: number
}
