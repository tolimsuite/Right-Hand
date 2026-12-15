import type {TaskPartialFailedData} from '@/utils/task-partial-failed'
import type {CountProgressSnapshot} from '@/utils/task-sse-progress-text'

export interface ExtractAgentOption {
    id: string
    name: string
    desc?: string
    thumbnail?: string
    bizCategoryCode?: string
    defaultModelCode?: string
}

export interface ExtractAgents {
    scene: ExtractAgentOption
    character: ExtractAgentOption
    prop: ExtractAgentOption
}

export type PendingExtractFormAssetItem = {
    assetId: number
    assetType: 'scene' | 'character' | 'prop'
    title: string
}

export interface SceneImage {
    id: string
    title: string
    url: string
    thumbnail?: string
    source: string
    importDate: string
}

export interface CharacterImage {
    id: string
    title: string
    url: string
    thumbnail?: string
    source: string
    importDate: string
}

export type SceneGenerationStatus = 'idle' | 'generating' | 'success' | 'failed'

export type ExtractUiScopeSnapshot = {
    isExtractingAssets: boolean
    extractingStage: 'scene' | 'character' | 'prop'
    extractingStages: { scene: boolean; character: boolean; prop: boolean }
    extractingTaskProgress: {
        percent: number
        stepTitle: string
        message: string
        stepIndex: number | null
        stepTotal: number | null
    }
}

export type Step3GenVisualScopeMaps = {
    scene: Record<number, SceneGenerationStatus>
    character: Record<string, SceneGenerationStatus>
    prop: Record<string, SceneGenerationStatus>
    modalSseTasks?: Record<string, SceneModalSseTaskSnapshot>
}

export type SceneModalSseTaskKind =
    | 'edit-image'
    | 'dialogue'
    | 'upscale'
    | 'multi-view'
    | 'setting-card'
    | 'form-image'

export type SceneModalSseTaskSnapshot = {
    taskId: number
    taskKind: SceneModalSseTaskKind
    sceneIdx: number
    imageIdx: number
    formId?: number | null
    imageId?: number | null
    editorScopeKey: string
    message?: string
    stepTitle?: string
}

export type StoryboardModalImageGenKind =
    | 'storyboard'
    | 'dialogue'
    | 'upscale'
    | 'multiangle'
    | 'ninegrid'

export type StoryboardImageGenTaskSnapshot = {
    taskId: number
    sceneIdx: number
    kind?: StoryboardModalImageGenKind
    imageIdx?: number
    message?: string
    stepTitle?: string
}

export type StoryboardVideoGenTaskSnapshot = {
    taskId: number
    sceneIdx: number
    taskKind: 'i2v' | 'multi' | 'edge' | 'grid'
    message?: string
    stepTitle?: string
}

export type StoryboardDubbingGenTaskSnapshot = {
    taskId?: number
    composeBatchId?: string
    audioRecordId?: number
    sceneIdx: number
    lipSync?: boolean
    message?: string
    stepTitle?: string
}

export type StoryboardVideoPromptGenTaskKind =
    | 'video-prompt-gen'
    | 'grid-video-prompt-gen'
    | 'multi-video-prompt-gen'

export type StoryboardVideoPromptGenTaskSnapshot = {
    taskId: number
    sceneIdx: number
    taskKind: StoryboardVideoPromptGenTaskKind
}

export type Step4PlusLiveGenSnapshot = {
    isGeneratingStoryboard: boolean
    storyboardGenerationProgress: CountProgressSnapshot
    storyboardGenerationError: string | null
    isGeneratingStoryboardImageBatch: boolean
    storyboardImageBatchProgress: CountProgressSnapshot
    storyboardImageBatchError: string | null
    storyboardImageBatchActiveTaskId: number | null
    storyboardImageBatchActiveImageTaskId: number | null
    storyboardPanelImageGenStatusByStoryboardId: Record<string, SceneGenerationStatus>
    storyboardImageBatchTargetStoryboardIds: number[]
    isGeneratingStoryboardVideo: boolean
    storyboardVideoBatchProgress: CountProgressSnapshot
    storyboardVideoBatchError: string | null
    storyboardVideoBatchActivePromptTaskId: number | null
    storyboardVideoBatchActiveVideoTaskId: number | null
    storyboardPanelVideoGenStatusByStoryboardId: Record<string, SceneGenerationStatus>
    storyboardPanelVideoGenErrorByStoryboardId: Record<string, string>
    storyboardVideoBatchTargetStoryboardIds: number[]
    dubbingBatchGeneratingIndices: number[]
    storyboardScriptActiveTaskId: number | null
    storyboardScriptPartialFailedData: TaskPartialFailedData | null
    storyboardImageGenTasksByStoryboardId: Record<string, StoryboardImageGenTaskSnapshot>
    storyboardImagePromptGenTasksByStoryboardId: Record<string, StoryboardImageGenTaskSnapshot>
    storyboardVideoGenTasksByStoryboardId: Record<string, StoryboardVideoGenTaskSnapshot>
    storyboardVideoPromptGenTasksByStoryboardId: Record<string, StoryboardVideoPromptGenTaskSnapshot>
    storyboardDubbingGenTasksByStoryboardId: Record<string, StoryboardDubbingGenTaskSnapshot>
    episodeExportTaskId: number | null
    episodeExportEditorId: number | null
}

export function liveGenScopeKeyFromIds(projectId: number | null, episodeId: number | null): string {
    const pid = projectId != null && Number.isFinite(Number(projectId)) ? Number(projectId) : 0
    if (episodeId === null || episodeId === undefined) {
        return `${pid}:0`
    }
    const n = Number(episodeId)
    const ep = Number.isFinite(n) && n >= 0 ? n : 0
    return `${pid}:${ep}`
}

export function scopeKeyLegacyAliases(key: string): string[] {
    const keys = [key]
    const m = /^(\d+):(.+)$/.exec(String(key || '').trim())
    if (!m) return keys
    const pid = m[1]
    const ep = m[2]
    if (ep === 'null') keys.push(`${pid}:0`)
    if (ep === '0') keys.push(`${pid}:null`)
    return keys
}

export type ExtractModelCodesMap = {
    scene: string
    character: string
    prop: string
}

export type OptionalModelCodesScopeSnapshot = {
    extractText: ExtractModelCodesMap
    extractImage: ExtractModelCodesMap
    storyboardScriptModelCode: string
    storyboardStylistModelCode: string
    storyboardScriptAgentId: string
    storyboardScriptAgentName: string
    storyboardScriptAgentDesc: string
    storyboardScriptAgentThumbnail: string
    extract?: ExtractModelCodesMap
}

export type StoryboardVideoSettingsScopeSnapshot = {
    agentId: string
    agentName: string
    agentDesc: string
    agentThumbnail: string
    videoModel: string
    videoPromptModelCode: string
    aspectRatio: string
    resolution: string
    durationSeconds?: number
    soundEffects: 'none' | 'with-sound'
}
