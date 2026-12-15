import type {
    DirectorActionAsset,
    DirectorActorActionClip,
    DirectorActorMeta,
    DirectorLensSpec,
    DirectorPathClip,
    DirectorScenePackageRef,
    DirectorSceneryMeta,
    DirectorSpaceGenJob,
    DirectorViewportPrefs
} from './director-previz'
import type {Edge, Node, Viewport, XYPosition} from '@xyflow/react'

import type {VideoSubjectEdit} from './video-subject'
import type {AudioEdit} from './audio'
import type {SmartEditState} from './smart-edit'
import type {AgentThinkingStep} from '@/utils/agent-thinking-steps'

export type * from './director-previz'

export type * from './smart-edit'

export type NodeKind =
    | 'image'
    | 'video'
    | 'frame_breakdown'
    | 'smart_edit'
    | 'text'
    | 'storyboard_script'
    | 'director'
    | 'style_library'
    | 'official_asset'
    | 'voice'
    | 'note'

export type ImagePurpose =
    | 'generic'
    | 'character'
    | 'scene'
    | 'prop'
    | 'storyboard'
    | 'reference'
    | 'hd'
    | 'outpaint'
    | 'crop'
    | 'matting'
    | 'erase'
    | 'repaint'
    | 'grid_storyboard'
    | 'layer_separation'
    | 'layer_extract'

export type ImageAiToolKind = 'hd' | 'expand' | 'repaint' | 'erase' | 'matting' | 'crop'

export type ImageHdScale = 2 | 4 | 6
export type ImageFineness = 'high' | 'medium' | 'low'

export type VideoPurpose =
    | 'hd'
    | 'subtitle_removal'
    | 'reshoot'
    | 'continuation'
    | 'trim'
    | 'crop'
    | 'depth_capture'
    | 'audio_separation'
    | 'vocal_extraction'
    | 'background_audio_extraction'
    | 'subject_edit'
export type VideoAudioTool = 'separate' | 'extract_vocals' | 'extract_background_audio'
export type MediaDerivationRole = 'video' | 'audio'

export interface MediaDerivation {
    groupId: string
    sourceNodeId: string
    sourceVideoUrl: string
    sourceRecordId?: number
    operation: VideoAudioTool
    outputRole: MediaDerivationRole
    pairedNodeId: string
}

export type VideoDepthResolution = '480' | '720'
export type VideoResolution = '720' | '1080' | '2K' | '4K'
export type VideoInterpolationMode = 'none' | 'high_quality'
export type VideoFrameRate = 23.976 | 24 | 25 | 29.97 | 30 | 48 | 50 | 59.94 | 60 | 120
export type VideoSlowMotionFactor = 1 | 2 | 3 | 4 | 5
export type VideoSubtitleMode = 'auto' | 'region'

export interface VideoClipRange {
    startSeconds: number
    endSeconds: number
    durationSeconds: number
}

export interface EditorSourceIdentity {
    resultId?: string
    resourceId?: string
    mediaUrl?: string
}

export interface NodeEditorSession {
    sourceIdentity?: EditorSourceIdentity
}

export interface VideoClipSession extends NodeEditorSession {
    nodeId: string
    range: VideoClipRange
    mode?: 'continuation' | 'trim' | 'crop'
    snapToSeconds?: boolean
    loopSelection?: boolean
    cropRect?: LayerSplitRect
}

export interface VideoSubtitleRegion {
    id: string
    rect: LayerSplitRect
}

export interface VideoEditSession extends NodeEditorSession {
    nodeId: string
    mode: VideoSubtitleMode
    regions: VideoSubtitleRegion[]
    historyPast: VideoSubtitleRegion[][]
    historyFuture: VideoSubtitleRegion[][]
}

export type ImageMaskTool = 'brush' | 'rect' | 'eraser'

export interface LayerSplitRect {
    x: number
    y: number
    w: number
    h: number
}

export interface LayerSplitRegion {
    id: string
    rect: LayerSplitRect
    prompt: string
    thumbnailDataUrl?: string
}

export interface LayerSplitSession extends NodeEditorSession {
    nodeId: string
    regions: LayerSplitRegion[]
    activeRegionId: string | null
    draftPrompt: string
    historyPast: LayerSplitRegion[][]
    historyFuture: LayerSplitRegion[][]
}

export interface LayerTransform {
    rect: LayerSplitRect
    rotationDeg: number
    flipX: boolean
    flipY: boolean
    opacity: number
    visible: boolean
}

export interface LayerItem {
    id: string
    resourceId?: string
    mediaUrl: string
    label?: string
    transform: LayerTransform
}

export interface LayerSeparationState {
    sourceNodeId: string
    backgroundResourceId?: string
    backgroundUrl: string
    canvasWidth?: number
    canvasHeight?: number
    backgroundLocked: true
    layers: LayerItem[]
    activeLayerId: string | null
    dirty: boolean
}

export type GridCellCoord = { row: number; col: number }

export type GridStoryboardCellStatus = 'empty' | 'uploading' | 'generating' | 'success' | 'failed'
export type MediaKind = 'image' | 'video' | 'audio' | 'text'

export type FrameBreakdownDimension = 'storyboard' | 'motion' | 'music'

export interface FrameBreakdownConfig {
    dimensions: FrameBreakdownDimension[]
    sourceNodeId?: string
    sourceTitle?: string
}

export interface FrameBreakdownSourceInput {
    nodeId?: string
    title: string
    mediaUrl: string
    resourceIds?: string[]
    primaryResourceId?: string
}

export interface GridStoryboardCell {
    id: string
    row: number
    col: number
    mediaUrl?: string
    resourceId?: string
    mediaKind?: Extract<MediaKind, 'image' | 'video'>
    mediaAspectRatio?: number
    canvasWidth?: number
    canvasHeight?: number
    title?: string
    status?: GridStoryboardCellStatus
}

export interface GridStoryboardOrigin {
    gridNodeId: string
    cellId: string
    sourceNodeId?: string
    canvasWidth?: number
    canvasHeight?: number
}

export interface GridStoryboard {
    rows: number
    columns: number
    aspectRatio: string
    showSerial: boolean
    cells: GridStoryboardCell[]
    sourceNodeId?: string
}

export interface ImageEditSession extends NodeEditorSession {
    mode: 'crop' | 'expand' | 'erase' | 'repaint' | 'grid'
    nodeId: string
    aspectRatio: string
    rect: { x: number; y: number; w: number; h: number }
    showGrid?: boolean
    maskTool?: ImageMaskTool
    brushSize?: number
    repaintPrompt?: string
    gridRows?: number
    gridColumns?: number
    selectedCells?: GridCellCoord[]
    splitMode?: 'GRID' | 'REGIONS'
    regionSelected?: boolean
    hdScale?: 2 | 4
}

export type TouchEditTool = 'point' | 'marquee' | 'brush'
export type TouchEditRegionKind = 'modify' | 'move'
export type TouchEditMenuPhase = 'action' | 'modifyInput' | 'moveConfirm'

export interface TouchEditRect {
    x: number
    y: number
    w: number
    h: number
}

export interface TouchEditRegion {
    id: string
    source: TouchEditTool
    kind: TouchEditRegionKind
    rect: TouchEditRect
    fromRect?: TouchEditRect
    brushPath?: { x: number; y: number }[]
    brushSize?: number
    detectLabel?: string
    instruction: string
    thumbnailDataUrl?: string
}

export interface TouchEditSession extends NodeEditorSession {
    nodeId: string
    tool: TouchEditTool
    brushSize: number
    draft: TouchEditRegion | null
    menuPhase: TouchEditMenuPhase
    activeRegionId: string | null
    edits: TouchEditRegion[]
    history: Array<{
        draft: TouchEditRegion | null
        edits: TouchEditRegion[]
        menuPhase: TouchEditMenuPhase
        activeRegionId: string | null
    }>
    draftInstruction: string
}

export type NodeStatus = 'empty' | 'queued' | 'generating' | 'success' | 'failed'
export type EdgeKind = 'sequence' | 'reference' | 'flow'
export type TextBackgroundId = 'neutral' | 'paper' | 'mist' | 'lavender' | 'sage'
export type TaskStatus =
    | 'queued'
    | 'running'
    | 'waiting'
    | 'succeeded'
    | 'failed'
    | 'cancelled'

export type AutonomyMode = 'structure' | 'ask' | 'semi' | 'auto'
export type Mode = 'free' | 'flow'
export type CanvasTool = 'select' | 'pan'
export type VideoGenMode = 'imageToVideo' | 'multiParam' | 'gridVideo'

export type FlowStep =
    | 'global-setting'
    | 'story-script'
    | 'scene-character'
    | 'storyboard-script'
    | 'storyboard-video'
    | 'dubbing'
    | 'preview'

export type FlowEntityType =
    | 'project'
    | 'story_script'
    | 'rps_asset'
    | 'storyboard'
    | 'storyboard_video'
    | 'dubbing'
    | 'preview'

export interface FlowBinding {
    role: 'step' | 'item'
    step: FlowStep
    entityType: FlowEntityType
    projectId: number
    episodeId: number
    serverId?: number
    assetType?: 'scene' | 'character' | 'prop'
    bindingKey: string
}

export type ComposerRefChannel = 'attachment' | 'mention'

export interface ComposerRef {
    id: string
    kind: 'node' | 'asset' | 'library' | 'upload' | 'frame' | 'likeness'
    nodeId?: string
    assetId?: string
    sourceCategoryCode?: string
    personalAudioAssetId?: string
    title: string
    promptMentionOffsets?: number[]
    mediaKind: MediaKind
    previewUrl?: string
    textContent?: string
    sourceKey?: string
    channel?: ComposerRefChannel
    inputRole?: 'reference' | 'first_frame' | 'last_frame' | 'text' | 'audio'
    inputError?: string
}

export type StoryboardDialogueKind = 'dialogue' | 'narration'

export interface StoryboardDialogueItem {
    id: string
    kind: StoryboardDialogueKind
    speaker?: string
    content: string
}

export interface StoryboardTableRow {
    id: string
    shot: string
    duration: number
    description: string
    shotSize: string
    lighting: string
    dialogue: StoryboardDialogueItem[]
    soundEffect: string
    cameraMovement: string
    finalPrompt: string
    motionPrompt: string
    rowColor?: string
}

export type StoryboardAssetKind = 'scene' | 'character' | 'prop'

export interface StoryboardAssetRef {
    kind: StoryboardAssetKind
    nodeId: string
    title: string
    imageUrl: string
}

export interface FlowAssetImagePreview {
    imageId: number | string
    name?: string
    imageUrl: string
    selected: boolean
}

export interface FlowAssetFormPreview {
    formId: number
    name: string
    prompt: string
    selectedImageUrl?: string
    images: FlowAssetImagePreview[]
}

export interface NodeData extends Record<string, unknown> {
    canvasGenerationRetry?: {
        kind: 'image' | 'video' | 'text' | 'audio'
        prompt: string
        model?: string
        negativePrompt?: string
        generationOptions?: Record<string, unknown>
    }
    mediaId?: string
    canvasResourceIds?: string[]
    canvasPrimaryResourceId?: string
    canvasTransient?: boolean
    imageSplitOrigin?: {
        sourceNodeId: string;
        sourceResourceId: string;
        row?: number;
        col?: number;
        x: number;
        y: number;
        width: number;
        height: number
    }
    canvasCurrentTaskId?: string
    canvasLatestTaskStatus?: string
    canvasCurrentResultId?: string
    previzOfSceneId?: string
    previzOfNodeId?: string
    previzRecordMode?: 'active_camera' | 'director'
    operationOrigin?: 'director_reference' | 'director_recording'
    previzFps?: number
    previzWidth?: number
    previzHeight?: number
    previzBurnedNameplates?: boolean
    labelColor?: import('@/utils/studio/node-labels').LabelId
    kind: NodeKind
    title: string
    defaultTitleKey?: string
    defaultTitleSource?: string
    subtitle?: string
    zoneId?: string
    status: NodeStatus
    prompt: string
    defaultPromptKey?: string
    defaultPromptSource?: string
    documentContent?: string
    emptyNextStepConsumed?: boolean
    textEditingEnabled?: boolean
    displayWidth?: number
    displayHeight?: number
    textBackground?: TextBackgroundId
    imagePurpose?: ImagePurpose
    imageDescribe?: { sourceNodeId: string }
    composerAgentOpen?: boolean
    composerSkillId?: string
    composerRefs?: ComposerRef[]
    storyboardCompositionId?: string
    highlightRefNodeId?: string
    negativePrompt?: string
    model?: string
    modelName?: string
    modelCostCredits?: number | null
    modelIsFree?: boolean
    recommendedDurationSeconds?: number | null
    recommendedDurationSource?: string | null
    recommendedDurationDescription?: string | null
    composerAgentCode?: string
    composerAgentName?: string
    mediaKind?: MediaKind
    frameBreakdown?: FrameBreakdownConfig
    smartEdit?: SmartEditState
    smartEditOrigin?: { nodeId: string; kind: 'video' | 'voice'; sourceNodeId?: string }
    generationOptions?: {
        aspectRatio?: string
        duration?: number
        audioEnabled?: boolean
        motion?: string
        shootingTechnique?: string
        voice?: string
        quality?: string
        count?: number
        imageCustomSize?: string
        imageParameters?: Record<string, string | boolean>
        videoMode?: VideoGenMode
        videoCapability?: string
        endFrameEnabled?: boolean
        startFrameUrl?: string
        endFrameUrl?: string
        styleId?: string
        styleName?: string
        stylePreviewUrl?: string
        stylePrompt?: string
        benchPreset?: 'three_view' | 'multi_camera' | 'quad_grid'
        texture?: { preset?: string; sharpness?: number; contrast?: number; grain?: number }
        narrative?: { shotSize?: string; cameraHeight?: string; moods?: string[] }
        autoLink?: boolean
        audioCapability?: string
        audioFunction?: import('@/utils/studio/canvas-official-audio').CanvasAudioFunction
        audioParameters?: Record<string, unknown>
        audioFiles?: import('./audio-model').AudioFileReference[]
        audioResourceIds?: string[]
        audioPurpose?: 'speech' | 'music'
        audioLanguage?: 'zh' | 'en'
        sampleRate?: 8000 | 16000 | 24000 | 48000
        audioFormat?: 'wav' | 'mp3' | 'pcm' | 'ogg_opus'
        lyricsMode?: 'adaptive' | 'custom'
        lyrics?: string
    }
    mediaUrl?: string
    mediaAspectRatio?: number
    resultSummary?: string
    composerHidden?: boolean
    layerSeparation?: LayerSeparationState
    gridStoryboard?: GridStoryboard
    gridStoryboardOrigin?: GridStoryboardOrigin
    imageToolOptions?: {
        provider?: string
        modelCode?: string
        scale?: ImageHdScale
        fineness?: ImageFineness
        aspectRatio?: string
        quality?: string
        count?: number
        sourceNodeId?: string
    }
    videoPurpose?: VideoPurpose
    videoSubjectEdit?: VideoSubjectEdit
    audioEdit?: AudioEdit
    audioRunId?: string
    operationRunId?: string
    audioDurationSeconds?: number
    mediaDerivation?: MediaDerivation
    videoToolOptions?: {
        sourceNodeId?: string
        sourceResourceId?: string
        promptContext?: string
        sourceVideoUrl?: string
        sourceRecordId?: number
        depthResolution?: VideoDepthResolution
        clipRange?: VideoClipRange
        cropRect?: LayerSplitRect
        resolution?: VideoResolution
        interpolationMode?: VideoInterpolationMode
        frameRate?: VideoFrameRate
        slowMotionFactor?: VideoSlowMotionFactor
        subtitleMode?: VideoSubtitleMode
        subtitleRegions?: VideoSubtitleRegion[]
    }
    storyboardRows?: StoryboardTableRow[]
    storyboardAssets?: StoryboardAssetRef[]
    flowAssetForms?: FlowAssetFormPreview[]
    storyboardWorkflowStep?: 1 | 2 | 3
    storyboardPromptMode?: 'smart' | 'balanced'
    storyboardPromptTaskId?: number
    storyboardPromptTaskStatus?: 'QUEUED' | 'PENDING' | 'PROCESSING' | 'SUCCEEDED' | 'FAILED' | 'CANCELLED'
    storyboardPromptTaskRowIds?: string[]
    errorMessage?: string
    storyboardId?: string
    assetId?: string
    bindingKey?: string
    flowBinding?: FlowBinding
    flowLayoutOnly?: boolean
    directorSceneId?: string
    groupId?: string
    renderLod?: 'ghost' | 'compact' | 'full'
    createdAt: string
    updatedAt: string
}

export interface ZoneData extends Record<string, unknown> {
    zoneId: string
    title: string
    caption: string
    color: string
    collapsed: boolean
}

export type CanvasNode = Node<NodeData, 'node'>
export type ZoneNode = Node<ZoneData, 'zone'>

export interface GroupData extends Record<string, unknown> {
    title: string
    childIds: string[]
    colorTag?: string | null
    layoutMode?: 'auto' | 'manual'
}

export type GroupNode = Node<GroupData, 'group'>
export type FlowNode = CanvasNode | GroupNode | ZoneNode

export interface EdgeData extends Record<string, unknown> {
    kind: EdgeKind
    label: string
    flowManaged?: boolean
    bindingKey?: string
    energy?: boolean
}

export type FlowEdge = Edge<EdgeData>

export interface Zone {
    id: string
    title: string
    caption: string
    color: string
    position: XYPosition
    width: number
    height: number
    collapsed: boolean
}

export interface Group {
    id: string
    title: string
    position: XYPosition
    width: number
    height: number
    childIds: string[]
    layoutMode?: 'auto' | 'manual'
    colorTag?: string | null
}

export interface SavedAsset {
    id: string
    sourceNodeId: string
    kind: 'image' | 'video'
    title: string
    mediaUrl: string
    mediaKind?: MediaKind
    createdAt: string
}

export interface Task {
    id: string
    title: string
    nodeId?: string
    targetNodeIds?: string[]
    runId?: string
    stage: string
    progress: number
    status: TaskStatus
    errorMessage?: string
    remoteTaskId?: number
    canvasProgress?: number | null
    canvasVideoFinishEta?: { p50: number; p90: number }
    canvasAwaitingVerification?: boolean
    canvasTaskId?: string
    canvasOperationId?: string
    canCancel?: boolean
    remoteTaskType?: 'storyboard_prompt' | 'director_space_gen'
    resultKind?: 'image' | 'video' | 'audio' | 'video_audio' | 'layer_split' | 'touch_edit' | 'director_space'
    inputSnapshotHash?: string
    inputNodeIds?: string[]
    autonomyMode?: AutonomyMode
    completedNodeIds?: string[]
    createdAt: string
    updatedAt: string
}

export type ConversationPhase =
    | 'idle'
    | 'clarifying'
    | 'planning'
    | 'awaiting_confirmation'
    | 'executing'
    | 'paused'
    | 'completed'
    | 'failed'

export interface ConversationPlanStep {
    id: 'screenplay' | 'assets' | 'storyboard' | 'video'
    label: string
    status: 'pending' | 'waiting' | 'running' | 'completed' | 'failed'
    credits?: number
}

export interface ConversationState {
    phase: ConversationPhase
    goal: string
    parameters: { durationSeconds?: number; style?: string }
    pendingField?: 'durationSeconds' | 'style'
    planSteps: ConversationPlanStep[]
    updatedAt: string
}

export interface ChatMessage {
    id: string
    role: 'user' | 'assistant'
    content: string
    status?: 'thinking' | 'generating' | 'complete' | 'failed'
    reasoning?: string
    thinkingSteps?: AgentThinkingStep[]
    thinkingStartedAt?: string
    thinkingCompletedAt?: string
    actionable?: boolean
    nodeIds?: string[]
    nodeReferences?: Array<{ id: string; title: string; kind: NodeKind }>
    quickReplies?: Array<{ label: string; value: string }>
    quickReplyField?: 'durationSeconds' | 'style'
    actions?: Array<{ id: 'confirm_plan' | 'revise_plan'; label: string; primary?: boolean }>
    createdAt: string
}

export type DirectorObjectKind = 'actor' | 'prop' | 'scenery'
export type DirectorPropShape = 'box' | 'sphere' | 'cylinder' | 'torus' | 'cone' | 'pyramid' | 'capsule'
export type DirectorViewMode = 'director' | 'camera'
export type DirectorAspectRatio = 'adaptive' | '21:9' | '16:9' | '4:3' | '1:1' | '3:4' | '9:16'
export type DirectorModelFormat = 'fbx' | 'obj' | 'glb' | 'gltf'
export type DirectorModelAssetKind = 'actor' | 'prop'

export interface DirectorModelAsset {
    resourceId?: string
    bundle?: import('./canvas-api').CanvasModelBundle
    id: string
    name: string
    fileName: string
    url: string
    format: DirectorModelFormat
    kind: DirectorModelAssetKind
    source: 'local' | 'library' | 'builtin'
    byteSize?: number
    createdAt: string
}

export interface DirectorTransform {
    position: [number, number, number]
    rotation: [number, number, number]
    scale: [number, number, number]
}

export interface DirectorObject {
    scenery?: DirectorSceneryMeta
    actorMeta?: DirectorActorMeta
    id: string
    kind: DirectorObjectKind
    name: string
    color: string
    shape?: DirectorPropShape
    sourceNodeId?: string
    referenceImageUrl?: string
    modelAssetId?: string
    crowdGroupId?: string
    visible?: boolean
    locked?: boolean
    transform: DirectorTransform
    pose: Record<string, number>
}

export type DirectorLightKind = 'ambient' | 'directional' | 'point' | 'spot'

export interface DirectorLight {
    id: string
    kind: DirectorLightKind
    name: string
    color: string
    intensity: number
    position: [number, number, number]
    enabled: boolean
}

export interface DirectorCamera {
    position: [number, number, number]
    target: [number, number, number]
    fov: number
    roll?: number
}

export interface DirectorCameraBookmark {
    lens?: DirectorLensSpec
    aimObjectId?: string
    id: string
    name: string
    camera: DirectorCamera
    preset?: string
    thumbnailUrl?: string
    visible?: boolean
    locked?: boolean
    createdAt?: string
}

export interface DirectorCapture {
    id: string
    name: string
    mediaUrl: string
    camera: DirectorCamera
    createdAt: string
}

export type DirectorTransformTuple = [number, number, number]

export interface DirectorKeyframeTransformValue {
    position: DirectorTransformTuple
    rotation: DirectorTransformTuple
    scale: DirectorTransformTuple
}

export interface DirectorObjectTimelineKeyframe {
    id: string
    time: number
    value: DirectorKeyframeTransformValue
}

export interface DirectorObjectTimelineTrack {
    objectId: string
    keyframes: DirectorObjectTimelineKeyframe[]
}

export interface DirectorCameraKeyframeValue {
    position: DirectorTransformTuple
    target: DirectorTransformTuple
    fov: number
    roll?: number
}

export interface DirectorCameraTimelineKeyframe {
    id: string
    time: number
    value: DirectorCameraKeyframeValue
}

export interface DirectorCameraTimelineTrack {
    cameraId: string
    keyframes: DirectorCameraTimelineKeyframe[]
}

export type DirectorPoseKeyframeValue = Record<string, number>

export interface DirectorPoseTimelineKeyframe {
    id: string
    time: number
    value: DirectorPoseKeyframeValue
}

export interface DirectorPoseTimelineTrack {
    objectId: string
    keyframes: DirectorPoseTimelineKeyframe[]
}

export interface DirectorTimelineKeyframe {
    id: string
    objectId: string
    time: number
    transform: DirectorTransform
}

export interface DirectorTimeline {
    actionClips?: DirectorActorActionClip[]
    pathClips?: DirectorPathClip[]
    laneIds?: string[]
    fps?: 30
    duration: number
    currentTime: number
    tracks: DirectorObjectTimelineTrack[]
    cameraTracks: DirectorCameraTimelineTrack[]
    poseTracks: DirectorPoseTimelineTrack[]
    keyframes?: DirectorTimelineKeyframe[]
}

export interface DirectorSceneData {
    modeling?: import('./three-previz').ThreePrevizModeling
    actionLibrary?: DirectorActionAsset[]
    revision?: number
    scenePackage?: DirectorScenePackageRef
    scenePackages?: DirectorScenePackageRef[]
    spaceGenJob?: DirectorSpaceGenJob
    viewportPrefs?: DirectorViewportPrefs
    id: string
    name: string
    objects: DirectorObject[]
    lights: DirectorLight[]
    camera: DirectorCamera
    environmentColor: string
    environmentPreset?: import('@/utils/studio/director-environment').DirectorEnvironment
    weather?: import('@/utils/studio/director-environment').DirectorWeather
    gridVisible?: boolean
    gridSnap?: boolean
    groundVisible?: boolean
    groundOpacity?: number
    aspectRatio?: DirectorAspectRatio
    viewMode?: DirectorViewMode
    directorCamera?: DirectorCamera
    cameraBookmarks?: DirectorCameraBookmark[]
    modelAssets?: DirectorModelAsset[]
    mainCameraPresent?: false
    mainCameraVisible?: boolean
    mainCameraLocked?: boolean
    mainCameraLens?: DirectorLensSpec
    mainCameraAimObjectId?: string
    activeCameraId?: string
    panoramaUrl?: string
    panoramaHistory?: string[]
    panoramaYaw?: number
    panoramaRadius?: number
    captures?: DirectorCapture[]
    timeline?: DirectorTimeline
    prompt?: string
    sourceNodeIds?: string[]
    previewImageUrl?: string
    updatedAt: string
}

export interface WorkspaceSnapshot {
    nodes: CanvasNode[]
    edges: FlowEdge[]
    zones: Zone[]
    groups: Group[]
}

export interface WorkspaceData extends WorkspaceSnapshot {
    version: 1 | 2 | 3
    scopeKey: string
    canvasMode: Mode
    title: string
    viewport: Viewport
    tasks: Task[]
    messages: ChatMessage[]
    conversation: ConversationState
    savedAssets: SavedAsset[]
    directorScenes: Record<string, DirectorSceneData>
    personalTemplates: Template[]
    personalSkills: Skill[]
    reducedMotion: boolean
    savedAt: string
}

export interface Diagnostic {
    id: string
    severity: 'info' | 'warning' | 'error'
    nodeId?: string
    title: string
    reason: string
    action: string
}

export interface Template {
    id: string
    name: string
    description: string
    source?: 'preset' | 'personal'
    nodes: Array<{
        kind: NodeKind
        title: string
        zoneId: string
        position: XYPosition
        mediaKind?: MediaKind
        imagePurpose?: ImagePurpose
    }>
    edges: Array<{ sourceIndex: number; targetIndex: number; kind: EdgeKind }>
}

export interface Skill {
    id: string
    name: string
    description: string
    action:
        | 'structure_only'
        | 'gen_script'
        | 'gen_assets'
        | 'gen_unit_chain'
        | 'diagnose'
        | 'quality_check'
    source: 'preset' | 'personal'
}

export interface EmotionFaceRect {
    x: number;
    y: number;
    w: number;
    h: number
}

export interface EmotionFace {
    id: string
    label: string
    rect: EmotionFaceRect
    source: 'auto' | 'manual' | 'default'
    affinity: number
    arousal: number
}

export interface EmotionSession {
    id: string
    nodeId: string
    sourceUrl: string
    phase: 'picking' | 'editing'
    faces: EmotionFace[]
    selectedFaceId: string | null
    detectionStatus: 'pending' | 'ready' | 'empty' | 'failed'
    manualMode: boolean
    quality: string
    count: number
}
