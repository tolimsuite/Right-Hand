import type { DirectorSceneryMeta, DirectorActorMeta, DirectorActorActionClip, DirectorActionAsset, DirectorLensSpec, DirectorPathClip, DirectorViewportPrefs, DirectorScenePackageRef, DirectorSpaceGenJob } from './director-previz'
export type * from './director-previz'
import type { Edge, Node, Viewport, XYPosition } from '@xyflow/react'

import type { StudioVideoSubjectEdit } from './studio-video-subject'
import type { StudioAudioEdit } from './studio-audio'
import type { StudioSmartEditState } from './studio-smart-edit'
export type * from './studio-smart-edit'

export type StudioNodeKind =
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

export type StudioImagePurpose =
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

export type StudioImageAiToolKind = 'hd' | 'expand' | 'repaint' | 'erase' | 'matting' | 'crop'

export type StudioImageHdScale = 2 | 4 | 6
export type StudioImageFineness = 'high' | 'medium' | 'low'

export type StudioVideoPurpose =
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
export type StudioVideoAudioTool = 'separate' | 'extract_vocals' | 'extract_background_audio'
export type StudioMediaDerivationRole = 'video' | 'audio'

export interface StudioMediaDerivation {
  groupId: string
  sourceNodeId: string
  sourceVideoUrl: string
  sourceRecordId?: number
  operation: StudioVideoAudioTool
  outputRole: StudioMediaDerivationRole
  pairedNodeId: string
}
export type StudioVideoDepthResolution = '480' | '720'
export type StudioVideoResolution = '720' | '1080' | '2K' | '4K'
export type StudioVideoInterpolationMode = 'none' | 'high_quality'
export type StudioVideoFrameRate = 23.976 | 24 | 25 | 29.97 | 30 | 48 | 50 | 59.94 | 60 | 120
export type StudioVideoSlowMotionFactor = 1 | 2 | 3 | 4 | 5
export type StudioVideoSubtitleMode = 'auto' | 'region'

export interface StudioVideoClipRange {
  startSeconds: number
  endSeconds: number
  durationSeconds: number
}

export interface StudioEditorSourceIdentity {
  resultId?: string
  resourceId?: string
  mediaUrl?: string
}

export interface StudioNodeEditorSession {
  sourceIdentity?: StudioEditorSourceIdentity
}

export interface StudioVideoClipSession extends StudioNodeEditorSession {
  nodeId: string
  range: StudioVideoClipRange
  mode?: 'continuation' | 'trim' | 'crop'
  snapToSeconds?: boolean
  loopSelection?: boolean
  cropRect?: StudioLayerSplitRect
}

export interface StudioVideoSubtitleRegion {
  id: string
  rect: StudioLayerSplitRect
}

export interface StudioVideoEditSession extends StudioNodeEditorSession {
  nodeId: string
  mode: StudioVideoSubtitleMode
  regions: StudioVideoSubtitleRegion[]
  historyPast: StudioVideoSubtitleRegion[][]
  historyFuture: StudioVideoSubtitleRegion[][]
}

export type StudioImageMaskTool = 'brush' | 'rect' | 'eraser'

export interface StudioLayerSplitRect {
  x: number
  y: number
  w: number
  h: number
}

export interface StudioLayerSplitRegion {
  id: string
  rect: StudioLayerSplitRect
  prompt: string
  thumbnailDataUrl?: string
}

export interface StudioLayerSplitSession extends StudioNodeEditorSession {
  nodeId: string
  regions: StudioLayerSplitRegion[]
  activeRegionId: string | null
  draftPrompt: string
  historyPast: StudioLayerSplitRegion[][]
  historyFuture: StudioLayerSplitRegion[][]
}

export interface StudioLayerTransform {
  rect: StudioLayerSplitRect
  rotationDeg: number
  flipX: boolean
  flipY: boolean
  opacity: number
  visible: boolean
}

export interface StudioLayerItem {
  id: string
  resourceId?: string
  mediaUrl: string
  label?: string
  transform: StudioLayerTransform
}

export interface StudioLayerSeparationState {
  sourceNodeId: string
  backgroundResourceId?: string
  backgroundUrl: string
  canvasWidth?: number
  canvasHeight?: number
  backgroundLocked: true
  layers: StudioLayerItem[]
  activeLayerId: string | null
  dirty: boolean
}

export type StudioGridCellCoord = { row: number; col: number }

export type StudioGridStoryboardCellStatus = 'empty' | 'uploading' | 'generating' | 'success' | 'failed'
export type StudioMediaKind = 'image' | 'video' | 'audio' | 'text'

export type StudioFrameBreakdownDimension = 'storyboard' | 'motion' | 'music'

export interface StudioFrameBreakdownConfig {
  dimensions: StudioFrameBreakdownDimension[]
  sourceNodeId?: string
  sourceTitle?: string
}

export interface StudioFrameBreakdownSourceInput {
  nodeId?: string
  title: string
  mediaUrl: string
  resourceIds?: string[]
  primaryResourceId?: string
}

export interface StudioGridStoryboardCell {
  id: string
  row: number
  col: number
  mediaUrl?: string
  resourceId?: string
  mediaKind?: Extract<StudioMediaKind, 'image' | 'video'>
  mediaAspectRatio?: number
  canvasWidth?: number
  canvasHeight?: number
  title?: string
  status?: StudioGridStoryboardCellStatus
}

export interface StudioGridStoryboardOrigin {
  gridNodeId: string
  cellId: string
  sourceNodeId?: string
  canvasWidth?: number
  canvasHeight?: number
}

export interface StudioGridStoryboard {
  rows: number
  columns: number
  aspectRatio: string
  showSerial: boolean
  cells: StudioGridStoryboardCell[]
  sourceNodeId?: string
}

export interface StudioImageEditSession extends StudioNodeEditorSession {
  mode: 'crop' | 'expand' | 'erase' | 'repaint' | 'grid'
  nodeId: string
  aspectRatio: string
  rect: { x: number; y: number; w: number; h: number }
  showGrid?: boolean
  maskTool?: StudioImageMaskTool
  brushSize?: number
  repaintPrompt?: string
  gridRows?: number
  gridColumns?: number
  selectedCells?: StudioGridCellCoord[]
  splitMode?: 'GRID' | 'REGIONS'
  regionSelected?: boolean
  hdScale?: 2 | 4
}

export type StudioTouchEditTool = 'point' | 'marquee' | 'brush'
export type StudioTouchEditRegionKind = 'modify' | 'move'
export type StudioTouchEditMenuPhase = 'action' | 'modifyInput' | 'moveConfirm'

export interface StudioTouchEditRect {
  x: number
  y: number
  w: number
  h: number
}

export interface StudioTouchEditRegion {
  id: string
  source: StudioTouchEditTool
  kind: StudioTouchEditRegionKind
  rect: StudioTouchEditRect
  fromRect?: StudioTouchEditRect
  brushPath?: { x: number; y: number }[]
  brushSize?: number
  detectLabel?: string
  instruction: string
  thumbnailDataUrl?: string
}

export interface StudioTouchEditSession extends StudioNodeEditorSession {
  nodeId: string
  tool: StudioTouchEditTool
  brushSize: number
  draft: StudioTouchEditRegion | null
  menuPhase: StudioTouchEditMenuPhase
  activeRegionId: string | null
  edits: StudioTouchEditRegion[]
  history: Array<{
    draft: StudioTouchEditRegion | null
    edits: StudioTouchEditRegion[]
    menuPhase: StudioTouchEditMenuPhase
    activeRegionId: string | null
  }>
  draftInstruction: string
}

export type StudioNodeStatus = 'empty' | 'queued' | 'generating' | 'success' | 'failed'
export type StudioEdgeKind = 'sequence' | 'reference' | 'flow'
export type StudioTextBackgroundId = 'neutral' | 'paper' | 'mist' | 'lavender' | 'sage'
export type StudioTaskStatus =
  | 'queued'
  | 'running'
  | 'waiting'
  | 'succeeded'
  | 'failed'
  | 'cancelled'

export type StudioAutonomyMode = 'structure' | 'ask' | 'semi' | 'auto'
export type StudioMode = 'free' | 'flow'
export type StudioCanvasTool = 'select' | 'pan'
export type StudioVideoGenMode = 'imageToVideo' | 'multiParam' | 'gridVideo'

export type StudioFlowStep =
  | 'global-setting'
  | 'story-script'
  | 'scene-character'
  | 'storyboard-script'
  | 'storyboard-video'
  | 'dubbing'
  | 'preview'

export type StudioFlowEntityType =
  | 'project'
  | 'story_script'
  | 'rps_asset'
  | 'storyboard'
  | 'storyboard_video'
  | 'dubbing'
  | 'preview'

export interface StudioFlowBinding {
  role: 'step' | 'item'
  step: StudioFlowStep
  entityType: StudioFlowEntityType
  projectId: number
  episodeId: number
  serverId?: number
  assetType?: 'scene' | 'character' | 'prop'
  bindingKey: string
}

export type StudioComposerRefChannel = 'attachment' | 'mention'

export interface StudioComposerRef {
  id: string
  kind: 'node' | 'asset' | 'library' | 'upload' | 'frame' | 'likeness'
  nodeId?: string
  assetId?: string
  sourceCategoryCode?: string
  personalAudioAssetId?: string
  title: string
  promptMentionOffsets?: number[]
  mediaKind: StudioMediaKind
  previewUrl?: string
  textContent?: string
  sourceKey?: string
  channel?: StudioComposerRefChannel
  inputRole?: 'reference' | 'first_frame' | 'last_frame' | 'text' | 'audio'
  inputError?: string
}

export type StudioStoryboardDialogueKind = 'dialogue' | 'narration'

export interface StudioStoryboardDialogueItem {
  id: string
  kind: StudioStoryboardDialogueKind
  speaker?: string
  content: string
}

export interface StudioStoryboardTableRow {
  id: string
  shot: string
  duration: number
  description: string
  shotSize: string
  lighting: string
  dialogue: StudioStoryboardDialogueItem[]
  soundEffect: string
  cameraMovement: string
  finalPrompt: string
  motionPrompt: string
  rowColor?: string
}

export type StudioStoryboardAssetKind = 'scene' | 'character' | 'prop'

export interface StudioStoryboardAssetRef {
  kind: StudioStoryboardAssetKind
  nodeId: string
  title: string
  imageUrl: string
}

export interface StudioFlowAssetImagePreview {
  imageId: number | string
  name?: string
  imageUrl: string
  selected: boolean
}

export interface StudioFlowAssetFormPreview {
  formId: number
  name: string
  prompt: string
  selectedImageUrl?: string
  images: StudioFlowAssetImagePreview[]
}

export interface StudioNodeData extends Record<string, unknown> {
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
  imageSplitOrigin?: { sourceNodeId: string; sourceResourceId: string; row?: number; col?: number; x: number; y: number; width: number; height: number }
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
  labelColor?: import('@/utils/studio/studio-node-labels').StudioLabelId
  kind: StudioNodeKind
  title: string
  subtitle?: string
  zoneId?: string
  status: StudioNodeStatus
  prompt: string
  documentContent?: string
  emptyNextStepConsumed?: boolean
  textEditingEnabled?: boolean
  displayWidth?: number
  displayHeight?: number
  textBackground?: StudioTextBackgroundId
  imagePurpose?: StudioImagePurpose
  imageDescribe?: { sourceNodeId: string }
  composerAgentOpen?: boolean
  composerSkillId?: string
  composerRefs?: StudioComposerRef[]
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
  mediaKind?: StudioMediaKind
  frameBreakdown?: StudioFrameBreakdownConfig
  smartEdit?: StudioSmartEditState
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
    videoMode?: StudioVideoGenMode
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
    audioFunction?: import('../utils/studio/canvas-official-audio').CanvasAudioFunction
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
  layerSeparation?: StudioLayerSeparationState
  gridStoryboard?: StudioGridStoryboard
  gridStoryboardOrigin?: StudioGridStoryboardOrigin
  imageToolOptions?: {
    provider?: string
    modelCode?: string
    scale?: StudioImageHdScale
    fineness?: StudioImageFineness
    aspectRatio?: string
    quality?: string
    count?: number
    sourceNodeId?: string
  }
  videoPurpose?: StudioVideoPurpose
  videoSubjectEdit?: StudioVideoSubjectEdit
  audioEdit?: StudioAudioEdit
  audioRunId?: string
  operationRunId?: string
  audioDurationSeconds?: number
  mediaDerivation?: StudioMediaDerivation
  videoToolOptions?: {
    sourceNodeId?: string
    sourceResourceId?: string
    promptContext?: string
    sourceVideoUrl?: string
    sourceRecordId?: number
    depthResolution?: StudioVideoDepthResolution
    clipRange?: StudioVideoClipRange
    cropRect?: StudioLayerSplitRect
    resolution?: StudioVideoResolution
    interpolationMode?: StudioVideoInterpolationMode
    frameRate?: StudioVideoFrameRate
    slowMotionFactor?: StudioVideoSlowMotionFactor
    subtitleMode?: StudioVideoSubtitleMode
    subtitleRegions?: StudioVideoSubtitleRegion[]
  }
  storyboardRows?: StudioStoryboardTableRow[]
  storyboardAssets?: StudioStoryboardAssetRef[]
  flowAssetForms?: StudioFlowAssetFormPreview[]
  storyboardWorkflowStep?: 1 | 2 | 3
  storyboardPromptMode?: 'smart' | 'balanced'
  storyboardPromptTaskId?: number
  storyboardPromptTaskStatus?: 'QUEUED' | 'PENDING' | 'PROCESSING' | 'SUCCEEDED' | 'FAILED' | 'CANCELLED'
  storyboardPromptTaskRowIds?: string[]
  errorMessage?: string
  storyboardId?: string
  assetId?: string
  bindingKey?: string
  flowBinding?: StudioFlowBinding
  flowLayoutOnly?: boolean
  directorSceneId?: string
  groupId?: string
  renderLod?: 'ghost' | 'compact' | 'full'
  createdAt: string
  updatedAt: string
}

export interface StudioZoneData extends Record<string, unknown> {
  zoneId: string
  title: string
  caption: string
  color: string
  collapsed: boolean
}

export type StudioCanvasNode = Node<StudioNodeData, 'studioNode'>
export type StudioZoneNode = Node<StudioZoneData, 'studioZone'>

export interface StudioGroupData extends Record<string, unknown> {
  title: string
  childIds: string[]
  colorTag?: string | null
  layoutMode?: 'auto' | 'manual'
}

export type StudioGroupNode = Node<StudioGroupData, 'studioGroup'>
export type StudioFlowNode = StudioCanvasNode | StudioGroupNode | StudioZoneNode

export interface StudioEdgeData extends Record<string, unknown> {
  kind: StudioEdgeKind
  label: string
  flowManaged?: boolean
  bindingKey?: string
  energy?: boolean
}

export type StudioFlowEdge = Edge<StudioEdgeData>

export interface StudioZone {
  id: string
  title: string
  caption: string
  color: string
  position: XYPosition
  width: number
  height: number
  collapsed: boolean
}

export interface StudioGroup {
  id: string
  title: string
  position: XYPosition
  width: number
  height: number
  childIds: string[]
  layoutMode?: 'auto' | 'manual'
  colorTag?: string | null
}

export interface StudioSavedAsset {
  id: string
  sourceNodeId: string
  kind: 'image' | 'video'
  title: string
  mediaUrl: string
  mediaKind?: StudioMediaKind
  createdAt: string
}

export interface StudioTask {
  id: string
  title: string
  nodeId?: string
  targetNodeIds?: string[]
  runId?: string
  stage: string
  progress: number
  status: StudioTaskStatus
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
  autonomyMode?: StudioAutonomyMode
  completedNodeIds?: string[]
  createdAt: string
  updatedAt: string
}

export type StudioConversationPhase =
  | 'idle'
  | 'clarifying'
  | 'planning'
  | 'awaiting_confirmation'
  | 'executing'
  | 'paused'
  | 'completed'
  | 'failed'

export interface StudioConversationPlanStep {
  id: 'screenplay' | 'assets' | 'storyboard' | 'video'
  label: string
  status: 'pending' | 'waiting' | 'running' | 'completed' | 'failed'
  credits?: number
}

export interface StudioConversationState {
  phase: StudioConversationPhase
  goal: string
  parameters: { durationSeconds?: number; style?: string }
  pendingField?: 'durationSeconds' | 'style'
  planSteps: StudioConversationPlanStep[]
  updatedAt: string
}

import type { AgentThinkingStep } from '@/utils/agent-thinking-steps'

export interface StudioChatMessage {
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
  nodeReferences?: Array<{ id: string; title: string; kind: StudioNodeKind }>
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

export interface StudioWorkspaceSnapshot {
  nodes: StudioCanvasNode[]
  edges: StudioFlowEdge[]
  zones: StudioZone[]
  groups: StudioGroup[]
}

export interface StudioWorkspaceData extends StudioWorkspaceSnapshot {
  version: 1 | 2 | 3
  scopeKey: string
  studioMode: StudioMode
  title: string
  viewport: Viewport
  tasks: StudioTask[]
  messages: StudioChatMessage[]
  conversation: StudioConversationState
  savedAssets: StudioSavedAsset[]
  directorScenes: Record<string, DirectorSceneData>
  personalTemplates: StudioTemplate[]
  personalSkills: StudioSkill[]
  reducedMotion: boolean
  savedAt: string
}

export interface StudioDiagnostic {
  id: string
  severity: 'info' | 'warning' | 'error'
  nodeId?: string
  title: string
  reason: string
  action: string
}

export interface StudioTemplate {
  id: string
  name: string
  description: string
  source?: 'preset' | 'personal'
  nodes: Array<{
    kind: StudioNodeKind
    title: string
    zoneId: string
    position: XYPosition
    mediaKind?: StudioMediaKind
    imagePurpose?: StudioImagePurpose
  }>
  edges: Array<{ sourceIndex: number; targetIndex: number; kind: StudioEdgeKind }>
}

export interface StudioSkill {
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

export interface StudioEmotionFaceRect { x: number; y: number; w: number; h: number }
export interface StudioEmotionFace {
  id: string
  label: string
  rect: StudioEmotionFaceRect
  source: 'auto' | 'manual' | 'default'
  affinity: number
  arousal: number
}
export interface StudioEmotionSession {
  id: string
  nodeId: string
  sourceUrl: string
  phase: 'picking' | 'editing'
  faces: StudioEmotionFace[]
  selectedFaceId: string | null
  detectionStatus: 'pending' | 'ready' | 'empty' | 'failed'
  manualMode: boolean
  quality: string
  count: number
}
